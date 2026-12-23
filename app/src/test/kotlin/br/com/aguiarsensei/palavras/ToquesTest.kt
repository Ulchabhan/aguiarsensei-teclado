package br.com.aguiarsensei.palavras

import java.io.File
import kotlin.math.roundToInt
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Erro de dedo pela posição do toque (0.1.16). */
class ToquesTest {
    companion object {
        private fun linhas(nome: String) = File("src/main/assets/aguiarsensei/$nome").readLines()
        private val pt = Dicionario(linhas("palavras-pt.txt").filter { it.isNotBlank() && !it.startsWith("#") })
        private val en = Dicionario(linhas("palavras-en.txt").filter { it.isNotBlank() && !it.startsWith("#") })
        private val pares = Pares(linhas("pares-pt.txt").asSequence())
        private val LINHAS = listOf("qwertyuiop" to 0f, "asdfghjkl" to 0f, "zxcvbnm" to 1.5f)
    }

    @BeforeTest fun preparar() { Palavras.usar(pt, en, pares); Toques.limpar() }

    /** Tecla que fica debaixo do ponto (x, y) da grade. */
    private fun teclaEm(x: Float, y: Float): Char {
        val (letras, desloc) = LINHAS[y.roundToInt().coerceIn(0, 2)]
        return letras[(x - desloc).roundToInt().coerceIn(0, letras.length - 1)]
    }

    @Test fun guardaSoAPalavraQueConfere() {
        for (c in "casa") Toques.registrar(c, 0.1f, 0f)
        assertEquals(8, Toques.daPalavra("casa")?.size)
        assertNull(Toques.daPalavra("cada"), "letras diferentes: não serve")
        Toques.apagarUltimo()
        assertEquals(6, Toques.daPalavra("cas")?.size)
        Toques.limpar()
        assertNull(Toques.daPalavra("cas"))
    }

    @Test fun beiradaBarateiaATroca() {
        // "cada" com o "d" tocado na beirada esquerda (perto do "s") e no meio do "d".
        val beirada = floatArrayOf(Teclas.x('c'), 2f, Teclas.x('a'), 1f, Teclas.x('d') - 0.45f, 1f, Teclas.x('a'), 1f)
        val meio = floatArrayOf(Teclas.x('c'), 2f, Teclas.x('a'), 1f, Teclas.x('d'), 1f, Teclas.x('a'), 1f)
        val longe = floatArrayOf(Teclas.x('c'), 2f, Teclas.x('a'), 1f, Teclas.x('d') + 0.45f, 1f, Teclas.x('a'), 1f)
        val cb = Corretor.custo("cada", "casa", 2f, beirada)
        val cm = Corretor.custo("cada", "casa", 2f, meio)
        val cl = Corretor.custo("cada", "casa", 2f, longe)
        assertTrue(cb < cm && cm < cl, "beirada=$cb meio=$cm longe=$cl")
        assertEquals(Corretor.custo("cada", "casa", 2f), cm, 0.1f) // no meio, quase como sem toque
    }

    /**
     * Avaliação: o aluno mira o centro de cada tecla e o dedo erra um pouco (desvio de 0,3 tecla);
     * quando cai na tecla vizinha sai uma palavra errada. Compara a correção com e sem o ponto do toque.
     */
    @Test fun avaliacaoComDedoImpreciso() {
        val rnd = java.util.Random(11)
        val palavras = linhas("palavras-pt.txt").filter { it.isNotBlank() && !it.startsWith("#") }.drop(100).take(6000)
            .filter { it.length >= 4 && it.all { c -> c in 'a'..'z' } }
        var total = 0; var certoSem = 0; var certoCom = 0; var erradoSem = 0; var erradoCom = 0
        var tempoCom = 0L; var tempoSem = 0L
        val ganhos = mutableListOf<String>()
        while (total < 400) {
            val w = palavras[rnd.nextInt(palavras.size)]
            val pts = FloatArray(w.length * 2)
            val sb = StringBuilder()
            for ((i, c) in w.withIndex()) {
                val x = Teclas.x(c) + (rnd.nextGaussian() * 0.3).toFloat()
                val y = Teclas.y(c) + (rnd.nextGaussian() * 0.22).toFloat()
                pts[2 * i] = x; pts[2 * i + 1] = y
                sb.append(teclaEm(x, y))
            }
            val t = sb.toString()
            if (t == w || pt.contem(t)) continue
            total++
            Palavras.esquecerCache()
            val t1 = System.nanoTime()
            val sem = Palavras.corrigir("Eu acho que $t")?.second
            tempoSem += System.nanoTime() - t1
            Palavras.esquecerCache()
            val t0 = System.nanoTime()
            val com = Palavras.corrigir("Eu acho que $t", ' ', pts)?.second
            tempoCom += System.nanoTime() - t0
            if (sem == w) certoSem++ else if (sem != null) erradoSem++
            if (com == w) certoCom++ else if (com != null) erradoCom++
            if (com == w && sem != w && ganhos.size < 10) ganhos += "$t→$w (sem toque: ${sem ?: t})"
        }
        println("dedo impreciso: $total palavras; sem toque certo $certoSem errado $erradoSem; com toque certo $certoCom errado $erradoCom; %.2f ms por palavra (sem toque %.2f ms)".format(tempoCom / 1e6 / total, tempoSem / 1e6 / total))
        println("exemplos: $ganhos")
        assertTrue(certoCom >= certoSem + total / 20, "o toque precisa ajudar: $certoSem → $certoCom")
        assertTrue(erradoCom <= erradoSem + total / 50, "sem trocar errado a mais: $erradoSem → $erradoCom")
    }
}
