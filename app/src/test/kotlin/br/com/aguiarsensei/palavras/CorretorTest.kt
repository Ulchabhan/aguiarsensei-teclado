package br.com.aguiarsensei.palavras

import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Correção automática e contexto da frase (Teclado 0.0.35), com as listas reais do aplicativo. */
class CorretorTest {
    companion object {
        private fun linhas(nome: String) = File("src/main/assets/aguiarsensei/$nome").readLines()
        private val pt = Dicionario(linhas("palavras-pt.txt").filter { it.isNotBlank() && !it.startsWith("#") })
        private val en = Dicionario(linhas("palavras-en.txt").filter { it.isNotBlank() && !it.startsWith("#") })
        private val pares = Pares(linhas("pares-pt.txt").asSequence())
    }

    @BeforeTest fun preparar() = Palavras.usar(pt, en, pares)

    private fun corrige(antes: String) = Palavras.corrigir(antes)?.second

    private fun candidatas(antes: String): String {
        val (ant, _) = Palavras.contexto(antes)
        return Corretor.candidatos(Palavras.palavraAtual(antes), ant, pt, en, pares, 1.0, 0.25, 4)
            .joinToString { "${it.palavra}:%.1f/%.2f".format(it.custo, it.nota) }
    }

    @Test fun teclaVizinhaCustaMenos() {
        val perto = Corretor.custo("cada", "casa", 2f); val longe = Corretor.custo("cava", "casa", 2f)
        assertTrue(perto < longe, "cada=$perto cava=$longe") // d é vizinha de s
        assertEquals(0.7f, Corretor.custo("qeuro", "quero", 2f), 0.001f) // letras trocadas
        assertEquals(0.5f, Corretor.custo("pasaro", "passaro", 2f), 0.001f) // faltou a dupla
    }

    @Test fun corrigeErrosComuns() {
        val casos = mapOf(
            "Eu qeuro" to "quero",
            "eu nao" to "não",
            "Obrigado, voce" to "você",
            "Muito obrigdo" to "obrigado",
            "Tenho um pasaro" to "pássaro",
            "Vou ao trabalhp" to "trabalho",
            "Ele esta em csaa" to "casa",
            "Qual é o seu nomr" to "nome",
            "Eu gosot" to "gosto",
            "Boa nooite" to "noite",
            "Eu ja" to "já",
            "Até amanah" to "amanhã",
        )
        val erradas = casos.filter { (antes, certo) -> corrige(antes) != certo }
            .map { (antes, certo) -> "$antes → ${corrige(antes)} (esperado $certo) " + candidatas(antes) }
        assertTrue(erradas.isEmpty(), erradas.joinToString("\n"))
    }

    @Test fun naoMexeNoQueEstaCerto() {
        for (antes in listOf(
            "Eu quero", "Minha casa", "Ele esta", "e", "Eu vc", "Olá Luan", "Falei com a ANA", "I love", "hello",
            "Eu fui pra", "kkkk", "Ele mora em Itaquera", "Muito obrigado",
        )) assertNull(corrige(antes), antes)
    }

    @Test fun palavraMantidaNaoECorrigidaDeNovo() {
        assertEquals("quero", corrige("Eu qeuro"))
        Corretor.manter("qeuro")
        assertNull(corrige("Eu qeuro"))
    }

    @Test fun barraMostraCorrecaoEPalavraEntreAspas() {
        val s = Palavras.sugerir("Muito obrigdo")
        assertEquals("obrigado", s[0], s.toString())
        assertEquals("“obrigdo”", s[1], s.toString())
    }

    @Test fun contextoAjudaACompletar() {
        assertEquals("obrigado", Palavras.sugerir("Muito ob").first())
        assertEquals("dia", Palavras.sugerir("Bom d").first())
    }

    @Test fun preveAProximaPalavra() {
        val depoisDeEu = Palavras.sugerir("Eu ")
        assertTrue("não" in depoisDeEu || "tenho" in depoisDeEu, depoisDeEu.toString())
        assertEquals("Eu", Palavras.sugerir("").firstOrNull(), "começo da frase, com maiúscula")
        assertTrue(Palavras.sugerir("I love ").isEmpty(), "frase em inglês: sem previsão do português")
    }

