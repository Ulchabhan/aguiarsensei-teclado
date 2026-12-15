package br.com.aguiarsensei.escrita

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** O desenho decide; a palavra só desempata. */
class FormaTest {
    private val zh = File("src/main/assets/aguiarsensei/tracos-zh.txt").useLines { OrdemTracos.lerGabaritos(it) }
    private val ja = File("src/main/assets/aguiarsensei/tracos-ja.txt").useLines { OrdemTracos.lerGabaritos(it) }

    private fun escrever(c: String, seed: Int, de: Map<String, List<List<P>>> = zh): List<List<P>> {
        val rnd = Random(seed)
        return de.getValue(c).map { t ->
            val dx = rnd.nextFloat() * 30 - 15; val dy = rnd.nextFloat() * 30 - 15
            t.map { P(100 + it.x * 560 + dx + rnd.nextFloat() * 10 - 5, 100 + it.y * 560 + dy + rnd.nextFloat() * 10 - 5) }
        }
    }

    @Test fun `palavra sozinha não troca letra bem escrita`() {
        for ((certa, outra) in listOf("们" to "行", "司" to "同", "同" to "司", "去" to "走", "走" to "去", "可" to "哥", "哥" to "可", "云" to "去", "们" to "门")) {
            for (s in 1..10) assertEquals(certa, Forma.escolher(escrever(certa, s), listOf(certa, outra), { if (it == outra) 1f else 0f }) { zh[it] }, "$certa × $outra")
        }
    }

    @Test fun `desenho corrige o 1º palpite errado`() {
        for ((certa, errada) in listOf("们" to "行", "司" to "同", "同" to "司", "去" to "走", "走" to "去", "可" to "哥", "哥" to "可")) {
            for (s in 1..10) assertEquals(certa, Forma.escolher(escrever(certa, s), listOf(errada, certa), { 0f }) { zh[it] }, "$errada → $certa")
        }
    }

    @Test fun `少 lido como 小 volta a ser 少 antes de し`() {
        for (s in 1..10) assertEquals("少", Forma.escolher(escrever("少", s, ja), listOf("小", "少"), { if (it == "少") 1f else 0f }) { ja[it] })
    }

    @Test fun `várias letras e letra sem gabarito ficam como o reconhecedor leu`() {
        assertEquals("哥哥", Forma.escolher(escrever("哥", 1), listOf("哥哥", "哥"), { 1f }) { zh[it] })
        assertEquals("x", Forma.escolher(escrever("哥", 1), listOf("x", "哥"), { 0f }) { zh[it] })
        assertEquals(null, Forma.escolher(emptyList(), emptyList(), { 0f }) { zh[it] })
        assertEquals("哥", Forma.escolher(emptyList(), listOf("哥"), { 0f }) { zh[it] })
    }
}
