package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Kitsune-bi 狐火 (Teclado 0.0.46). */
class KitsuneBiTest {
    private fun reta(x0: Float, n: Int) = (0..n).map { Ponto(x0 + it * 5f, 0f, it.toLong() * 16) }

    @Test
    fun liberadoPeloArtefatoKitsuneMen() {
        assertEquals(EstiloTraco.KITSUNE, Cosmeticos.porId("ja-kitsune-men")?.estilo)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.KITSUNE, emptyMap()))
        assertEquals(EstiloTraco.KITSUNE, Desbloqueios.emUso(EstiloTraco.KITSUNE, mapOf("ja-kitsune-men" to 2)))
    }

    @Test
    fun bolinhasEspalhadasPelaLetra() {
        // Dois traços de 100 e 300: 4 pontos a 50, 150, 250, 350 do comprimento total.
        val p = KitsuneBi.pontosAoLongo(listOf(reta(0f, 20), reta(1000f, 60)), 4)
        assertEquals(4, p.size)
        assertEquals(50f, p[0].x, 0.5f)
        assertEquals(1050f, p[1].x, 0.5f)
        assertEquals(1250f, p[3].x, 0.5f)
        assertTrue(KitsuneBi.pontosAoLongo(listOf(reta(0f, 10)), 0).isEmpty())
        assertEquals(1, KitsuneBi.pontosAoLongo(listOf(listOf(Ponto(3f, 4f, 0))), 4).size) // um toque só
    }

    @Test
    fun fioCintilaMasNuncaSome() {
        for (i in 0..400) {
            val c = KitsuneBi.cintilar(i * 0.7f, i * 0.013f, 1f, true)
            assertTrue(c in 0.69f..1.01f, "cintilar $c")
        }
        assertEquals(0.9f, KitsuneBi.cintilar(10f, 3f, 1f, false))
    }

    @Test
    fun fogoAcompanhaAEspessura() {
        assertTrue(KitsuneBi.escala(12f) > KitsuneBi.escala(6f))
        assertEquals(0.6f, KitsuneBi.escala(1f))
        assertEquals(2.2f, KitsuneBi.escala(40f))
    }

    @Test
    fun bolinhasSobemEApagam() {
        val o = Onibi()
        var t = 1000L
        o.passo(t, null, 2f)
        o.virarBolinhas(listOf(reta(0f, 40)), 2f, 6f)
        assertEquals(KitsuneBi.BOLINHAS, o.bolinhas())
        repeat(30) { t += 16; o.passo(t, null, 2f) }
        assertEquals(KitsuneBi.BOLINHAS, o.bolinhas())
        repeat(120) { t += 16; o.passo(t, null, 2f) } // ~2,4 s: todas apagaram
        assertEquals(0, o.vivas())
        repeat(60) { t += 16; o.passo(t, androidx.compose.ui.geometry.Offset(it * 4f, 10f), 2f) }
        assertTrue(o.vivas() in 1..60, "faíscas: ${o.vivas()}")
    }

    @Test
    fun someDepoisDasBolinhas() {
        assertEquals(JeitoDeSumir.ONIBI, JeitoDeSumir.doEstilo(EstiloTraco.KITSUNE))
        assertEquals(1600, Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.ONIBI))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.ONIBI))
    }

    @Test
    fun rapidoParaOQuadro() {
        val ts = (0 until 6).map { reta(it * 400f, 200) }
        val o = Onibi()
        repeat(200) { KitsuneBi.pontosAoLongo(ts, 7); o.passo(it * 16L, null, 2f) }
        val t0 = System.nanoTime()
        repeat(100) { KitsuneBi.pontosAoLongo(ts, 7); o.passo(4000L + it * 16L, null, 2f) }
        val ms = (System.nanoTime() - t0) / 1e6 / 100
        assertTrue(ms < 1.0, "bolinhas + partículas: $ms ms")
    }
}
