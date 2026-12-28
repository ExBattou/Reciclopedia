#!/usr/bin/env python3
"""Verificador del contrato del detail model (ML-03).

Valida detail_model.tflite contra lo que espera el decoder de la app
(AndroidWasteDetector.kt), que tiene DOS ramas segun la forma de salida:

  A) [1, num_boxes, 6]  -> NMS integrado: columnas x1, y1, x2, y2, score, classId
                           (coords normalizadas, umbral interno 0.25)
  B) [1, channels, anchors] -> formato generico: filas 0-3 = cx, cy, w, h
                           normalizadas [0,1]; filas 4+ = scores por clase
                           (umbral interno 0.35)

Entrada que escribe la app: buffer NHWC de HxWx3, con pixel-128 si el tensor
es INT8/UINT8 o pixel/255 si es float32.

Uso:
    python verificar_output.py [--model detail_model.tflite]
                              [--labels detail_labels.txt]
                              [--image ../../TestPics/01.jpeg]
                              [--conf <override del umbral de la rama>]
"""
from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np
from PIL import Image

try:
    from ai_edge_litert.interpreter import Interpreter
except ImportError:
    import tensorflow as tf

    Interpreter = tf.lite.Interpreter

BASE = Path(__file__).resolve().parent
DEFAULT_MODEL = BASE / "detail_model.tflite"
DEFAULT_LABELS = BASE / "detail_labels.txt"
DEFAULT_IMAGE = BASE.parent.parent / "TestPics" / "01.jpeg"

UMBRAL_NMS = 0.25
UMBRAL_GENERICO = 0.35


def report(nombre: str, ok: bool, detalle: str) -> None:
    marca = "[OK]  " if ok else "[FAIL]"
    print(f"{marca} {nombre}: {detalle}")


