package br.com.aguiarsensei.entrada

import android.content.Context

/**
 * Dicionário leitura (hiragana) → palavras com kanji, melhor primeiro
 * (assets/aguiarsensei/kana-kanji.txt; vocabulário do curso antes do JMdict).
 */
object KanaKanji {
    private var leituras: Array<String> = emptyArray() // ordenadas
    private var palavras: Array<List<String>> = emptyArray()

    @Synchronized
    fun preparar(context: Context) {
        if (leituras.isNotEmpty()) return
        runCatching {
            context.assets.open("aguiarsensei/kana-kanji.txt").bufferedReader().useLines { usar(it) }
        }
    }

    /** Lê linhas "leitura<TAB>palavra palavra…" (também usado nos testes). */
    @Synchronized
    fun usar(linhas: Sequence<String>) {
        val itens = linhas.filter { it.isNotBlank() && !it.startsWith("#") }
            .mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1].split(' ') } }
            .sortedBy { it.first }.toList()
        leituras = Array(itens.size) { itens[it].first }
        palavras = Array(itens.size) { itens[it].second }
    }

    private fun inicio(k: String): Int {
        var lo = 0; var hi = leituras.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (leituras[m] < k) lo = m + 1 else hi = m
        }
        return lo
    }

    fun exatas(kana: String): List<String> {
        val i = inicio(kana)
        return if (i < leituras.size && leituras[i] == kana) palavras[i] else emptyList()
    }

    /** Palavras de leituras mais longas que começam com [kana] (as leituras mais curtas primeiro). */
    fun comecandoCom(kana: String, max: Int): List<String> {
        val achadas = mutableListOf<Pair<Int, String>>()
        var i = inicio(kana)
        while (i < leituras.size && leituras[i].startsWith(kana)) {
            if (leituras[i] != kana) achadas += leituras[i].length to palavras[i].first()
            i++
            if (achadas.size > 200) break
        }
        return achadas.sortedBy { it.first }.map { it.second }.take(max)
    }
}
