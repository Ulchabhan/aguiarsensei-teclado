package br.com.aguiarsensei.visual

import br.com.aguiarsensei.emoji.Kaomoji
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Kaomoji do painel de emojis (Teclado 0.0.43). */
class KaomojiTest {
    @Test
    fun gruposCheiosSemRepetir() {
        val todos = Kaomoji.GRUPOS.flatMap { it.itens }
        assertEquals(todos.size, todos.toSet().size, "kaomoji repetido")
        assertEquals(Kaomoji.GRUPOS.size, Kaomoji.GRUPOS.map { it.nome }.toSet().size, "grupo repetido")
        for (g in Kaomoji.GRUPOS) {
            assertTrue(g.itens.isNotEmpty(), g.nome)
            assertTrue(g.japones.isNotBlank(), g.nome)
            assertTrue(g.itens.none { it.isBlank() || it.contains('\n') }, g.nome)
        }
        assertTrue(Kaomoji.largo("(╯°□°）╯︵ ┻━┻"))
        assertTrue(!Kaomoji.largo(":-)"))
    }
}
