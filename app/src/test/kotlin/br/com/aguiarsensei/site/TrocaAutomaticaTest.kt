package br.com.aguiarsensei.site

import br.com.aguiarsensei.entrada.Modo
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

class TrocaAutomaticaTest {
    private val agora = 1_800_000_000_000L

    @Test
    fun mapeiaAsLinguas() {
        assertEquals(Modo.PT, TrocaAutomatica.decidir("pt", agora, agora, null, null)?.modo)
        assertEquals(Modo.PT, TrocaAutomatica.decidir("en", agora, agora, null, null)?.modo)
        assertEquals(Modo.JA, TrocaAutomatica.decidir("ja", agora, agora, null, null)?.modo)
        assertEquals(Modo.KANA, TrocaAutomatica.decidir("ja", agora, agora, null, Modo.KANA)?.modo)
        assertEquals(Modo.ZH, TrocaAutomatica.decidir("zh", agora, agora, null, null)?.modo)
        assertNull(TrocaAutomatica.decidir("xx", agora, agora, null, null))
    }

    @Test
    fun naoRepeteOMesmoAviso() {
        val d = TrocaAutomatica.decidir("ja", agora, agora, null, null)!!
        assertNull(TrocaAutomatica.decidir("ja", agora, agora + 1000, d.chave, null))
        // Aviso novo (mesma língua, outro horário) troca de novo.
        assertEquals(Modo.JA, TrocaAutomatica.decidir("ja", agora + 5000, agora + 6000, d.chave, null)?.modo)
    }

    @Test
    fun ignoraAvisoVelhoOuVazio() {
        assertNull(TrocaAutomatica.decidir("ja", agora - TrocaAutomatica.VALIDADE_MS - 1, agora, null, null))
        assertNull(TrocaAutomatica.decidir(null, null, agora, null, null))
        assertNull(TrocaAutomatica.decidir("ja", null, agora, null, null))
    }

    @Test
    fun navegadoresEAviso() {
        assertTrue(TrocaAutomatica.ehNavegador("com.android.chrome"))
        assertTrue(TrocaAutomatica.ehNavegador("org.chromium.webapk.a1b2c3"))
        assertFalse(TrocaAutomatica.ehNavegador("com.whatsapp"))
        assertFalse(TrocaAutomatica.ehNavegador(null))
        assertEquals("Exercício em japonês: teclado あ", TrocaAutomatica.aviso("ja", Modo.JA))
    }

    @Test
    fun perguntaDentroDoIntervaloEsperaEmVezDeSumir() {
        assertEquals(0L, TrocaAutomatica.espera(agora = 10_000, ultima = 0, intervalo = 2_500)) // faz tempo: já
        assertEquals(1_500L, TrocaAutomatica.espera(agora = 1_000, ultima = 0, intervalo = 2_500)) // espera o resto
        assertEquals(2_500L, TrocaAutomatica.espera(agora = 0, ultima = 5_000, intervalo = 2_500)) // relógio voltou: no máximo o intervalo
    }

    @Test
    fun repetirAPerguntaNaoTrocaDeNovo() {
        // A 2ª pergunta (confirmação) devolve o mesmo aviso: não troca outra vez nem desfaz a troca manual.
        val d = TrocaAutomatica.decidir("zh", agora - 1_000, agora, null, null)!!
        assertNull(TrocaAutomatica.decidir("zh", agora - 1_000, agora + 2_500, d.chave, null))
    }

    @Test
    fun exercicioNovoQuandoOCampoEsvazia() {
        // O site apaga a resposta ao passar de exercício (mesmo campo, teclado aberto): só aí pergunta.
        assertTrue(TrocaAutomatica.campoEsvaziou(tinhaTexto = true, vazioAgora = true))
        assertFalse(TrocaAutomatica.campoEsvaziou(tinhaTexto = false, vazioAgora = true)) // já estava vazio
        assertFalse(TrocaAutomatica.campoEsvaziou(tinhaTexto = true, vazioAgora = false)) // ainda digitando
    }
}
