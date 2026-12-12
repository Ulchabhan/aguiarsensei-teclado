package br.com.aguiarsensei.palavras

import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MemoriaTest {
    @BeforeTest fun limpar() { Memoria.carregar(emptyList()) }
    @kotlin.test.AfterTest fun limparDepois() { Memoria.carregar(emptyList()) }

    @Test fun contaPalavraEPar() {
        Memoria.aprender("bom", Pares.INICIO)
        Memoria.aprender("dia", "bom")
        Memoria.aprender("dia", "bom")
        assertEquals(2, Memoria.vezes("dia"))
        assertEquals(2, Memoria.vezesPar("bom", "dia"))
        assertEquals(listOf("dia"), Memoria.seguintes("bom", 3))
    }

    @Test fun naoAprendeNumeroNemCoisaEstranha() {
        Memoria.aprender("123", null)
        Memoria.aprender("a", null)
        Memoria.aprender("abc@x", null)
        assertEquals(0, Memoria.total())
    }

    @Test fun nomeProprioGuardaMaiusculaSoNoMeioDaFrase() {
        Memoria.aprender("Aguiar", "professor")
        Memoria.aprender("Aguiar", "professor")
        assertEquals(listOf("Aguiar" to 2), Memoria.comPrefixo("agu", 3))
        // No começo da frase a maiúscula não diz nada.
        Memoria.aprender("Hoje", Pares.INICIO)
        assertEquals("hoje", Memoria.comPrefixo("hoj", 1).first().first)
    }

    @Test fun usouAssimSoComAMesmaFormaEDuasVezes() {
        Memoria.aprender("trampo", null)
        assertFalse(Memoria.usouAssim("trampo")) // uma vez pode ser erro de digitação
        Memoria.aprender("trampo", null)
        assertTrue(Memoria.usouAssim("trampo"))
        // Quem escreve "não" com acento não protege o "nao" sem acento da correção.
        Memoria.aprender("não", null); Memoria.aprender("não", null)
        assertFalse(Memoria.usouAssim("nao"))
    }

    @Test fun gravaELeDeVolta() {
        Memoria.aprender("grana", "sem", 2)
        val linhas = Memoria.linhas()
        Memoria.carregar(emptyList())
        assertEquals(0, Memoria.vezes("grana"))
        Memoria.carregar(linhas)
        assertEquals(2, Memoria.vezes("grana"))
        assertEquals(2, Memoria.vezesPar("sem", "grana"))
    }

    @Test fun passouDoLimiteEsqueceOsPoucoUsados() {
        Memoria.aprender("favorita", null, 50)
        for (i in 0..Memoria.MAX_PALAVRAS) Memoria.aprender("palavra" + ('a' + i % 26) + ('a' + i / 26 % 26) + ('a' + i / 676), null)
        assertTrue(Memoria.total() < Memoria.MAX_PALAVRAS)
        assertTrue(Memoria.vezes("favorita") >= 25)
    }

    @Test fun sugestaoSobeAPalavraDoAluno() {
        val pt = Dicionario(listOf("de", "que", "trabalho", "trabalhar", "trabalhando"))
        Palavras.usar(pt, Dicionario(listOf("the")))
        assertEquals("trabalho", Palavras.sugerir("o trab", 3).first())
        repeat(5) { Memoria.aprender("trabalhando", "tô") }
        assertEquals("trabalhando", Palavras.sugerir("tô trab", 3).first())
        // Palavra fora do dicionário usada 2 vezes aparece.
        Memoria.aprender("trampo", null); Memoria.aprender("trampo", null)
        assertTrue("trampo" in Palavras.sugerir("o tram", 3))
    }

    @Test fun proximaPalavraPeloJeitoDoAluno() {
        val pt = Dicionario(listOf("de", "que", "dia", "noite"))
        Palavras.usar(pt, Dicionario(listOf("the")))
        Memoria.aprender("noite", "boa"); Memoria.aprender("noite", "boa")
        assertEquals("noite", Palavras.sugerir("boa ", 3).first())
    }
}
