package br.com.aguiarsensei.cosmeticos

import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.visual.JeitoDeSumir
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.visual.Tempos
import org.florisboard.lib.snygg.SnyggStylesheet
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Orochi 八岐大蛇: traço, tema, fundo vivo e sons (Teclado 0.0.51). */
class OrochiTest {
    private val livre = mapOf("ja-orochi" to 1)

    @Test
    fun liberadoPeloArtefatoOrochi() {
        assertEquals(EstiloTraco.OROCHI, Cosmeticos.porId("ja-orochi")?.estilo)
        assertEquals(Degrau.TECLADO, Cosmeticos.porId("ja-orochi")?.degrau)
        assertEquals(EstiloTraco.SIMPLES, Desbloqueios.emUso(EstiloTraco.OROCHI, emptyMap()))
        assertEquals(EstiloTraco.OROCHI, Desbloqueios.emUso(EstiloTraco.OROCHI, livre))
    }

    @Test
    fun ajustesComecamDiscretos() {
        val v = emptyMap<String, Float>()
        assertEquals(2f, AjustesEfeito.valor(EstiloTraco.OROCHI, "serpentes", v))
        assertEquals(8f, AjustesEfeito.valor(EstiloTraco.OROCHI, "serpentes", mapOf("OROCHI.serpentes" to 99f)))
        assertTrue(AjustesEfeito.valor(EstiloTraco.OROCHI, "faiscas", v) <= 0.25f)
        assertEquals("Mincho", AjustesEfeito.OROCHI.first { it.id == "fonte" }.texto(0f))
    }

    @Test
    fun temaSoValeComOrochiEmUso() {
        val v = emptyMap<String, Float>()
        assertEquals(TemaOrochi.Estado.DESLIGADO, TemaOrochi.estadoPara(EstiloTraco.OROCHI, emptyMap(), v)) // não desbloqueado
        assertEquals(TemaOrochi.Estado.DESLIGADO, TemaOrochi.estadoPara(EstiloTraco.SENBAZURU, livre + ("ja-senbazuru" to 0), v))
        assertEquals(TemaOrochi.Estado(true, true, true, true), TemaOrochi.estadoPara(EstiloTraco.OROCHI, livre, v))
        // Sem o tema, nada de fundo nem fonte; os sons seguem o próprio ajuste.
        val semTema = TemaOrochi.estadoPara(EstiloTraco.OROCHI, livre, mapOf("OROCHI.tema" to 1f))
        assertFalse(semTema.tema); assertFalse(semTema.fundo); assertFalse(semTema.fonte); assertTrue(semTema.sons)
        assertFalse(TemaOrochi.estadoPara(EstiloTraco.OROCHI, livre, mapOf("OROCHI.fundo" to 1f)).fundo)
    }

    @Test
    fun trocaSoEntreTemasAguiar() {
        assertEquals("aguiar_orochi_noite", TemaOrochi.temaPara("aguiar_sumi", orochi = true, noite = true))
        assertEquals("aguiar_orochi_dia", TemaOrochi.temaPara("aguiar_washi", orochi = true, noite = false))
        assertEquals("aguiar_sumi", TemaOrochi.temaPara("aguiar_orochi_noite", orochi = false, noite = true))
        assertNull(TemaOrochi.temaPara("floris_night", orochi = true, noite = true)) // escolhido à mão: fica
        assertNull(TemaOrochi.temaPara("aguiar_orochi_dia", orochi = true, noite = false))
    }

    @Test
    fun ondaDeCalorAtravessaOCorpo() {
        assertNull(Orochi.frente(1f)); assertNull(Orochi.frente(null))
        assertEquals(1.35f, Orochi.frente(0f))
        assertEquals(1f, Orochi.viva(0.5f, null)); assertEquals(0f, Orochi.calor(0.5f, null))
        assertEquals(0f, Orochi.viva(0.1f, 0.6f)) // a frente já passou: cinza
        assertEquals(1f, Orochi.calor(0.5f, 0.5f))
        assertEquals(JeitoDeSumir.CALOR, JeitoDeSumir.doEstilo(EstiloTraco.OROCHI))
        assertTrue(Tempos.sumir(Movimento.NORMAL, JeitoDeSumir.CALOR) >= 2000)
        assertEquals(0, Tempos.sumir(Movimento.PARADO, JeitoDeSumir.CALOR))
        // Corpo mais largo que o traço do aluno e afinando nas pontas.
        assertEquals(19f, Orochi.largura(10f, 1f, 0.5f), 1e-4f)
        assertTrue(Orochi.largura(10f, 1f, 0.01f) < Orochi.largura(10f, 1f, 0.5f))
    }

    @Test
    fun fundoRespeitaAsAnimacoes() {
        assertEquals(600, FundoOrochi.duracaoToque(Movimento.NORMAL))
        assertEquals(250, FundoOrochi.duracaoToque(Movimento.MENOS))
        assertEquals(0, FundoOrochi.duracaoToque(Movimento.PARADO))
        assertEquals(2f, ToquesOrochi.idade(0L, 5000L, 600)) // nunca tocou
        assertEquals(0.5f, ToquesOrochi.idade(1000L, 1300L, 600))
        assertEquals(2f, ToquesOrochi.idade(1000L, 1300L, 0)) // paradas: apagado
        assertTrue(FundoOrochi.tempo(1_260_000L + 500L) < 1f) // ciclo longo, sem perder precisão
        assertTrue(FundoOrochi.ESCALA <= 0.5f && FundoOrochi.INTERVALO_MS >= 33L) // meia resolução, 30 qps
    }

    @Test
    fun temasOrochiSaoValidos() {
        val pasta = File("src/main/assets/extensions/org.florisboard.themes/stylesheets")
        for (id in listOf("aguiar_orochi_noite", "aguiar_orochi_dia")) {
            val json = File(pasta, "$id.json").readText()
            val folha = SnyggStylesheet.fromJson(json)
            assertTrue(folha.isSuccess, "$id: ${folha.exceptionOrNull()}")
            assertTrue("rgba(" in json, "$id: teclas translúcidas")
        }
        assertTrue("#ecc977" in File(pasta, "aguiar_orochi_noite.json").readText(), "letras em ouro")
        val ext = File("src/main/assets/extensions/org.florisboard.themes/extension.json").readText()
        assertTrue("aguiar_orochi_noite" in ext && "aguiar_orochi_dia" in ext)
    }

    @Test
    fun arquivosDoOrochiSaoLeves() {
        for (nome in listOf("orochi_tecla", "orochi_espaco", "orochi_apagar", "orochi_gongo", "orochi_brasas_loop")) {
            val f = File("src/main/res/raw/$nome.wav")
            assertTrue(f.exists() && f.length() < 160_000, "$nome.wav: existe e é pequeno")
        }
        val fonte = File("src/main/res/font/mincho_teclas.ttf")
        assertTrue(fonte.exists() && fonte.length() < 250_000, "Mincho cortada para as letras das teclas")
        assertTrue(File("src/main/res/drawable-nodpi/escama_orochi.png").exists())
        assertTrue(File("src/main/assets/aguiarsensei/licencas/OFL-ShipporiMincho.txt").exists(), "licença da fonte junto")
    }
}
