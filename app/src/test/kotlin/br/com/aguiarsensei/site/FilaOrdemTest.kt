package br.com.aguiarsensei.site

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FilaOrdemTest {
    @Test
    fun soKanjiHanziVaoParaOSite() {
        assertTrue(FilaOrdem.ehHan("人"))
        assertTrue(FilaOrdem.ehHan("么"))
        assertFalse(FilaOrdem.ehHan("ぬ"))
        assertFalse(FilaOrdem.ehHan("ア"))
        assertFalse(FilaOrdem.ehHan("a"))
        assertFalse(FilaOrdem.ehHan("人人"))
        assertFalse(FilaOrdem.ehHan(""))
        assertEquals("zh:人", FilaOrdem.item("zh", "人"))
        assertNull(FilaOrdem.item("pt", "人"))
        assertNull(FilaOrdem.item("ja", "ね"))
    }

    @Test
    fun separaSoItensValidos() {
        assertEquals("ja" to "書", FilaOrdem.separar("ja:書"))
        assertNull(FilaOrdem.separar("ja:ね"))
        assertNull(FilaOrdem.separar("lixo"))
    }

    @Test
    fun filaSemRepetirEComLimite() {
        var f = listOf("zh:人", "zh:大")
        f = FilaOrdem.adicionar(f, "zh:人")
        assertEquals(listOf("zh:大", "zh:人"), f)
        var grande = emptyList<String>()
        for (i in 0 until FilaOrdem.MAXIMO + 5) grande = FilaOrdem.adicionar(grande, "zh:" + String(Character.toChars(0x4E00 + i)))
        assertEquals(FilaOrdem.MAXIMO, grande.size)
        assertEquals("zh:" + String(Character.toChars(0x4E00 + 5)), grande.first())
    }
}
