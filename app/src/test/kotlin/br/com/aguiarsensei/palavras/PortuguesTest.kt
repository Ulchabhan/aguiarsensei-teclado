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
            l("$a/nao-corrigir-pt.txt").map { it.toInt() }.toSet(), Crase(l("$a/crase-pt.txt").asSequence()),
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

    @Test fun nomes() = confere(
        "moro no brasil" to "moro no Brasil", "eles são bons" to "eles são bons",
        "fui para curitiba" to "fui para Curitiba", "a letícia chegou" to "a Letícia chegou", "moro no paraná" to "moro no Paraná",
    )

    /** 0.1.16: crase com verbo de destino, "às vezes", "à direita". */
    @Test fun crase() = confere(
        "vou a praia amanhã" to "vou à praia amanhã", "fui a farmácia" to "fui à farmácia", "vamos a festa" to "vamos à festa",
        "cheguei a escola cedo" to "cheguei à escola cedo", "as vezes eu esqueço" to "às vezes eu esqueço", "vire a direita" to "vire à direita",
    )

    @Test fun craseNaoEntraOndeNaoCabe() = confere(
        "vou a pé" to "vou a pé", "chegou a hora" to "chegou a hora", "foi a primeira vez" to "foi a primeira vez",
        "começou a chover" to "começou a chover", "dei a ela" to "dei a ela", "vou a uma festa" to "vou a uma festa",
        "ele ama a escola" to "ele ama a escola", "como vai a escola" to "como vai a escola", "vou a casa" to "vou a casa",
        "as meninas saíram" to "as meninas saíram", "comprei as duas" to "comprei as duas", "todas as vezes" to "todas as vezes",
    )

    /** 0.1.16: "eles tem" → "eles têm". */
    @Test fun temPlural() = confere(
        "eles tem dois filhos" to "eles têm dois filhos", "elas não tem tempo" to "elas não têm tempo",
        "vocês vem amanhã" to "vocês vêm amanhã", "o que eles tem" to "o que eles têm", "eles mantem" to "eles mantêm",
        "ele tem" to "ele tem", "para eles tem bolo" to "para eles tem bolo", "ela vem" to "ela vem",
    )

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
