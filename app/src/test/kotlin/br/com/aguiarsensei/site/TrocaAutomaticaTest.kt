package br.com.aguiarsensei.site

import br.com.aguiarsensei.entrada.Modo
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class TrocaAutomaticaTest {
    private val agora = 1_800_000_000_000L

    @Test
    fun mapeiaAsLinguas() {
        assertEquals(Modo.PT, TrocaAutomatica.decidir("pt", agora, agora, null, null)?.modo)
        assertEquals(Modo.PT, TrocaAutomatica.decidir("en", agora, agora, null, null)?.modo)
        assertEquals(Modo.JA, TrocaAutomatica.decidir("ja", agora, agora, null, null)?.modo)
        assertEquals(Modo.KANA, TrocaAutomatica.decidir("ja", agora, agora, null, Modo.KANA)?.modo)
        assertEquals(Modo.ZH, TrocaAutomatica.decidir("zh", agora, agora, null, null)?.modo)
        assertNull(TrocaAutomatica.decidir("xx", agora, agora, null, null))
    }

    @Test
    fun naoRepeteOMesmoAviso() {
        val d = TrocaAutomatica.decidir("ja", agora, agora, null, null)!!
        assertNull(TrocaAutomatica.decidir("ja", agora, agora + 1000, d.chave, null))
        // Aviso novo (mesma língua, outro horário) troca de novo.
        assertEquals(Modo.JA, TrocaAutomatica.decidir("ja", agora + 5000, agora + 6000, d.chave, null)?.modo)
    }

    @Test
    fun ignoraAvisoVelhoOuVazio() {
        assertNull(TrocaAutomatica.decidir("ja", agora - TrocaAutomatica.VALIDADE_MS - 1, agora, null, null))
        assertNull(TrocaAutomatica.decidir(null, null, agora, null, null))
        assertNull(TrocaAutomatica.decidir("ja", null, agora, null, null))
    }

    @Test
    fun navegadoresEAviso() {
        assertTrue(TrocaAutomatica.ehNavegador("com.android.chrome"))
        assertTrue(TrocaAutomatica.ehNavegador("org.chromium.webapk.a1b2c3"))
        assertFalse(TrocaAutomatica.ehNavegador("com.whatsapp"))
        assertFalse(TrocaAutomatica.ehNavegador(null))
        assertEquals("Exercício em japonês: teclado あ", TrocaAutomatica.aviso("ja", Modo.JA))
    }
}
