package br.com.aguiarsensei.cosmeticos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import br.com.aguiarsensei.escrita.Ponto
import br.com.aguiarsensei.visual.Rasgo
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Como um traço mágico está sendo desenhado neste quadro.
 * [tempo] em segundos (só para cintilar/respirar), [acabamento] 0..2 (bronze, prata, ouro),
 * [animar] = animações normais; [apagar] 1 → 0 enquanto o traço some e [subida] 0 → 1 (as estrelas sobem).
 */
class Magia(
    val tempo: Float,
    val acabamento: Int,
    val animar: Boolean,
    val apagar: Float = 1f,
    val subida: Float = 0f,
)

/**
 * 🖋 Tanabata 天の川 (Teclado 0.0.44, cosmético do artefato "Tanabata, o festival das estrelas").
 * Escrever vira desenhar uma constelação: um halo de noite, uma nebulosa violeta que respira,
 * o rio de luz azul com o miolo branco afinando nas pontas, estrelas de quatro pontas que cintilam
 * ao longo do traço e, na ponta do dedo, poeira estelar ([PoeiraEstelar]). Quando vira letra,
 * o rio se apaga e as estrelas sobem ao céu. Referência feita no EffectCraft
 * (arte-teclado/rasgo/tanabata.ecproj e tanabata-referencia.png).
 *
 * Prata: mais estrelas e brilho prateado. Ouro: estrelas douradas e miolo morno.
 * "Menos" e "paradas": tudo parado (sem cintilar, sem poeira).
 */
object Tanabata {
    val NOITE = Color(0xFF160F3A)
    val NEBULOSA = Color(0xFF6D4BEF)
    val RIO = Color(0xFF8FD3FF)
    val PRATA = Color(0xFFE6ECF5)
    val OURO = Color(0xFFFFE08A)

    /**
     * Estrelas fixas ao longo do traço: uma a cada [passo] px de comprimento, empurrada para o lado
     * até [desvio] px. Cada estrela = 4 números (x, y, tamanho 0..1, fase 0..2π). Como dependem só
     * da distância ao longo do traço, as do começo não mudam enquanto o aluno escreve. Regra pura.
     */
    fun estrelas(xy: FloatArray, passo: Float, desvio: Float): FloatArray {
        val n = xy.size / 2
        if (n < 2 || passo <= 0f) return FloatArray(0)
        val saida = ArrayList<Float>()
        var falta = passo * 0.5f
        var k = 1
        for (i in 1 until n) {
            var ax = xy[2 * i - 2]; var ay = xy[2 * i - 1]
            val bx = xy[2 * i]; val by = xy[2 * i + 1]
            var seg = hypot(bx - ax, by - ay)
            if (seg == 0f) continue
            val ux = (bx - ax) / seg; val uy = (by - ay) / seg
            while (seg >= falta) {
                ax += ux * falta; ay += uy * falta; seg -= falta
                val r = Rasgo.ruido(k * 7 + 3) * desvio
                saida.add(ax - uy * r); saida.add(ay + ux * r)
                saida.add(0.25f + 0.75f * abs(Rasgo.ruido(k * 13 + 5)))
                saida.add((Rasgo.ruido(k * 31 + 11) + 1f) * PI.toFloat())
                k++
                falta = passo
            }
            falta -= seg
        }
        return saida.toFloatArray()
    }

    /** Comprimento do traço (px). */
    fun comprimento(xy: FloatArray): Float {
        var s = 0f
        var i = 2
        while (i < xy.size) { s += hypot(xy[i] - xy[i - 2], xy[i + 1] - xy[i - 1]); i += 2 }
        return s
    }

    /** Largura relativa do miolo em [s] de [total]: nasce fino, engrossa e afina no fim (como o taper). */
    fun afinar(s: Float, total: Float): Float {
        if (total <= 0f) return 1f
        val ini = (s / (total * 0.18f)).coerceAtMost(1f)
        val fim = ((total - s) / (total * 0.32f)).coerceAtMost(1f)
        return minOf(ini, fim).coerceIn(0.22f, 1f)
    }

