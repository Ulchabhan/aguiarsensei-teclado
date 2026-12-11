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
}
