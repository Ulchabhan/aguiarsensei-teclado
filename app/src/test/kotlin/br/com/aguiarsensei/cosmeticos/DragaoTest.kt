package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Portão do Dragão 龙门 (Aguiarsensei_teclado 0.1.11). */
class DragaoTest {
    private val livre = mapOf("zh-dragon-gate" to 1)

    @Test
    fun liberadoPeloArtefatoComoTecladoInteiro() {
        val c = Cosmeticos.porId("zh-dragon-gate")
        assertEquals(EstiloTraco.DRAGAO, c?.estilo)
        assertEquals(Degrau.TECLADO, c?.degrau)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.DRAGAO, emptyMap()))
    }

    @Test
    fun saidaTemOTempoDoVoo() {
        assertEquals(JeitoDeSumir.SALTAR_PORTAO, JeitoDeSumir.doEstilo(EstiloTraco.DRAGAO))
        assertEquals(Dragao.SAIDA_MS, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.SALTAR_PORTAO))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.SALTAR_PORTAO))
        assertEquals(1f, Dragao.fica(0f)); assertEquals(0f, Dragao.fica(0.28f), 0.001f)
        assertEquals(0f, Dragao.onda(0f)); assertEquals(1f, Dragao.onda(0.4f), 0.001f); assertEquals(0f, Dragao.onda(0.9f), 0.001f)
    }

    @Test
    fun cadaParteSegueOSeuAjuste() {
        assertEquals(TemaDragao.Estado.DESLIGADO, TemaDragao.estadoPara(EstiloTraco.DRAGAO, emptyMap(), emptyMap()))
        assertEquals(TemaDragao.Estado(true, true, true, true), TemaDragao.estadoPara(EstiloTraco.DRAGAO, livre, emptyMap()))
        val semTema = TemaDragao.estadoPara(EstiloTraco.DRAGAO, livre, mapOf("DRAGAO.tema" to 1f))
        assertFalse(semTema.tema || semTema.fundo || semTema.fonte)
        assertTrue(semTema.sons)
    }

    @Test
    fun trocaDeTemaVaiEVoltaEmQualquerOrdem() {
        assertEquals("aguiar_dragao_noite", TemaDragao.temaPara("aguiar_sumi", true, noite = true))
        assertEquals("aguiar_washi", TemaDragao.temaPara("aguiar_dragao_dia", false, noite = false))
        assertNull(TemaDragao.temaPara("floris_night", true, noite = true)) // escolhido à mão: fica
        for (noite in listOf(true, false)) {
            val l = if (noite) "noite" else "dia"
            fun dragao(t: String, on: Boolean) = TemaDragao.temaPara(t, on, noite) ?: t
            fun orochi(t: String, on: Boolean) = TemaOrochi.temaPara(t, on, noite) ?: t
            assertEquals("aguiar_dragao_$l", orochi(dragao("aguiar_orochi_$l", true), false))
            assertEquals("aguiar_dragao_$l", dragao(orochi("aguiar_orochi_$l", false), true))
            assertEquals("aguiar_orochi_$l", orochi(dragao("aguiar_dragao_$l", false), true))
            assertEquals("aguiar_orochi_$l", dragao(orochi("aguiar_dragao_$l", true), false))
        }
    }

    @Test
    fun pecasCabemNoQuadroEmQualquerTamanho() {
        // celular deitado e em pé, tela toda, quadro pequeno; letra nos cantos e ajuste no máximo
        for ((w, h) in listOf(360f to 220f, 360f to 640f, 800f to 300f, 120f to 90f)) for (cx in listOf(0f, w / 2, w)) for (tam in listOf(0.6f, 1f, 1.3f)) for (d in listOf(1f, 2.75f)) {
            val g = Dragao.geometria(w * d, h * d, cx * d, d, tam)
            assertTrue(g.sg > 0 && g.wo > 0 && g.hw > 0)
            assertTrue(g.gx0 >= 0f && g.gy0 >= 0f, "o portão começa dentro do quadro")
        }
    }

    @Test
    fun molduraDizAFuncaoDaTecla() {
        assertEquals(Moldura.SELO, MoldurasDragao.para(enviar = true, funcao = false, noite = false))
        assertEquals(Moldura.JADE, MoldurasDragao.para(enviar = false, funcao = true, noite = true))
        assertEquals(Moldura.LACA, MoldurasDragao.para(enviar = false, funcao = false, noite = true))
        assertEquals(Moldura.MARFIM, MoldurasDragao.para(enviar = false, funcao = false, noite = false))
    }

    @Test
    fun aguaEAnelParamComAsAnimacoesParadas() {
        assertEquals(0f, SomDragao.alvo(0f, 1f))
        assertTrue(SomDragao.alvo(99f, 1f) <= 0.4f)
        assertEquals(0, FundoDragao.duracaoToque(Movimento.PARADO))
    }
}