    /** Passo entre estrelas (dp) por acabamento: prata e ouro têm mais estrelas. */
    fun passoEstrelasDp(acabamento: Int) = when (acabamento) { 2 -> 22f; 1 -> 28f; else -> 34f }

    // Geometria de traços já terminados (a lista de pontos não muda mais), por identidade.
    private class Geo(val larg: Float, val passo: Float, val xy: FloatArray, val liso: Path, val rasgado: Path, val estrelas: FloatArray, val total: Float)
    private val cache = IdentityHashMap<List<Ponto>, Geo>()

    private fun caminho(xy: FloatArray) = Path().apply {
        moveTo(xy[0], xy[1])
        if (xy.size == 2) lineTo(xy[0] + 0.1f, xy[1])
        var i = 2
        while (i < xy.size) { lineTo(xy[i], xy[i + 1]); i += 2 }
    }

    private fun DrawScope.geo(t: List<Ponto>, b: Float, passo: Float, guardar: Boolean): Geo {
        val g = cache[t]
        if (g != null && g.larg == b && g.passo == passo) return g
        val xy = FloatArray(t.size * 2) { i -> if (i % 2 == 0) t[i / 2].x else t[i / 2].y }
        val novo = Geo(
            b, passo, xy, caminho(xy),
            caminho(Rasgo.rasgar(xy, 4f * density, b * 0.45f)),
            estrelas(xy, passo, b * 1.5f),
            comprimento(xy),
        )
        if (guardar) {
            if (cache.size > 40) cache.clear()
            cache[t] = novo
        }
        return novo
    }

    /**
     * Desenha os traços. [ultimoAberto] = o último traço ainda está sendo escrito (não vai para o
     * cache, porque a lista muda a cada quadro).
     */
    fun DrawScope.desenhar(tracos: List<List<Ponto>>, larg: Float, m: Magia, ultimoAberto: Boolean = false) {
        val validos = tracos.filter { it.isNotEmpty() }
        if (validos.isEmpty()) return
        val b = larg.coerceIn(3f * density, 12f * density)
        val passo = passoEstrelasDp(m.acabamento) * density
        val geos = validos.mapIndexed { i, t -> geo(t, b, passo, guardar = !(ultimoAberto && i == validos.lastIndex)) }
        val cap = StrokeCap.Round
        val join = StrokeJoin.Round
        val a = m.apagar.coerceIn(0f, 1f)
        val brilho = a * a // o rio apaga antes das estrelas
        val t = if (m.animar) m.tempo else 0f

        // 1) halo de noite (três camadas = desfoque barato, funciona em qualquer Android)
        for ((w, al) in listOf(5.4f to 0.10f, 4.1f to 0.16f, 2.9f to 0.26f)) {
            for (g in geos) drawPath(g.liso, NOITE.copy(alpha = al * brilho), style = Stroke(b * w, cap = cap, join = join))
        }
        // 2) nebulosa violeta respirando, de borda irregular
        geos.forEachIndexed { i, g ->
            val resp = 1f + 0.10f * sin(t * 1.7f + i * 1.3f)
            drawPath(g.rasgado, NEBULOSA.copy(alpha = 0.18f * brilho), style = Stroke(b * 2.5f * resp, cap = cap, join = join))
            drawPath(g.liso, NEBULOSA.copy(alpha = 0.22f * brilho), style = Stroke(b * 1.6f, cap = cap, join = join))
        }
        // 3) o rio de luz
        val rio = if (m.acabamento == 1) lerp(RIO, PRATA, 0.35f) else RIO
        for (g in geos) drawPath(g.liso, rio.copy(alpha = 0.3f * brilho), style = Stroke(b * 1.0f, cap = cap, join = join))
        // 4) miolo branco, fino nas pontas
        val miolo = if (m.acabamento == 2) lerp(Color.White, OURO, 0.3f) else Color.White
        for (g in geos) {
            val xy = g.xy
            if (xy.size < 4) { drawCircle(miolo.copy(alpha = a), b * 0.3f, Offset(xy[0], xy[1])); continue }
            var s = 0f
            var i = 2
            while (i < xy.size) {
                val seg = hypot(xy[i] - xy[i - 2], xy[i + 1] - xy[i - 1])
                val w = b * 0.46f * afinar(s + seg / 2, g.total)
                drawLine(miolo.copy(alpha = a), Offset(xy[i - 2], xy[i - 1]), Offset(xy[i], xy[i + 1]), strokeWidth = w, cap = cap)
                s += seg; i += 2
            }
        }
        // 5) estrelas
        val subir = m.subida * density
        val estrelaA = sqrt(a)
        for (g in geos) {
            val e = g.estrelas
            var i = 0
            var k = 0
            while (i < e.size) {
                val tam = e[i + 2]
                val tw = if (m.animar) 0.55f + 0.45f * sin(t * (2f + tam * 3f) + e[i + 3]) else 0.85f
                val cor = when (m.acabamento) {
                    2 -> if (k % 3 == 0) Color.White else OURO
                    1 -> if (k % 2 == 0) Color.White else PRATA
                    else -> if (k % 3 == 0) RIO else Color.White
                }
                val r = (1.3f + tam * 2.6f) * density
                estrela(cor, Offset(e[i], e[i + 1] - subir * (22f + tam * 34f)), r * (1f + 0.25f * m.subida), tw * estrelaA)
                i += 4; k++
            }
        }
    }

