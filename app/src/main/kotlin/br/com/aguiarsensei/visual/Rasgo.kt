package br.com.aguiarsensei.visual

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Estilo "Rasgo no espaço-tempo" (Teclado 0.0.39, passo 5 da identidade): o traço abre um
 * rasgo de borda irregular e, por dentro, aparece um céu roxo com estrelas e nebulosa que
 * desliza devagar. Referência feita no EffectCraft (arte-teclado/rasgo/).
 *
 * Tudo em Canvas comum (funciona em qualquer Android): o céu é uma imagem de [LADO] px gerada
 * uma vez, que se repete sem emenda; o deslizar só muda a matriz da textura. Só anima com as
 * animações normais e enquanto há traço na tela; "menos" e "paradas" deixam o céu parado.
 */
object Rasgo {
    const val LADO = 320
    /** Tempo para o céu andar uma imagem inteira (bem devagar: é decorativo). */
    const val CICLO_MS = 24_000

    val BRILHO = Color(0xFFC4B5FD)
    val BORDA = Color(0xFFDDD6FE)
    private val FUNDO = 0xFF12062A.toInt()
    private val NEBULOSAS = intArrayOf(0xFF4C1D95.toInt(), 0xFF7C3AED.toInt(), 0xFF2E1065.toInt())

    private var shader: Shader? = null
    private var brush: ShaderBrush? = null
    private val matriz = Matrix()

    /** Pinceladas do céu (criadas na primeira vez que o estilo aparece; ~400 KB). */
    fun pincel(desloca: Float): ShaderBrush {
        val s = shader ?: android.graphics.BitmapShader(ceu(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            .also { shader = it; brush = ShaderBrush(it) }
        // Uma imagem inteira nos dois eixos por ciclo: ao voltar a 0 não há salto.
        matriz.setTranslate(desloca * LADO, -desloca * LADO)
        s.setLocalMatrix(matriz)
        return brush!!
    }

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
    internal fun ruido(k: Int): Float {
        var h = k * 0x27d4eb2d
        h = h xor (h ushr 15); h *= 0x2c1b3c6d; h = h xor (h ushr 12)
        return ((h and 0xFFFF) / 32767.5f) - 1f
    }

    /** Céu repetível: fundo escuro, manchas de nebulosa e estrelas, tudo desenhado nas 9 posições vizinhas. */
    internal fun ceu(): Bitmap {
        val bmp = Bitmap.createBitmap(LADO, LADO, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(FUNDO)
        val r = Random(7)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun emVolta(x: Float, y: Float, desenho: (Float, Float) -> Unit) {
            for (dx in -1..1) for (dy in -1..1) desenho(x + dx * LADO, y + dy * LADO)
        }
        repeat(7) { i ->
            val x = r.nextFloat() * LADO; val y = r.nextFloat() * LADO
            val raio = LADO * (0.25f + r.nextFloat() * 0.3f)
            val cor = NEBULOSAS[i % NEBULOSAS.size]
            emVolta(x, y) { cx, cy ->
                p.shader = RadialGradient(cx, cy, raio, (cor and 0x00FFFFFF) or 0x8C000000.toInt(), cor and 0x00FFFFFF, Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, raio, p)
            }
        }
        p.shader = null
        repeat(90) { i ->
            val x = r.nextFloat() * LADO; val y = r.nextFloat() * LADO
            val grande = i % 12 == 0
            val raio = if (grande) 1.8f else 0.6f + r.nextFloat() * 0.8f
            p.color = if (i % 5 == 0) 0xFFDDD6FE.toInt() else 0xFFFFFFFF.toInt()
            p.alpha = 140 + r.nextInt(116)
            emVolta(x, y) { cx, cy -> c.drawCircle(cx, cy, raio, p) }
        }
        return bmp
    }
}

private val SEM_DERIVA: State<Float> = mutableFloatStateOf(0f)

/**
 * Quanto o céu do rasgo já andou (0..1). Ler o valor dentro do Canvas (não na composição):
 * assim só o desenho se refaz a cada quadro.
 */
@Composable
fun derivaRasgo(ativo: Boolean): State<Float> {
    if (!ativo) return SEM_DERIVA
    val t = rememberInfiniteTransition(label = "rasgo")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(Rasgo.CICLO_MS, easing = LinearEasing)), label = "ceu")
}
