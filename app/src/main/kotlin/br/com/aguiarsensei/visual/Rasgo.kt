package br.com.aguiarsensei.visual

import kotlin.math.hypot

/**
 * Bordas irregulares para os traços mágicos. Nasceu no estilo "Rasgo no espaço" (Teclado 0.0.39),
 * que deu lugar ao cosmético Tanabata (0.0.44); ficaram as regras puras, usadas pela nebulosa
 * e pelas estrelas do Tanabata.
 */
object Rasgo {
    /**
     * Borda rasgada: refaz o traço com um ponto a cada [passo] px, cada um empurrado para o lado
     * até [desvio] px por um ruído fixo do número do ponto. Como o ruído depende só da posição
     * ao longo do traço, o começo não muda enquanto o aluno continua escrevendo (sem tremer).
     * Recebe e devolve x,y intercalados. Regra pura (VisualTest).
     */
    fun rasgar(xy: FloatArray, passo: Float, desvio: Float): FloatArray {
        val n = xy.size / 2
        if (n < 2 || passo <= 0f) return xy
        val saida = ArrayList<Float>(n * 2)
        saida.add(xy[0]); saida.add(xy[1])
        var falta = passo
        var k = 1
        for (i in 1 until n) {
            var ax = xy[2 * i - 2]; var ay = xy[2 * i - 1]
            val bx = xy[2 * i]; val by = xy[2 * i + 1]
            var seg = hypot(bx - ax, by - ay)
            if (seg == 0f) continue
            val ux = (bx - ax) / seg; val uy = (by - ay) / seg
            while (seg >= falta) {
                ax += ux * falta; ay += uy * falta; seg -= falta
                val r = ruido(k++) * desvio
                saida.add(ax - uy * r); saida.add(ay + ux * r)
                falta = passo
            }
            falta -= seg
        }
        saida.add(xy[2 * n - 2]); saida.add(xy[2 * n - 1])
        return saida.toFloatArray()
    }

    /** Número entre -1 e 1, sempre o mesmo para o mesmo [k]. */
    fun ruido(k: Int): Float {
        var h = k * 0x27d4eb2d
        h = h xor (h ushr 15); h *= 0x2c1b3c6d; h = h xor (h ushr 12)
        return ((h and 0xFFFF) / 32767.5f) - 1f
    }
}
