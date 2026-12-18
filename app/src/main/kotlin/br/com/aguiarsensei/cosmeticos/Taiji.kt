package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 🖋 Taiji 太极 (Aguiarsensei_teclado 0.1.8, cosmético do artefato "O símbolo do yin e yang").
 * O traço é nanquim de verdade: a tinta se espalha pelas fibras do papel (borda irregular, contorno
 * mais escuro onde o pigmento para, franja clara de água) e dois fios de qi giram devagar em volta,
 * em hélice, um claro e um escuro (yang e yin). Quando vira letra, o traço afina das bordas para o
 * centro, gotas de tinta correm em espiral até o meio da letra e ali nasce um pequeno taiji que
 * gira meia volta e some. Feito na página de teste (artefato "Taiji 太极: teste do traço") e
 * aprovado pelo professor com os ajustes padrão.
 *
 * Arte: o taiji é do VectorCraft (`arte-teclado/taiji.vectorcraft`, `res/drawable-nodpi/taiji_yinyang.png`:
 * preto = yin, branco = yang, vermelho = aro, pintado com o acabamento); as fibras são o washi do
 * Senbazuru (PhotoCraft), já no app.
 *
 * Caminho (Android 13+): máscara (R = traço, G = quanto já se recolheu, B = quanto a tinta já se
 * espalhou) → desfoque → shader AGSL que corta o desfoque num limiar com ruído e fibras (é a tinta)
 * → miolo nítido em Canvas por cima. Antes disso (ou nas amostras), [desenharSimples].
 */
object Taiji {
    /** Ganho da amostra do desfoque (o traço fino desfocado fica fraco). Igual à página de teste. */
    const val GANHO = 1.9f
    /** Desfoque, em dp, para a espessura padrão (escala com a espessura do aluno). */
    const val SIGMA_DP = 3.5f
    /** Quanto tempo a tinta leva para se espalhar (ms). */
    const val ESPALHAR_MS = 420f
    /** Duração da saída com animações normais (o taiji termina de girar e some). */
    const val SAIDA_MS = 1700

