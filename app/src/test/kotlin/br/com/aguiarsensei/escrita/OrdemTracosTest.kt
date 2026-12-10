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

    @Test fun `書 com a vertical cedo e dica que aponta o traço 6`() {
        // KanjiVG e animCJK: a vertical do 聿 é o 6º traço. Fazê-la em 5º é erro (não variante).
        val ref = ja.getValue("書")
        val aluno = escrever(ref).let { t -> t.toMutableList().also { val x = it[4]; it[4] = it[5]; it[5] = x } }
        assertTrue(aceitas["JA:書"] == null && aceitas["書"] == null)
        val ordem = OrdemTracos.verificar(aluno, ref).filterIsInstance<Dica.Ordem>().single()
        assertEquals(listOf(5 to 6, 6 to 5), ordem.fora)
    }

    @Test fun `texto da dica diz qual traço`() {
        val troca = listOf<Dica>(Dica.Ordem(listOf(5 to 6, 6 to 5)))
        assertEquals("書 — Os traços 5 e 6 ficaram trocados.", textoDica("書", troca))
        assertEquals(setOf(5, 6), tracosErrados(troca))
        assertEquals("三 — Traço 3: comece pelo ponto.", textoDica("三", listOf(Dica.Invertido(3))))
        assertEquals("字 — Atenção ao traço 4: você o fez em 2º.", textoDica("字", listOf(Dica.Ordem(listOf(2 to 4)))))
    }

    @Test fun `traço partido no lugar certo passa sem dica`() {
        val ref = ja.getValue("ね")
        val t = escrever(ref)
        val partido = listOf(t[0], t[1].take(4), t[1].drop(4)) // levantou a caneta no meio do 2º
        assertEquals(emptyList(), OrdemTracos.verificar(partido, ref))
    }

    @Test fun `pedaço do 2º traço antes do 1º recebe dica de ordem (ね do professor)`() {
        val ref = ja.getValue("ね")
        val t = escrever(ref)
        // horizontal curta (começo do 2º) ANTES da vertical; depois o resto do 2º.
        val aluno = listOf(t[1].take(4), t[0], t[1].drop(4))
        val ordem = OrdemTracos.verificar(aluno, ref).filterIsInstance<Dica.Ordem>().single()
        assertEquals(listOf(1 to 2, 2 to 1), ordem.fora)
    }

    @Test fun `traços emendados não são julgados`() {
        val ref = ja.getValue("三")
        val t = escrever(ref)
        assertEquals(emptyList(), OrdemTracos.verificar(listOf(t[0] + t[1], t[2]), ref))
    }

    @Test fun `variante aceita silencia a dica`() {
        val alts = OrdemTracos.lerAceitas(sequenceOf("# teste", "JA:十\t2 1")).getValue("JA:十")
        val ref = ja.getValue("十")
        val aluno = escrever(ref).reversed()
        assertTrue(OrdemTracos.verificar(aluno, ref).any { it is Dica.Ordem })
        assertEquals(emptyList(), OrdemTracos.verificar(aluno, ref, alts))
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
            if (tracos.size != g.size && tracos.size != g.size + 1) return@forEachLine
            val alts = aceitas["${lang.uppercase()}:$alvo"] ?: aceitas[alvo] ?: emptyList()
            if (OrdemTracos.verificar(tracos, g, alts).isEmpty()) ok++ else dicas++
        }
        // 8 dicas com a contagem certa: 这 com 辶 primeiro; 2 ぬ e 2 め com o laço primeiro (horários);
        // 3 書 com a vertical do 聿 em 5º (KanjiVG e animCJK põem em 6º).
        // + 17 com um traço a mais: 15 ね/れ/わ com a horizontal curta antes da vertical (KanjiVG e
        // animCJK: vertical em 1º) e 2 飲. 去, 我, ぬ e 話 partidos passam sem dica.
        assertEquals(25, dicas, "dicas")
        assertTrue(ok >= 70, "aprovadas: $ok")
    }
}