def modo_lote(args) -> int:
    """Evalua todas las imagenes de --dir con el decode EXACTO de AndroidWasteDetector.

    Rama B generica: muestreo de anclas con step 4 (como el decoder actual),
    umbral 0.35, coordenadas clampaadas a [0,1]. Escribe un CSV con cada
    deteccion que la app recibiria (una fila por deteccion).
    """
    import csv as csv_mod

    if not Path(args.model).exists():
        print(f"Modelo no encontrado: {args.model}")
        return 1
    try:
        it = Interpreter(model_path=str(args.model))
        it.allocate_tensors()
    except Exception as e:
        print(f"No se pudo cargar el modelo: {e}")
        return 1

    inp = it.get_input_details()
    out = it.get_output_details()
    in_shape = [int(x) for x in inp[0]["shape"]]
    in_dtype = inp[0]["dtype"]
    out_shape = [int(x) for x in out[0]["shape"]]

    if in_shape[1] == 3 and in_shape[3] != 3:
        layout, alto, ancho = "NCHW", in_shape[2], in_shape[3]
    else:
        layout, alto, ancho = "NHWC", in_shape[1], in_shape[2]

    labels = [line.strip() for line in Path(args.labels).read_text(encoding="utf-8").splitlines() if line.strip()]

    # La rama B del decoder actual itera las anclas de a 4 (step 4) y usa umbral 0.35
    umbral = args.conf if args.conf is not None else UMBRAL_GENERICO
    step = 4 if out_shape[2] != 6 else 1

    imagenes = sorted(Path(args.dir).glob("*.jpeg"), key=lambda p: p.stem)
    if not imagenes:
        print(f"No hay imagenes .jpeg en {args.dir}")
        return 1

    filas = []
    total_det = 0
    for img in imagenes:
        im = Image.open(img).convert("RGB").resize((ancho, alto), Image.BICUBIC)
        x = np.asarray(im, dtype=np.float32)
        if in_dtype in (np.int8, np.uint8):
            x = (x - 128).astype(in_dtype)
        else:
            x = x / 255.0
        if layout == "NCHW":
            x = x.transpose(2, 0, 1)
        it.set_tensor(inp[0]["index"], x[None, ...])
        it.invoke()
        y = it.get_tensor(out[0]["index"])[0]

        bbox = y[:4]
        scores = y[4:]
        for a in range(0, out_shape[2], step):
            c = int(np.argmax(scores[:, a]))
            score = float(scores[c, a])
            if score > umbral:
                cx, cy, w, h = (float(v) for v in bbox[:, a])
                x1 = max(0.0, min(1.0, cx - w / 2))
                y1 = max(0.0, min(1.0, cy - h / 2))
                x2 = max(0.0, min(1.0, cx + w / 2))
                y2 = max(0.0, min(1.0, cy + h / 2))
                filas.append([img.stem, labels[c], f"{score:.3f}", f"{x1:.4f}", f"{y1:.4f}", f"{x2:.4f}", f"{y2:.4f}", a])
                total_det += 1

    with open(args.csv, "w", newline="", encoding="utf-8") as f:
        w = csv_mod.writer(f, delimiter=";")
        w.writerow(["imagen", "clase", "confianza", "x1", "y1", "x2", "y2", "ancla"])
        w.writerows(filas)

    print(f"CSV generado: {args.csv}")
    print(f"Imagenes: {len(imagenes)} | Detecciones totales (umbral {umbral}): {total_det}")
    print(f"Decode: rama B de la app, anclas con step {step} (como el decoder actual), coords clampaadas a [0,1], entrada {layout}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--model", default=str(DEFAULT_MODEL))
    ap.add_argument("--labels", default=str(DEFAULT_LABELS))
    ap.add_argument("--image", default=str(DEFAULT_IMAGE))
    ap.add_argument("--conf", type=float, default=None, help="umbral de confianza (default: el de la rama de la app)")
    ap.add_argument("--csv", default=None, help="modo lote: evalua --dir y escribe el CSV de detecciones (ej: ../../TestResults/4.csv)")
    ap.add_argument("--dir", default=str(BASE.parent.parent / "TestPics"), help="carpeta de imagenes para el modo lote")
    args = ap.parse_args()

    if args.csv:
        return modo_lote(args)

    fallas = 0
    total = 0

    def check(nombre: str, ok: bool, detalle: str) -> None:
        nonlocal fallas, total
        total += 1
        if not ok:
            fallas += 1
        report(nombre, ok, detalle)

    # ---------------------------------------------------------------- CHECK 1: carga
    if not Path(args.model).exists():
        print(f"Modelo no encontrado: {args.model}")
        return 1
    try:
        it = Interpreter(model_path=str(args.model))
        it.allocate_tensors()
    except Exception as e:
        print(f"No se pudo cargar el modelo: {e}")
        return 1
    check("1. Carga del modelo", True, str(Path(args.model).name))

    inp = it.get_input_details()
    out = it.get_output_details()

    # ---------------------------------------------------------------- CHECK 2: entrada
    if len(inp) != 1:
        check("2. Entrada: un solo tensor", False, f"hay {len(inp)} tensores de entrada")
        return 1
    in_shape = [int(x) for x in inp[0]["shape"]]
    in_dtype = inp[0]["dtype"]

    if len(in_shape) == 4 and in_shape[0] == 1 and in_shape[1] == 3 and in_shape[3] != 3:
        layout = "NCHW"
        alto, ancho = in_shape[2], in_shape[3]
    elif len(in_shape) == 4 and in_shape[0] == 1 and in_shape[3] == 3:
        layout = "NHWC"
        alto, ancho = in_shape[1], in_shape[2]
    else:
        check("2. Entrada: forma reconocible", False, f"shape inesperado {in_shape}")
        return 1

    if alto != ancho:
        check("2. Entrada: imagen cuadrada", False, f"{ancho}x{alto} no es cuadrado")
    else:
        check("2. Entrada: forma", True, f"{in_shape} -> layout {layout}, imagen {ancho}x{alto}")

    if in_dtype == np.float32:
        normalizacion = "pixel / 255 (rama float del detector)"
    elif in_dtype in (np.int8, np.uint8):
        normalizacion = "pixel - 128 (rama INT8 del detector)"
    else:
        check("2. Entrada: dtype soportado", False, f"dtype {in_dtype} no esta contemplado por la app")
        return 1
    check("2. Entrada: dtype", True, f"{in_dtype} -> normalizacion: {normalizacion}")

    # La app escribe SIEMPRE NHWC; si el modelo pide NCHW hay que tocar AND-02
    if layout == "NHWC":
        check("2. Entrada: layout vs app", True, "el modelo espera NHWC, igual que el llenado actual de la app")
    else:
        check(
            "2. Entrada: layout vs app",
            False,
            "el modelo espera NCHW pero AndroidWasteDetector escribe NHWC -> requiere fix de layout en AND-02",
        )

    # ---------------------------------------------------------------- CHECK 3: salida
    if len(out) != 1:
        check("3. Salida: un solo tensor", False, f"hay {len(out)} tensores de salida")
        return 1
    out_shape = [int(x) for x in out[0]["shape"]]
    out_dtype = out[0]["dtype"]

    rama = None
    if len(out_shape) == 3 and out_shape[0] == 1 and out_shape[2] == 6:
        rama = "nms"
        check("3. Salida: formato", True, f"{out_shape} -> rama A de la app (NMS integrado, umbral {UMBRAL_NMS})")
    elif len(out_shape) == 3 and out_shape[0] == 1 and out_shape[1] >= 5:
        rama = "generico"
        nc = out_shape[1] - 4
        check(
            "3. Salida: formato",
            True,
            f"{out_shape} -> rama B de la app (generico, umbral {UMBRAL_GENERICO}), {nc} clases (4 + {nc})",
        )
    else:
        check("3. Salida: formato soportado por la app", False, f"shape {out_shape} no cae en ninguna rama del decoder")
        return 1
    check("3. Salida: dtype", out_dtype == np.float32, f"{out_dtype} (la app lee FloatArray, espera float32)")

    # ---------------------------------------------------------------- CHECK 4: labels
    labels_path = Path(args.labels)
    if not labels_path.exists():
        check("4. Labels: archivo", False, f"no existe {args.labels}")
    else:
        labels = [line.strip() for line in labels_path.read_text(encoding="utf-8").splitlines() if line.strip()]
        if rama == "generico":
            check("4. Labels: cantidad vs canales", len(labels) == nc, f"{len(labels)} etiquetas vs {nc} clases del tensor")
        else:
            check("4. Labels: cantidad (no verificable por shape)", len(labels) > 0, f"{len(labels)} etiquetas leidas")
        check("4. Labels: contenido", True, " -> ".join(f"{i}:{n}" for i, n in enumerate(labels)))

    # ---------------------------------------------------------------- CHECK 5: rangos empiricos
    img_path = Path(args.image)
    if not img_path.exists():
        check("5. Rangos: imagen de prueba", False, f"no existe {args.image}")
        return 1

    img = Image.open(img_path).convert("RGB").resize((ancho, alto), Image.BICUBIC)
    x = np.asarray(img, dtype=np.float32)
    if in_dtype in (np.int8, np.uint8):
        x = (x - 128).astype(in_dtype)
    else:
        x = x / 255.0
    if layout == "NCHW":
        x = x.transpose(2, 0, 1)
    x = x[None, ...]

    it.set_tensor(inp[0]["index"], x)
    it.invoke()
    y = it.get_tensor(out[0]["index"])[0]
    check("5. Rangos: inferencia sobre imagen", True, str(img_path.name))

    if rama == "generico":
        bbox = y[:4]
        scores = y[4:]
        bbox_min, bbox_max = float(bbox.min()), float(bbox.max())
        scores_min, scores_max = float(scores.min()), float(scores.max())
        coords_ok = bbox_max <= 2.0
        check(
            "5. Rangos: coordenadas en escala normalizada (la app clampa a [0,1]; en pixeles seria ~640)",
            coords_ok,
            f"min={bbox_min:.4f} max={bbox_max:.4f}" + ("" if coords_ok else " -> parecen pixeles"),
        )
        check(
            "5. Rangos: scores en [0,1] (la app los usa directo, sin sigmoide)",
            0.0 <= scores_min and scores_max <= 1.01,
            f"min={scores_min:.4f} max={scores_max:.4f}",
        )
    else:
        x1y1 = y[:, :4]
        score_col = y[:, 4]
        check(
            "5. Rangos: columnas x1,y1,x2,y2 en escala normalizada (tolerancia 1.5)",
            bool((x1y1 >= 0).all() and (x1y1 <= 1.5).all()),
            f"min={float(x1y1.min()):.4f} max={float(x1y1.max()):.4f}",
        )
        check(
            "5. Rangos: columna score en [0,1]",
            bool((score_col >= 0).all() and (score_col <= 1.01).all()),
            f"min={float(score_col.min()):.4f} max={float(score_col.max()):.4f}",
        )

    # ---------------------------------------------------------------- CHECK 6: decode como la app
    umbral = args.conf if args.conf is not None else (UMBRAL_NMS if rama == "nms" else UMBRAL_GENERICO)
    detecciones = []

    if rama == "nms":
        for i in range(out_shape[1]):
            score = float(y[i, 4])
            if score > umbral:
                detecciones.append(
                    (
                        int(y[i, 5]),
                        score,
                        (float(y[i, 0]), float(y[i, 1]), float(y[i, 2]), float(y[i, 3])),
                    )
                )
    else:
        for a in range(out_shape[2]):
            c = int(np.argmax(scores[:, a]))
            score = float(scores[c, a])
            if score > umbral:
                cx, cy, w, h = (float(v) for v in bbox[:, a])
                x1 = max(0.0, min(1.0, cx - w / 2))
                y1 = max(0.0, min(1.0, cy - h / 2))
                x2 = max(0.0, min(1.0, cx + w / 2))
                y2 = max(0.0, min(1.0, cy + h / 2))
                detecciones.append((c, score, (x1, y1, x2, y2)))

    detecciones.sort(key=lambda d: -d[1])
    check("6. Decode: detecciones sobre el umbral", len(detecciones) > 0, f"{len(detecciones)} con umbral {umbral}")

    if rama == "generico":
        nombres = labels
    else:
        nombres = labels
    print(f"\nTop detecciones (decode identico al de la app, umbral {umbral}):")
    for clase, score, (x1, y1, x2, y2) in detecciones[:10]:
        nombre = nombres[clase] if clase < len(nombres) else f"clase {clase}"
        print(f"  {nombre:<12} {score:.2f}  caja=({x1:.2f},{y1:.2f})-({x2:.2f},{y2:.2f})")

    # ---------------------------------------------------------------- resumen del contrato
    print("\nCONTRATO PARA ANDROID (lo que AndroidWasteDetector debe hacer):")
    print(f"  Entrada : {in_shape} {in_dtype} ({layout}) -> {normalizacion}")
    if rama == "generico":
        print(
            f"  Salida  : {out_shape} -> rama B generica, iterar TODAS las anclas, "
            f"cx,cy,w,h normalizados, umbral {UMBRAL_GENERICO}"
        )
    else:
        print(
            f"  Salida  : {out_shape} -> rama A NMS integrado, columnas x1,y1,x2,y2,score,class, umbral {UMBRAL_NMS}"
        )
    print(f"  Clases  : {', '.join(labels)}")

    print(f"\nVeredicto: {total - fallas}/{total} checks OK" + (" - listo para integrar" if fallas == 0 else " - resolver los FAIL antes de integrar"))
    return 1 if fallas else 0


if __name__ == "__main__":
    sys.exit(main())