    @Test fun rapidoOSuficiente() {
        val frases = listOf("Eu qeuro", "Muito obrigdo", "Vou ao trabalhp", "Ele esta em csaa", "Tenho um pasaro", "Até amanah")
        Palavras.usar(pt, en, pares)
        // Aquece o JIT de verdade (com 6 rodadas o PC media ~9 ms, ruído; 0.0.42 mediu 0,6 ms aquecido).
        repeat(300) { i -> Palavras.usar(pt, en, pares); Palavras.corrigir(frases[i % frases.size]) }
        val n = 60
        val t0 = System.nanoTime()
        repeat(n) { i -> Palavras.usar(pt, en, pares); Palavras.corrigir(frases[i % frases.size]) } // sem cache
        val ms = (System.nanoTime() - t0) / 1e6 / n
        println("correção: %.2f ms por palavra".format(ms))
        assertTrue(ms < 5.0, "correção levou $ms ms")
    }

    /** Filtro de letras (0.0.42): com d letras diferentes o custo é ≥ 0,6·⌈d/2⌉. */
    @Test fun filtroDeLetras() {
        assertEquals(0, Corretor.letrasDiferentesMax(0f))
        assertEquals(2, Corretor.letrasDiferentesMax(1.0f))
        assertEquals(4, Corretor.letrasDiferentesMax(1.7f))
        assertEquals(6, Corretor.letrasDiferentesMax(2.2f))
        // Nunca descarta uma palavra que estaria dentro do limite.
        val pares = listOf("qeuro" to "quero", "csaa" to "casa", "trabalhp" to "trabalho", "pasaro" to "passaro", "amanah" to "amanha", "obrigdo" to "obrigado")
        for ((a, b) in pares) {
            val lim = Corretor.limite(a.length)
            val dif = Integer.bitCount(Dicionario.mascara(a) xor Dicionario.mascara(b))
            if (Corretor.custo(a, b, lim) <= lim + 0.01f) assertTrue(dif <= Corretor.letrasDiferentesMax(lim), "$a→$b")
        }
    }

    /** Avaliação: 400 palavras comuns com 1 erro de celular aleatório (semente fixa). */
    @Test fun avaliacaoComErrosAleatorios() {
        val rnd = java.util.Random(7)
        fun vizinha(c: Char): Char {
            val viz = ('a'..'z').filter { it != c && Teclas.vizinhas(c, it) }
            return if (viz.isEmpty()) c else viz[rnd.nextInt(viz.size)]
        }
        val palavras = linhas("palavras-pt.txt")
            .filter { it.isNotBlank() && !it.startsWith("#") }.drop(100).take(6000)
            .filter { it.length >= 4 && it.all { c -> c in 'a'..'z' } }
        var certo = 0; var nada = 0; var errado = 0; val exemplosErrados = mutableListOf<String>()
        repeat(400) {
            val w = palavras[rnd.nextInt(palavras.size)]
            val i = 1 + rnd.nextInt(w.length - 1)
            val t = when (rnd.nextInt(4)) {
                0 -> w.substring(0, i) + vizinha(w[i]) + w.substring(i + 1)               // tecla vizinha
                1 -> if (i < w.length - 1) w.substring(0, i) + w[i + 1] + w[i] + w.substring(i + 2) else w.dropLast(1) // troca
                2 -> w.substring(0, i) + w.substring(i + 1)                                 // faltou letra
                else -> w.substring(0, i) + w[i] + w.substring(i)                           // letra dobrada
            }
            if (pt.contem(t) || t == w) return@repeat
            val r = Palavras.corrigir("Eu acho que $t")?.second
            when (r) { null -> nada++; w -> certo++; else -> { errado++; if (exemplosErrados.size < 12) exemplosErrados += "$t→$r ($w)" } }
        }
        val total = certo + nada + errado
        println("avaliação: $total erros; corrigiu certo $certo, deixou $nada, trocou errado $errado")
        println("trocas erradas: $exemplosErrados")
        assertTrue(certo * 100 / total >= 55, "acertos baixos")
        assertTrue(errado * 100 / total <= 12, "trocas erradas demais")
    }
}
