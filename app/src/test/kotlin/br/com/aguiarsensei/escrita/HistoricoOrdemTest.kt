package br.com.aguiarsensei.escrita

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistoricoOrdemTest {
    @Test
    fun guardaSoOsUltimosTres() {
        var h = ""
        for (erro in listOf(true, false, false, true)) h = HistoricoOrdem.somar(h, erro)
        assertEquals("CCE", h)
    }

    @Test
    fun revisarSoQuandoOErroSeRepete() {
        assertFalse(HistoricoOrdem.precisaRevisar("E"))
        assertFalse(HistoricoOrdem.precisaRevisar("ECC"))
        assertTrue(HistoricoOrdem.precisaRevisar("EE"))
        assertTrue(HistoricoOrdem.precisaRevisar("ECE"))
        // Escrever certo duas vezes tira da lista.
        assertFalse(HistoricoOrdem.precisaRevisar(HistoricoOrdem.somar(HistoricoOrdem.somar("ECE", false), false)))
    }

    @Test
    fun separaNaoJulgadoDeAprovado() {
        val ref = listOf(listOf(P(0.1f, 0.5f), P(0.9f, 0.5f)), listOf(P(0.5f, 0.1f), P(0.5f, 0.9f)))
        // Contagem diferente (3 traços sem união possível boa / 1 traço): não julga.
        assertNull(OrdemTracos.verificarOuNulo(listOf(ref[0]), ref))
        // Mesma escrita do gabarito: julgado e aprovado (lista vazia, não null).
        val certo = OrdemTracos.verificarOuNulo(ref, ref)
        assertNotNull(certo)
        assertTrue(certo.isEmpty())
    }
}
