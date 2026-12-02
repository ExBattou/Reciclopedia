# ♻️ Reciclopedia UADE

Aplicación móvil educativa basada en **Kotlin Multiplatform (KMP)** y visión artificial en el dispositivo (*Edge AI*) para asistir a la comunidad universitaria de **UADE** en la correcta separación de residuos y medición de impacto ambiental.

---

## 🎯 Propósito

Al apuntar la cámara a un residuo, la app lo clasifica localmente en tiempo real, indica el cesto correspondiente mediante un sistema de semáforo (Verde / Amarillo / Rojo), detalla los pasos previos al descarte (vaciar, aplastar, separar componentes) y estima los gramos de $CO_2$ evitados.

---

## 🏗️ Arquitectura del Proyecto

El proyecto comparte la lógica de negocio, modelos de dominio, reglas de reciclaje e interfaz de usuario en `commonMain` mediante **Compose Multiplatform**, delegando únicamente cámara e inferencia nativa a cada plataforma.

```text
├── composeApp/           # UI Compose Multiplatform, ViewModels, Orquestador y runners Android/iOS
├── core/
│   ├── model/            # Modelos de dominio (DetectionResult, RecyclabilityAssessment, TargetBin)
│   ├── ml/               # Contratos de detección, mapeo de clases y asociación espacial (IoA)
│   └── settings/         # Persistencia de umbrales y configuración (Multiplatform Settings)
```

### Stack Tecnológico
* **Lenguaje & UI:** Kotlin `2.0.20` · Compose Multiplatform `1.6.11`
* **Inyección de Dependencias:** Koin
* **Red & Serialización:** Ktor · `kotlinx-serialization`
* **Android:** CameraX · TensorFlow Lite (`2.16.1`)
* **iOS:** AVFoundation · CoreML *(en integración)*

---

## 📍 Estado Actual (MVP — Fase 1)

* ✅ **Android operativo:** Captura en vivo con CameraX e inferencia local con `model.tflite` (10 categorías base).
* ✅ **Asociación Espacial (`WasteSpatialAssociator`):** Algoritmo basado en *Intersection over Area (IoA)* preparado para vincular componentes secundarios (ej. tapas) a su envase contenedor.
* ✅ **Calibración en tiempo real:** Pantalla de ajustes para regular umbrales de confianza e IoA.
* 🚧 **iOS (`iosMain`):** Estructura base lista (`IosWasteDetector` y `CameraViewfinder.ios.kt` pendientes de implementación nativa).

---

## 🚀 Roadmap — Fase 2 (En Desarrollo)

1. **Detección Granular de Envases:** Identificación diferenciada de **botella PET + tapa a rosca + etiqueta plástica** mediante modelos optimizados (Roboflow Universe / fine-tuning en Google Colab) exportados a `.tflite` y `.mlpackage`.
2. **Paridad iOS:** Implementación de cámara con `AVFoundation` e inferencia nativa con `CoreML`.
3. **Pipeline Cloud (S3):** Subida asíncrona de escaneos y metadatos vía *Pre-signed URLs* con retroalimentación del usuario (*Human-in-the-Loop*) para mejora continua del dataset.
4. **Métricas y UX:** Renderizado de *Bounding Boxes* en pantalla y registro histórico acumulado de $CO_2$ evitado.

---

## 🛠️ Requisitos para Compilar (Android)

1. Clonar el repositorio:
   ```bash
   git clone <URL_DEL_REPO>
   ```
2. Abrir en **Android Studio** (Koala o superior) o compilar desde terminal:
   ```bash
   ./gradlew :composeApp:assembleDebug
   ```
3. Para colaborar, crear una rama propia desde `main` según el área asignada (`feat/ml`, `feat/core`, `feat/android`, `feat/ios`, `feat/cloud`).
