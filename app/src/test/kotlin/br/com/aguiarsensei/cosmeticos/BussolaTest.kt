package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Bússola 司南 (Aguiarsensei_teclado 0.1.9). */
class BussolaTest {
    @Test
    fun liberadoPeloArtefatoBussola() {
        assertEquals(EstiloTraco.BUSSOLA, Cosmeticos.porId("zh-compass")?.estilo)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.BUSSOLA, emptyMap()))
        assertEquals(EstiloTraco.BUSSOLA, Desbloqueios.emUso(EstiloTraco.BUSSOLA, mapOf("zh-compass" to 1)))
    }

    @Test
    fun saidaDuraOBastanteParaAColherParar() {
        assertEquals(JeitoDeSumir.APONTAR, JeitoDeSumir.doEstilo(EstiloTraco.BUSSOLA))
        assertEquals(Bussola.SAIDA_MS, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.APONTAR))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.APONTAR))
    }

    @Test
    fun colherGiraEParaNoSul() {
        assertTrue(Bussola.giroColher(0f) > 4f * PI.toFloat())
        assertTrue(abs(Bussola.giroColher(1f)) < 0.01f, "para no sul: ${Bussola.giroColher(1f)}")
        assertTrue(abs(Bussola.giroColher(1.4f)) < 0.01f)
        // gira cada vez mais devagar
        assertTrue(Bussola.giroColher(0.2f) > Bussola.giroColher(0.5f))
    }

    @Test
    fun bronzeSeFechaNaPrimeiraMetade() {
        assertEquals(1f, Bussola.fica(0f))
        assertEquals(0f, Bussola.fica(0.5f))
        assertEquals(0f, Bussola.fica(1f))
        var antes = 2f
        for (i in 0..100) { val f = Bussola.fica(i / 100f); assertTrue(f <= antes && f in 0f..1f); antes = f }
    }

    @Test
    fun trigramasNaOrdemESemSobrar() {
        assertEquals(8, Bussola.TRIGRAMAS.size)
        assertEquals(8, Bussola.TRIGRAMAS.map { it.joinToString("") }.toSet().size) // os oito são diferentes
        assertTrue(Bussola.posicoesTrigramas(20f, 1f).isEmpty()) // traço curto: nenhum
        val p = Bussola.posicoesTrigramas(200f, 1f)
        assertEquals(listOf(20f, 66f, 112f, 158f), p)
        // o mesmo traço maior só acrescenta (os que já nasceram não mudam de lugar)
        assertEquals(p, Bussola.posicoesTrigramas(300f, 1f).take(4))
    }

    @Test
    fun luopanAcompanhaAEspessuraComLimites() {
        assertEquals(66f, Bussola.tamanhoDp(6f, 1f), 0.01f)
        assertEquals(56f, Bussola.tamanhoDp(2f, 1f))
        assertEquals(110f, Bussola.tamanhoDp(30f, 1f))
    }

    @Test
    fun ajustesComPadraoDiscreto() {
        val ps = AjustesEfeito.parametros(EstiloTraco.BUSSOLA)
        assertEquals(listOf("relevo", "reflexo", "patina", "trigramas", "faiscas", "luopan"), ps.map { it.id })
        assertEquals(8f, AjustesEfeito.valor(EstiloTraco.BUSSOLA, "faiscas", emptyMap()))
        assertEquals(0.3f, AjustesEfeito.valor(EstiloTraco.BUSSOLA, "patina", emptyMap()))
    }
}
