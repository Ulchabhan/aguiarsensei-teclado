package br.com.aguiarsensei.escrita

import kotlin.test.Test
import kotlin.test.assertEquals

class ContextoPalavraTest {
    private val ja = listOf("少し", "少しずつ", "小さい", "大人", "大学", "学生", "日本", "日本語")
    private fun conhece(s: String): Int {
        ContextoPalavra.usar(Lingua.JA, ja)
        return ContextoPalavra.conhece(Lingua.JA, s)
    }

    @Test fun dicionarioAchaPalavraEComeco() {
        assertEquals(2, conhece("少し"))
        assertEquals(2, conhece("日本"))
        assertEquals(1, conhece("小さ"))
        assertEquals(0, conhece("小ル"))
    }

    @Test fun combinaComOFimDoTexto() {
        assertEquals(1f, ContextoPalavra.combina("日本", "語") { conhece(it) })
        assertEquals(1f, ContextoPalavra.combina("少", "し") { conhece(it) })
        assertEquals(0.5f, ContextoPalavra.combina("小", "さ") { conhece(it) })
        assertEquals(0f, ContextoPalavra.combina("小", "ル") { conhece(it) })
        assertEquals(0f, ContextoPalavra.combina("", "木") { conhece(it) })
        // Não atravessa espaço.
        assertEquals(0f, ContextoPalavra.combina("少 ", "し") { conhece(it) })
    }
}
