package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Cosméticos desbloqueáveis (Teclado 0.0.44). */
class CosmeticosTest {
    @Test
    fun catalogoTemOsTresDegrausPorLingua() {
        val c = Cosmeticos.CATALOGO
        assertEquals(9, c.size)
        assertEquals(c.size, c.map { it.id }.toSet().size)
        assertEquals(listOf("en-alice"), c.filter { it.lingua == "en" }.map { it.id }) // o inglês parou na Alice
        for (lg in listOf("ja", "zh")) {
            val d = c.filter { it.lingua == lg }.groupingBy { it.degrau }.eachCount()
            assertEquals(mapOf(Degrau.TRACO to 2, Degrau.FEITICO to 1, Degrau.TECLADO to 1), d, lg)
        }
        // Todo estilo de cosmético aponta para um item do catálogo que o libera.
        for (e in EstiloTraco.entries.filter { it.cosmetico != null }) assertEquals(e, Cosmeticos.porId(e.cosmetico)?.estilo)
    }

    @Test
    fun catalogoBateComOSite() {
        val site = File("../../Aguiarsensei/src/lib/artifacts/tecladoCosmeticos.ts")
        if (!site.exists()) return // site em outra pasta: nada a conferir
        val txt = site.readText()
        for (c in Cosmeticos.CATALOGO) {
            val degrau = when (c.degrau) { Degrau.TRACO -> "traco"; Degrau.FEITICO -> "feitico"; Degrau.TECLADO -> "teclado" }
            assertTrue("'${c.id}': '$degrau'" in txt, c.id)
        }
    }

    @Test
    fun respostaDoSiteViraMapaLimpo() {
        assertEquals(mapOf("ja-tanabata" to 2, "zh-taiji" to 0),
            Desbloqueios.ler("""{"artefatos":{"ja-tanabata":2,"zh-taiji":0,"ja-daruma":1,"en-alice":7}}"""))
        assertEquals(mapOf("en-alice" to 1), Desbloqueios.ler("""{"en-alice":1}"""))
        assertEquals(emptyMap(), Desbloqueios.ler("não é json"))
        assertEquals(emptyMap(), Desbloqueios.ler(null))
    }

    @Test
    fun estiloDeCosmeticoSoValeDesbloqueado() {
        assertTrue(Desbloqueios.liberado(EstiloTraco.PINCEL, emptyMap()))
        assertFalse(Desbloqueios.liberado(EstiloTraco.TANABATA, emptyMap()))
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.TANABATA, emptyMap()))
        assertEquals(EstiloTraco.TANABATA, Desbloqueios.emUso(EstiloTraco.TANABATA, mapOf("ja-tanabata" to 0)))
    }

    @Test
    fun estrelasEstaveisEnquantoOTracoCresce() {
        val curto = floatArrayOf(0f, 0f, 100f, 0f)
        val longo = floatArrayOf(0f, 0f, 100f, 0f, 100f, 80f)
        val a = Tanabata.estrelas(curto, 10f, 6f)
        val b = Tanabata.estrelas(longo, 10f, 6f)
        assertEquals(40, a.size) // 10 estrelas × 4 números
        for (i in a.indices) assertEquals(a[i], b[i])
        for (i in a.indices step 4) {
            assertTrue(kotlin.math.abs(a[i + 1]) <= 6f)
            assertTrue(a[i + 2] in 0.25f..1f)
        }
        // Ouro tem mais estrelas que bronze.
        assertTrue(Tanabata.passoEstrelasDp(2) < Tanabata.passoEstrelasDp(0))
    }

    @Test
    fun mioloAfinaNasPontas() {
        assertTrue(Tanabata.afinar(0f, 100f) < 0.3f)
        assertEquals(1f, Tanabata.afinar(50f, 100f))
        assertTrue(Tanabata.afinar(99f, 100f) < 0.3f)
    }

    @Test
    fun poeiraTemTamanhoFixoEMorre() {
        val p = PoeiraEstelar(50)
        var t = 1000L
        p.passo(t, null, 2f)
        repeat(60) { t += 16; p.passo(t, androidx.compose.ui.geometry.Offset(it * 4f, 10f), 2f) }
        assertTrue(p.vivas() in 1..50)
        repeat(200) { t += 16; p.passo(t, null, 2f) } // 3,2 s sem dedo: tudo apagou
        assertEquals(0, p.vivas())
        p.subirAoCeu(listOf((0..40).map { Ponto(it * 5f, 0f, it.toLong()) }), 1f)
        assertTrue(p.vivas() > 10)
    }

    @Test
    fun estrelasSobemDevagar() {
        assertEquals(JeitoDeSumir.SUBIR_ESTRELAS, JeitoDeSumir.doEstilo(EstiloTraco.TANABATA))
        assertEquals(JeitoDeSumir.ESMAECER, JeitoDeSumir.doEstilo(EstiloTraco.PINCEL))
        assertTrue(Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.SUBIR_ESTRELAS) > Tempos.sumir(Movimento.NORMAL))
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.SUBIR_ESTRELAS))
    }

    @Test
    fun geometriaRapida() {
        val xy = FloatArray(800) { if (it % 2 == 0) it * 1.5f else 200f + 60f * kotlin.math.sin(it / 30f) }
        repeat(200) { Tanabata.estrelas(xy, 25f, 10f); br.com.aguiarsensei.visual.Rasgo.rasgar(xy, 10f, 5f) }
        val t0 = System.nanoTime()
        repeat(100) { Tanabata.estrelas(xy, 25f, 10f); br.com.aguiarsensei.visual.Rasgo.rasgar(xy, 10f, 5f) }
        val ms = (System.nanoTime() - t0) / 1e6 / 100
        assertTrue(ms < 2.0, "geometria de um traço longo: $ms ms")
    }
}
