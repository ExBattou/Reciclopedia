package ar.edu.uade.reciclopedia.core.ml

import ar.edu.uade.reciclopedia.core.model.BoundingBox
import ar.edu.uade.reciclopedia.core.model.DetectionResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WasteSpatialAssociatorTest {

    private val umbral = 0.55f

    private fun det(id: String, label: String, x1: Float, y1: Float, x2: Float, y2: Float) =
        DetectionResult(id = id, label = label, confidence = 0.9f, boundingBox = BoundingBox(x1, y1, x2, y2))

    // Botella de plástico ocupando el centro de la imagen
    private val botella = det("botella", "plastic bottle", 0.30f, 0.10f, 0.60f, 0.90f)
    // Tapa arriba de la botella, adentro de su recuadro
    private val tapa = det("tapa", "bottle cap", 0.40f, 0.10f, 0.50f, 0.18f)
    // Etiqueta en el medio de la botella, adentro de su recuadro
    private val etiqueta = det("etiqueta", "bottle_label", 0.30f, 0.40f, 0.60f, 0.60f)

    private fun itemDe(items: List<CompositeWasteItem>, id: String) =
        items.first { it.primaryItem.id == id }

    @Test
    fun botellaConTapaYEtiquetaQuedaComoUnSoloItem() {
        val items = WasteSpatialAssociator.associate(listOf(botella, tapa, etiqueta), umbral)

        assertEquals(1, items.size)
        assertEquals("botella", items[0].primaryItem.id)
        assertEquals(setOf("tapa", "etiqueta"), items[0].attachedComponents.map { it.id }.toSet())
    }

    @Test
    fun etiquetaSolaSeAsociaALaBotella() {
        val items = WasteSpatialAssociator.associate(listOf(botella, etiqueta), umbral)

        assertEquals(1, items.size)
        assertEquals(listOf("etiqueta"), items[0].attachedComponents.map { it.id })
    }

    @Test
    fun tapaSolaSigueAsociandoseALaBotella() {
        val items = WasteSpatialAssociator.associate(listOf(botella, tapa), umbral)

        assertEquals(1, items.size)
        assertEquals(listOf("tapa"), items[0].attachedComponents.map { it.id })
    }

    @Test
    fun etiquetaDeBotellaDeVidrioSeAsociaAlVidrio() {
        val vidrio = det("vidrio", "glass bottle", 0.30f, 0.10f, 0.60f, 0.90f)
        val items = WasteSpatialAssociator.associate(listOf(vidrio, etiqueta), umbral)

        assertEquals(1, items.size)
        assertEquals("vidrio", items[0].primaryItem.id)
        assertEquals(listOf("etiqueta"), items[0].attachedComponents.map { it.id })
    }

    @Test
    fun etiquetaLejosDeLaBotellaQuedaSuelta() {
        val etiquetaLejos = det("etiquetaLejos", "bottle_label", 0.70f, 0.40f, 0.95f, 0.60f)
        val items = WasteSpatialAssociator.associate(listOf(botella, etiquetaLejos), umbral)

        assertEquals(2, items.size)
        assertTrue(itemDe(items, "botella").attachedComponents.isEmpty())
        assertTrue(itemDe(items, "etiquetaLejos").attachedComponents.isEmpty())
    }

    @Test
    fun conDosBotellasCadaEtiquetaVaALaQueMasSeSuperpone() {
        val botellaIzq = det("izq", "plastic bottle", 0.05f, 0.10f, 0.40f, 0.90f)
        val botellaDer = det("der", "plastic bottle", 0.50f, 0.10f, 0.85f, 0.90f)
        // Etiqueta casi toda sobre la botella derecha, apenas pisa la izquierda
        val etiquetaDer = det("etiquetaDer", "bottle_label", 0.38f, 0.40f, 0.80f, 0.60f)

        val items = WasteSpatialAssociator.associate(listOf(botellaIzq, botellaDer, etiquetaDer), umbral)

        assertEquals(2, items.size)
        assertEquals(listOf("etiquetaDer"), itemDe(items, "der").attachedComponents.map { it.id })
        assertTrue(itemDe(items, "izq").attachedComponents.isEmpty())
    }

    @Test
    fun otrosResiduosNoSeAsocian() {
        val lata = det("lata", "can", 0.35f, 0.40f, 0.55f, 0.60f)
        val items = WasteSpatialAssociator.associate(listOf(botella, lata), umbral)

        assertEquals(2, items.size)
        assertTrue(itemDe(items, "botella").attachedComponents.isEmpty())
    }
}