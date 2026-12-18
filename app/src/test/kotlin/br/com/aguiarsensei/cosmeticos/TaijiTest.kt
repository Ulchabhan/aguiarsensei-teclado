package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Taiji 太极 (Aguiarsensei_teclado 0.1.8). */
class TaijiTest {
    @Test
    fun liberadoPeloArtefatoTaiji() {
        assertEquals(EstiloTraco.TAIJI, Cosmeticos.porId("zh-taiji")?.estilo)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.TAIJI, emptyMap()))
        assertEquals(EstiloTraco.TAIJI, Desbloqueios.emUso(EstiloTraco.TAIJI, mapOf("zh-taiji" to 0)))
    }

    @Test
    fun saidaRecolheEDuraOBastanteParaOTaijiGirar() {
        assertEquals(JeitoDeSumir.RECOLHER, JeitoDeSumir.doEstilo(EstiloTraco.TAIJI))
        assertEquals(Taiji.SAIDA_MS, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.RECOLHER))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.RECOLHER))
        assertTrue(Tempos.sumir(Movimento.MENOS, JeitoDeSumir.RECOLHER) < Taiji.SAIDA_MS)
    }

    @Test
    fun tintaSeEspalhaERecolheSemPassarDosLimites() {
        assertEquals(0f, Taiji.espalhou(0, true))
        assertTrue(Taiji.espalhou(420, true) in 0.6f..0.66f)
        assertTrue(Taiji.espalhou(5000, true) > 0.99f)
        assertEquals(1f, Taiji.espalhou(0, false)) // sem animação já nasce espalhada
        assertEquals(1f, Taiji.espalhou(-30, false))
        assertEquals(0f, Taiji.espalhou(-30, true))
        assertEquals(0f, Taiji.recolhido(0f))
        assertEquals(1f, Taiji.recolhido(0.55f))
        assertEquals(1f, Taiji.recolhido(1f))
        var antes = -1f
        for (i in 0..100) {
            val r = Taiji.recolhido(i / 100f)
            assertTrue(r >= antes && r in 0f..1f)
            antes = r
        }
    }

    @Test
    fun tamanhoDoTaijiAcompanhaAEspessuraComLimites() {
        assertEquals(33.6f, Taiji.tamanhoDp(6f, 1f), 0.01f)
        assertEquals(30f, Taiji.tamanhoDp(2f, 1f))
        assertEquals(64f, Taiji.tamanhoDp(30f, 1f))
        assertEquals(32f, Taiji.tamanhoDp(30f, 0.5f))
        assertEquals(1f, Taiji.escala(6f))
        assertEquals(0.6f, Taiji.escala(1f))
    }

    @Test
    fun ajustesComPadraoDiscreto() {
        val ps = AjustesEfeito.parametros(EstiloTraco.TAIJI)
        assertEquals(listOf("niji", "agua", "fibras", "qi", "gotas", "taiji"), ps.map { it.id })
        // Os padrões são os aprovados na página de teste.
        assertEquals(0.5f, AjustesEfeito.valor(EstiloTraco.TAIJI, "niji", emptyMap()))
        assertEquals(10f, AjustesEfeito.valor(EstiloTraco.TAIJI, "gotas", emptyMap()))
        assertEquals(1f, AjustesEfeito.valor(EstiloTraco.TAIJI, "taiji", emptyMap()))
    }
}
