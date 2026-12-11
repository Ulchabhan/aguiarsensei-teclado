package br.com.aguiarsensei.palavras

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import java.io.File

class PalavrasTest {
    companion object {
        private fun ler(nome: String) = Dicionario(
            File("src/main/assets/aguiarsensei/$nome").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        )

        init {
            Palavras.usar(ler("palavras-pt.txt"), ler("palavras-en.txt"))
        }
    }

    @Test fun palavraAtual() {
        assertEquals("obri", Palavras.palavraAtual("Muito obri"))
        assertEquals("", Palavras.palavraAtual("Muito obrigado "))
        assertEquals("guarda-chu", Palavras.palavraAtual("um guarda-chu"))
        assertEquals("don't", Palavras.palavraAtual("I don't"))
        assertEquals("ab", Palavras.palavraAtual("(ab"))
    }

    @Test fun completaPelaFrequencia() {
        val s = Palavras.sugerir("Muito obri")
        assertTrue("obrigado" in s || "obrigada" in s, s.toString())
    }

    @Test fun corrigeAcento() {
        assertEquals("não", Palavras.sugerir("eu nao").first())
        assertEquals("você", Palavras.sugerir("e voce").first())
        assertTrue(Palavras.sugerir("a licao").contains("lição"))
    }

    @Test fun mantemMaiuscula() {
        assertTrue(Palavras.sugerir("Obri").all { it.first().isUpperCase() })
        assertTrue(Palavras.sugerir("OBRI").all { it == it.uppercase() })
    }

    @Test fun linguaPeloContexto() {
        // Frase em inglês: "th" vira "the"/"that"/"this".
        val en = Palavras.sugerir("I think th")
        assertTrue(en.first() in setOf("the", "that", "this", "there", "they", "think"), en.toString())
        // Frase em português: "pa" vira "para".
        val pt = Palavras.sugerir("Eu vou pa")
        assertEquals("para", pt.first(), pt.toString())
    }

    @Test fun naoRepeteODigitado() {
        assertTrue(Palavras.sugerir("eu").none { it == "eu" })
        assertTrue(Palavras.sugerir("ok ").isEmpty())
    }

    @Test fun palavraCompletaSoSugereComuns() {
        assertTrue("Tudor" !in Palavras.sugerir("Tudo"), Palavras.sugerir("Tudo").toString())
        assertTrue("bemol" !in Palavras.sugerir("bem"), Palavras.sugerir("bem").toString())
    }

    @Test fun rapido() {
        val t0 = System.nanoTime()
        repeat(1000) { Palavras.sugerir("Eu gostaria de estu") }
        val ms = (System.nanoTime() - t0) / 1e6 / 1000
        assertTrue(ms < 5.0, "$ms ms por sugestão")
    }
}

class DeslizarTest {
    @Test fun listaDoDeslizarTemPortuguesComAcentoEInglesDepois() {
        val ler = { n: String -> Dicionario(java.io.File("src/main/assets/aguiarsensei/$n").readLines().filter { it.isNotBlank() && !it.startsWith("#") }) }
        Palavras.usar(ler("palavras-pt.txt"), ler("palavras-en.txt"))
        val m = Palavras.paraDeslizar()
        assertTrue(m.size in 25000..(Palavras.DESLIZAR_PT + Palavras.DESLIZAR_EN))
        assertTrue("não" in m && "você" in m && "obrigado" in m)
        assertTrue("the" in m)
        assertTrue(m.getValue("não") > m.getValue("the"))
        assertTrue(m.values.all { it in 0.0..1.0 })
    }
}
