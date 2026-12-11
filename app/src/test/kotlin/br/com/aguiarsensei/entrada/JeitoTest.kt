package br.com.aguiarsensei.entrada

import br.com.aguiarsensei.escrita.CamadaTelaToda
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JeitoTest {
    @Test fun escritaVaiParaAProximaQuestaoDaMesmaLingua() {
        assertTrue(Jeito.abrirNaEscrita("ja", escritaJa = true, escritaZh = false))
        assertFalse(Jeito.abrirNaEscrita("zh", escritaJa = true, escritaZh = false))
        assertTrue(Jeito.abrirNaEscrita("zh", escritaJa = false, escritaZh = true))
    }

    @Test fun respostaEmPortuguesNuncaAbreNaEscrita() {
        assertFalse(Jeito.abrirNaEscrita("pt", escritaJa = true, escritaZh = true))
        assertFalse(Jeito.abrirNaEscrita(null, escritaJa = true, escritaZh = true))
    }

    @Test fun linguaDeCadaModo() {
        assertEquals("ja", Jeito.linguaDoModo(Modo.KANA))
        assertEquals("zh", Jeito.linguaDoModo(Modo.PY))
        assertEquals("pt", Jeito.linguaDoModo(Modo.PT))
    }

    @Test fun toqueRapidoComQuadroVazioSaiDaTelaToda() {
        assertTrue(CamadaTelaToda.ehToqueDeSair(quadroVazio = true, duracaoMs = 90, deslocamentoDp = 2f))
        // Um ponto (、 ou o pingo de 主) no meio do caractere não sai.
        assertFalse(CamadaTelaToda.ehToqueDeSair(quadroVazio = false, duracaoMs = 90, deslocamentoDp = 2f))
        // Traço curto de verdade ou toque demorado não saem.
        assertFalse(CamadaTelaToda.ehToqueDeSair(quadroVazio = true, duracaoMs = 90, deslocamentoDp = 20f))
        assertFalse(CamadaTelaToda.ehToqueDeSair(quadroVazio = true, duracaoMs = 400, deslocamentoDp = 2f))
    }
}
