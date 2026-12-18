package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Alice (Aguiarsensei_teclado 0.1.12). */
class AliceTest {
    @Test
    fun liberadaPeloArtefatoAlice() {
        val c = Cosmeticos.porId("en-alice")
        assertEquals(EstiloTraco.ALICE, c?.estilo)
        assertEquals(Degrau.TRACO, c?.degrau)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.ALICE, emptyMap()))
    }

    @Test
    fun saidaCabeNoTempoDeSumir() {
        assertEquals(JeitoDeSumir.SORRISO, JeitoDeSumir.doEstilo(EstiloTraco.ALICE))
        assertEquals(Alice.SAIDA_MAX_MS, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.SORRISO))
        assertEquals(Alice.SAIDA_MAX_MS, Alice.saidaMs(1f))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.SORRISO))
        assertEquals(1f, Alice.escritaSumida(900f))
    }

    @Test
    fun oSorrisoEOUltimoASumir() {
        for (fica in listOf(0f, 0.5f, 1f)) {
            val total = Alice.saidaMs(fica)
            fun fim(f: (Alice.Momento) -> Float) = (0..total).last { f(Alice.momento(it.toFloat(), fica)) > 0.01f }
            val corpo = fim { it.corpo }; val olhos = fim { it.olhos }; val sorriso = fim { it.sorriso }
            assertTrue(corpo < olhos && olhos < sorriso, "fica=$fica: $corpo $olhos $sorriso")
            assertTrue(Alice.momento(1200f, fica).corpo > 1f, "o gato chega a aparecer inteiro")
            assertEquals(0f, Alice.momento(total.toFloat(), fica).sorriso, 0.001f)
        }
    }

    @Test
    fun escritaSomeDoPrimeiroTracoAoUltimo() {
        assertEquals(listOf(1f, 0f), Alice.sumidoPorTraco(listOf(100f, 100f), 0.5f))
        assertEquals(listOf(0f, 0f), Alice.sumidoPorTraco(listOf(100f, 0f), 0f))
        assertEquals(listOf(1f, 1f), Alice.sumidoPorTraco(listOf(100f, 0f), 1f))
    }

    @Test
    fun amostrasRegularesComTangente() {
        val t = (0..50).map { Ponto(it * 4f, 0f, it * 16L) }
        val q = Alice.amostrar(t, 5f, 0f)
        assertEquals(41 * 5, q.size)
        for (i in 0 until q.size / 5) {
            assertEquals(i * 5f, q[i * 5], 0.01f)
            assertEquals(1f, hypot(q[i * 5 + 2], q[i * 5 + 3]), 0.01f)
        }
        assertEquals(0, Alice.amostrar(t, 5f, 500f).size)
        // dedo parado no mesmo ponto não quebra
        Alice.amostrar(List(5) { Ponto(3f, 3f, 0L) }, 5f, 0f)
    }

    @Test
    fun ajustesIguaisAosDaPaginaAprovada() {
        val e = EstiloTraco.ALICE
        assertEquals(listOf("listras", "pelo", "buril", "some", "gato", "fica"), AjustesEfeito.parametros(e).map { it.id })
        assertEquals(0.85f, AjustesEfeito.valor(e, "gato", emptyMap()), 0.001f)
        assertEquals(0.9f, Alice.forcaListras(AjustesEfeito.valor(e, "listras", emptyMap())), 0.001f)
        assertEquals(0.6f, Alice.forcaBuril(AjustesEfeito.valor(e, "buril", emptyMap())), 0.001f)
        assertEquals(0f, Alice.forcaListras(0f))
        assertEquals(1f, Alice.forcaBuril(1f))
    }
}