    /** Estrela de quatro pontas: brilho redondo, cruz afinando e o centro branco. */
    fun DrawScope.estrela(cor: Color, c: Offset, r: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        drawCircle(cor.copy(alpha = 0.22f * alpha), r * 1.9f, c)
        val w = (r * 0.26f).coerceAtLeast(0.8f)
        drawLine(cor.copy(alpha = alpha), Offset(c.x - r * 2.2f, c.y), Offset(c.x + r * 2.2f, c.y), w, StrokeCap.Round)
        drawLine(cor.copy(alpha = alpha), Offset(c.x, c.y - r * 2.2f), Offset(c.x, c.y + r * 2.2f), w, StrokeCap.Round)
        drawCircle(Color.White.copy(alpha = alpha), r * 0.45f, c)
    }
}

/**
 * Poeira estelar que sai da ponta do dedo enquanto o aluno escreve e sobe quando o traço vira
 * letra. Tamanho fixo ([capacidade]): nada é criado a cada quadro. Sorteio próprio (sempre igual
 * para os testes). Só com as animações normais.
 */
class PoeiraEstelar(val capacidade: Int = 160) {
    private companion object { val VIOLETA = Color(0xFF6B4DF2) }
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val vx = FloatArray(capacidade)
    private val vy = FloatArray(capacidade)
    private val vida = FloatArray(capacidade)
    private val dur = FloatArray(capacidade)
    private val tam = FloatArray(capacidade)
    private var proxima = 0
    private var ultimo = 0L
    private var acumulado = 0f
    private var semente = 12345
    private var px = Float.NaN
    private var py = Float.NaN

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun vivas(): Int = vida.count { it > 0f }

    fun limpar() {
        vida.fill(0f); ultimo = 0L; acumulado = 0f; px = Float.NaN; py = Float.NaN
    }

    fun emitir(ex: Float, ey: Float, evx: Float, evy: Float, duracao: Float, tamanho: Float) {
        val i = proxima
        proxima = (proxima + 1) % capacidade
        x[i] = ex; y[i] = ey; vx[i] = evx; vy[i] = evy; vida[i] = duracao; dur[i] = duracao; tam[i] = tamanho
    }

