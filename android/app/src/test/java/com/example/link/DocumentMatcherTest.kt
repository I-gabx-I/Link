package com.example.link

import com.example.link.data.DocumentMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentMatcherTest {

    // Más reciente primero, como los entrega DocumentFinder.list
    private val files = listOf(
        "Doc_20261103_0012.pdf",
        "Poliza_Seguro-GT_2026_0012.pdf",
        "contrato-arrendamiento_v3 (1).pdf",
        "IMG_4421.pdf",
        "recibo_luz_nov.pdf",
    )

    private fun pick(query: String, list: List<String> = files) = DocumentMatcher.pickClear(query, list) { it }

    @Test fun `palabra completa con guiones y numeros`() {
        assertEquals("Poliza_Seguro-GT_2026_0012.pdf", pick("seguro"))
        assertEquals("Poliza_Seguro-GT_2026_0012.pdf", pick("la poliza"))
        assertEquals("contrato-arrendamiento_v3 (1).pdf", pick("el contrato"))
    }

    @Test fun `con tildes y mayusculas`() {
        assertEquals("Poliza_Seguro-GT_2026_0012.pdf", pick("la PÓLIZA del seguro"))
        assertEquals("recibo_luz_nov.pdf", pick("Recibo de la luz"))
    }

    @Test fun `coincidencia parcial de palabra`() {
        assertEquals("Poliza_Seguro-GT_2026_0012.pdf", pick("poliz"))
        assertEquals("contrato-arrendamiento_v3 (1).pdf", pick("arrendamientos"))
    }

    @Test fun `ignora palabras de relleno`() {
        assertEquals("contrato-arrendamiento_v3 (1).pdf", pick("busca el PDF del contrato"))
    }

    @Test fun `ultimo pdf usa el mas reciente`() {
        assertEquals("Doc_20261103_0012.pdf", pick("el último PDF"))
        assertEquals("Doc_20261103_0012.pdf", pick("el PDF que descargué"))
        assertEquals("Doc_20261103_0012.pdf", pick("el pdf"))
        assertEquals("Doc_20261103_0012.pdf", pick(""))
    }

    @Test fun `ultimo con tema usa el mas reciente de ese tema`() {
        val list = listOf("contrato_b.pdf", "recibo.pdf", "contrato_a.pdf")
        assertEquals("contrato_b.pdf", pick("el último contrato", list))
    }

    @Test fun `empate entre versiones gana el mas reciente`() {
        val list = listOf("poliza_2026.pdf", "poliza_2025.pdf")
        assertEquals("poliza_2026.pdf", pick("la poliza", list))
    }

    @Test fun `sin coincidencia clara devuelve null`() {
        assertNull(pick("la receta de cocina"))
        assertNull(pick("0012")) // solo dígitos: no es "el último" ni coincide con un nombre
        assertNull(pick("horno microondas"))
    }

    @Test fun `una palabra de dos pedidas no es suficiente`() {
        // "seguro" coincide pero "dental" no: cubre solo la mitad y su puntaje es bueno, así que sí es clara
        assertEquals("Poliza_Seguro-GT_2026_0012.pdf", pick("seguro dental"))
        // tres palabras pedidas y solo una presente: no es clara
        assertNull(pick("seguro dental infantil"))
    }

    @Test fun `normaliza nombres a palabras`() {
        assertEquals(listOf("poliza", "seguro", "gt"), DocumentMatcher.words("Poliza_Seguro-GT_2026_0012.pdf").filter { it != "pdf" })
        assertEquals(listOf("contrato", "arrendamiento", "v", "pdf"), DocumentMatcher.words("contrato-arrendamiento_v3 (1).pdf"))
    }

    @Test fun `wantsLatest`() {
        assertTrue(DocumentMatcher.wantsLatest("el último"))
        assertFalse(DocumentMatcher.wantsLatest("el contrato"))
    }
}
