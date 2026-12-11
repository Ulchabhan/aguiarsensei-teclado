package br.com.aguiarsensei.entrada

import android.content.Context

/**
 * Modo chinês: o aluno digita pinyin sem tom ("nihao", "ü" = "v") e escolhe os hanzi na barra.
 * Dicionário assets/aguiarsensei/pinyin.txt (rime-pinyin-simp, Apache 2.0) com peso de frequência.
 * - Pinyin inteiro que é palavra: as palavras dele, a mais frequente primeiro ("shi" → 是 时 事…).
 * - Começo de palavra mais longa: previsões ("xues" → 学生…).
 * - Frase sem palavra inteira ("woxihuan…"): o maior começo que é palavra (我), e o resto
 *   continua em letras para a próxima escolha.
 * - Espaço escolhe o 1º candidato; pontuação vira ，。？！.
 */
object Pinyin {
    private var chaves: Array<String> = emptyArray()
    private var pesos: IntArray = IntArray(0)
    private var palavras: Array<List<String>> = emptyArray()

    @Synchronized
    fun preparar(context: Context) {
        if (chaves.isNotEmpty()) return
        runCatching { context.assets.open("aguiarsensei/pinyin.txt").bufferedReader().useLines { usar(it) } }
    }

    @Synchronized
    fun usar(linhas: Sequence<String>) {
        val itens = linhas.filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { l -> l.split('\t').takeIf { it.size == 3 } }
            .sortedBy { it[0] }.toList()
        chaves = Array(itens.size) { itens[it][0] }
        pesos = IntArray(itens.size) { itens[it][1].toIntOrNull() ?: 0 }
        palavras = Array(itens.size) { itens[it][2].split(' ') }
    }

    /** Percorre o dicionário inteiro (peso da leitura, palavras na ordem dela). Para a associação. */
    @Synchronized
    fun paraCada(f: (peso: Int, palavras: List<String>) -> Unit) {
        for (i in chaves.indices) f(pesos[i], palavras[i])
    }

    private fun inicio(k: String): Int {
        var lo = 0; var hi = chaves.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (chaves[m] < k) lo = m + 1 else hi = m
        }
        return lo
    }

    fun exatas(py: String): List<String> {
        val i = inicio(py)
        return if (i < chaves.size && chaves[i] == py) palavras[i] else emptyList()
    }

    /** Palavras de pinyin mais longo que começa com [py], pelas mais frequentes. */
    fun previstas(py: String, max: Int): List<String> {
        val achadas = mutableListOf<Pair<Int, String>>()
        var i = inicio(py)
        var vistos = 0
        while (i < chaves.size && chaves[i].startsWith(py) && vistos < 3000) {
            if (chaves[i] != py) achadas += pesos[i] to palavras[i].first()
            i++; vistos++
        }
        return achadas.sortedByDescending { it.first }.map { it.second }.take(max)
    }

    /** Maior começo de [py] (mais curto que ele) que é palavra, ou null. */
    fun maiorComeco(py: String): String? {
        for (n in py.length - 1 downTo 1) {
            val p = py.substring(0, n)
            if (exatas(p).isNotEmpty()) return p
        }
        return null
    }

    private fun peso(py: String): Int {
        val i = inicio(py)
        return if (i < chaves.size && chaves[i] == py) pesos[i] else 0
    }

    /**
     * Frase inteira: divide o pinyin na sequência de palavras mais provável (soma dos logaritmos
     * dos pesos; cada palavra a mais custa, então prefere palavras longas). "woxihuanxuexi" → 我喜欢学习.
     * Null se não dá para cobrir tudo ou se é uma palavra só.
     */
    fun frase(py: String): String? {
        val n = py.length
        if (n < 3) return null
        val melhor = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val de = IntArray(n + 1) { -1 }
        melhor[0] = 0.0
        for (i in 0 until n) {
            if (melhor[i] == Double.NEGATIVE_INFINITY) continue
            for (j in i + 1..minOf(n, i + 16)) {
                val w = peso(py.substring(i, j))
                if (w <= 0) continue
                val nota = melhor[i] + Math.log(w.toDouble()) - 18.0
                if (nota > melhor[j]) { melhor[j] = nota; de[j] = i }
            }
        }
        if (de[n] < 0) return null
        val partes = mutableListOf<String>()
        var j = n
        while (j > 0) { val i = de[j]; partes += exatas(py.substring(i, j)).first(); j = i }
        return if (partes.size >= 2) partes.reversed().joinToString("") else null
    }

    // ── Digitação ────────────────────────────────────────────────────────

    private val PONTUACAO = mapOf('.' to "。", ',' to "，", '?' to "？", '!' to "！", ':' to "：", ';' to "；")

    /** Letras latinas minúsculas no fim do texto (o pinyin ainda não escolhido), até 30. */
    fun pendente(antes: CharSequence): String {
        var i = antes.length
        while (i > 0 && antes.length - i < 30 && antes[i - 1] in 'a'..'z') i--
        return antes.substring(i)
    }

    fun sugerir(antes: CharSequence, max: Int = 8): List<String> {
        val py = pendente(antes)
        if (py.isEmpty()) return emptyList()
        val exatas = exatas(py)
        val prev = if (py.length >= 2) previstas(py, 4) else emptyList()
        val comeco = maiorComeco(py)?.let { exatas(it) } ?: emptyList()
        val frase = if (exatas.isEmpty()) frase(py) else null
        val lista = if (exatas.isNotEmpty()) exatas.take(5) + prev + exatas.drop(5)
        else if (prev.isNotEmpty() && comeco.isEmpty()) prev
        else listOfNotNull(frase) + comeco.take(5) + prev
        return lista.distinct().take(max)
    }

    /** O que escrever quando o aluno toca [texto] (ou dá espaço com ele em 1º). */
    fun escolher(antes: CharSequence, texto: String): Troca {
        val py = pendente(antes)
        if (texto in exatas(py) || (py.length >= 2 && texto in previstas(py, 4)) || texto == frase(py)) return Troca(py.length, texto)
        val c = maiorComeco(py)
        if (c != null && texto in exatas(c)) return Troca(py.length, texto + py.substring(c.length))
        return Troca(py.length, texto)
    }

    fun tecla(antes: CharSequence, tecla: String): Troca? {
        if (tecla.length != 1) return null
        val ch = tecla[0]
        // Maiúscula do auto-shift: no pinyin tudo é minúsculo.
        if (ch in 'A'..'Z') return Troca(0, ch.lowercaseChar().toString())
        if (ch == ' ' && pendente(antes).isNotEmpty()) {
            val primeiro = sugerir(antes).firstOrNull() ?: return null
            return escolher(antes, primeiro)
        }
        val p = PONTUACAO[ch] ?: return null
        return Troca(0, p)
    }
}