    /**
     * Avança até [agoraMs]. Com [ponta] (o dedo no quadro), solta ~70 grãos por segundo mais um a
     * cada 5 dp andados. Velocidades em dp/s.
     */
    fun passo(agoraMs: Long, ponta: Offset?, densidade: Float, taxa: Float = 1f) {
        val dt = if (ultimo == 0L) 0f else ((agoraMs - ultimo) / 1000f).coerceIn(0f, 0.05f)
        ultimo = agoraMs
        for (i in 0 until capacidade) {
            if (vida[i] <= 0f) continue
            vida[i] -= dt
            val freio = 1f - 1.2f * dt
            vx[i] *= freio; vy[i] = vy[i] * freio - 18f * densidade * dt // sobe devagar
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
        }
        if (ponta == null) { px = Float.NaN; return }
        val andou = if (px.isNaN()) 0f else hypot(ponta.x - px, ponta.y - py)
        px = ponta.x; py = ponta.y
        acumulado += (dt * 60f + andou / (6f * densidade)) * taxa
        while (acumulado >= 1f) {
            acumulado -= 1f
            val ang = sorteio() * 2f * PI.toFloat()
            val vel = (10f + sorteio() * 38f) * densidade
            emitir(
                ponta.x + (sorteio() - 0.5f) * 6f * densidade, ponta.y + (sorteio() - 0.5f) * 6f * densidade,
                kotlin.math.cos(ang) * vel, sin(ang) * vel - 12f * densidade,
                0.6f + sorteio() * 0.8f, 0.3f + sorteio() * 0.7f,
            )
        }
    }

    /** O traço virou letra: grãos saem de todo o traço e sobem ao céu. */
    fun subirAoCeu(tracos: List<List<Ponto>>, densidade: Float) {
        val passo = 9f * densidade
        for (t in tracos) {
            var falta = 0f
            for (i in 1 until t.size) {
                val seg = hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
                falta -= seg
                if (falta > 0f) continue
                falta = passo
                emitir(
                    t[i].x, t[i].y,
                    (sorteio() - 0.5f) * 30f * densidade, -(40f + sorteio() * 55f) * densidade,
                    0.7f + sorteio() * 0.4f, 0.4f + sorteio() * 0.6f,
                )
            }
        }
    }

    /** [fundoClaro]: no fundo claro as estrelas sobem em violeta, com um halo de noite (aprovado na página de teste). */
    fun desenhar(scope: DrawScope, acabamento: Int, fundoClaro: Boolean = false) = with(scope) {
        val d = density
        for (i in 0 until capacidade) {
            if (vida[i] <= 0f) continue
            val f = (vida[i] / dur[i]).coerceIn(0f, 1f)
            val r = (0.6f + tam[i] * 1.9f) * d * (0.15f + 0.85f * f)
            val base = when {
                acabamento == 2 && i % 3 != 0 -> Tanabata.OURO
                acabamento == 1 && i % 2 == 0 -> Tanabata.PRATA
                i % 4 == 0 -> Tanabata.RIO
                else -> Color.White
            }
            val cor = if (fundoClaro) lerp(VIOLETA, base, 0.45f) else base
            val al = sqrt(f)
            drawCircle(Tanabata.NOITE.copy(alpha = 0.45f * al), r * 2.6f, Offset(x[i], y[i]))
            if (tam[i] > 0.75f) {
                with(Tanabata) { estrela(cor, Offset(x[i], y[i]), r * 0.8f, al) }
            } else {
                drawCircle(cor.copy(alpha = 0.25f * al), r * 2f, Offset(x[i], y[i]))
                drawCircle(cor.copy(alpha = al), r * 0.7f, Offset(x[i], y[i]))
            }
        }
    }
}

/**
 * Relógio dos traços mágicos (ms do quadro). Só corre quando [ativo]; ler o valor DENTRO do Canvas,
 * assim só o desenho se refaz a cada quadro (a composição não).
 */
@Composable
fun relogioMagico(ativo: Boolean): State<Long> {
    val s = remember { mutableLongStateOf(0L) }
    LaunchedEffect(ativo) {
        if (ativo) while (true) withFrameMillis { s.longValue = it }
    }
    return s
}
