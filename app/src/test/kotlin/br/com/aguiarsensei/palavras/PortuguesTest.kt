package br.com.aguiarsensei.palavras

import java.io.File
import java.text.Normalizer
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Correção do português pela frase inteira (0.1.13), com as listas que vão no APK. */
class PortuguesTest {
    private fun l(f: String) = File(f).readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    private val a = "src/main/assets/aguiarsensei"

    @BeforeTest fun preparar() {
        Palavras.usar(
            Dicionario(l("$a/palavras-pt.txt")), Dicionario(l("$a/palavras-en.txt")), Pares(l("$a/pares-pt.txt").asSequence()),
            Acentos(l("$a/acentos-pt.txt").asSequence()), Trocas(l("$a/trocas-pt.txt").asSequence()),
            l("$a/nao-corrigir-pt.txt").map { it.toInt() }.toSet(),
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
                Palavras.corrigir(sb.takeLast(50), c)?.let { (d, n) -> sb.setLength(sb.length - d.length); sb.append(n) }
            }
            sb.append(c)
        }
        return sb.toString()
    }

    private fun confere(vararg casos: Pair<String, String>) =
        casos.forEach { (errado, certo) -> assertEquals(certo, digita("$errado ").trim(), errado) }

    @Test fun acentoPelaFrase() = confere(
        "voce esta bem" to "você está bem", "esta casa" to "esta casa", "ela e bonita" to "ela é bonita",
        "pai e mae" to "pai e mãe", "um mes" to "um mês",
    )

    @Test fun errosClassicos() = confere(
        "geito" to "jeito", "asim" to "assim", "chegase" to "chegasse", "aplicatvo" to "aplicativo",
        "sao paulo" to "São Paulo", "segunda feira" to "segunda-feira", "ajuda-lo" to "ajudá-lo", "da-me" to "dá-me",
    )

    @Test fun nomes() = confere("moro no brasil" to "moro no Brasil", "eles são bons" to "eles são bons")

    @Test fun deixaQuietoOQueEstaCerto() = confere(
        "ela é automatizada" to "ela é automatizada", "estou de saco cheio" to "estou de saco cheio",
        "vc ta" to "vc tá", "me dê isso" to "me dê isso", "as más notícias" to "as más notícias",
    )

    @Test fun frasesDeVerdade() {
        val frases = l("src/test/dados-aguiar/frases-pt.txt")
        fun difere(x: String, y: String) = x.split(" ").zip(y.split(" ")).count { it.first != it.second }
        val estragadas = frases.sumOf { difere(it, digita(it)) }
        assertTrue(estragadas <= 8, "palavras certas mexidas: $estragadas")
        fun semAcento(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")
        val faltavam = frases.sumOf { difere(it, semAcento(it)) }
        val ficaram = frases.sumOf { difere(it, digita(semAcento(it))) }
        assertTrue(ficaram < faltavam * 0.18, "acentos que ficaram errados: $ficaram de $faltavam")
    }
}
