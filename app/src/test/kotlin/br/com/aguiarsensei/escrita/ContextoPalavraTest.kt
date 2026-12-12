package br.com.aguiarsensei.escrita

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    @Test fun shoRuViraSukoshi() {
        // O aluno escreveu 少 torto (saiu 小, com 少 entre os palpites) e depois し (saiu ル primeiro).
        val e = ContextoPalavra.escolher("小", "小", listOf("小", "少", "山"), listOf("ル", "レ", "し")) { conhece(it) }!!
        assertEquals("少", e.anterior)
        assertEquals("し", e.atual)
    }

    @Test fun naoMexeNoQueJaFormaPalavra() {
        // 小 + さ = começo de 小さい: fica.
        val e = ContextoPalavra.escolher("小", "小", listOf("小", "少"), listOf("さ", "ち")) { conhece(it) }!!
        assertNull(e.anterior)
        assertEquals("さ", e.atual)
        // 大 + 学 = 大学, mesmo com 犬 nos palpites do anterior.
        val f = ContextoPalavra.escolher("大", "大", listOf("大", "犬"), listOf("学")) { conhece(it) }!!
        assertNull(f.anterior)
    }

    @Test fun semPalavraFicaComOPrimeiroPalpite() {
        val e = ContextoPalavra.escolher("", null, emptyList(), listOf("木", "本")) { conhece(it) }!!
        assertNull(e.anterior)
        assertEquals("木", e.atual)
    }

    @Test fun anteriorQueNaoEstaMaisNoTextoNaoETrocado() {
        // O aluno apagou ou mexeu no texto: o "小" não está mais antes do cursor.
        val e = ContextoPalavra.escolher("x", "小", listOf("小", "少"), listOf("し")) { conhece(it) }!!
        assertNull(e.anterior)
    }

    @Test fun palavraDeTresUsaOTextoAntes() {
        // 日本 + 語: a janela de 3 caracteres reconhece 日本語 e sobe 語 acima de 吾.
        val e = ContextoPalavra.escolher("日本", "本", listOf("本", "木"), listOf("吾", "語")) { conhece(it) }!!
        assertNull(e.anterior)
        assertEquals("語", e.atual)
    }
}
