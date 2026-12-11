package br.com.aguiarsensei.visual

import dev.patrickgold.florisboard.ime.editor.ImeOptions
import org.florisboard.lib.snygg.SnyggStylesheet
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import java.io.File

/** Temas Washi/Sumi e micro-animações (Teclado 0.0.34). */
class VisualTest {
    private val pasta = File("src/main/assets/extensions/org.florisboard.themes/stylesheets")

    @Test
    fun temasSaoValidosParaOFlorisBoard() {
        for (id in listOf("aguiar_washi", "aguiar_sumi")) {
            val json = File(pasta, "$id.json").readText()
            val folha = SnyggStylesheet.fromJson(json) // configuração estrita: regra ou valor inválido falha
            assertTrue(folha.isSuccess, "$id: ${folha.exceptionOrNull()}")
        }
    }

    @Test
    fun temasTemAsCoresDaPrancha() {
        val washi = File(pasta, "aguiar_washi.json").readText()
        val sumi = File(pasta, "aguiar_sumi.json").readText()
        for (cor in listOf("#f2ece0", "#ffffff", "#e2dacb", "#17191f", "#e9e1d2", "#c0281e")) assertTrue(cor in washi, cor)
        for (cor in listOf("#0e1116", "#1c212b", "#2d3341", "#eeebe4", "#151a22", "#e24a3e", "#13161d")) assertTrue(cor in sumi, cor)
        assertTrue("key[output=`@k3:action/enter`]" in washi, "Enter em vermelho do carimbo")
    }

    @Test
    fun temposRespeitamAsAnimacoes() {
        assertEquals(90, Tempos.descer(Movimento.NORMAL))
        assertEquals(140, Tempos.subir(Movimento.NORMAL))
        assertEquals(260, Tempos.carimbo(Movimento.NORMAL))
        assertEquals(180, Tempos.rastro(Movimento.NORMAL))
        for (m in listOf(Movimento.MENOS, Movimento.PARADO)) {
            assertEquals(0, Tempos.descer(m)); assertEquals(0, Tempos.subir(m)); assertEquals(0, Tempos.carimbo(m))
        }
        assertEquals(0, Tempos.rastro(Movimento.PARADO))
        assertEquals(Movimento.PARADO, Tempos.efetivo(Movimento.NORMAL, 0f))
        assertEquals(Movimento.MENOS, Tempos.efetivo(Movimento.MENOS, 1f))
    }

    @Test
    fun cadaTeclaTemSeuSom() {
        assertEquals(SomTecla.CARIMBO, somPara(dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Enter))
        assertEquals(SomTecla.APAGAR, somPara(dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Backspace))
        assertEquals(SomTecla.ESPACO, somPara(dev.patrickgold.florisboard.ime.keyboard3.interaction.InteractionTimingOptions.ASCII_SPACE))
        assertEquals(SomTecla.LETRA, somPara(null))
        for (nome in listOf("tecla_papel", "tecla_apagar", "tecla_espaco", "tecla_carimbo")) {
            val f = File("src/main/res/raw/$nome.wav")
            assertTrue(f.exists() && f.length() < 20_000, "$nome.wav: existe e é pequeno")
        }
    }

    @Test
    fun enterDizAAcaoEmPalavras() {
        assertEquals("Enviar", palavraDoEnter(ImeOptions.Action.SEND))
        assertEquals("OK", palavraDoEnter(ImeOptions.Action.DONE))
        assertEquals("Buscar", palavraDoEnter(ImeOptions.Action.SEARCH))
        assertNull(palavraDoEnter(ImeOptions.Action.UNSPECIFIED))
        assertNull(palavraDoEnter(null))
    }

    /** Rasgo no espaço (0.0.39): borda irregular, estável enquanto o traço cresce, e barata. */
    @Test
    fun rasgoTemBordaIrregularEEstavel() {
        val reta = floatArrayOf(0f, 0f, 100f, 0f)
        val r = Rasgo.rasgar(reta, 5f, 2f)
        assertTrue(r.size / 2 >= 20, "um ponto a cada 5 px")
        assertEquals(0f, r[0]); assertEquals(100f, r[r.size - 2]) // pontas no lugar
        val ys = (1 until r.size / 2 - 1).map { r[2 * it + 1] }
        assertTrue(ys.all { kotlin.math.abs(it) <= 2f }, "não passa do desvio")
        assertTrue(ys.count { kotlin.math.abs(it) > 0.3f } > ys.size / 2, "borda de fato irregular")
        // Continuar o traço não muda o começo (o rasgo não treme enquanto se escreve).
        val maior = Rasgo.rasgar(floatArrayOf(0f, 0f, 100f, 0f, 100f, 60f), 5f, 2f)
        for (i in 0 until r.size - 2) assertEquals(r[i], maior[i], "ponto $i mudou")
        // Toque rápido (um ponto só) passa direto.
        assertEquals(2, Rasgo.rasgar(floatArrayOf(5f, 5f), 5f, 2f).size)
        // Um traço longo (2000 pontos) é rápido de rasgar.
        val longo = FloatArray(4000) { if (it % 2 == 0) it * 0.5f else (it % 7).toFloat() }
        val t0 = System.nanoTime()
        repeat(20) { Rasgo.rasgar(longo, 9f, 4f) }
        val ms = (System.nanoTime() - t0) / 20 / 1e6
        assertTrue(ms < 10, "rasgar levou $ms ms")
    }

    /** Traço sumindo (0.0.41): esmaece só no fim da espera, termina de sumir rápido, e "paradas" não anima. */
    @Test
    fun tracoEsmaeceNoFimDaEspera() {
        val (antes, dura) = Tempos.esmaecer(Movimento.NORMAL, 1100)
        assertEquals(1100L, antes + dura, "a letra sai no mesmo tempo de antes")
        assertEquals(440L, antes); assertEquals(660L, dura)
        assertEquals(1300L to 700L, Tempos.esmaecer(Movimento.NORMAL, 2000), "no máximo 0,7 s esmaecendo")
        val (antesCurto, duraCurto) = Tempos.esmaecer(Movimento.NORMAL, 200)
        assertEquals(80L, antesCurto); assertEquals(120L, duraCurto)
        assertEquals(1100L to 0L, Tempos.esmaecer(Movimento.PARADO, 1100))
        assertEquals(0L to 0L, Tempos.esmaecer(Movimento.NORMAL, 0))
        assertEquals(0, Tempos.sumir(Movimento.PARADO))
        assertTrue(Tempos.sumir(Movimento.MENOS) < Tempos.sumir(Movimento.NORMAL))
        assertTrue(Tempos.OPACIDADE_ANTES_DE_SUMIR in 0.2f..0.5f, "ainda dá para ver o traço antes de virar letra")
    }
}
