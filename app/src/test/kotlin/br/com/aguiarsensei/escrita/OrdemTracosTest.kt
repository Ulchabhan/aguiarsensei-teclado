package br.com.aguiarsensei.escrita

import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Verificador de ordem: justo com quem escreve certo, firme com erros claros. */
class OrdemTracosTest {
    private val assets = File("src/main/assets/aguiarsensei")
    private val zh = File(assets, "tracos-zh.txt").useLines { OrdemTracos.lerGabaritos(it) }
    private val ja = File(assets, "tracos-ja.txt").useLines { OrdemTracos.lerGabaritos(it) }
    private val aceitas = File(assets, "ordens-aceitas.txt").useLines { OrdemTracos.lerAceitas(it) }

    /** Simula a escrita do aluno: gabarito em pixels, um pouco torto e tremido. */
    private fun escrever(ref: List<List<P>>, seed: Int = 1): List<List<P>> {
        val rnd = Random(seed)
        return ref.map { t -> t.map { P(100 + it.x * 600 + rnd.nextFloat() * 14 - 7, 80 + it.y * 640 + rnd.nextFloat() * 14 - 7) } }
    }

    @Test fun `escrita certa nao recebe dica`() {
        for (c in listOf("这", "我", "很", "公", "么", "幺")) assertEquals(emptyList(), OrdemTracos.verificar(escrever(zh.getValue(c)), zh.getValue(c)), c)
        for (c in listOf("ぬ", "め", "右", "飲", "曜")) assertEquals(emptyList(), OrdemTracos.verificar(escrever(ja.getValue(c)), ja.getValue(c)), c)
    }

    @Test fun `ordem trocada recebe dica de ordem`() {
        val ref = zh.getValue("这")
        val aluno = escrever(ref).let { it.drop(4) + it.take(4) } // 辶 antes de 文
        assertTrue(OrdemTracos.verificar(aluno, ref).any { it is Dica.Ordem })
    }

    @Test fun `traco ao contrario recebe dica de direcao`() {
        val ref = ja.getValue("三")
        val aluno = escrever(ref).mapIndexed { i, t -> if (i == 2) t.reversed() else t }
        assertEquals(listOf<Dica>(Dica.Invertido(3)), OrdemTracos.verificar(aluno, ref))
    }

    @Test fun `traco partido ou emendado nao e julgado`() {
        val ref = zh.getValue("我")
        val partido = escrever(ref).let { t -> t.take(1) + listOf(t[1].take(6), t[1].drop(6)) + t.drop(2) }
        assertEquals(emptyList(), OrdemTracos.verificar(partido, ref))
    }

    @Test fun `variante aceita de 書 passa`() {
        val ref = ja.getValue("書")
        val aluno = escrever(ref).let { t -> t.toMutableList().also { val x = it[4]; it[4] = it[5]; it[5] = x } }
        assertTrue(OrdemTracos.verificar(aluno, ref).any { it is Dica.Ordem }, "sem a variante, é dica")
        assertEquals(emptyList(), OrdemTracos.verificar(aluno, ref, aceitas.getValue("JA:書")))
    }

    /** Regressão nas amostras reais do professor (fora do git; pula se não houver). */
    @Test fun `amostras do professor`() {
        val f = File("../../teclado-dados/amostras-escrita-2026-12-10.jsonl")
        if (!f.exists()) return
        var ok = 0; var dicas = 0
        f.forEachLine { l ->
            val lang = Regex("\"lang\":\"(\\w+)\"").find(l)!!.groupValues[1]
            val alvo = Regex("\"target\":\"([^\"]+)\"").find(l)!!.groupValues[1]
            val g = (if (lang == "zh") zh else ja)[alvo] ?: return@forEachLine
            val tracos = l.substringAfter("\"strokes\":[").split("]],[").map { t ->
                Regex("\\[(-?[\\d.]+),(-?[\\d.]+),\\d+]").findAll(t).map { P(it.groupValues[1].toFloat(), it.groupValues[2].toFloat()) }.toList()
            }
            if (tracos.size != g.size) return@forEachLine
            val alts = aceitas["${lang.uppercase()}:$alvo"] ?: aceitas[alvo] ?: emptyList()
            if (OrdemTracos.verificar(tracos, g, alts).isEmpty()) ok++ else dicas++
        }
        // 5 dicas = erros reais conferidos pelos horários (这 com 辶 primeiro; 2 ぬ e 2 め com o laço primeiro).
        assertEquals(5, dicas, "dicas")
        assertTrue(ok >= 70, "aprovadas: $ok")
    }
}
