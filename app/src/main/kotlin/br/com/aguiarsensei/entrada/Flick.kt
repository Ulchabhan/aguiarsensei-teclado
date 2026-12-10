package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — regras do teclado de kana "flick" (12 teclas, como nos celulares japoneses)
 * e da tecla ゛゜小 (também usada como atalho no modo romaji). Puro, testado em FlickTest.
 *
 * Cada tecla tem 5 kana: tocar = o do centro; deslizar para a esquerda, cima, direita ou baixo
 * escolhe os outros (あ: い ← , う ↑, え →, お ↓). Tocar de novo a mesma tecla logo em seguida
 * passa para o próximo (あ → い → う …), como nos teclados de telefone antigos.
 */

enum class Direcao { CENTRO, ESQUERDA, CIMA, DIREITA, BAIXO }

/** [kanas] na ordem centro, esquerda, cima, direita, baixo ("" = nada naquela direção). */
data class TeclaKana(val kanas: List<String>) {
    val centro get() = kanas[0]
    fun em(d: Direcao): String = kanas[d.ordinal]
    /** Sequência do toque repetido: só as direções que têm kana. */
    val ciclo: List<String> get() = kanas.filter { it.isNotEmpty() }
}

object Flick {
    private fun t(s: String) = TeclaKana(s.map { if (it == '_') "" else it.toString() })

    /** As 12 teclas, linha por linha (a 4ª linha tem ゛゜小 e a pontuação, tratadas à parte). */
    val LINHAS: List<List<TeclaKana>> = listOf(
        listOf(t("あいうえお"), t("かきくけこ"), t("さしすせそ")),
        listOf(t("たちつてと"), t("なにぬねの"), t("はひふへほ")),
        listOf(t("まみむめも"), t("や「ゆ」よ"), t("らりるれろ")),
    )
    val WA = t("わをんー_")
    val PONTUACAO = t("、。？！…")

    /** Direção do deslize: só conta a partir de [limiar] pixels; vence o eixo maior. */
    fun direcao(dx: Float, dy: Float, limiar: Float): Direcao {
        if (dx * dx + dy * dy < limiar * limiar) return Direcao.CENTRO
        return if (kotlin.math.abs(dx) >= kotlin.math.abs(dy)) {
            if (dx < 0) Direcao.ESQUERDA else Direcao.DIREITA
        } else {
            if (dy < 0) Direcao.CIMA else Direcao.BAIXO
        }
    }

    /** Grupos da tecla ゛゜小, em hiragana: tocar passa para o próximo da roda. */
    private val GRUPOS_HIRA: List<String> = buildList {
        for (c in "かきくけこさしすせそたちてと") add("$c${c + 1}") // か→が
        add("つっづ")
        for (c in "はひふへほ") add("$c${c + 1}${c + 2}") // は→ば→ぱ
        for (c in "あいえおやゆよわ") add("$c${c - 1}") // あ→ぁ, や→ゃ
        add("うぅゔ")
    }
    private val GRUPOS: List<String> = GRUPOS_HIRA + GRUPOS_HIRA.map { g -> g.map { it + 0x60 }.joinToString("") }

    /** O próximo da roda ゛゜小 para [c] (つ → っ → づ → つ; は → ば → ぱ; カ → ガ), ou null. */
    fun variante(c: Char): Char? {
        val g = GRUPOS.firstOrNull { c in it } ?: return null
        return g[(g.indexOf(c) + 1) % g.length]
    }
}
