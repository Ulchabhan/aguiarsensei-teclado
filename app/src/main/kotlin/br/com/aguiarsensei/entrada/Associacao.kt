package br.com.aguiarsensei.entrada

import android.content.Context

/**
 * Associação (联想) da escrita à mão em chinês (Teclado 0.0.49): depois de escrever 学, a faixa
 * sugere 学生, 学习, 学校…; tocar escreve só o que falta (生) e já sugere a próxima. Usa o
 * dicionário do pinyin (rime + vocabulário do curso na frente). Palavras feitas só de
 * caracteres do curso (caracteres-zh.txt) vêm antes das outras; dentro disso, as mais comuns.
 * O índice ("primeiro caractere → até [POR_CARACTERE] palavras") é montado uma vez, em segundo plano.
 */
object Associacao {
    const val POR_CARACTERE = 24
    @Volatile private var indice: Map<Int, List<String>> = emptyMap()

    @Synchronized
    fun preparar(context: Context) {
        if (indice.isNotEmpty()) return
        Pinyin.preparar(context)
        val conhecidos = runCatching {
            context.assets.open("aguiarsensei/caracteres-zh.txt").bufferedReader().readText()
        }.getOrDefault("")
        montar(conhecidos) { f -> Pinyin.paraCada(f) }
    }

    /** Monta o índice a partir de cada leitura (peso, palavras em ordem). Puro (AssociacaoTest). */
    @Synchronized
    fun montar(conhecidos: String, percorrer: ((Int, List<String>) -> Unit) -> Unit) {
        val curso = conhecidos.codePoints().toArray().toHashSet()
        val melhores = HashMap<Int, MutableList<Pair<Double, String>>>()
        percorrer { peso, palavras ->
            palavras.forEachIndexed { pos, w ->
                val cps = w.codePoints().toArray()
                if (cps.size < 2 || cps.size > 4 || !cps.all { ehHan(it) }) return@forEachIndexed
                val doCurso = cps.all { it in curso }
                val nota = (if (doCurso) 1e9 else 0.0) + peso.toDouble() / (1 + pos)
                melhores.getOrPut(cps[0]) { ArrayList() } += nota to w
            }
        }
        indice = melhores.mapValues { (_, l) -> l.sortedByDescending { it.first }.map { it.second }.distinct().take(POR_CARACTERE) }
    }

    fun pronto() = indice.isNotEmpty()

    private fun ehHan(cp: Int) = Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN

    /** Os ideogramas no fim do texto (até 4), ou vazio se ele não termina em ideograma. */
    fun finalHan(antes: CharSequence): String {
        val cps = antes.toString().codePoints().toArray()
        var i = cps.size
        while (i > 0 && cps.size - i < 4 && ehHan(cps[i - 1])) i--
        return String(cps, i, cps.size - i)
    }

    /**
     * Palavras que continuam o fim do texto: primeiro as que começam com os 2 últimos caracteres
     * (学生 → 学生们), depois as que começam com o último (生 → 生活). Puro.
     */
    fun sugerir(antes: CharSequence, max: Int = 8): List<String> {
        val fim = finalHan(antes)
        if (fim.isEmpty()) return emptyList()
        val cps = fim.codePoints().toArray()
        val saida = LinkedHashSet<String>()
        if (cps.size >= 2) {
            val dois = String(cps, cps.size - 2, 2)
            indice[cps[cps.size - 2]].orEmpty().filter { it.startsWith(dois) && it.length > dois.length }.forEach { saida += it }
        }
        val um = String(cps, cps.size - 1, 1)
        indice[cps.last()].orEmpty().forEach { if (it != um) saida += it }
        return saida.take(max)
    }

    /** O que escrever ao tocar [palavra]: só o que falta depois do fim do texto. Puro. */
    fun resto(antes: CharSequence, palavra: String): String {
        val fim = finalHan(antes)
        for (n in minOf(fim.length, palavra.length) downTo 1) {
            if (palavra.startsWith(fim.takeLast(n))) return palavra.drop(n)
        }
        return palavra
    }
}
