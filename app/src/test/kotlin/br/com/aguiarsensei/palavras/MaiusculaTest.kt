package br.com.aguiarsensei.palavras

import br.com.aguiarsensei.palavras.Maiuscula.Pedido
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MaiusculaTest {
    private fun frase(t: String) = Maiuscula.deve(t, Pedido.FRASE)

    @Test
    fun `comeco do campo e depois de ponto, exclamacao, interrogacao ou linha nova`() {
        for (t in listOf("", "Oi. ", "Tudo bem? ", "Que bom! ", "Oi!  ", "Linha um\n", "Oi.\n", "Ele disse: \"Vamos.\" ", "(Fim.) ", "1. "))
            assertTrue(frase(t), "<$t>")
    }

    @Test
    fun `meio de frase, palavra em andamento e ponto sem espaco nao`() {
        for (t in listOf("Oi", "Oi ", "Oi, ", "Olá.", "site.com", "Veja: ", "3,5 ", "Então... ", "Bom… "))
            assertFalse(frase(t), "<$t>")
    }

    @Test
    fun `abreviacoes que seguem em minuscula nao contam, titulos antes de nome contam`() {
        for (t in listOf("Veja a pág. ", "Frutas, p.ex. ", "Cf. ", "Corinthians vs. ", "Aprox. ", "ex. "))
            assertFalse(frase(t), "<$t>")
        for (t in listOf("Falei com o Sr. ", "A Dra. ", "Fui ao mercado etc. "))
            assertTrue(frase(t), "<$t>")
    }

    @Test
    fun `aspas, parentese e travessao de dialogo no comeco da frase`() {
        for (t in listOf("\"", "Oi. (", "Oi. “", "— ", "Ele saiu.\n— ", "—"))
            assertTrue(frase(t), "<$t>")
        assertFalse(frase("Bom — "), "travessão no meio da frase")
    }

    @Test
    fun `mensagem sem pedido do campo ganha frase so no portugues`() {
        assertEquals(Pedido.FRASE, Maiuscula.pedido(Pedido.NADA, modoPortugues = true, campoDeMensagem = true))
        assertEquals(Pedido.NADA, Maiuscula.pedido(Pedido.NADA, modoPortugues = true, campoDeMensagem = false))
        assertEquals(Pedido.NADA, Maiuscula.pedido(Pedido.NADA, modoPortugues = false, campoDeMensagem = true))
        assertEquals(Pedido.PALAVRAS, Maiuscula.pedido(Pedido.PALAVRAS, modoPortugues = true, campoDeMensagem = true))
    }

    @Test
    fun `nada, tudo e palavras`() {
        assertFalse(Maiuscula.deve("", Pedido.NADA))
        assertTrue(Maiuscula.deve("abc", Pedido.TUDO))
        assertTrue(Maiuscula.deve("Maria ", Pedido.PALAVRAS))
        assertTrue(Maiuscula.deve("Maria (", Pedido.PALAVRAS))
        assertFalse(Maiuscula.deve("Mar", Pedido.PALAVRAS))
    }
}
