package br.com.aguiarsensei.escrita

import kotlin.test.Test
import kotlin.test.assertEquals

/** Casos tirados das amostras reais do professor (teclado-dados/, 2026-12-10). */
class ReordenarTest {
    private val curso = setOf("很", "么", "公", "良")
    private val conhecidos = curso + setOf("幺", "厶")

    private fun r(vararg c: String) = Reconhecedor.reordenar(c.toList(), curso, conhecidos)

    @Test fun `tira bopomofo e mantem o radical que o aluno escreveu`() {
        assertEquals("幺", r("ㄠ", "幺", "么").first())
        assertEquals("厶", r("ㄙ", "厶", "么").first())
    }

    @Test fun `variante rara cede ao caractere do curso`() {
        assertEquals(listOf("很", "佷", "良"), r("佷", "很", "良"))
    }

    @Test fun `nao mexe quando o primeiro ja e conhecido`() {
        assertEquals(listOf("么", "幺", "公"), r("么", "幺", "公"))
    }

    @Test fun `so promove dentro dos tres primeiros`() {
        assertEquals("佷", r("佷", "x", "y", "很").first())
        assertEquals("佷", r("佷", "L", "(").first()) // rabisco latino nunca sobe
    }

    @Test fun `kana conta como conhecida`() {
        assertEquals("し", r("し", "L", "(").first())
    }
}
