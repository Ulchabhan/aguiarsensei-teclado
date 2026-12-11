package br.com.aguiarsensei.deslizar

import br.com.aguiarsensei.palavras.Dicionario
import br.com.aguiarsensei.palavras.Palavras
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeslizarTest {
    companion object {
        const val L = 100f // largura de tecla (px)
        val teclas: Map<Char, Pair<Float, Float>> = buildMap {
            listOf("qwertyuiop" to 0f, "asdfghjkl" to 0.5f, "zxcvbnm" to 1.5f).forEachIndexed { linha, (letras, recuo) ->
                letras.forEachIndexed { i, c -> put(c, (recuo + i + 0.5f) * L to (linha + 0.5f) * 1.4f * L) }
            }
        }
        private fun ler(n: String) = Dicionario(File("src/main/assets/aguiarsensei/$n").readLines().filter { it.isNotBlank() && !it.startsWith("#") })
        val motor: Deslizar by lazy {
            Palavras.usar(ler("palavras-pt.txt"), ler("palavras-en.txt"))
            Deslizar(teclas, L, Palavras.paraDeslizar())
        }

        /** Gesto de uma pessoa: passa perto do centro das teclas, com tremor, cantos arredondados. */
        fun gesto(palavra: String, rnd: Random, tremor: Float = 0.25f): List<Pair<Float, Float>> {
            val base = Deslizar.letrasBase(palavra)!!.map { teclas.getValue(it) }
            val pts = ArrayList<Pair<Float, Float>>()
            for (i in base.indices) {
                val (x, y) = base[i]
                val alvo = (x + (rnd.nextFloat() - 0.5f) * 2 * tremor * L) to (y + (rnd.nextFloat() - 0.5f) * 2 * tremor * L)
                if (pts.isEmpty()) { pts += alvo; continue }
                val (px, py) = pts.last()
                for (k in 1..8) { val t = k / 8f; pts += (px + t * (alvo.first - px)) to (py + t * (alvo.second - py)) }
            }
            return pts
        }
    }

    @Test fun palavrasComunsDoAluno() {
        val rnd = Random(7)
        val palavras = listOf("obrigado", "você", "não", "casa", "bom", "dia", "professor", "japonês", "escola", "água",
            "comer", "beber", "livro", "amigo", "trabalho", "hoje", "amanhã", "família", "the", "hello")
        var acertos = 0
        val erradas = mutableListOf<String>()
        for (w in palavras) {
            val s = motor.sugerir(gesto(w, rnd))
            if (s.firstOrNull() == w) acertos++ else erradas += "$w→${s.take(3)}"
        }
        println("Deslizar: $acertos/${palavras.size} em 1º. Erradas: $erradas")
        assertTrue(acertos >= 16, "acertos $acertos: $erradas")
    }

    @Test fun acentoVemDaLista() {
        assertEquals("não", motor.sugerir(gesto("nao", Random(1), tremor = 0.1f)).first())
    }

    @Test fun toqueNaoEhDeslizar() {
        assertTrue(motor.sugerir(listOf(teclas.getValue('a'), teclas.getValue('a').let { it.first + 20 to it.second })).isEmpty())
    }

    @Test fun rapido() {
        val rnd = Random(3)
        motor.sugerir(gesto("obrigado", rnd)) // aquece
        val gestos = listOf("trabalho", "professor", "família", "comer", "escola").map { gesto(it, rnd) }
        val t0 = System.nanoTime()
        repeat(4) { gestos.forEach { motor.sugerir(it) } }
        val ms = (System.nanoTime() - t0) / 1e6 / 20
        println("Deslizar: %.1f ms por gesto; %d palavras".format(ms, motor.totalPalavras))
        assertTrue(ms < 40, "lento: $ms ms")
    }
}
