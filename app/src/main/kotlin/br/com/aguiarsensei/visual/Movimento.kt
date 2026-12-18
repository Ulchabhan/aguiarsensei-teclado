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

    /**
     * Traço da escrita à mão sumindo (Teclado 0.0.41). No automático, o traço esmaece nos
     * últimos 60% da espera (até 700 ms) até [OPACIDADE_ANTES_DE_SUMIR]; depois de escrito, termina
     * de sumir em [sumir] ms. Devolve (quanto esperar antes de começar, quanto dura o esmaecer).
     * Paradas = nada de esmaecer: espera inteira e some na hora, como antes.
     */
    fun esmaecer(m: Movimento, esperaMs: Long): Pair<Long, Long> {
        if (m == Movimento.PARADO || esperaMs <= 0) return esperaMs.coerceAtLeast(0) to 0L
        val dur = minOf((esperaMs * 0.6f).toLong(), 700L)
        return (esperaMs - dur) to dur
    }
    const val OPACIDADE_ANTES_DE_SUMIR = 0.35f
    fun sumir(m: Movimento, jeito: JeitoDeSumir = JeitoDeSumir.ESMAECER) = when (m) {
        // As estrelas precisam de tempo para subir (a poeira vive até ~1,1 s).
        Movimento.NORMAL -> when (jeito) {
            JeitoDeSumir.SUBIR_ESTRELAS -> 1100
            JeitoDeSumir.ONIBI -> 1600 // as bolinhas vivem até 1,6 s
            JeitoDeSumir.TSURUS -> 2100 // até o último tsuru e o selo sumirem
            JeitoDeSumir.CALOR -> 2300 // onda de calor em ~1,5 s; depois as serpentes e o selo terminam
            JeitoDeSumir.RECOLHER -> 1700 // a tinta se recolhe, o taiji gira meia volta e some
            JeitoDeSumir.APONTAR -> 1900 // a colher para no sul e o luopan some
            JeitoDeSumir.SUBIR_LANTERNAS -> 2200 // as lanternas somem lá em cima e o selo desbota
            JeitoDeSumir.SALTAR_PORTAO -> 3200 // onda, salto, e o dragão atravessa o quadro
            JeitoDeSumir.SORRISO -> 3800 // Alice.SAIDA_MAX_MS: o gato termina antes, conforme o ajuste do sorriso
            JeitoDeSumir.ESMAECER -> 320
        }
        Movimento.MENOS -> 160
        Movimento.PARADO -> 0
    }

    /** Se as animações do Android estão desligadas (escala 0), o teclado também para. */
    fun efetivo(escolha: Movimento, escalaDoSistema: Float): Movimento =
        if (escalaDoSistema == 0f) Movimento.PARADO else escolha
}
