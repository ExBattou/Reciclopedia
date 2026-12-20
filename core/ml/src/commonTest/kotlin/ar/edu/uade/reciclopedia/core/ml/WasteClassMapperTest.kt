package ar.edu.uade.reciclopedia.core.ml
import ar.edu.uade.reciclopedia.core.model.TargetBin
import kotlin.test.Test
import kotlin.test.assertEquals

class WasteClassMapperTest {

    @Test
    fun etiquetasSeMapeanABottleLabel() {
        listOf("bottle_label", "Bottle Label", "plastic label", " label ").forEach {
            assertEquals(LocalWasteGroup.BOTTLE_LABEL, WasteClassMapper.mapRawLabelToGroup(it), "falló con '$it'")
        }
    }

    @Test
    fun plasticLabelNoCaeEnPlastico() {
        assertEquals(LocalWasteGroup.BOTTLE_LABEL, WasteClassMapper.mapRawLabelToGroup("plastic label"))
    }

    @Test
    fun lasDemasCategoriasNoCambian() {
        assertEquals(LocalWasteGroup.BOTTLE_CAP, WasteClassMapper.mapRawLabelToGroup("bottle cap"))
        assertEquals(LocalWasteGroup.PLASTIC, WasteClassMapper.mapRawLabelToGroup("plastic bottle"))
        assertEquals(LocalWasteGroup.METAL, WasteClassMapper.mapRawLabelToGroup("can"))
        assertEquals(LocalWasteGroup.GENERAL_TRASH, WasteClassMapper.mapRawLabelToGroup("banana"))
    }

    @Test
    fun bottleLabelVaAlTachoVerde() {
        assertEquals(3, LocalWasteGroup.BOTTLE_LABEL.instructions.size)
        assertEquals(TargetBin.RECYCLABLES_GREEN, LocalWasteGroup.BOTTLE_LABEL.defaultBin)
    }
}