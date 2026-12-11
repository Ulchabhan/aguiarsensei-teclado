package br.com.aguiarsensei.visual

import androidx.compose.animation.core.CubicBezierEasing

/**
 * Animações do teclado (Teclado 0.0.34), as mesmas três opções do site (`html[data-motion]`):
 * normais, menos e paradas. As animações são só enfeite: nada depende delas para ser entendido.
 */
enum class Movimento(val rotulo: String, val explicacao: String) {
    NORMAL("Normais", "A tecla afunda ao tocar e o Enviar carimba"),
    MENOS("Menos", "Só a cor muda ao tocar; nada se mexe"),
    PARADO("Paradas", "Nenhuma animação"),
}

/** Tempos das micro-animações, em ms (prancha 01). Regra pura (MovimentoTest). */
object Tempos {
    /** Mesma curva do site: `--ease-out cubic-bezier(0.2, 0.8, 0.2, 1)`. */
    val SUAVE = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** Quanto a tecla afunda (dp) e encolhe quando apertada, no movimento normal. */
    const val AFUNDA_DP = 1.5f
    const val ENCOLHE = 0.03f

    fun descer(m: Movimento) = if (m == Movimento.NORMAL) 90 else 0
    fun subir(m: Movimento) = if (m == Movimento.NORMAL) 140 else 0
    fun carimbo(m: Movimento) = if (m == Movimento.NORMAL) 260 else 0
    fun rastro(m: Movimento) = when (m) {
        Movimento.NORMAL -> 180
        Movimento.MENOS -> 90
        Movimento.PARADO -> 0
    }

    /** Se as animações do Android estão desligadas (escala 0), o teclado também para. */
    fun efetivo(escolha: Movimento, escalaDoSistema: Float): Movimento =
        if (escalaDoSistema == 0f) Movimento.PARADO else escolha
}
