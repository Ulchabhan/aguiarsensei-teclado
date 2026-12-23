package br.com.aguiarsensei.palavras

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Inglês no teclado bilíngue (0.1.17), com as listas que vão no APK. */
class InglesTest {
    private fun l(f: String) = File(f).readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    private val a = "src/main/assets/aguiarsensei"

    @BeforeTest fun preparar() {
        Palavras.usar(
            Dicionario(l("$a/palavras-pt.txt")), Dicionario(l("$a/palavras-en.txt")), Pares(l("$a/pares-pt.txt").asSequence()),
            Acentos(l("$a/acentos-pt.txt").asSequence()), Trocas(l("$a/trocas-pt.txt").asSequence()),
            l("$a/nao-corrigir-pt.txt").map { it.toInt() }.toSet(), Crase(l("$a/crase-pt.txt").asSequence()),
            Pares(l("$a/pares-en.txt").asSequence()), Acentos(l("$a/trocas-en.txt").asSequence()),
        )
    }

    @AfterTest fun limpar() {
        Palavras.usar(Dicionario(l("$a/palavras-pt.txt")), Dicionario(l("$a/palavras-en.txt")), Pares(l("$a/pares-pt.txt").asSequence()))
    }

    /** Digita a frase como no teclado: corrige a cada espaço ou pontuação. */
    private fun digita(frase: String): String {
        val sb = StringBuilder()
        for (c in frase) {
            if (c in " .,!?;:" && sb.isNotEmpty() && sb.last().isLetter()) {
                Palavras.corrigir(sb.takeLast(60), c)?.let { (d, n) -> sb.setLength(sb.length - d.length); sb.append(n) }
            }
            sb.append(c)
        }
        return sb.toString()
    }

    private fun confere(vararg casos: Pair<String, String>) {
        val erradas = casos.map { (f, certo) -> Triple(f, certo, digita("$f ").trimEnd()) }.filter { it.second != it.third }
        assertTrue(erradas.isEmpty(), erradas.joinToString("\n") { "${it.first} → ${it.third} (esperado ${it.second})" })
    }

    @Test fun contracoes() = confere(
        "i dont know" to "I don't know", "im happy" to "I'm happy", "i'm tired" to "I'm tired", "youre right" to "you're right",
        "she doesnt like it" to "she doesn't like it", "thats true" to "that's true", "Dont go" to "Don't go",
    )

    @Test fun pelaFrase() = confere(
        "i think its a good idea" to "I think it's a good idea", "she is taller then me" to "she is taller than me",
        "thank you so much, your welcome" to "thank you so much, you're welcome",
    )

    @Test fun naoMexeNoQueEstaCerto() = confere(
        "the dog wagged its tail" to "the dog wagged its tail", "your car is nice" to "your car is nice",
        "we were happy" to "we were happy", "i feel ill" to "I feel ill", "he speaks well" to "he speaks well",
        "eu não sei" to "eu não sei", "eu fui la" to "eu fui lá",
    )

    @Test fun nomes() = confere(
        "i live in london" to "I live in London", "i study english on monday" to "I study English on Monday",
    )

    @Test fun listaSemPedacos() {
        val en = Dicionario(l("$a/palavras-en.txt"))
        for (w in listOf("don", "dont", "im", "youre")) assertTrue(!en.contem(w), w)
        assertEquals("don't", en.formaDe("don't"))
        assertEquals("I'm", en.formaDe("i'm"))
    }

    @Test fun proximaPalavraEmIngles() {
        val s = Palavras.sugerir("I really want to go to the ")
        assertTrue(s.isNotEmpty(), "sem sugestão")
        val s2 = Palavras.sugerir("I don't ")
        assertTrue(s2.any { it in setOf("know", "think", "want", "have") }, "$s2")
    }
}
