package br.com.aguiarsensei.escrita

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Emenda: pausa no meio da letra junta; letras separadas continuam separadas; a forma freia o contexto. */
class EmendaTest {
    private val zh = File("src/main/assets/aguiarsensei/tracos-zh.txt").useLines { OrdemTracos.lerGabaritos(it) }
    private val g = { c: String -> zh[c] }

    private fun julgar(tr: List<List<P>>, n: Int, velho: String, novo: String, junto: String) =
        Emenda.julgar(Emenda.medir(tr, n, velho, novo, junto, g))

    private fun escrever(c: String, x: Float = 100f, y: Float = 100f, lado: Float = 560f, seed: Int = 1): List<List<P>> {
        val rnd = Random(seed)
        return zh.getValue(c).map { t -> t.map { P(x + it.x * lado + rnd.nextFloat() * 16 - 8, y + it.y * lado + rnd.nextFloat() * 16 - 8) } }
    }

    @Test fun `哥 com pausa entre os dois 可 vira 哥`() {
        for (s in 1..10) assertEquals(Emenda.Veredito.SIM, julgar(escrever("哥", seed = s), 5, "可", "可", "哥"))
    }

    @Test fun `pausa no meio de letras de lado a lado junta`() {
        for ((c, n) in listOf("好女子" to 3, "明日月" to 4, "林木木" to 4)) {
            val (junto, a, b) = Emenda.letras(c)
            assertEquals(Emenda.Veredito.SIM, julgar(escrever(junto), n, a, b, junto), junto)
        }
    }

    @Test fun `pausa no meio da segunda letra`() {
        val tr = escrever("你", lado = 430f) + escrever("好", x = 580f, lado = 430f)
        assertEquals(Emenda.Veredito.SIM, julgar(tr, 10, "你女", "子", "你好"))
    }

    @Test fun `duas letras separadas não juntam`() {
        val lado = escrever("可", lado = 430f) + escrever("可", x = 600f, lado = 430f)
        assertEquals(Emenda.Veredito.NAO, julgar(lado, 5, "可", "可", "可可"))
        assertEquals(Emenda.Veredito.NAO, julgar(lado, 5, "可", "可", "哥"))
        val cima = escrever("女") + escrever("子", seed = 2)
        // Uma por cima da outra: no máximo oferece, nunca junta sozinho.
        assertFalse(julgar(cima, 3, "女", "子", "好") == Emenda.Veredito.SIM)
    }

    @Test fun `frase com espaço entre as letras não junta - embaixo nem ao lado`() {
        for ((c, n) in listOf("可可哥" to 5, "木子李" to 4, "日生星" to 4, "田力男" to 5)) for (vao in listOf(0.1f, 0.2f, 0.4f)) for (s in 1..5) {
            val (a, b, junto) = Emenda.letras(c)
            val tr = escrever(a, lado = 420f, seed = s) + escrever(b, y = 100f + 420f * (1 + vao), lado = 420f, seed = s + 9)
            assertFalse(julgar(tr, n, a, b, junto) == Emenda.Veredito.SIM, "$c vão $vao semente $s")
        }
        for ((c, n) in listOf("女子好" to 3, "口十叶" to 3, "又又双" to 2)) for (vao in listOf(0.1f, 0.2f, 0.4f)) for (s in 1..5) {
            val (a, b, junto) = Emenda.letras(c)
            val tr = escrever(a, lado = 420f, seed = s) + escrever(b, x = 100f + 420f * (1 + vao), lado = 420f, seed = s + 9)
            assertFalse(julgar(tr, n, a, b, junto) == Emenda.Veredito.SIM, "$c vão $vao semente $s")
        }
    }

    @Test fun `letra empilhada com pausa continua juntando`() {
        for ((c, n) in listOf("星日生" to 4, "李木子" to 4, "男田力" to 5, "早日十" to 4)) for (s in 1..5) {
            val (junto, a, b) = Emenda.letras(c)
            assertEquals(Emenda.Veredito.SIM, julgar(escrever(junto, seed = s), n, a, b, junto), "$junto semente $s")
        }
    }

    @Test fun `大 com pausa junta, 一 e 人 no mesmo lugar não`() {
        assertEquals(Emenda.Veredito.SIM, julgar(escrever("大"), 1, "一", "人", "大"))
        for (s in 1..10) {
            val tr = escrever("一", seed = s) + escrever("人", seed = s + 50) // mesmo centro
            assertFalse(julgar(tr, 1, "一", "人", "大") == Emenda.Veredito.SIM, "semente $s")
        }
    }

    @Test fun `entradas estranhas não quebram`() {
        assertEquals(Emenda.Veredito.NAO, julgar(emptyList(), 0, "", "", "哥"))
        assertEquals(Emenda.Veredito.NAO, julgar(List(6) { listOf(P(1f, 1f)) }, 3, "可", "可", "哥"))
        assertEquals(Emenda.Veredito.NAO, julgar(escrever("哥"), 5, "可", "可", ""))
    }

    /** Amostras reais do professor (fora do git; pula se não houver): duas letras diferentes uma por cima da outra. */
    @Test fun `amostras do professor - letras separadas raramente juntam`() {
        val f = File("../../teclado-dados/amostras-escrita-2026-12-10.jsonl")
        if (!f.exists()) return
        val am = f.readLines().filter { "\"lang\":\"zh\"" in it }.map { l ->
            Regex("\"target\":\"([^\"]+)\"").find(l)!!.groupValues[1] to l.substringAfter("\"strokes\":[").split("]],[").map { t ->
                Regex("\\[(-?[\\d.]+),(-?[\\d.]+),\\d+]").findAll(t).map { P(it.groupValues[1].toFloat(), it.groupValues[2].toFloat()) }.toList()
            }
        }
        var falsos = 0; var total = 0
        for (i in am.indices) for (c in listOf("哥", "好", "明", "大", "们", "这")) {
            val (a, ta) = am[i]; val (b, tb) = am[(i * 7 + 3) % am.size]
            total++
            if (julgar(ta + tb, ta.size, a, b, c) == Emenda.Veredito.SIM) falsos++
        }
        // Aqui a leitura junta é IMPOSTA (o reconhecedor quase nunca a daria): 7 de 372 (1,9%).
        assertTrue(falsos * 100 <= total * 3, "$falsos de $total")
    }
}
