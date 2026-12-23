package br.com.aguiarsensei.palavras

/**
 * ⌫ segurado (Teclado 0.1.15): depois de ~1,5 s apagando letra por letra, passa a apagar a
 * palavra inteira de cada vez, como nos teclados comuns. Lógica pura, testada em `ApagarTest`.
 */
object Apagar {
    /** Repetições letra a letra antes de passar a apagar palavras. */
    const val LETRAS_ANTES_DE_PALAVRAS = 20

    /** Tempo entre uma palavra e outra (ms) — mais devagar que as letras, para dar tempo de soltar. */
    const val MS_POR_PALAVRA = 260L

    private fun daPalavra(cp: Int) = Character.isLetterOrDigit(cp) || cp == '-'.code || cp == '\''.code || cp == '’'.code

    /**
     * Quantos caracteres (code points, como o ⌫) apagar para levar a última palavra antes do
     * cursor: os espaços do fim + a palavra ("guarda-chuva", "d'água" contam inteiras). Se antes
     * dos espaços houver pontuação ou emoji, só esse um sinal vai junto. 0 = nada a apagar.
     */
    fun palavra(antes: CharSequence): Int {
        val s = antes.toString()
        var i = s.length
        var n = 0
        while (i > 0) {
            val cp = s.codePointBefore(i)
            if (!Character.isWhitespace(cp)) break
            i -= Character.charCount(cp); n++
        }
        if (i == 0) return n
        val primeiro = s.codePointBefore(i)
        if (!daPalavra(primeiro)) return n + 1
        while (i > 0) {
            val cp = s.codePointBefore(i)
            if (!daPalavra(cp)) break
            i -= Character.charCount(cp); n++
        }
        return n
    }
}
