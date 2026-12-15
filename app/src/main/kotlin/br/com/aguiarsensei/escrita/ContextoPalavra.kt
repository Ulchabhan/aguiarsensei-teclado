package br.com.aguiarsensei.escrita

import android.content.Context

/**
 * O que forma PALAVRA na escrita à mão (Teclado 0.1.2; desde a 0.1.7 é só um empurrão). Diz se um
 * palpite combina com o texto antes do cursor; quem decide é [Forma.escolher], que olha primeiro o
 * que o aluno desenhou. Também corrige o caractere anterior (小 → 少 antes de し), pela mesma regra.
 *
 * Dicionários: japonês = kana-kanji.txt (curso primeiro + JMdict comum); chinês = pinyin.txt
 * (curso HSK + rime). Só palavras de 2 a 5 caracteres. Tudo no aparelho; nada sai dele.
 */
object ContextoPalavra {
    /** Palavras ordenadas, por língua (busca binária para palavra inteira e para começo de palavra). */
    @Volatile private var palavras: Map<Lingua, Array<String>> = emptyMap()

    /** Quantos palpites de cada lado entram na conta (o 1º do ML Kit quase sempre está certo). */
    const val PALPITES = 5

    fun pronto(lingua: Lingua) = palavras[lingua] != null

    @Synchronized
    fun preparar(context: Context, lingua: Lingua) {
        if (palavras[lingua] != null) return
        val lista = ArrayList<String>()
        runCatching {
            when (lingua) {
                Lingua.JA -> context.assets.open("aguiarsensei/kana-kanji.txt").bufferedReader().useLines { linhas ->
                    linhas.filter { it.isNotBlank() && !it.startsWith("#") }.forEach { l ->
                        val tab = l.indexOf('\t')
                        if (tab > 0) l.substring(tab + 1).split(' ').forEach { w -> if (serve(w)) lista += w }
                    }
                }
                Lingua.ZH -> {
                    br.com.aguiarsensei.entrada.Pinyin.preparar(context)
                    br.com.aguiarsensei.entrada.Pinyin.paraCada { _, ws ->
                        // As 4 primeiras de cada leitura bastam (as outras são raras) e poupam memória.
                        ws.take(4).forEach { w -> if (serve(w)) lista += w }
                    }
                }
            }
        }
        usar(lingua, lista)
    }

    /** Também usado nos testes. */
    @Synchronized
    fun usar(lingua: Lingua, lista: Collection<String>) {
        palavras = palavras + (lingua to lista.distinct().sorted().toTypedArray())
    }

    private fun serve(w: String): Boolean {
        val n = w.codePointCount(0, w.length)
        return n in 2..5 && w.codePoints().anyMatch { ehHan(it) }
    }

    private fun ehHan(cp: Int) = Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN

    /** 2 = palavra inteira; 1 = começo de palavra; 0 = nada. */
    fun conhece(lingua: Lingua, s: String): Int {
        val a = palavras[lingua] ?: return 0
        var lo = 0; var hi = a.size
        while (lo < hi) {
            val m = (lo + hi) ushr 1
            if (a[m] < s) lo = m + 1 else hi = m
        }
        if (lo < a.size && a[lo] == s) return 2
        return if (lo < a.size && a[lo].startsWith(s)) 1 else 0
    }

    /** 1 = [c] forma palavra com o fim de [texto]; 0,5 = começo de palavra; 0 = nada (janelas de 2 a 4 caracteres). */
    fun combina(texto: String, c: String, conhece: (String) -> Int): Float {
        val cps = texto.codePoints().toArray()
        var nota = 0f
        for (n in 1..3) { // n caracteres do texto + o atual
            if (cps.size < n) break
            val ini = cps.size - n
            // Janela não atravessa espaço nem pontuação.
            if ((ini until cps.size).any { !Character.isLetter(cps[it]) }) break
            val w = String(cps, ini, n) + c
            when (conhece(w)) {
                2 -> nota = maxOf(nota, 1f)
                1 -> nota = maxOf(nota, 0.5f)
            }
        }
        return nota
    }
}
