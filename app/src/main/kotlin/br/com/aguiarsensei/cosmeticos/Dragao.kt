package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import dev.patrickgold.florisboard.R
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 👑 Portão do Dragão 龙门 (Aguiarsensei_teclado 0.1.11, cosmético do artefato "A carpa que salta o
 * Portão do Dragão", degrau teclado inteiro). O traço é água de jade correndo dentro de um filete de
 * ouro (tinta escura no tema claro): correnteza, cáusticas, espuma na borda e brilhos de metal. Ao
 * virar letra a água escoa, uma onda se ergue, a carpa salta da crista até o vão do portão, um clarão
 * de ouro acende e a carpa vira o dragão, que serpenteia pelo quadro e sai; o selo 龍 carimba ao lado
 * da letra. Sons: água em laço que segue o dedo, salto, sino do portão e carimbo.
 * Aprovado na página de teste (artefato "Portão do Dragão 龙门", versão épica, fundo B · Carpas).
 *
 * Arte (desenho vetorial em código, `../arte-teclado/dragao` → WebP): `res/drawable-nodpi/dragao_*.webp`.
 * Caminho (Android 13+): máscara nítida (R = corpo, B = posição ao longo do traço) → soma do R
 * desfocado com o B nítido → shader AGSL. Sem shader (ou nas amostras), [desenharSimples].
 */
object Dragao {
    const val GANHO = 1.9f
    const val SIGMA_DP = 5f
    /** Duração da saída com animações normais (o dragão sai do quadro e o selo desbota). */
    const val SAIDA_MS = 3200
    /** Momentos da saída (fração): salto da carpa, sino no clarão, selo. */
    const val K_SALTO = 0.14f
    const val K_SINO = 0.5f
    const val K_SELO = 0.6f

    private val JADE = Color(0xFF3FA79A)
    private val JADE_FUNDO = Color(0xFF0B4650)
    private val JADE_CLARO = Color(0xFFA8E8DA)
    private val TINTA = Color(0xFF1A0F08)
    val SELO = Color(0xFFA8180F)

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarDragao", "shader ok") }
            .onFailure { android.util.Log.e("AguiarDragao", "shader falhou: " + it.message) }
            .isSuccess
    }

    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    fun suave(k: Float): Float {
        val x = k.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    /** Fração 0..1 de [k] entre [a] e [b]. Puro. */
    fun fase(k: Float, a: Float, b: Float) = ((k - a) / (b - a)).coerceIn(0f, 1f)

    /** "Passa e volta" (0 → 1 com 1,1 no meio). Puro. */
    fun saiVolta(k: Float): Float {
        val x = k.coerceIn(0f, 1f) - 1f
        return 1f + 2.5f * x * x * x + 1.5f * x * x
    }

    /** Quanto da água ainda fica na saída: escoa nos primeiros 28%. Puro. */
    fun fica(k: Float) = 1f - suave(k / 0.28f)

    /** Quanto a onda está de pé: sobe entre 5% e 25% e afunda entre 55% e 78%. Puro. */
    fun onda(k: Float) = suave(fase(k, 0.05f, 0.25f)) * (1f - suave(fase(k, 0.55f, 0.78f)))

    /** Tamanho do selo 龍 em dp: entre 36 e 58. Puro. */
    fun tamanhoSeloDp(baseDp: Float) = (baseDp * 5.6f).coerceIn(36f, 58f)

    /** Período da correnteza ao longo do traço (o B da máscara), em dp. Puro. */
    fun periodoDp(baseDp: Float) = 60f * escala(baseDp)

    /**
     * Onde fica cada peça da saída num quadro de [w]×[h] px, com a letra centrada em [cx] e o ajuste
     * de tamanho [tam]. Tudo em px. Puro (DragaoTest).
     */
    data class Geo(
        val w: Float, val h: Float, val sg: Float, val hg: Float, val gx0: Float, val gy0: Float, val gx: Float, val gy: Float,
        val wo: Float, val ho: Float, val ox: Float, val oy: Float, val cristaX: Float, val cristaY: Float, val hw: Float,
    )

    fun geometria(w: Float, h: Float, cx: Float, d: Float, tam: Float): Geo {
        val m = minOf(w, h)
        val sg = (m * 0.62f).coerceIn(150f * d, 300f * d) * tam
        val hg = sg * 376f / 392f
        val gx0 = (cx - sg / 2f).coerceIn(4f * d, maxOf(4f * d, w - sg - 4f * d))
        val gy0 = (h * 0.04f).coerceIn(4f * d, maxOf(4f * d, h - hg))
        val gx = gx0 + sg * 186f / 392f
        val gy = gy0 + hg * 254f / 376f
        val wo = minOf((w * 0.78f).coerceIn(220f * d, 460f * d), h * 0.55f * 420f / 260f) * tam
        val ho = wo * 260f / 420f
        val ox = (cx - wo * 0.62f).coerceIn(-wo * 0.25f, maxOf(-wo * 0.25f, w - wo * 0.75f))
        val oy = h - ho * 0.92f
        val hw = (m * 0.5f).coerceIn(130f * d, 250f * d) * tam
        return Geo(w, h, sg, hg, gx0, gy0, gx, gy, wo, ho, ox, oy, ox + wo * 0.66f, oy + ho * 0.2f, hw)
    }

    // ---- arte -------------------------------------------------------------------------------
    class Arte(
        val cabeca: Bitmap, val carpa: Bitmap, val portao: Bitmap, val onda: Bitmap,
        val corpo: Bitmap, val crista: Bitmap, val pata: Bitmap, val cauda: Bitmap,
    )
    @Volatile var arte: Arte? = null; private set

    fun preparar(ctx: Context) {
        if (arte != null) return
        val r = ctx.resources
        // HARDWARE: a imagem já nasce na memória de vídeo (sem envio no meio da animação, sem cópia na RAM).
        val op = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE; inScaled = false }
        fun b(id: Int) = BitmapFactory.decodeResource(r, id, op)
        arte = runCatching {
            Arte(b(R.drawable.dragao_cabeca), b(R.drawable.dragao_carpa), b(R.drawable.dragao_portao), b(R.drawable.dragao_onda),
                b(R.drawable.dragao_corpo), b(R.drawable.dragao_crista), b(R.drawable.dragao_pata), b(R.drawable.dragao_cauda))
        }.onFailure { android.util.Log.e("AguiarDragao", "arte não carregou", it) }.getOrNull()
    }

    // ---- traço ------------------------------------------------------------------------------
    private fun comprimento(t: List<Ponto>): Float {
        var s = 0f
        for (i in 1 until t.size) s += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
        return s
    }

    private fun afina(s: Float, total: Float) = minOf(1f, (s / total) / 0.05f, (1f - s / total) / 0.10f).coerceAtLeast(0.5f)

    /** A máscara do shader: corpo (R) e a posição ao longo do traço, em ciclos (B). [k] < 1 escoa a água. */
    fun DrawScope.mascara(ts: List<List<Ponto>>, base: Float, k: Float) {
        if (k <= 0.01f) return
        val rep = periodoDp(base / density) * density
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) { drawCircle(Color(k, 0f, 0f), base * 0.95f, Offset(t[0].x, t[0].y)); continue }
            val total = comprimento(t).coerceAtLeast(1f)
            var s = 0f
            for (i in 1 until t.size) {
                val a = t[i - 1]; val b = t[i]
                val seg = hypot(b.x - a.x, b.y - a.y)
                val u = ((s + seg / 2f) / rep) % 1f
                drawLine(Color(k, 0f, u), Offset(a.x, a.y), Offset(b.x, b.y), base * 1.9f * afina(s, total), StrokeCap.Round)
                s += seg
            }
        }
    }

    /**
     * Sem shader (Android 12 ou menos, amostras do ✎ Estilo e dos Ajustes): filete de metal (tinta no
     * claro), água funda de jade e um fio claro no meio. [apagar] 1 → 0 ao sumir.
     */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, apagar: Float, acab: Int, escuro: Boolean) {
        if (apagar <= 0.01f) return
        val fio = if (escuro) Bussola.metal(acab) else TINTA
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                val o = Offset(t[0].x, t[0].y)
                drawCircle(fio.copy(alpha = apagar), base * 0.95f, o)
                drawCircle(JADE.copy(alpha = apagar), base * 0.75f, o)
                continue
            }
            val total = comprimento(t).coerceAtLeast(1f)
            for (camada in 0..3) {
                val (cor, w) = when (camada) {
                    0 -> fio to base * 1.9f
                    1 -> JADE_FUNDO to base * 1.55f
                    2 -> JADE to base * 1.15f
                    else -> JADE_CLARO.copy(alpha = 0.55f) to base * 0.38f
                }
                var s = 0f
                for (i in 1 until t.size) {
                    val a = t[i - 1]; val b = t[i]
                    drawLine(cor.copy(alpha = cor.alpha * apagar), Offset(a.x, a.y), Offset(b.x, b.y), w * afina(s, total), StrokeCap.Round)
                    s += hypot(b.x - a.x, b.y - a.y)
                }
            }
        }
    }

    // AGSL: a mesma conta da página de teste, sem o fundo de laca (o fundo é o do quadro). Entrada:
    // R = corpo desfocado e B = posição ao longo do traço, nítido. Saída pré-multiplicada; no escuro o
    // halo de jade vai com alfa 0, isto é, soma luz ao fundo.
    private const val AGSL = """
uniform shader mask;
uniform float tt;
uniform float dpr;
uniform float larg;
uniform float ganho;
uniform float escuro;
uniform float kCor;
uniform float kEsp;
uniform float kBri;
uniform float anima;
uniform half3 metal;
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<4;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
half4 main(float2 fp){
 float esc=clamp(larg/6.,.6,2.2);
 half4 m=mask.eval(fp);
 float a=clamp(m.r*ganho,0.,1.3);
 if(a<.04){return half4(0.);}
 float t=tt*anima;
 float2 q=fp/dpr;
 float3 mt=float3(metal);
 float corpo=smoothstep(.47,.53,a);
 float filete=clamp((smoothstep(.34,.40,a)-corpo)*1.15,0.,1.);
 float halo=smoothstep(.05,.34,a)*(1.-smoothstep(.34,.40,a));
 float3 c=float3(0.);float al=0.;
 if(escuro>.5){c=float3(.10,.50,.44)*halo*halo*.35;}else{al=.12*halo;}
 float3 fio=escuro>.5?mt*float3(.95,.9,.8)*(.75+.25*sin(q.y*.15-q.x*.07)):float3(.10,.06,.03);
 c=c*(1.-filete)+fio*filete;al=al*(1.-filete)+filete;
 if(corpo>0.){
  float fundo=smoothstep(.53,1.1,a);
  float3 raso=escuro>.5?float3(.30,.80,.74):float3(.20,.62,.60);
  float3 prof=escuro>.5?float3(.03,.20,.30):float3(.02,.22,.30);
  float3 col=mix(raso,prof,fundo);
  float fase=6.2832*m.b*2.;
  float rip=.5+.5*sin(fase-t*3.2+fbm(q/(5.*esc))*3.);
  float risco=smoothstep(.62,1.,rip)*(.55+.45*sin(a*16.+fbm(q/(3.*esc))*4.));
  float cau=1.-abs(vn(q/(4.5*esc)+float2(t*.45,-t*.3))*2.-1.);cau=cau*cau*cau*cau;
  col+=float3(.75,1.,.95)*(risco*.30+cau*.22)*kCor;
  float borda=1.-smoothstep(.50,.66,a);
  float esp=borda*smoothstep(.40,.72,fbm(q/(2.4*esc)+float2(t*.8,0.)))*kEsp;
  col=mix(col,float3(.96,1.,.98),clamp(esp*1.2,0.,.9));
  float2 cel=floor(q/(3.2*esc)+float2(t*.6,0.));float hh=h1(cel);
  float brilho=step(.988,hh)*(.55+.45*sin(t*5.+hh*60.))*kBri*(1.-borda);
  col=mix(col,mt*1.15,clamp(brilho,0.,1.));
  col=clamp(col,0.,1.);
  c=c*(1.-corpo)+col*corpo;al=al*(1.-corpo)+corpo;
 }
 return half4(half3(c),half(al));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)
        private fun matriz(vararg m: Float) = ColorMatrixColorFilter(ColorMatrix(m))
        private val soR = matriz(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        private val soB = matriz(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        fun efeito(densidade: Float, baseDp: Float, tempo: Float, acab: Int, escuro: Boolean, animar: Boolean): RenderEffect {
            val sigma = SIGMA_DP * escala(baseDp)
            val raio = ((sigma * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val luz = RenderEffect.createColorFilterEffect(soR, RenderEffect.createBlurEffect(raio, raio, Shader.TileMode.DECAL))
            val nitido = RenderEffect.createColorFilterEffect(soB)
            val soma = RenderEffect.createBlendModeEffect(luz, nitido, BlendMode.PLUS)
            val e = EstiloTraco.DRAGAO
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("escuro", if (escuro) 1f else 0f)
            shader.setFloatUniform("kCor", AjustesEfeito.valor(e, "correnteza"))
            shader.setFloatUniform("kEsp", AjustesEfeito.valor(e, "espuma"))
            shader.setFloatUniform("kBri", AjustesEfeito.valor(e, "brilhos"))
            shader.setFloatUniform("anima", if (animar) 1f else 0f)
            val m = Bussola.metal(acab)
            shader.setFloatUniform("metal", m.red, m.green, m.blue)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }
}

/**
 * A saída do Portão do Dragão: onda, portão, carpa que salta, clarão, dragão em voo e o selo 龍.
 * O caminho do voo é calculado uma vez por tamanho de quadro; o tempo é o do relógio mágico.
 */
class SoltarDragao {
    private var t0 = -1L
    private var x0 = 0f; private var x1 = 0f; private var y1 = 0f
    private var selo = true
    private var tam = 1f
    // caminho do voo (px): pontos e distância acumulada
    private var vooW = -1f; private var vooH = -1f; private var vooHw = -1f
    private var vx = FloatArray(0); private var vy = FloatArray(0); private var vl = FloatArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val src = Rect(); private val dst = RectF()
    // gotas do salto (relativas à crista; px por segundo em dp, multiplicadas pela densidade no desenho)
    private val gdx = FloatArray(14); private val gvx = FloatArray(14); private val gvy = FloatArray(14); private val gr = FloatArray(14); private val gvida = FloatArray(14)
    private var semente = 2024

    private fun sorteio(): Float { semente = semente * 1103515245 + 12345; return ((semente ushr 8) and 0xFFFF) / 65535f }

    fun virar(tracos: List<List<Ponto>>, agoraMs: Long, comSelo: Boolean, tamanho: Float) {
        var mnx = Float.MAX_VALUE; var mxx = -Float.MAX_VALUE; var mxy = -Float.MAX_VALUE
        for (t in tracos) for (p in t) { mnx = minOf(mnx, p.x); mxx = maxOf(mxx, p.x); mxy = maxOf(mxy, p.y) }
        if (mxx == -Float.MAX_VALUE) return
        x0 = mnx; x1 = mxx; y1 = mxy; selo = comSelo; tam = tamanho
        for (i in gdx.indices) {
            gdx[i] = (sorteio() - 0.5f) * 30f; gvx[i] = (sorteio() - 0.3f) * 160f; gvy[i] = -120f - sorteio() * 220f
            gr[i] = 1.5f + sorteio() * 2.5f; gvida[i] = 0.5f + sorteio() * 0.5f
        }
        t0 = agoraMs
    }

    fun parar() { t0 = -1L }
    val ativo get() = t0 >= 0

    private fun prepararVoo(g: Dragao.Geo) {
        if (g.w == vooW && g.h == vooH && g.hw == vooHw) return
        vooW = g.w; vooH = g.h; vooHw = g.hw
        val W = g.w; val H = g.h; val mg = g.hw * 0.36f
        fun cy(y: Float) = y.coerceIn(mg, maxOf(mg, H - mg))
        fun cx(x: Float) = x.coerceIn(mg, maxOf(mg, W - mg))
        val pts = arrayOf(
            floatArrayOf(g.gx, g.gy), floatArrayOf(g.gx + W * 0.06f, cy(g.gy + H * 0.16f)), floatArrayOf(cx(W * 0.80f), cy(H * 0.62f)),
            floatArrayOf(cx(W * 0.52f), cy(H * 0.86f)), floatArrayOf(cx(W * 0.18f), cy(H * 0.72f)), floatArrayOf(cx(W * 0.12f), cy(H * 0.40f)),
            floatArrayOf(cx(W * 0.36f), cy(H * 0.20f)), floatArrayOf(cx(W * 0.72f), cy(H * 0.24f)), floatArrayOf(W * 1.0f, cy(H * 0.42f)),
            floatArrayOf(W * 1.6f, cy(H * 0.5f)),
        )
        val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
        val passo = 3f * (g.hw / 190f).coerceAtLeast(0.5f)
        for (i in 0 until pts.size - 1) {
            val p0 = pts[maxOf(0, i - 1)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[minOf(pts.size - 1, i + 2)]
            val n = maxOf(2, ceil(hypot(p2[0] - p1[0], p2[1] - p1[1]) / passo).toInt())
            for (j in 0 until n) {
                val t = j.toFloat() / n; val t2 = t * t; val t3 = t2 * t
                for (k in 0..1) {
                    val v = 0.5f * ((2 * p1[k]) + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3)
                    if (k == 0) xs.add(v) else ys.add(v)
                }
            }
        }
        xs.add(pts.last()[0]); ys.add(pts.last()[1])
        vx = xs.toFloatArray(); vy = ys.toFloatArray(); vl = FloatArray(vx.size)
        for (i in 1 until vx.size) vl[i] = vl[i - 1] + hypot(vx[i] - vx[i - 1], vy[i] - vy[i - 1])
    }

    /** Posição (x, y) e ângulo à distância [d] do começo do voo, escritos em [o]. */
    private fun noVoo(d0: Float, o: FloatArray) {
        val tot = vl.last()
        val d = d0.coerceIn(0f, tot)
        var lo = 0; var hi = vl.size - 1
        while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (vl[m] < d) lo = m else hi = m }
        val k = (d - vl[lo]) / maxOf(1e-6f, vl[hi] - vl[lo])
        o[0] = vx[lo] + (vx[hi] - vx[lo]) * k; o[1] = vy[lo] + (vy[hi] - vy[lo]) * k
        o[2] = atan2(vy[hi] - vy[lo], vx[hi] - vx[lo])
    }

    private fun img(c: android.graphics.Canvas, b: Bitmap, l: Float, t: Float, w: Float, h: Float, al: Float) {
        paint.alpha = (al * 255).roundToInt().coerceIn(0, 255)
        dst.set(l, t, l + w, t + h)
        c.drawBitmap(b, null, dst, paint)
    }

    private inline fun naPos(c: android.graphics.Canvas, i: Int, bloco: () -> Unit) {
        c.save(); c.translate(px[i], py[i]); c.rotate(Math.toDegrees(pa[i].toDouble()).toFloat()); if (pf[i] < 0f) c.scale(1f, -1f)
        bloco(); c.restore()
    }

    private val amostra = FloatArray(3)
    // pontos do corpo (reaproveitados a cada quadro)
    private var px = FloatArray(256); private var py = FloatArray(256); private var pa = FloatArray(256)
    private var pd = FloatArray(256); private var pt = FloatArray(256); private var pT = FloatArray(256); private var pf = FloatArray(256)

    private fun desenharDragao(c: android.graphics.Canvas, a: Dragao.Arte, g: Dragao.Geo, kd: Float, al: Float, d: Float) {
        val hw = g.hw; val hh = hw * 420f / 640f; val len = hw * 3.7f; val T0 = hw * 0.2f
        val tot = vl.last()
        val cab = Dragao.suave(kd) * tot * 0.86f
        val passo = 4.5f * d
        var n = 0
        var dd = 0f
        while (dd <= len) {
            val s = cab - dd
            if (s < 0f) break
            if (n == px.size) {
                px = px.copyOf(n * 2); py = py.copyOf(n * 2); pa = pa.copyOf(n * 2); pd = pd.copyOf(n * 2); pt = pt.copyOf(n * 2); pT = pT.copyOf(n * 2); pf = pf.copyOf(n * 2)
            }
            noVoo(s, amostra)
            px[n] = amostra[0]; py[n] = amostra[1]; pa[n] = amostra[2]; pd[n] = dd
            pt[n] = dd / len; pT[n] = T0 * (1f - 0.55f * pt[n].pow(1.4f))
            n++; dd += passo
        }
        if (n == 0) return
        // vira de lado só quando o cosseno cruza ±0,45 (sem tremer na vertical)
        var fl = if (cos(pa[0]) < 0f) -1f else 1f
        for (i in 0 until n) { val co = cos(pa[i]); if (fl > 0f && co < -0.45f) fl = -1f else if (fl < 0f && co > 0.45f) fl = 1f; pf[i] = fl }
        val ult = n - 1
        if (pt[ult] > 0.97f) { val k = pT[ult] * 2.6f / 128f; naPos(c, ult) { img(c, a.cauda, -150f * k, -64f * k, 160f * k, 128f * k, al) } }
        var i = ult
        while (i >= 0) {
            if (pd[i] >= hw * 0.3f) { val k = pT[i] * 1.7f / 128f; val ii = i; naPos(c, ii) { img(c, a.crista, -40f * k, -pT[ii] * 0.36f - 118f * k, 96f * k, 128f * k, al) } }
            i -= 6
        }
        val FW = a.corpo.width; val FH = a.corpo.height; val esc2 = FH / 96f
        paint.alpha = (al * 255).roundToInt().coerceIn(0, 255)
        for (j in ult downTo 0) {
            val u = ((pd[j] * 96f / T0) * (1f + 0.5f * pt[j])) % 256f
            val sw = minOf(passo * 96f / pT[j], 40f)
            val sx = minOf(u, 256f - sw) * esc2
            src.set(sx.toInt(), 0, minOf(FW, (sx + sw * esc2).toInt() + 1), FH)
            naPos(c, j) { dst.set(-passo / 2f - 0.6f * d, -pT[j] / 2f, passo / 2f + 0.6f * d, pT[j] / 2f); c.drawBitmap(a.corpo, src, dst, paint) }
        }
        for (fr in floatArrayOf(0.12f, 0.5f)) {
            val j = (fr * len / passo).roundToInt()
            if (j >= n) continue
            val k = pT[j] * 1.9f / 160f
            naPos(c, j) { img(c, a.pata, -60f * k, pT[j] * 0.15f - 8f * k, 140f * k, 160f * k, al) }
        }
        naPos(c, 0) { img(c, a.cabeca, -hw * 0.03f, -hh * 0.574f, hw, hh, al) }
    }

    private val tintaSelo by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD); textAlign = Paint.Align.CENTER } }
    private val tracoSelo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fundoSelo = Paint(Paint.ANTI_ALIAS_FLAG)

    fun desenhar(scope: DrawScope, agoraMs: Long, baseDp: Float, escuro: Boolean, acab: Int) = with(scope) {
        if (t0 < 0) return@with
        val k = (agoraMs - t0) / Dragao.SAIDA_MS.toFloat()
        if (k >= 1f) { parar(); return@with }
        val a = Dragao.arte ?: return@with
        val d = density
        val g = Dragao.geometria(size.width, size.height, (x0 + x1) / 2f, d, tam)
        prepararVoo(g)
        val c = drawContext.canvas.nativeCanvas
        val met = Bussola.metal(acab)
        // onda que se ergue embaixo da letra e depois afunda
        val ko = Dragao.onda(k)
        if (ko > 0f) img(c, a.onda, g.ox, g.oy + (1f - ko) * g.ho, g.wo, g.ho, minOf(1f, ko * 1.4f))
        // portão
        val kp = Dragao.fase(k, 0.08f, 0.24f); val saiP = 1f - Dragao.fase(k, 0.86f, 1f)
        if (kp > 0f) {
            val s = 0.9f + 0.1f * Dragao.saiVolta(kp)
            val w = g.sg * s; val h = g.hg * s
            img(c, a.portao, g.gx0 + g.sg / 2f - w / 2f, g.gy0 + g.hg - h, w, h, Dragao.suave(kp) * saiP)
        }
        // gotas do salto
        val eg = (k - Dragao.K_SALTO) * Dragao.SAIDA_MS / 1000f
        if (eg > 0f) for (i in gdx.indices) {
            val e = eg; if (e > gvida[i]) continue
            val x = g.cristaX + (gdx[i] + gvx[i] * e) * d; val y = g.cristaY + (gvy[i] * e + 300f * e * e) * d
            val al = 1f - e / gvida[i]
            drawCircle(if (escuro) Color(0.78f, 0.98f, 0.98f, al * 0.95f) else Color(0.08f, 0.35f, 0.39f, al * 0.85f), gr[i] * d, Offset(x, y))
        }
        // carpa: sai da crista da onda e salta até o vão do portão
        val kc = (k - 0.14f) / 0.36f
        if (kc > 0f && kc < 1.04f) {
            val u = kc.coerceIn(0f, 1f)
            val p0x = g.cristaX; val p0y = g.cristaY
            val p1x = (g.cristaX + g.gx) / 2f + g.w * 0.12f; val p1y = minOf(g.cristaY, g.gy) - g.h * 0.25f
            val x = (1 - u) * (1 - u) * p0x + 2 * (1 - u) * u * p1x + u * u * g.gx
            val y = (1 - u) * (1 - u) * p0y + 2 * (1 - u) * u * p1y + u * u * g.gy
            val dx = 2 * (1 - u) * (p1x - p0x) + 2 * u * (g.gx - p1x); val dy = 2 * (1 - u) * (p1y - p0y) + 2 * u * (g.gy - p1y)
            val ang = atan2(dy, dx) + sin(agoraMs / 55f) * 0.10f
            val s = g.sg * 0.62f * minOf(1f, Dragao.saiVolta(minOf(1f, kc / 0.18f))) * (1f - 0.45f * Dragao.suave(Dragao.fase(u, 0.75f, 1f)))
            val al = minOf(1f, kc / 0.06f) * (1f - Dragao.fase(kc, 0.96f, 1.04f))
            val fl = if (cos(ang) < 0f) -1f else 1f
            val dob = sin(agoraMs / 120f) * 0.22f * (1f - u * 0.5f)
            val IW = a.carpa.width; val IH = a.carpa.height; val cort = 0.56f
            c.save(); c.translate(x, y); c.rotate(Math.toDegrees(ang.toDouble()).toFloat()); if (fl < 0f) c.scale(1f, -1f)
            paint.alpha = (al * 255).roundToInt().coerceIn(0, 255)
            c.save(); c.rotate(Math.toDegrees(-dob.toDouble()).toFloat())
            src.set(0, 0, minOf(IW, (IW * cort).toInt() + 2), IH); dst.set(-s * 0.6f, -s * 0.28f, -s * 0.6f + s * cort + 0.6f, s * 0.28f); c.drawBitmap(a.carpa, src, dst, paint)
            c.restore()
            c.rotate(Math.toDegrees((dob * 0.6f).toDouble()).toFloat())
            src.set((IW * cort).toInt(), 0, IW, IH); dst.set(-s * 0.6f + s * cort, -s * 0.28f, -s * 0.6f + s, s * 0.28f); c.drawBitmap(a.carpa, src, dst, paint)
            c.restore()
        }
        // clarão de ouro no vão: brilho redondo + raios
        val kf = Dragao.fase(k, 0.48f, 0.66f)
        if (kf > 0f && kf < 1f) {
            val r = (14f * d + kf * g.sg * 0.75f)
            val ctr = Offset(g.gx, g.gy)
            val modo = if (escuro) androidx.compose.ui.graphics.BlendMode.Plus else androidx.compose.ui.graphics.BlendMode.SrcOver
            drawCircle(Brush.radialGradient(0f to met.copy(alpha = (1 - kf) * 0.9f), 0.5f to met.copy(alpha = (1 - kf) * 0.35f), 1f to met.copy(alpha = 0f), center = ctr, radius = r), r, ctr, blendMode = modo)
            for (i in 0 until 14) {
                val an = i / 14f * 6.283f + kf * 0.6f
                val r0 = r * 0.35f; val r1 = r * (0.9f + 0.25f * sin(i * 2.1f))
                drawLine(met.copy(alpha = (1 - kf) * 0.9f), Offset(g.gx + cos(an) * r0, g.gy + sin(an) * r0), Offset(g.gx + cos(an) * r1, g.gy + sin(an) * r1), (2f + 4f * (1 - kf)) * d, StrokeCap.Round, blendMode = modo)
            }
        }
        // dragão
        val kd = Dragao.fase(k, 0.5f, 1f)
        if (kd > 0f) desenharDragao(c, a, g, kd, minOf(1f, kd / 0.04f) * (1f - Dragao.fase(kd, 0.86f, 1f)), d)
        // selo 龍 ao lado da letra
        val ks = Dragao.fase(k, Dragao.K_SELO, 1f)
        if (ks > 0f && selo) {
            val s = Dragao.tamanhoSeloDp(baseDp) * d
            val bate = if (ks < 0.06f) 1.5f - 0.5f * (ks / 0.06f) else 1f
            val al = minOf(1f, ks / 0.04f) * (1f - Dragao.fase(ks, 0.75f, 1f)) * 0.95f
            val cx = (x1 + s * 0.55f).coerceIn(s * 0.6f, maxOf(s * 0.6f, size.width - s * 0.6f))
            val cy = (y1 - s * 0.3f).coerceIn(s * 0.6f, maxOf(s * 0.6f, size.height - s * 0.6f))
            val a255 = (al * 255).roundToInt().coerceIn(0, 255)
            c.save(); c.translate(cx, cy); c.rotate(-5.7f); c.scale(bate, bate)
            fundoSelo.color = Dragao.SELO.toArgb(); fundoSelo.alpha = a255
            c.drawRoundRect(-s / 2, -s / 2, s / 2, s / 2, s * 0.1f, s * 0.1f, fundoSelo)
            tracoSelo.color = android.graphics.Color.rgb(18, 8, 4); tracoSelo.alpha = a255; tracoSelo.strokeWidth = 2.4f * d / 2f
            c.drawRoundRect(-s / 2, -s / 2, s / 2, s / 2, s * 0.1f, s * 0.1f, tracoSelo)
            tracoSelo.color = met.toArgb(); tracoSelo.alpha = a255; tracoSelo.strokeWidth = maxOf(1.5f, s * 0.05f)
            c.drawRoundRect(-s * 0.4f, -s * 0.4f, s * 0.4f, s * 0.4f, s * 0.06f, s * 0.06f, tracoSelo)
            tintaSelo.textSize = s * 0.6f; tintaSelo.color = android.graphics.Color.rgb(251, 240, 220); tintaSelo.alpha = a255
            c.drawText("龍", 0f, s * 0.22f, tintaSelo)
            c.restore()
        }
    }
}

/**
 * Sons do Portão do Dragão (SoundCraft, `arte-teclado/sons/sons-dragao.session`): água em laço cujo
 * volume segue a velocidade do dedo, o salto da carpa, o sino do portão (duas vezes, a segunda mais
 * grave) e o carimbo do selo. Só toca com "Som das teclas" ligado e o ajuste "Sons do dragão" em Ligado.
 */
object SomDragao {
    @Volatile private var pool: SoundPool? = null
    private var idAgua = 0
    private var idSalto = 0
    private var idSino = 0
    private var idCarimbo = 0
    @Volatile private var prontos = 0
    private var tocando = 0
    private var volAtual = 0f

    @Synchronized
    fun preparar(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
        p.setOnLoadCompleteListener { _, _, st -> if (st == 0) prontos++ }
        val app = ctx.applicationContext
        idAgua = p.load(app, R.raw.dragao_agua_loop, 1)
        idSalto = p.load(app, R.raw.dragao_salto, 1)
        idSino = p.load(app, R.raw.dragao_sino, 1)
        idCarimbo = p.load(app, R.raw.tecla_carimbo, 1)
        pool = p
    }

    private fun volumeTeclas(): Float? {
        if (!AjustesEfeito.sim(EstiloTraco.DRAGAO, "som")) return null
        val prefs by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        if (!prefs.inputFeedback.audioEnabled.get()) return null
        return prefs.inputFeedback.audioVolume.get() / 100f
    }

    /** Volume alvo da água pela velocidade do dedo (dp por quadro de 16 ms). Puro. */
    fun alvo(dpPorQuadro: Float, volume: Float) = (minOf(1f, dpPorQuadro * 0.3f) * volume * 0.4f).coerceIn(0f, 1f)

    /** Chamado a cada quadro: [dpPorQuadro] = 0 quando o dedo saiu. */
    fun escrever(dpPorQuadro: Float) {
        val p = pool ?: return
        val vol = volumeTeclas()
        val alvo = if (vol == null) 0f else alvo(dpPorQuadro, vol)
        volAtual += (alvo - volAtual) * 0.3f
        if (volAtual < 0.005f && alvo == 0f) {
            if (tocando != 0) { p.stop(tocando); tocando = 0 }
            volAtual = 0f
            return
        }
        if (tocando == 0 && prontos >= 4) tocando = p.play(idAgua, 0f, 0f, 1, -1, 1f)
        if (tocando != 0) p.setVolume(tocando, volAtual, volAtual)
    }

    fun parar() {
        val p = pool ?: return
        if (tocando != 0) { p.stop(tocando); tocando = 0 }
        volAtual = 0f
    }

    /** O salto da carpa, o sino do portão (e o eco grave) e, com selo, o carimbo. */
    fun virar(comSelo: Boolean) {
        val vol = volumeTeclas() ?: return
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        val ms = Dragao.SAIDA_MS
        fun toca(id: () -> Int, v: Float, tom: Float, aos: Long) = h.postDelayed({
            val p = pool
            if (p != null && prontos >= 4) p.play(id(), (vol * v).coerceIn(0f, 1f), (vol * v).coerceIn(0f, 1f), 1, 0, tom)
        }, aos)
        toca({ idSalto }, 0.6f, 1f, (ms * Dragao.K_SALTO).toLong())
        toca({ idSino }, 0.4f, 1f, (ms * Dragao.K_SINO).toLong())
        toca({ idSino }, 0.2f, 0.5f, (ms * Dragao.K_SINO).toLong() + 120)
        if (comSelo) toca({ idCarimbo }, 0.55f, 1f, (ms * Dragao.K_SELO).toLong())
    }
}

/** As camadas do Dragão no quadro (Android 13+): a água de jade no filete de ouro (máscara + shader). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasDragao(
    tracos: List<List<Ponto>>,
    atual: List<Ponto>,
    saindo: List<List<Ponto>>,
    fade: State<Float>,
    opAtivos: State<Float>,
    relogio: State<Long>,
    espessura: Float,
    acabamento: Int,
    escuro: Boolean,
    animar: Boolean,
) {
    val ef = remember { Dragao.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    fun fica() = if (saindo.isEmpty()) 1f else if (animar) Dragao.fica(1f - fade.value) else fade.value
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            renderEffect = ef.efeito(density, base / density, tempo(), acabamento, escuro, animar).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value
            with(Dragao) {
                if (saindo.isNotEmpty()) mascara(saindo, base, if (animar) sqrt(fica()) else fica())
                mascara(tracos + listOf(atual.toList()), base, opAtivos.value)
            }
        }
    }
}

/** Som da água que segue o dedo e a saída (onda, carpa, portão, dragão, selo), por cima de tudo. */
@Composable
fun DragaoNoQuadro(soltar: SoltarDragao, relogio: State<Long>, atual: List<Ponto>, espessura: Float, acabamento: Int, escuro: Boolean) {
    DisposableEffect(Unit) { onDispose { SomDragao.parar() } }
    Canvas(Modifier.fillMaxSize()) {
        val agora = relogio.value
        val n = atual.size
        val vivo = n > 0 && System.currentTimeMillis() - atual[n - 1].t < 120
        val vel = if (n >= 2) {
            val a = atual[n - 2]; val b = atual[n - 1]
            hypot(b.x - a.x, b.y - a.y) / density / ((b.t - a.t).coerceAtLeast(1L) / 16.7f)
        } else 0f
        SomDragao.escrever(if (vivo) vel else 0f)
        val base = espessura * TanabataLuz.ESCALA_ESPESSURA
        soltar.desenhar(this, agora, base / density, escuro, acabamento)
    }
}