    private val SUMI = Color(0xFF13110F)
    private val GOFUN = Color(0xFFEDE7DB)
    fun tinta(escuro: Boolean) = if (escuro) GOFUN else SUMI

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarTaiji", "shader ok") }
            .onFailure { android.util.Log.e("AguiarTaiji", "shader falhou: " + it.message) }
            .isSuccess
    }

    /** Escala pela espessura do aluno (6 na página = espessura padrão 5 dp × 1,2). */
    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    /** Quanto a tinta deste ponto já se espalhou, 0..1 (parado: já nasce espalhada). Puro. */
    fun espalhou(idadeMs: Long, animar: Boolean) = if (animar) (1f - exp(-idadeMs.coerceAtLeast(0) / ESPALHAR_MS)).coerceIn(0f, 1f) else 1f

    /** Curva suave (entra e sai devagar). Pura. */
    fun suave(k: Float): Float {
        val x = k.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    /** Quanto a tinta já se recolheu na saída: tudo na primeira metade (55%). Puro. */
    fun recolhido(k: Float) = suave(k / 0.55f)

    /** Tamanho do taiji em dp: acompanha a espessura, entre 30 e 64 dp, × ajuste. Puro. */
    fun tamanhoDp(baseDp: Float, ajuste: Float) = (baseDp * 5.6f).coerceIn(30f, 64f) * ajuste

    // ---- arte -------------------------------------------------------------------------------
    @Volatile private var arte: Bitmap? = null
    @Volatile private var fibras: Bitmap? = null
    private val pintados = HashMap<Int, ImageBitmap>()

    fun preparar(ctx: Context) {
        if (arte == null) arte = runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.taiji_yinyang)
        }.getOrNull()
        if (fibras == null) fibras = runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.washi_senbazuru)
        }.getOrNull()
    }

    /**
     * O taiji pintado: preto → yin, branco → yang, vermelho → aro do acabamento; fora do círculo,
     * transparente. Guardado por (fundo, acabamento).
     */
    fun pintado(escuro: Boolean, acab: Int): ImageBitmap? {
        val chave = (if (escuro) 10 else 0) + acab
        pintados[chave]?.let { return it }
        val src = arte ?: return null
        val n = src.width
        val px = IntArray(n * n)
        src.getPixels(px, 0, n, 0, 0, n, n)
        val yin = if (escuro) intArrayOf(12, 11, 10) else intArrayOf(24, 22, 20)
        val yang = if (escuro) intArrayOf(238, 232, 220) else intArrayOf(251, 248, 240)
        val aro = when (acab) { 2 -> intArrayOf(205, 160, 60); 1 -> intArrayOf(190, 198, 208); else -> intArrayOf(140, 92, 45) }
        val c = (n - 1) / 2f
        val raio = n * 119f / 256f
        for (i in px.indices) {
            val x = i % n; val y = i / n
            val dentro = (raio - hypot(x - c, y - c)).coerceIn(0f, 1f)
            if (dentro <= 0f) { px[i] = 0; continue }
            val r = ((px[i] shr 16) and 0xFF) / 255f
            val g = ((px[i] shr 8) and 0xFF) / 255f
            val k = 1f - r; val ar = (r - g).coerceAtLeast(0f); val pa = g
            fun canal(j: Int) = (yin[j] * k + aro[j] * ar + yang[j] * pa).roundToInt().coerceIn(0, 255)
            px[i] = ((255 * dentro).roundToInt() shl 24) or (canal(0) shl 16) or (canal(1) shl 8) or canal(2)
        }
        val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
        pintados[chave] = bmp
        return bmp
    }

    // ---- desenho ----------------------------------------------------------------------------
    private fun comprimento(t: List<Ponto>): Float {
        var s = 0f
        for (i in 1 until t.size) s += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
        return s
    }

    /**
     * A máscara do shader: cada trecho com R = 1, G = [recolhe], B = quanto a tinta já se espalhou.
     * Largura de pincel (devagar engrossa, rápido afina) que afina na saída.
     */
    fun DrawScope.mascara(ts: List<List<Ponto>>, base: Float, recolhe: Float, agora: Long, animar: Boolean) {
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                drawCircle(Color(1f, recolhe, espalhou(agora - t[0].t, animar)), base * 0.55f, Offset(t[0].x, t[0].y))
                continue
            }
            val total = comprimento(t).coerceAtLeast(1f)
            var s = 0f
            var w = base * 1.1f
            for (i in 1 until t.size) {
                val a = t[i - 1]; val b = t[i]
                val seg = hypot(b.x - a.x, b.y - a.y)
                w = TanabataLuz.largura(base, seg / (b.t - a.t).coerceAtLeast(1L), 0f, w, density)
                val u = (s + seg / 2f) / total
                val afina = minOf(1f, u / 0.08f, (1f - u) / 0.25f).coerceAtLeast(0.35f)
                drawLine(Color(1f, recolhe, espalhou(agora - b.t, animar)), Offset(a.x, a.y), Offset(b.x, b.y), w * afina, StrokeCap.Round)
                s += seg
            }
        }
    }

    /** O miolo nítido (a letra continua legível); some depressa quando a tinta começa a se recolher. */
    fun DrawScope.miolo(ts: List<List<Ponto>>, base: Float, recolhe: Float, escuro: Boolean, opacidade: Float = 1f) {
        val al = 0.96f * (1f - (recolhe / 0.35f).coerceIn(0f, 1f)) * opacidade
        if (al <= 0.01f) return
        val cor = tinta(escuro).copy(alpha = al)
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) { drawCircle(cor, base * 0.45f, Offset(t[0].x, t[0].y)); continue }
            val total = comprimento(t).coerceAtLeast(1f)
            var s = 0f
            var w = base * 1.1f
            for (i in 1 until t.size) {
                val a = t[i - 1]; val b = t[i]
                val seg = hypot(b.x - a.x, b.y - a.y)
                w = TanabataLuz.largura(base, seg / (b.t - a.t).coerceAtLeast(1L), 0f, w, density)
                val u = (s + seg / 2f) / total
                val afina = minOf(1f, u / 0.08f, (1f - u) / 0.25f).coerceAtLeast(0.35f)
                drawLine(cor, Offset(a.x, a.y), Offset(b.x, b.y), w * afina * 0.9f, StrokeCap.Round)
                s += seg
            }
        }
    }

    /**
     * Sem shader (Android 12 ou menos, amostras do ✎ Estilo e dos Ajustes): franja de água clara e a
     * tinta por cima, com largura de pincel. [apagar] 1 → 0 ao sumir.
     */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, apagar: Float, escuro: Boolean) {
        if (apagar <= 0.01f) return
        val cor = tinta(escuro)
        val caminhos = ts.filter { it.isNotEmpty() }.map { t ->
            Path().apply { moveTo(t[0].x, t[0].y); for (p in t.drop(1)) lineTo(p.x, p.y); if (t.size == 1) lineTo(t[0].x + 0.1f, t[0].y) }
        }
        val agua = AjustesEfeito.valor(EstiloTraco.TAIJI, "agua")
        if (agua > 0.02f) for (c in caminhos) drawPath(c, cor.copy(alpha = 0.10f * apagar), style = Stroke(base * (1.8f + 1.4f * agua), cap = StrokeCap.Round, join = StrokeJoin.Round))
        for (c in caminhos) drawPath(c, cor.copy(alpha = 0.18f * apagar), style = Stroke(base * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        miolo(ts, base, 0f, escuro, apagar)
    }

    /**
     * Fios de qi: dois fios em hélice em volta do traço (um claro, um escuro: yang e yin), girando
     * devagar; o fio fica mais fraco quando passa "por trás" do traço. [alfa] 0..1.
     */
    fun DrawScope.fiosQi(ts: List<List<Ponto>>, base: Float, alfa: Float, tempo: Float, escuro: Boolean) {
        val k = AjustesEfeito.valor(EstiloTraco.TAIJI, "qi")
        if (k <= 0f || alfa <= 0.01f) return
        val dp = density
        val esc = escala(base / dp)
        val raio = base * 0.7f + 4f * esc * dp
        val onda = 64f * esc * dp
        val claro = if (escuro) Color(0xFFBEECDC) else Color(0xFF287C68)
        val sombra = if (escuro) Color(0xFF6EAA98) else Color(0xFF1E463C)
        val passo = 3f * dp
        for (t in ts) {
            if (t.size < 2) continue
            val total = comprimento(t)
            if (total < 6f * dp) continue
            for (f in 0 until 2) {
                val fase = f * PI.toFloat()
                val cor = if (f == 0) claro else sombra
                val forca = if (f == 0) 0.9f else 0.4f
                val larg = (if (f == 0) 1.6f else 1.2f) * esc * dp
                var acum = 0f
                var antX = Float.NaN; var antY = Float.NaN
                for (i in 1 until t.size) {
                    val a = t[i - 1]; val b = t[i]
                    val seg = hypot(b.x - a.x, b.y - a.y)
                    if (seg < 0.01f) continue
                    val nx = -(b.y - a.y) / seg; val ny = (b.x - a.x) / seg
                    var d = passo - (acum % passo)
                    while (d <= seg) {
                        val fr = d / seg
                        val s = acum + d
                        val ang = s / onda * 6.283f - tempo * 2.2f + fase
                        val x = a.x + (b.x - a.x) * fr + nx * raio * sin(ang)
                        val y = a.y + (b.y - a.y) * fr + ny * raio * sin(ang)
                        if (!antX.isNaN()) {
                            val frente = 0.35f + 0.65f * (0.5f + 0.5f * cos(ang))
                            val u = s / total
                            val borda = minOf(1f, u / 0.12f, (1f - u) / 0.12f).coerceAtLeast(0f)
                            val al = alfa * k * frente * borda * forca
                            if (al > 0.01f) drawLine(cor.copy(alpha = al.coerceAtMost(1f)), Offset(antX, antY), Offset(x, y), larg, StrokeCap.Round)
                        }
                        antX = x; antY = y
                        d += passo
                    }
                    acum += seg
                }
            }
        }
    }

    // AGSL: a mesma conta da página de teste (só com um desfoque; a franja de água sai do mesmo campo
    // com um limiar mais baixo). Devolve a tinta com alfa (pré-multiplicada); o fundo é o do teclado.
    private const val AGSL = """
uniform shader mask;
uniform shader fib;
uniform float tt;
uniform float dpr;
uniform float larg;
uniform float ganho;
uniform float acab;
uniform float kNiji;
uniform float kAgua;
uniform float kFib;
uniform half3 tinta;
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<4;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
half4 main(float2 fp){
 float4 a4=mask.eval(fp);
 if(a4.r<.003)return half4(0);
 float2 q=fp/dpr;
 float esc=clamp(larg/6.,.6,2.2);
 float fv=fib.eval(fract(q/(180.*esc))*256.).r;fv=(fv-.5)*2.;
 float n=fbm(q/(4.5*esc))-.5;
 float a=clamp(a4.r*ganho,0.,1.5);
 float sp=clamp(a4.b/max(a4.r,.03),0.,1.);
 float rec=clamp(a4.g/max(a4.r,.03),0.,1.);
 float thr=mix(.55,.55-.36*kNiji,sp)+rec*rec*2.;
 float v=a+n*.30*kNiji+fv*.22*kFib*sp;
 float corpo=smoothstep(thr,thr+.05,v);
 float aro=corpo*(1.-smoothstep(thr+.05,thr+.22,v));
 float thrW=mix(.30,.30-.18*kAgua,sp)+rec*.9;
 float agua=smoothstep(thrW,thrW+.15,a+n*.35+fv*.25*kFib)*(1.-corpo)*step(.02,kAgua);
 float dens=corpo*(.80+.14*fbm(q/(2.*esc)));
 dens=clamp(dens+aro*.12,0.,1.);
 dens*=.94+.06*fv;
 dens*=1.-smoothstep(.75,.98,rec);
 float al=max(dens,agua*.26*(1.-rec));
 half3 cor=tinta;
 if(acab>.5){
  float2 cel=floor(q/3.2);float hh=h1(cel);
  float red=smoothstep(.42,.18,length(fract(q/3.2)-.5));
  float floco=step(acab>1.5?.988:.992,hh)*red*corpo;
  float cint=acab>1.5?1.:.6+.4*sin(tt*3.+hh*40.);
  half3 fc=acab>1.5?half3(.86,.68,.30):half3(.80,.83,.88);
  cor=mix(cor,fc,half(floco*cint*.85));
 }
 return half4(cor*half(al),half(al));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)
        private var fibrasPostas = false

        fun efeito(densidade: Float, baseDp: Float, tempo: Float, escuro: Boolean, acab: Int): RenderEffect {
            if (!fibrasPostas) {
                val f = fibras
                shader.setInputShader(
                    "fib",
                    if (f != null) BitmapShader(f, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                    else BitmapShader(Bitmap.createBitmap(intArrayOf(0xFF808080.toInt()), 1, 1, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT),
                )
                fibrasPostas = f != null
            }
            val sigma = SIGMA_DP * escala(baseDp)
            val raio = ((sigma * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val desfoque = RenderEffect.createBlurEffect(raio, raio, Shader.TileMode.DECAL)
            val e = EstiloTraco.TAIJI
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("acab", acab.toFloat())
            shader.setFloatUniform("kNiji", AjustesEfeito.valor(e, "niji"))
            shader.setFloatUniform("kAgua", AjustesEfeito.valor(e, "agua"))
            shader.setFloatUniform("kFib", AjustesEfeito.valor(e, "fibras"))
            val c = tinta(escuro)
            shader.setFloatUniform("tinta", c.red, c.green, c.blue)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), desfoque)
        }
    }
}

/**
 * A saída do Taiji: gotas de tinta que correm em espiral até o centro da letra e o pequeno taiji que
 * nasce ali, gira meia volta e some. Arrays fixos; o tempo é o do relógio mágico.
 */
class RecolherTaiji(val capacidade: Int = 24) {
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val atraso = FloatArray(capacidade)
    private val tam = FloatArray(capacidade)
    private var n = 0
    private var cx = 0f
    private var cy = 0f
    private var t0 = -1L
    private var semente = 4242

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    val ativo get() = t0 >= 0

    /** O traço virou letra: o centro é o meio da caixa da letra; as gotas nascem ao longo dela. */
    fun virar(tracos: List<List<Ponto>>, gotas: Int, agoraMs: Long) {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (t in tracos) for (p in t) { x0 = minOf(x0, p.x); y0 = minOf(y0, p.y); x1 = maxOf(x1, p.x); y1 = maxOf(y1, p.y) }
        if (x0 == Float.MAX_VALUE) return
        cx = (x0 + x1) / 2f; cy = (y0 + y1) / 2f
        val pts = KitsuneBi.pontosAoLongo(tracos, gotas.coerceIn(0, capacidade))
        n = pts.size
        for ((i, p) in pts.withIndex()) { x[i] = p.x; y[i] = p.y; atraso[i] = sorteio() * 0.15f; tam[i] = 0.8f + sorteio() * 0.5f }
        t0 = agoraMs
    }

    fun parar() { t0 = -1L; n = 0 }

    fun desenhar(scope: DrawScope, agoraMs: Long, baseDp: Float, escuro: Boolean, acab: Int) = with(scope) {
        if (t0 < 0) return@with
        val k = (agoraMs - t0) / Taiji.SAIDA_MS.toFloat()
        if (k >= 1f) { parar(); return@with }
        val esc = Taiji.escala(baseDp)
        val cor = Taiji.tinta(escuro)
        // gotas: em espiral até o centro nos primeiros 60%
        val kk = (k / 0.6f).coerceAtMost(1f)
        for (i in 0 until n) {
            val f = Taiji.suave(((kk - atraso[i]) / (1f - atraso[i])).coerceIn(0f, 1f))
            val ang = f * PI.toFloat() * 1.1f
            val dx = x[i] - cx; val dy = y[i] - cy; val rr = 1f - f
            val px = cx + (dx * cos(ang) - dy * sin(ang)) * rr
            val py = cy + (dx * sin(ang) + dy * cos(ang)) * rr
            val al = minOf(1f, f * 5f) * (1f - ((f - 0.85f) / 0.15f).coerceAtLeast(0f))
            if (al > 0.01f) drawCircle(cor.copy(alpha = 0.9f * al), (1.4f + 1.4f * (1f - f)) * tam[i] * esc * density, Offset(px, py))
        }
        // o taiji: nasce aos 42%, cresce, gira meia volta e some no fim
        val kt = ((k - 0.42f) / 0.58f)
        if (kt <= 0f) return@with
        val img = Taiji.pintado(escuro, acab) ?: return@with
        val tamPx = Taiji.tamanhoDp(baseDp, AjustesEfeito.valor(EstiloTraco.TAIJI, "taiji")) * density
        val cresce = 1f - (1f - (kt / 0.3f).coerceAtMost(1f)).pow(3)
        val giro = Taiji.suave(((kt - 0.12f) / 0.68f).coerceIn(0f, 1f)) * 180f
        val al = if (kt < 0.75f) (kt / 0.12f).coerceAtMost(1f) else (1f - (kt - 0.75f) / 0.25f).coerceAtLeast(0f)
        val s = tamPx * cresce
        if (s < 1f) return@with
        // Sombra de tinta esfumada (degradê), não um disco.
        drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(
                0f to cor.copy(alpha = 0.12f * al), 0.7f to cor.copy(alpha = 0.06f * al), 1f to Color.Transparent,
                center = Offset(cx, cy), radius = s * 0.66f,
            ),
            s * 0.66f, Offset(cx, cy),
        )
        rotate(giro, Offset(cx, cy)) {
            drawImage(
                img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((cx - s / 2f).roundToInt(), (cy - s / 2f).roundToInt()), dstSize = IntSize(s.roundToInt(), s.roundToInt()),
                alpha = al,
            )
        }
    }
}

/**
 * As camadas do Taiji no quadro (Android 13+): a tinta (máscara + desfoque + shader), o miolo nítido
 * e os fios de qi por cima. O traço que virou letra afina das bordas para o centro ([Taiji.recolhido]).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasTaiji(
    tracos: List<List<Ponto>>,
    atual: List<Ponto>,
    saindo: List<List<Ponto>>,
    fade: State<Float>,
    opAtivos: State<Float>,
    relogio: State<Long>,
    /** Espessura do traço em px (a do aluno). */
    espessura: Float,
    acabamento: Int,
    escuro: Boolean,
    animar: Boolean,
) {
    val ef = remember { Taiji.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    fun rec() = if (saindo.isEmpty()) 0f else Taiji.recolhido(1f - fade.value)
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = 1f
            renderEffect = ef.efeito(density, base / density, tempo(), escuro, acabamento).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value
            val agora = System.currentTimeMillis()
            with(Taiji) {
                if (saindo.isNotEmpty()) mascara(saindo, base, rec(), agora, animar)
                mascara(tracos + listOf(atual.toList()), base, 0f, agora, animar)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        relogio.value
        val r = rec()
        with(Taiji) {
            if (saindo.isNotEmpty()) miolo(saindo, base, r, escuro)
            miolo(tracos + listOf(atual.toList()), base, 0f, escuro, opAtivos.value)
            val t = tempo()
            if (saindo.isNotEmpty()) fiosQi(saindo, base, (1f - r).pow(3), t, escuro)
            fiosQi(tracos + listOf(atual.toList()), base, opAtivos.value, t, escuro)
        }
    }
}

/** Gotas e o taiji da saída, por cima de tudo (vale também sem shader). Lê o relógio só no desenho. */
@Composable
fun TaijiNoQuadro(recolher: RecolherTaiji, relogio: State<Long>, espessura: Float, acabamento: Int, escuro: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        recolher.desenhar(this, relogio.value, espessura * TanabataLuz.ESCALA_ESPESSURA / density, escuro, acabamento)
    }
}
