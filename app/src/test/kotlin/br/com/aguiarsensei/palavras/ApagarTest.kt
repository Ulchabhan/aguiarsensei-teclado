package br.com.aguiarsensei.palavras

import kotlin.test.Test
import kotlin.test.assertEquals

class ApagarTest {
    private fun apaga(t: String) = t.substring(0, t.offsetByCodePoints(t.length, -Apagar.palavra(t)))

    @Test
    fun `leva a ultima palavra e os espacos do fim`() {
        assertEquals("Bom dia, ", apaga("Bom dia, pessoal"))
        assertEquals("Bom dia, ", apaga("Bom dia, pessoal  "))
        assertEquals("Peguei o ", apaga("Peguei o guarda-chuva"))
        assertEquals("Copo ", apaga("Copo d'água"))
        assertEquals("", apaga("você"))
        assertEquals("", apaga(""))
    }

    @Test
    fun `pontuacao e emoji saem um de cada vez`() {
        assertEquals("Bom dia", apaga("Bom dia,"))
        assertEquals("Oi ", apaga("Oi 😀"))
        assertEquals("Oi", apaga("Oi! "))
        assertEquals("日本語", apaga("日本語。"))
    }
}
