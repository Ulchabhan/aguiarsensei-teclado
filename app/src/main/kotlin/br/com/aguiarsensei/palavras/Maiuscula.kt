package br.com.aguiarsensei.palavras

/**
 * Maiúscula automática (Teclado 0.1.15). Lógica pura, testada em `MaiusculaTest`.
 *
 * Antes valia só o que o campo pedia ao teclado (`TextUtils.getCapsMode`): campo sem o pedido
 * nunca ganhava maiúscula, e depois de "ex." ou "pág." a palavra seguinte vinha maiúscula.
 * Agora:
 * - o pedido do campo continua mandando (frase, palavras, tudo);
 * - no português, campo de MENSAGEM (várias linhas, mensagem, assunto) sem pedido ganha a
 *   maiúscula de frase — campo de uma linha sem pedido fica como está, porque pode ser código,
 *   usuário ou convite, em que a maiúscula atrapalha;
 * - começo de frase = começo do campo, linha nova ou depois de . ! ? com espaço; abreviações
 *   que costumam seguir em minúscula ("ex.", "pág.", "cf.") não contam; reticências e dois-pontos
 *   também não (em português a frase costuma continuar em minúscula).
 */
object Maiuscula {

    enum class Pedido { NADA, FRASE, PALAVRAS, TUDO }

    /** Abreviações seguidas, em geral, de minúscula (sem o ponto, em minúsculas). Títulos como
     *  "Sr." e "Dra." ficam de fora de propósito: depois deles vem um nome, com maiúscula. */
    private val ABREVIACOES = setOf(
        "ex", "p.ex", "pág", "págs", "pag", "pg", "cf", "vs", "aprox", "tel", "vol", "cap", "fig", "obs",
    )

    private val ABRE = setOf('(', '[', '{', '"', '“', '‘', '«', '\'', '¿', '¡')
    private val FECHA = setOf(')', ']', '}', '"', '”', '’', '»', '\'')
    private val TRAVESSAO = setOf('—', '–')

    /** O pedido que vale: o do campo; no português, mensagem sem pedido vira frase. */
    fun pedido(doCampo: Pedido, modoPortugues: Boolean, campoDeMensagem: Boolean): Pedido =
        if (doCampo == Pedido.NADA && modoPortugues && campoDeMensagem) Pedido.FRASE else doCampo

    /** A próxima letra digitada depois de [antes] deve sair maiúscula? */
    fun deve(antes: CharSequence, pedido: Pedido): Boolean = when (pedido) {
        Pedido.NADA -> false
        Pedido.TUDO -> true
        Pedido.PALAVRAS -> comecoDePalavra(antes)
        Pedido.FRASE -> comecoDeFrase(antes)
    }

    private fun comecoDePalavra(t: CharSequence): Boolean {
        var i = t.length
        while (i > 0 && t[i - 1] in ABRE) i--
        return i == 0 || t[i - 1].isWhitespace()
    }

    private fun comecoDeFrase(t: CharSequence): Boolean {
        var i = t.length
        // Aspas ou parêntese abrindo logo antes do cursor: olha o que vem antes deles.
        while (i > 0 && t[i - 1] in ABRE) i--
        // Travessão de diálogo ("— Oi") conta como começo se estiver no começo da frase.
        if (i > 0 && t[i - 1].isWhitespace()) {
            var j = i
            while (j > 0 && t[j - 1].isWhitespace() && t[j - 1] != '\n') j--
            if (j > 0 && t[j - 1] in TRAVESSAO) i = j - 1
        } else if (i > 0 && t[i - 1] in TRAVESSAO) {
            i--
        }
        if (i == 0) return true
        // Precisa de espaço (ou linha nova) entre a frase anterior e o cursor.
        if (!t[i - 1].isWhitespace()) return false
        while (i > 0 && t[i - 1].isWhitespace()) {
            if (t[i - 1] == '\n') return true
            i--
        }
        if (i == 0) return true
        while (i > 0 && t[i - 1] in FECHA) i--
        if (i == 0) return false
        return when (t[i - 1]) {
            '!', '?' -> true
            '.' -> !reticencias(t, i - 1) && !abreviacao(t, i - 1)
            else -> false // "…", ":", ",", letra
        }
    }

    /** O ponto em [p] faz parte de "..."? */
    private fun reticencias(t: CharSequence, p: Int): Boolean = p > 0 && t[p - 1] == '.'

    /** A palavra que termina no ponto [p] é uma abreviação da lista? ("p.ex." inclui o ponto do meio.) */
    private fun abreviacao(t: CharSequence, p: Int): Boolean {
        var k = p
        while (k > 0 && (t[k - 1].isLetter() || t[k - 1] == '.' || t[k - 1] == 'ª' || t[k - 1] == 'º')) k--
        val palavra = t.subSequence(k, p).toString().lowercase()
        return palavra in ABREVIACOES
    }
}
