#!/usr/bin/env python3
"""Verificador del contrato del detail_model.mlpackage (ML-03, lado iOS).

Valida la spec del paquete Core ML contra lo que consumira el equipo iOS
(IOS-02): entradas image 640x640 + iouThreshold + confidenceThreshold,
salidas confidence + coordinates, etiquetas embebidas (stringClassLabels)
y pesos presentes.

La verificacion de inferencia real solo corre en macOS (CoreML es runtime
de Apple); en Linux se verifica la spec y se omite la prediccion.

Uso:
    python verificar_mlpackage.py [--model detail_model.mlpackage]
                                 [--labels detail_labels.txt]
                                 [--image ../../TestPics/01.jpeg]
"""
from __future__ import annotations

import argparse
import platform
import sys
from pathlib import Path

import coremltools as ct

BASE = Path(__file__).resolve().parent
DEFAULT_MODEL = BASE / "detail_model.mlpackage"
DEFAULT_LABELS = BASE / "detail_labels.txt"
DEFAULT_IMAGE = BASE.parent.parent / "TestPics" / "01.jpeg"

ES_MAC = platform.system() == "Darwin"
CLASES_ESPERADAS = ["Bottle", "With_Cap", "Without_Cap"]


def report(nombre: str, ok: bool, detalle: str) -> None:
    marca = "[OK]  " if ok else "[FAIL]"
    print(f"{marca} {nombre}: {detalle}")


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--model", default=str(DEFAULT_MODEL))
    ap.add_argument("--labels", default=str(DEFAULT_LABELS))
    ap.add_argument("--image", default=str(DEFAULT_IMAGE))
    args = ap.parse_args()

    fallas = 0
    total = 0

    def check(nombre: str, ok: bool, detalle: str) -> None:
        nonlocal fallas, total
        total += 1
        if not ok:
            fallas += 1
        report(nombre, ok, detalle)

    # ---------------------------------------------------------------- CHECK 1: estructura y carga
    pkg = Path(args.model)
    if not pkg.exists():
        print(f"Paquete no encontrado: {args.model}")
        return 1
    check("1. Estructura: Manifest.json", (pkg / "Manifest.json").exists(), str(pkg / "Manifest.json"))

    pesos = pkg / "Data" / "com.apple.CoreML" / "weights"
    check(
        "1. Estructura: pesos presentes",
        pesos.exists(),
        str(pesos.relative_to(pkg.parent)) if pesos.exists() else "no existe Data/com.apple.CoreML/weights",
    )

    try:
        ml = ct.models.MLModel(str(pkg))
    except Exception as e:
        check("1. Carga con coremltools", False, str(e)[:150])
        return 1
    check("1. Carga con coremltools", True, pkg.name)

    spec = ml.get_spec()

    # ---------------------------------------------------------------- CHECK 2: entradas
    entradas = list(spec.description.input)
    nombres = [e.name for e in entradas]
    check("2. Entradas: nombres", nombres == ["image", "iouThreshold", "confidenceThreshold"], str(nombres))

    img = next((e for e in entradas if e.name == "image"), None)
    if img is not None and img.type.WhichOneof("Type") == "imageType":
        h, w = img.type.imageType.height, img.type.imageType.width
        check("2. Entrada image: tipo", True, f"imageType {w}x{h}")
        check("2. Entrada image: tamaño esperado 640x640", w == 640 and h == 640, f"{w}x{h}")
    else:
        check("2. Entrada image: tipo", False, "no es imageType")
        check("2. Entrada image: tamaño esperado 640x640", False, "no verificable sin imageType")

    for nombre in ("iouThreshold", "confidenceThreshold"):
        e = next((e for e in entradas if e.name == nombre), None)
        es_double = e is not None and e.type.WhichOneof("Type") == "doubleType"
        check(
            f"2. Entrada {nombre}: tipo double (ajustable en inferencia)",
            es_double,
            "doubleType" if es_double else "faltante o tipo incorrecto",
        )

    # ---------------------------------------------------------------- CHECK 3: salidas
    salidas = list(spec.description.output)
    nombres_out = [o.name for o in salidas]
    check("3. Salidas: nombres", nombres_out == ["confidence", "coordinates"], str(nombres_out))

    for o in salidas:
        tipo = o.type.WhichOneof("Type")
        check(f"3. Salida {o.name}: tipo", tipo == "multiArrayType", tipo)
        if tipo == "multiArrayType":
            ma = o.type.multiArrayType
            flexible = len(ma.shape) == 0 and len(ma.shapeRange.sizeRanges) > 0
            check(
                f"3. Salida {o.name}: shape flexible (N dinamico)",
                flexible,
                f"shape={list(ma.shape)} sizeRanges={len(ma.shapeRange.sizeRanges)}",
            )

    # ---------------------------------------------------------------- CHECK 4: NMS embebido y etiquetas
    # El .mlpackage es un pipeline: el nonMaximumSuppression vive en uno de
    # los modelos internos (spec.pipeline.models), no en la spec raiz.
    nms = None
    labels_emb: list[str] = []
    if spec.WhichOneof("Type") == "pipeline":
        for m in spec.pipeline.models:
            if m.HasField("nonMaximumSuppression"):
                nms = m.nonMaximumSuppression
                break
    if nms is None and spec.HasField("nonMaximumSuppression"):
        nms = spec.nonMaximumSuppression

    if nms is None:
        check("4. NMS: capa encontrada en el pipeline", False, "no hay nonMaximumSuppression en el paquete")
    else:
        check("4. NMS: capa encontrada en el pipeline", True, f"modelos en el pipeline: {len(spec.pipeline.models)}")
        labels_emb = list(nms.stringClassLabels.vector)
        # ultralytics rellena hasta 80 etiquetas por el bug MLProgram #22309;
        # las clases reales son los primeros indices (0-2)
        check(
            "4. NMS: clases reales en indices 0-2",
            labels_emb[:3] == CLASES_ESPERADAS,
            f"primeras 3: {labels_emb[:3]} (total {len(labels_emb)}, resto relleno del export)",
        )
        # iou/conf son defaults de la capa NMS; en runtime son entradas ajustables
        check(
            "4. NMS: umbrales por defecto validos (ajustables en inferencia)",
            0.0 < nms.iouThreshold < 1.0 and 0.0 < nms.confidenceThreshold < 1.0,
            f"iou={nms.iouThreshold:.2f} conf={nms.confidenceThreshold:.2f}",
        )

    # ---------------------------------------------------------------- CHECK 5: consistencia con detail_labels.txt
    labels_path = Path(args.labels)
    if labels_path.exists():
        labels_txt = [l.strip() for l in labels_path.read_text(encoding="utf-8").splitlines() if l.strip()]
        check(
            "5. Labels: coinciden con detail_labels.txt (primeras 3)",
            labels_txt == labels_emb[:3],
            f"txt={labels_txt} vs embebidas={labels_emb[:3]}",
        )
    else:
        check("5. Labels: coinciden con detail_labels.txt", False, f"no existe {args.labels}")

    # ---------------------------------------------------------------- CHECK 6: inferencia (solo macOS)
    if not ES_MAC:
        print("[SKIP] 6. Inferencia: solo disponible en macOS (runtime de Apple).")
        print("       Correr este script en el Mac del coordinador para validar la prediccion.")
    else:
        try:
            from PIL import Image

            imagen = Image.open(args.image).convert("RGB")
            out = ml.predict({"image": imagen, "iouThreshold": 0.45, "confidenceThreshold": 0.25})
            conf = out["confidence"]
            coords = out["coordinates"]
            check("6. Inferencia: prediccion ejecutada", True, f"confidence={conf.shape} coordinates={coords.shape}")

            conf_flat = conf.reshape(-1)
            coords_flat = coords.reshape(-1, 4)
            orden = conf_flat.argsort()[::-1]
            print(f"\nTop detecciones (imagen {Path(args.image).name}):")
            for i in orden[:10]:
                score = float(conf_flat[i])
                if score <= 0.0:
                    break
                x, y, w, h = (float(v) for v in coords_flat[i])
                print(f"  score {score:.2f}  caja xywh=({x:.2f},{y:.2f},{w:.2f},{h:.2f})")
        except Exception as e:
            check("6. Inferencia: prediccion ejecutada", False, str(e)[:150])

    print(f"\nVeredicto: {total - fallas}/{total} checks OK" + (" - listo para IOS-02" if fallas == 0 else " - resolver los FAIL antes de IOS-02"))
    return 1 if fallas else 0


if __name__ == "__main__":
    sys.exit(main())
