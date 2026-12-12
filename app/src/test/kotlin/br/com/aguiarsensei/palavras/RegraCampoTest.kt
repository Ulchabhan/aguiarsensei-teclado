package br.com.aguiarsensei.palavras

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegraCampoTest {
    @Test fun appComumQuePedeSemSugestoesAindaMostraABarra() {
        val insta = RegraCampo.ehNavegador("com.instagram.android")
        assertFalse(insta)
        assertTrue(RegraCampo.sugere(insta, semSugestoes = true))
        // ...mas só corrige sozinho se o campo aceitar correção.
        assertEquals("app_sem_sugestoes_so_barra", RegraCampo.motivoSemCorrecao(insta, semSugestoes = true, aceitaCorrecao = false))
        assertNull(RegraCampo.motivoSemCorrecao(insta, semSugestoes = true, aceitaCorrecao = true))
    }

    @Test fun whatsappContinuaCorrigindo() {
        assertNull(RegraCampo.motivoSemCorrecao(RegraCampo.ehNavegador("com.whatsapp"), semSugestoes = false, aceitaCorrecao = false))
    }

    @Test fun respostaDoSiteNoNavegadorFicaSemCorretor() {
        val chrome = RegraCampo.ehNavegador("com.android.chrome")
        assertTrue(chrome)
        // A barra aparece no site (português, japonês, chinês)...
        assertTrue(RegraCampo.sugere(chrome, semSugestoes = true))
        assertTrue(RegraCampo.sugere(chrome, semSugestoes = true, linguaSite = "pt"))
        assertTrue(RegraCampo.sugere(chrome, semSugestoes = true, linguaSite = "ja"))
        // ...menos quando a resposta é em inglês: a ortografia é do aluno.
        assertFalse(RegraCampo.sugere(chrome, semSugestoes = true, linguaSite = "en"))
        // Fora do navegador, inglês não muda nada.
        assertTrue(RegraCampo.sugere(false, semSugestoes = true, linguaSite = "en"))
        // E nunca corrige sozinho no site.
        assertEquals("navegador_sem_autocorrect", RegraCampo.motivoSemCorrecao(chrome, semSugestoes = true, aceitaCorrecao = false))
        assertEquals("navegador_sem_autocorrect", RegraCampo.motivoSemCorrecao(chrome, semSugestoes = false, aceitaCorrecao = false))
        assertNull(RegraCampo.motivoSemCorrecao(chrome, semSugestoes = false, aceitaCorrecao = true))
    }
}
