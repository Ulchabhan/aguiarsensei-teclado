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

    @Test fun `por cima da outra só oferece`() {
        val tr = escrever("大")
        assertEquals(Emenda.Veredito.TALVEZ, julgar(tr, 1, "一", "人", "大"))
    }

    @Test fun `contexto não troca 可 bem escrito por 哥 nem o contrário`() {
        assertFalse("哥" in Emenda.permitidos(escrever("可"), listOf("可", "司", "哥"), g))
        assertFalse("可" in Emenda.permitidos(escrever("哥"), listOf("哥", "晉", "可"), g))
        // E o par com a palavra: 大 + 可 continua 可.
        val pos = Emenda.permitidos(escrever("可"), listOf("可", "哥"), g)
        val e = ContextoPalavra.escolher("大", null, emptyList(), pos) { if (it == "大哥") 2 else 0 }
        assertEquals("可", e?.atual)
    }

    @Test fun `várias letras de uma vez ficam com a leitura inteira`() {
        assertEquals(listOf("哥哥"), Emenda.permitidos(escrever("哥"), listOf("哥哥", "哥", "哥可"), g))
    }

    @Test fun `entradas estranhas não quebram`() {
        assertEquals(Emenda.Veredito.NAO, julgar(emptyList(), 0, "", "", "哥"))
        assertEquals(Emenda.Veredito.NAO, julgar(List(6) { listOf(P(1f, 1f)) }, 3, "可", "可", "哥"))
        assertEquals(Emenda.Veredito.NAO, julgar(escrever("哥"), 5, "可", "可", ""))
        assertTrue(Emenda.permitidos(emptyList(), listOf("可", "哥"), g).isNotEmpty())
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
