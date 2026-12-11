package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Senbazuru 千羽鶴 e os ajustes por efeito (Teclado 0.0.47). */
class SenbazuruTest {
    private fun reta(x0: Float, n: Int, passo: Float = 5f) = (0..n).map { Ponto(x0 + it * passo, 0f, it.toLong() * 16) }

    @Test
    fun liberadoPeloArtefatoSenbazuru() {
        assertEquals(EstiloTraco.SENBAZURU, Cosmeticos.porId("ja-senbazuru")?.estilo)
        assertEquals(Degrau.FEITICO, Cosmeticos.porId("ja-senbazuru")?.degrau)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.SENBAZURU, emptyMap()))
    }

    @Test
    fun cadaEfeitoMagicoTemAjustesComPadraoDentroDaFaixa() {
        for (e in EstiloTraco.entries.filter { it.magico }) {
            val ps = AjustesEfeito.parametros(e)
            assertTrue(ps.isNotEmpty(), "${e.name} sem ajustes")
            assertEquals(ps.size, ps.map { it.id }.toSet().size)
            for (p in ps) {
                assertTrue(p.padrao in p.min..p.max, "${e.name}.${p.id}")
                assertEquals(p.padrao, AjustesEfeito.valor(e, p.id, emptyMap()))
                assertTrue(p.texto(p.padrao).isNotBlank(), "${e.name}.${p.id} sem texto")
                if (p.formato == Formato.OPCAO) assertEquals(p.max.toInt() + 1, p.opcoes.size)
            }
        }
        assertTrue(AjustesEfeito.parametros(EstiloTraco.PINCEL).isEmpty())
    }

    @Test
    fun padroesSaoDiscretos() {
        // O padrão nunca passa do meio da faixa (o aluno aumenta se quiser).
        for (e in EstiloTraco.entries.filter { it.magico }) for (p in AjustesEfeito.parametros(e)) {
            if (p.formato == Formato.OPCAO || p.formato == Formato.VEZES) continue
            assertTrue(p.padrao <= p.min + (p.max - p.min) * 0.5f, "${e.name}.${p.id} = ${p.padrao}")
        }
        assertTrue(AjustesEfeito.valor(EstiloTraco.SENBAZURU, "tsurus", emptyMap()) <= 3f)
        assertTrue(AjustesEfeito.valor(EstiloTraco.KITSUNE, "bolinhas", emptyMap()) <= 3f)
    }

    @Test
    fun valorDoAlunoFicaNaFaixaENoPasso() {
        val m = mapOf("SENBAZURU.tsurus" to 99f, "KITSUNE.chama" to 0.83f, "TANABATA.estrelas" to -1f)
        assertEquals(7f, AjustesEfeito.valor(EstiloTraco.SENBAZURU, "tsurus", m))
        assertEquals(0.85f, AjustesEfeito.valor(EstiloTraco.KITSUNE, "chama", m), 1e-4f)
        assertEquals(0f, AjustesEfeito.valor(EstiloTraco.TANABATA, "estrelas", m))
        val p = AjustesEfeito.SENBAZURU.first { it.id == "papel" }
        assertEquals("×1,5", p.texto(1.5f))
        assertEquals("Várias cores", AjustesEfeito.SENBAZURU.first { it.id == "cores" }.texto(0f))
    }

    @Test
    fun papelReamostradoComNormais() {
        val a = Senbazuru.amostrar(reta(0f, 40), 4f, 2f)
        assertTrue(a.size in 50..52, "amostras: ${a.size}")
        assertEquals(200f, a.last().s, 0.01f)
        // traço horizontal: normal vertical
        assertEquals(0f, a[10].nx, 1e-4f)
        assertEquals(1f, kotlin.math.abs(a[10].ny), 1e-4f)
        assertTrue(Senbazuru.amostrar(listOf(Ponto(0f, 0f, 0)), 4f, 2f).isEmpty())
        assertEquals(14f, Senbazuru.dobraPx(1f, 1f, 2f)) // nunca menor que 7 dp
    }

    @Test
    fun coresDoPapel() {
        assertEquals(Senbazuru.CORES[1], Senbazuru.corDoTraco(1, 0))
        assertEquals(Senbazuru.CORES[0], Senbazuru.corDoTraco(6, 1))
        assertEquals(Senbazuru.CORES[1], Senbazuru.corDoTraco(3, 2))
        val c = Senbazuru.CORES[0]
        assertTrue(Senbazuru.tom(c, 1.2f).red > c.red)
        assertTrue(Senbazuru.tom(c, 0.8f).red < c.red)
    }

    @Test
    fun tsurusVoamESomem() {
        val t = Tsurus()
        t.passo(1000L, 2f)
        t.virar(listOf(reta(0f, 40), reta(500f, 40)), 3, 0, 2f, 5f, 1000L, comSelo = true)
        assertEquals(3, t.vivos())
        assertTrue(t.temSelo(1500L))
        var agora = 1000L
        repeat(150) { agora += 16; t.passo(agora, 2f) } // 2,4 s
        assertEquals(0, t.vivos())
        assertTrue(!t.temSelo(agora))
        assertTrue(Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.TSURUS) >= 2000)
        assertEquals(JeitoDeSumir.TSURUS, JeitoDeSumir.doEstilo(EstiloTraco.SENBAZURU))
    }

    @Test
    fun somSegueODedo() {
        assertEquals(0f, SomSenbazuru.alvo(0f, 1f))
        assertTrue(SomSenbazuru.alvo(1f, 1f) < SomSenbazuru.alvo(2f, 1f))
        assertTrue(SomSenbazuru.alvo(50f, 1f) <= 0.5f)
    }

    @Test
    fun rapidoParaOQuadro() {
        val ts = (0 until 6).map { reta(it * 300f, 120, 2.5f) }
        repeat(100) { for (t in ts) Senbazuru.amostrar(t, 6f, 2.5f) }
        val t0 = System.nanoTime()
        repeat(100) { for (t in ts) Senbazuru.amostrar(t, 6f, 2.5f) }
        val ms = (System.nanoTime() - t0) / 1e6 / 100
        assertTrue(ms < 2.0, "reamostrar 6 traços: $ms ms")
    }
}
