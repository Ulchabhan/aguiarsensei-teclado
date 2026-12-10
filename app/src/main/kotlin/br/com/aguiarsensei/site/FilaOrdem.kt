package br.com.aguiarsensei.site

/**
 * Fila de caracteres para a página Revisar do site (regra pura, testada em FilaOrdemTest).
 *
 * Só entra um kanji/hanzi (um caractere CJK) que o HistoricoOrdem marcou para revisar
 * (ordem dos traços diferente em 2 das últimas 3 vezes). Kana fica só no celular:
 * a página Revisar do site trabalha com kanji/hanzi.
 * Cada item é "ja:人" ou "zh:人" — nada além do caractere e da língua.
 */
object FilaOrdem {
    const val MAXIMO = 50

    fun ehHan(c: String): Boolean {
        if (c.codePointCount(0, c.length) != 1) return false
        val cp = c.codePointAt(0)
        return cp in 0x3400..0x4DBF || cp in 0x4E00..0x9FFF || cp in 0xF900..0xFAFF
    }

    /** "ja" ou "zh" + caractere → item da fila, ou null se não deve ir para o site. */
    fun item(lingua: String, c: String): String? =
        if ((lingua == "ja" || lingua == "zh") && ehHan(c)) "$lingua:$c" else null

    fun separar(item: String): Pair<String, String>? {
        val i = item.indexOf(':')
        if (i <= 0) return null
        val lg = item.substring(0, i)
        val c = item.substring(i + 1)
        return if (item(lg, c) != null) lg to c else null
    }

    /** Põe no fim (sem repetir); passando do máximo, os mais antigos saem. */
    fun adicionar(fila: List<String>, novo: String): List<String> =
        (fila.filter { it != novo } + novo).takeLast(MAXIMO)
}
