package ar.edu.uade.reciclopedia.ml

import android.content.Context
import android.graphics.Bitmap
import ar.edu.uade.reciclopedia.core.ml.PlatformImageBuffer
import ar.edu.uade.reciclopedia.core.ml.WasteDetector
import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

class AndroidWasteDetector(
    private val context: Context,
    private val modelFileName: String = "model.tflite",
    private val labelsFileName: String = "labels.txt",
    private val inputSize: Int = 480
) : WasteDetector {

    private var interpreter: Interpreter? = null
    private val labels = mutableListOf<String>()
    private val pixels = IntArray(inputSize * inputSize)
    private var modelInput: ByteBuffer? = null
    private var modelOutput: Array<Array<FloatArray>>? = null
    private var closed = false

    @Volatile
    override var isInitialized: Boolean = false
        private set

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        initializeModel()
    }

    @Synchronized
    private fun initializeModel(): Result<Unit> =
        runCatching {
            check(!closed) { "El detector está cerrado." }
            if (isInitialized) return@runCatching
            val assetList = context.assets.list("") ?: emptyArray()

            // 1. Cargar etiquetas
            if (labels.isEmpty()) {
                val targetLabels = when {
                    assetList.contains(labelsFileName) -> labelsFileName
                    assetList.any { it.endsWith(".txt") } -> assetList.first { it.endsWith(".txt") }
                    else -> labelsFileName
                }
                context.assets.open(targetLabels).use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).useLines { lines ->
                        labels.clear()
                        labels.addAll(lines.filter { it.isNotBlank() })
                    }
                }
            }

            // 2. Buscar archivo .tflite automáticamente
            val targetModel = when {
                assetList.contains(modelFileName) -> modelFileName
                assetList.any { it.endsWith(".tflite") } -> assetList.first { it.endsWith(".tflite") }
                else -> modelFileName
            }

            android.util.Log.i("Reciclopedia", "Cargando modelo TFLite: $targetModel (${labels.size} etiquetas)")

            // 3. Cargar bytes directamente en ByteBuffer nativo para evitar problemas de compresión de assets
            val modelBytes = context.assets.open(targetModel).use { it.readBytes() }
            val modelBuffer = ByteBuffer.allocateDirect(modelBytes.size).apply {
                order(ByteOrder.nativeOrder())
                put(modelBytes)
                rewind()
            }

            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }

            interpreter = Interpreter(modelBuffer, options)
            isInitialized = true
            android.util.Log.i("Reciclopedia", "¡Motor TFLite inicializado con éxito!")
            Unit
        }.onFailure { error ->
            android.util.Log.e("Reciclopedia", "Fallo al inicializar TFLite: ${error.message}", error)
        }

    override suspend fun detect(imageBuffer: PlatformImageBuffer): Result<List<DetectionResult>> = withContext(Dispatchers.Default) {
        detectFrame(imageBuffer)
    }

    @Synchronized
    private fun detectFrame(imageBuffer: PlatformImageBuffer): Result<List<DetectionResult>> =
        runCatching {
            if (!isInitialized || interpreter == null) {
                initializeModel().getOrThrow()
            }
            val tflite = interpreter ?: error("El motor TFLite no pudo inicializarse.")
            val originalBitmap = imageBuffer.bitmap

            // Redimensionar al tamaño del tensor de entrada (480x480)
            val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, inputSize, inputSize, true)

            val inputTensor = tflite.getInputTensor(0)
            val isQuantized = inputTensor.dataType() == org.tensorflow.lite.DataType.UINT8 ||
                    inputTensor.dataType() == org.tensorflow.lite.DataType.INT8

            val bytesPerChannel = if (isQuantized) 1 else 4
            val buffer = modelInput ?: ByteBuffer.allocateDirect(pixels.size * 3 * bytesPerChannel)
                .order(ByteOrder.nativeOrder())
                .also { modelInput = it }
            buffer.clear()
            try {
                scaledBitmap.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
            } finally {
                if (scaledBitmap !== originalBitmap) scaledBitmap.recycle()
            }

            var pixelIndex = 0
            for (i in 0 until inputSize) {
                for (j in 0 until inputSize) {
                    val p = pixels[pixelIndex++]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF

                    if (isQuantized) {
                        buffer.put((r - 128).toByte())
                        buffer.put((g - 128).toByte())
                        buffer.put((b - 128).toByte())
                    } else {
                        buffer.putFloat(r / 255.0f)
                        buffer.putFloat(g / 255.0f)
                        buffer.putFloat(b / 255.0f)
                    }
                }
            }

            buffer.rewind()

            // Output Shape de YOLO (ej: [1, 14, 4725] o [1, 300, 6])
            val outputTensor = tflite.getOutputTensor(0)
            val outputShape = outputTensor.shape()
            val outputArray = modelOutput ?: Array(1) { Array(outputShape[1]) { FloatArray(outputShape[2]) } }
                .also { modelOutput = it }
            tflite.run(buffer, outputArray)

            val detections = mutableListOf<DetectionResult>()

            if (outputShape.size == 3 && outputShape[2] == 6) {
                // Formato NMS integrado [1, num_boxes, 6]
                val numBoxes = outputShape[1]

                for (i in 0 until numBoxes) {
                    val score = outputArray[0][i][4]
                    if (score > 0.25f) {
                        val classId = outputArray[0][i][5].toInt()
                        val label = labels.getOrElse(classId) { "Objeto $classId" }
                        detections.add(
                            DetectionResult(
                                id = UUID.randomUUID().toString(),
                                label = label,
                                confidence = score,
                                boundingBox = BoundingBox(
                                    xMin = outputArray[0][i][0],
                                    yMin = outputArray[0][i][1],
                                    xMax = outputArray[0][i][2],
                                    yMax = outputArray[0][i][3]
                                )
                            )
                        )
                    }
                }
            } else {
                // Formato genérico de salida YOLO [1, channels, anchors]
                val channels = outputShape[1]
                val anchors = outputShape[2]

                // Extraer detecciones con mayor confianza
                for (a in 0 until anchors step 4) {
                    var maxScore = 0f
                    var maxClass = -1
                    for (c in 4 until channels) {
                        val score = outputArray[0][c][a]
                        if (score > maxScore) {
                            maxScore = score
                            maxClass = c - 4
                        }
                    }

                    if (maxScore > 0.35f && maxClass >= 0) {
                        val cx = outputArray[0][0][a]
                        val cy = outputArray[0][1][a]
                        val w = outputArray[0][2][a]
                        val h = outputArray[0][3][a]

                        detections.add(
                            DetectionResult(
                                id = UUID.randomUUID().toString(),
                                label = labels.getOrElse(maxClass) { "Objeto $maxClass" },
                                confidence = maxScore,
                                boundingBox = BoundingBox(
                                    xMin = (cx - w / 2f).coerceIn(0f, 1f),
                                    yMin = (cy - h / 2f).coerceIn(0f, 1f),
                                    xMax = (cx + w / 2f).coerceIn(0f, 1f),
                                    yMax = (cy + h / 2f).coerceIn(0f, 1f)
                                )
                            )
                        )
                    }
                }
            }

            detections
        }

    @Synchronized
    override fun close() {
        closed = true
        interpreter?.close()
        interpreter = null
        modelInput = null
        modelOutput = null
        isInitialized = false
    }
}
