package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lanternas 灯笼 (Aguiarsensei_teclado 0.1.10). */
class LanternasTest {
    @Test
    fun liberadoPeloArtefatoLanternasComoFeitico() {
        val c = Cosmeticos.porId("zh-lanterns")
        assertEquals(EstiloTraco.LANTERNAS, c?.estilo)
        assertEquals(Degrau.FEITICO, c?.degrau)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.LANTERNAS, emptyMap()))
        assertEquals(EstiloTraco.LANTERNAS, Desbloqueios.emUso(EstiloTraco.LANTERNAS, mapOf("zh-lanterns" to 1)))
    }

    @Test
    fun saidaDuraOBastanteParaAsLanternasSubirem() {
        assertEquals(JeitoDeSumir.SUBIR_LANTERNAS, JeitoDeSumir.doEstilo(EstiloTraco.LANTERNAS))
        assertEquals(Lanternas.SAIDA_MS, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.SUBIR_LANTERNAS))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.SUBIR_LANTERNAS))
        // o sopro vem antes do carimbo, e os dois dentro da saída
        assertTrue(Lanternas.K_SOPRO < Lanternas.K_SELO && Lanternas.K_SELO < 1f)
    }

    @Test
    fun luzRecolheNosPrimeiros40PorCento() {
        assertEquals(1f, Lanternas.fica(0f))
        assertEquals(0f, Lanternas.fica(0.4f))
        assertEquals(0f, Lanternas.fica(1f))
        var antes = 2f
        for (i in 0..100) { val f = Lanternas.fica(i / 100f); assertTrue(f <= antes && f in 0f..1f); antes = f }
    }

    @Test
    fun lanternaNascePassandoEVoltando() {
        assertEquals(0f, Lanternas.saiVolta(0f), 0.001f)
        assertEquals(1f, Lanternas.saiVolta(1f), 0.001f)
        assertTrue(Lanternas.saiVolta(0.75f) > 1f, "passa um pouco do tamanho antes de assentar")
    }

    @Test
    fun tamanhosAcompanhamAEspessuraComLimites() {
        assertEquals(27.6f, Lanternas.tamanhoLanternaDp(6f), 0.01f)
        assertEquals(26f, Lanternas.tamanhoLanternaDp(2f))
        assertEquals(52f, Lanternas.tamanhoLanternaDp(30f))
        assertEquals(34f, Lanternas.tamanhoSeloDp(2f, 1f))
        assertEquals(56f * 1.6f, Lanternas.tamanhoSeloDp(30f, 1.6f), 0.01f)
        assertEquals(7f, Lanternas.passoVaretaDp(1f))
    }

    @Test
    fun ajustesComPadraoDiscreto() {
        val ps = AjustesEfeito.parametros(EstiloTraco.LANTERNAS)
        assertEquals(listOf("brilho", "chama", "varetas", "lanternas", "selo", "som"), ps.map { it.id })
        assertEquals(5f, AjustesEfeito.valor(EstiloTraco.LANTERNAS, "lanternas", emptyMap()))
        assertEquals(0.5f, AjustesEfeito.valor(EstiloTraco.LANTERNAS, "brilho", emptyMap()))
        assertTrue(AjustesEfeito.valor(EstiloTraco.LANTERNAS, "som", emptyMap()) < 0.5f) // som ligado (com o som das teclas)
    }
}
