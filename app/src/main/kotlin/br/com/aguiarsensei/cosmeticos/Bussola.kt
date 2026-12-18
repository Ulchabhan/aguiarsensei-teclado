package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.sqrt

/**
 * 🖋 Bússola 司南 (Aguiarsensei_teclado 0.1.9, cosmético do artefato "A bússola chinesa").
 * O traço vira uma faixa de bronze em relevo (luz de cima, sombra no papel, pátina verde nas bordas)
 * com um sulco de metal incrustado no meio (cobre/prata/ouro conforme o acabamento) e um reflexo de
 * luz que corre devagar por ele. Ao lado, os oito trigramas nascem na ordem do céu posterior e acendem
 * quando o dedo passa. Ao virar letra, o bronze se fecha, faíscas correm em espiral até o centro e
 * aparece um pequeno luopan: a colher magnética do 司南 gira, balança e para apontando o sul.
 * Aprovado na página de teste (artefato "Bússola 司南: teste do traço") com os ajustes padrão.
 *
 * Arte (VectorCraft, `arte-teclado/luopan.vectorcraft` e `colher.vectorcraft`):
 * `res/drawable-nodpi/bussola_luopan.png` (preto = linhas gravadas, branco = prato, vermelho = cinábrio)
 * e `bussola_colher.png` (cores próprias).
 *
 * Caminho (Android 13+): máscara nítida (R = corpo, G = sulco, B = posição ao longo do traço) →
 * soma do R desfocado (é a altura do relevo) com G e B nítidos → shader AGSL. Sem shader (ou nas
 * amostras), [desenharSimples].
 */
object Bussola {
    const val GANHO = 1.9f
    const val SIGMA_DP = 3.3f
    /** Duração da saída com animações normais (a colher para e o luopan some). */
    const val SAIDA_MS = 1900

    /** Metal do sulco e dos trigramas: 0 cobre, 1 prata, 2 ouro. */
    private val METAL = arrayOf(floatArrayOf(.86f, .58f, .30f), floatArrayOf(.84f, .87f, .92f), floatArrayOf(.96f, .77f, .33f))
    fun metal(acab: Int): Color = METAL[acab.coerceIn(0, 2)].let { Color(it[0], it[1], it[2]) }
    private val BRONZE = Color(0xFF6E4A26)
    private val BRONZE_ESCURO = Color(0xFF603C18)
    private val COBRE_FIO = Color(0xFFB07A3E)

    /** A ordem do céu posterior, de cima (sul) em sentido horário: Li, Kun, Dui, Qian, Kan, Gen, Zhen, Xun (linha de dentro → de fora). */
    val TRIGRAMAS = arrayOf(
        intArrayOf(1, 0, 1), intArrayOf(0, 0, 0), intArrayOf(1, 1, 0), intArrayOf(1, 1, 1),
        intArrayOf(0, 1, 0), intArrayOf(0, 0, 1), intArrayOf(1, 0, 0), intArrayOf(0, 1, 1),
    )

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarBussola", "shader ok") }
            .onFailure { android.util.Log.e("AguiarBussola", "shader falhou: " + it.message) }
            .isSuccess
    }

    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    fun suave(k: Float): Float {
        val x = k.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    /** Quanto do bronze ainda fica na saída: fecha das bordas para o centro na primeira metade. Puro. */
    fun fica(k: Float) = 1f - suave(k / 0.5f)

    /** Tamanho do luopan em dp: acompanha a espessura, entre 56 e 110 dp, × ajuste. Puro. */
    fun tamanhoDp(baseDp: Float, ajuste: Float) = (baseDp * 11f).coerceIn(56f, 110f) * ajuste

    /** Giro da colher (radianos) na saída: entra rápida, desacelera, balança e para em 0 (sul). Puro. */
    fun giroColher(kc: Float): Float {
        if (kc <= 0f) return 5f * PI.toFloat()
        val k = kc.coerceAtMost(1f)
        val gira = (1f - (1f - (1f - k).pow(3))) * PI.toFloat() * 5f
        val balanca = sin(kc * 22f) * exp(-kc * 5f) * 0.5f * (kc * 4f).coerceAtMost(1f)
        return gira + balanca
    }

    /** Onde nascem os trigramas ao longo de um traço de [total] px (passo ~46 px × escala). Puro. */
    fun posicoesTrigramas(total: Float, esc: Float): List<Float> {
        val passo = 46f * esc
        val r = ArrayList<Float>()
        var s = 20f * esc
        while (s < total - 6f * esc) { r.add(s); s += passo }
        return r
    }

    // ---- arte -------------------------------------------------------------------------------
    @Volatile private var arteLuopan: Bitmap? = null
    @Volatile var colher: ImageBitmap? = null; private set
    private val pintados = HashMap<Int, ImageBitmap>()

    fun preparar(ctx: Context) {
        if (arteLuopan == null) arteLuopan = runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.bussola_luopan)
        }.getOrNull()
        if (colher == null) colher = runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.bussola_colher)?.asImageBitmap()
        }.getOrNull()
    }

    /** O luopan pintado: preto → metal do acabamento, branco → bronze do prato (com luz de cima), vermelho → cinábrio. */
    fun luopan(acab: Int): ImageBitmap? {
        pintados[acab]?.let { return it }
        val src = arteLuopan ?: return null
        val n = src.width
        val px = IntArray(n * n)
        src.getPixels(px, 0, n, 0, 0, n, n)
        val met = METAL[acab.coerceIn(0, 2)].map { it * 255f }
        val prato = floatArrayOf(120f, 78f, 40f)
        val cin = floatArrayOf(178f, 40f, 30f)
        val c = (n - 1) / 2f
        for (i in px.indices) {
            val a = (px[i] ushr 24) and 0xFF
            if (a == 0) continue
            val x = i % n; val y = i / n
            val r = ((px[i] shr 16) and 0xFF) / 255f
            val g = ((px[i] shr 8) and 0xFF) / 255f
            val k = 1f - r; val ver = (r - g).coerceAtLeast(0f)
            val luz = 0.78f + 0.32f * (1f - hypot(x - c, y - c) / (n * 119f / 256f)) - 0.12f * ((y - c) / c)
            fun canal(j: Int) = (met[j] * k + cin[j] * ver + prato[j] * g * luz).roundToInt().coerceIn(0, 255)
            px[i] = (a shl 24) or (canal(0) shl 16) or (canal(1) shl 8) or canal(2)
        }
        val bmp = Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888).asImageBitmap()
        pintados[acab] = bmp
        return bmp
    }

    // ---- desenho ----------------------------------------------------------------------------
    private fun comprimento(t: List<Ponto>): Float {
        var s = 0f
        for (i in 1 until t.size) s += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
        return s
    }

    private inline fun aoLongo(t: List<Ponto>, bloco: (a: Ponto, b: Ponto, s: Float, seg: Float, total: Float) -> Unit) {
        val total = comprimento(t).coerceAtLeast(1f)
        var s = 0f
        for (i in 1 until t.size) {
            val a = t[i - 1]; val b = t[i]
            val seg = hypot(b.x - a.x, b.y - a.y)
            bloco(a, b, s, seg, total)
            s += seg
        }
    }

    private fun afina(s: Float, total: Float) = minOf(1f, (s / total) / 0.06f, (1f - s / total) / 0.12f).coerceAtLeast(0.45f)

    /** A máscara do shader: corpo (R), sulco (G) e a posição ao longo do traço (B). [k] < 1 fecha o bronze. */
    fun DrawScope.mascara(ts: List<List<Ponto>>, base: Float, k: Float) {
        if (k <= 0.01f) return
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                val o = Offset(t[0].x, t[0].y)
                drawCircle(Color(k, 0f, 0f), base * 0.8f, o)
                drawCircle(Color(k, k, 0f), base * 0.22f, o)
                continue
            }
            for (passo in 0..1) aoLongo(t) { a, b, s, seg, total ->
                val u = ((s + seg) / total).coerceIn(0f, 1f)
                val w = (if (passo == 1) base * 0.42f else base * 1.6f) * afina(s, total)
                drawLine(Color(k, if (passo == 1) k else 0f, u), Offset(a.x, a.y), Offset(b.x, b.y), w, StrokeCap.Round)
            }
        }
    }

    /**
     * Sem shader (Android 12 ou menos, amostras do ✎ Estilo e dos Ajustes): faixa de bronze com borda
     * mais escura, fio de luz e o sulco de metal. [apagar] 1 → 0 ao sumir.
     */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, apagar: Float, acab: Int) {
        if (apagar <= 0.01f) return
        val met = metal(acab)
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                val o = Offset(t[0].x, t[0].y)
                drawCircle(BRONZE_ESCURO.copy(alpha = apagar), base * 0.75f, o)
                drawCircle(met.copy(alpha = apagar), base * 0.2f, o)
                continue
            }
            for (camada in 0..3) aoLongo(t) { a, b, s, _, total ->
                val f = afina(s, total)
                val (cor, w) = when (camada) {
                    0 -> BRONZE_ESCURO to base * 1.45f
                    1 -> BRONZE to base * 1.1f
                    2 -> COBRE_FIO.copy(alpha = 0.6f) to base * 0.7f
                    else -> met to base * 0.36f
                }
                drawLine(cor.copy(alpha = cor.alpha * apagar), Offset(a.x, a.y), Offset(b.x, b.y), w * f, StrokeCap.Round)
            }
        }
    }

    /**
     * Os trigramas ao lado do traço, alternando os lados, na ordem do céu posterior (contando a partir de
     * [inicio]). Cada um acende por 0,7 s quando o dedo passa (só com animação) e depois fica discreto.
     * Devolve quantos trigramas foram desenhados, para o próximo traço continuar a ordem.
     */
    fun DrawScope.trigramas(t: List<Ponto>, base: Float, alfa: Float, agora: Long, escuro: Boolean, acab: Int, animar: Boolean, inicio: Int): Int {
        if (t.size < 2) return 0
        val k = AjustesEfeito.valor(EstiloTraco.BUSSOLA, "trigramas")
        val dp = density
        val esc = escala(base / dp)
        val total = comprimento(t)
        val pos = posicoesTrigramas(total / dp, esc).map { it * dp }
        if (k <= 0f || alfa <= 0.01f) return pos.size
        val met = metal(acab)
        val repouso = if (escuro) met else Color(0xFF603C18)
        val r0 = base * 0.8f + 8f * esc * dp
        val larg = 11f * esc * dp; val esp = 1.9f * esc * dp; val gap = 3f * esc * dp
        var j = 0
        var s = 0f
        for (i in 1 until t.size) {
            if (j >= pos.size) break
            val a = t[i - 1]; val b = t[i]
            val seg = hypot(b.x - a.x, b.y - a.y)
            while (j < pos.size && s + seg >= pos[j]) {
                val f = if (seg > 0f) (pos[j] - s) / seg else 0f
                val px = a.x + (b.x - a.x) * f; val py = a.y + (b.y - a.y) * f
                val tx = if (seg > 0f) (b.x - a.x) / seg else 1f; val ty = if (seg > 0f) (b.y - a.y) / seg else 0f
                val lado = if (j % 2 == 0) -1f else 1f
                val nx = -ty * lado; val ny = tx * lado
                val nasceu = a.t + ((b.t - a.t) * f).toLong()
                val aceso = if (animar) (1f - (agora - nasceu) / 700f).coerceIn(0f, 1f) else 0f
                val al = alfa * minOf(1f, k * 0.75f + aceso * 0.9f)
                if (aceso > 0f) {
                    val hx = px + nx * (r0 + gap); val hy = py + ny * (r0 + gap); val hr = 11f * esc * dp
                    drawCircle(Brush.radialGradient(listOf(met.copy(alpha = alfa * aceso * 0.45f), met.copy(alpha = 0f)), Offset(hx, hy), hr), hr, Offset(hx, hy))
                }
                val cor = (if (aceso > 0.05f) met else repouso).copy(alpha = al.coerceIn(0f, 1f))
                val tri = TRIGRAMAS[(inicio + j) % 8]
                for (l in 0..2) {
                    val r = r0 + l * gap
                    val cx = px + nx * r; val cy = py + ny * r
                    if (tri[l] == 1) {
                        drawLine(cor, Offset(cx - tx * larg / 2, cy - ty * larg / 2), Offset(cx + tx * larg / 2, cy + ty * larg / 2), esp, StrokeCap.Round)
                    } else {
                        drawLine(cor, Offset(cx - tx * larg / 2, cy - ty * larg / 2), Offset(cx - tx * larg * 0.12f, cy - ty * larg * 0.12f), esp, StrokeCap.Round)
                        drawLine(cor, Offset(cx + tx * larg * 0.12f, cy + ty * larg * 0.12f), Offset(cx + tx * larg / 2, cy + ty * larg / 2), esp, StrokeCap.Round)
                    }
                }
                j++
            }
            s += seg
        }
        return pos.size
    }

    // AGSL: a mesma conta da página de teste. Entrada: R = corpo desfocado (altura), G = sulco e
    // B = posição ao longo do traço, nítidos. Saída pré-multiplicada (o fundo é o do teclado).
    private const val AGSL = """
uniform shader mask;
uniform float tt;
uniform float dpr;
uniform float larg;
uniform float ganho;
uniform float acab;
uniform float kRel;
uniform float kRef;
uniform float kPat;
uniform float anima;
uniform half3 metal;
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<4;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
float alt(float2 p){return clamp(mask.eval(p).r*ganho,0.,1.2);}
half4 main(float2 fp){
 float esc=clamp(larg/6.,.6,2.2);
 float a=alt(fp);
 float corpo=smoothstep(.40,.47,a);
 float somb=smoothstep(.15,.6,alt(fp-float2(2.,3.)*esc*dpr))*(1.-corpo)*.20*(.4+.6*kRel);
 if(corpo<.003){return half4(0,0,0,half(somb));}
 float2 q=fp/dpr;
 half4 m=mask.eval(fp);
 float e=1.5*dpr;
 float dx=alt(fp+float2(e,0))-alt(fp-float2(e,0));
 float dy=alt(fp+float2(0,e))-alt(fp-float2(0,e));
 float3 N=normalize(float3(-dx*(1.+5.*kRel),-dy*(1.+5.*kRel),.35));
 float3 L=normalize(float3(-.55,-.6,.6));
 float dif=.42+.58*max(dot(N,L),0.);
 float spec=pow(max(dot(reflect(-L,N),float3(0,0,1)),0.),18.);
 float mn=fbm(q/(7.*esc));
 float3 br=mix(float3(.34,.21,.10),float3(.66,.45,.24),mn);
 float pat=smoothstep(.55,.75,fbm(q/(4.*esc)+7.3))*(1.-smoothstep(.55,.95,a))*kPat;
 br=mix(br,float3(.30,.52,.44),pat*.85);
 float u=m.b;float pos=fract(tt*.33)*1.7-.35;
 float dd=(u-pos)/.07;
 float sw=exp(-dd*dd)*kRef*anima;
 float3 col=br*dif+float3(1.,.9,.75)*spec*(.35+.5*kRel)*(1.+sw*2.);
 float g=m.g;
 if(g>.003){
  float2 Ld=normalize(float2(-.55,-.6))*1.3*dpr;
  float gL=mask.eval(fp+Ld).g;float gD=mask.eval(fp-Ld).g;
  float sombra=max(g-gL,0.);float luz=max(g-gD,0.);
  float veio=.82+.18*vn(q*float2(.9,.15)/esc);
  float3 mt=float3(metal)*veio*(.78+.35*dif);
  mt+=float3(1.,.95,.85)*sw*1.1;
  if(acab>1.5){float hh=h1(floor(q/2.6));mt+=float3(1.,.9,.6)*step(.985,hh)*(.6+.4*sin(tt*4.+hh*50.))*.7;}
  mt*=1.-.55*sombra;mt+=.30*luz;
  col=mix(col,mt,g);
 }
 col=clamp(col,0.,1.);
 float al=corpo+somb*(1.-corpo);
 return half4(half3(col*corpo),half(al));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)
        private fun matriz(vararg m: Float) = ColorMatrixColorFilter(ColorMatrix(m))
        // Desfocado: só R (a altura). Nítido: só G e B. O alfa fica nos dois (a soma satura em 1).
        private val soR = matriz(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        private val soGB = matriz(0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        fun efeito(densidade: Float, baseDp: Float, tempo: Float, acab: Int, animar: Boolean): RenderEffect {
            val sigma = SIGMA_DP * escala(baseDp)
            val raio = ((sigma * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val alto = RenderEffect.createColorFilterEffect(soR, RenderEffect.createBlurEffect(raio, raio, Shader.TileMode.DECAL))
            val nitido = RenderEffect.createColorFilterEffect(soGB)
            val soma = RenderEffect.createBlendModeEffect(alto, nitido, BlendMode.PLUS)
            val e = EstiloTraco.BUSSOLA
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("acab", acab.toFloat())
            shader.setFloatUniform("kRel", AjustesEfeito.valor(e, "relevo"))
            shader.setFloatUniform("kRef", AjustesEfeito.valor(e, "reflexo"))
            shader.setFloatUniform("kPat", AjustesEfeito.valor(e, "patina"))
            shader.setFloatUniform("anima", if (animar) 1f else 0f)
            val m = METAL[acab.coerceIn(0, 2)]
            shader.setFloatUniform("metal", m[0], m[1], m[2])
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }
}

/**
 * A saída da Bússola: faíscas de metal em espiral até o centro da letra e o luopan com a colher que
 * gira e aponta o sul. Arrays fixos; o tempo é o do relógio mágico.
 */
class ApontarBussola(val capacidade: Int = 24) {
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val atraso = FloatArray(capacidade)
    private val tam = FloatArray(capacidade)
    private var n = 0
    private var cx = 0f
    private var cy = 0f
    private var t0 = -1L
    private var semente = 2024

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun virar(tracos: List<List<Ponto>>, faiscas: Int, agoraMs: Long) {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (t in tracos) for (p in t) { x0 = minOf(x0, p.x); y0 = minOf(y0, p.y); x1 = maxOf(x1, p.x); y1 = maxOf(y1, p.y) }
        if (x0 == Float.MAX_VALUE) return
        cx = (x0 + x1) / 2f; cy = (y0 + y1) / 2f
        val pts = KitsuneBi.pontosAoLongo(tracos, faiscas.coerceIn(0, capacidade))
        n = pts.size
        for ((i, p) in pts.withIndex()) { x[i] = p.x; y[i] = p.y; atraso[i] = sorteio() * 0.2f; tam[i] = 0.7f + sorteio() * 0.6f }
        t0 = agoraMs
    }

    fun parar() { t0 = -1L; n = 0 }

    fun desenhar(scope: DrawScope, agoraMs: Long, baseDp: Float, escuro: Boolean, acab: Int) = with(scope) {
        if (t0 < 0) return@with
        val k = (agoraMs - t0) / Bussola.SAIDA_MS.toFloat()
        if (k >= 1f) { parar(); return@with }
        val esc = Bussola.escala(baseDp)
        val met = Bussola.metal(acab)
        val kk = (k / 0.55f).coerceAtMost(1f)
        for (i in 0 until n) {
            val f = Bussola.suave(((kk - atraso[i]) / (1f - atraso[i])).coerceIn(0f, 1f))
            val ang = f * PI.toFloat() * 1.2f
            val dx = x[i] - cx; val dy = y[i] - cy; val rr = 1f - f
            val px = cx + (dx * cos(ang) - dy * sin(ang)) * rr
            val py = cy + (dx * sin(ang) + dy * cos(ang)) * rr
            val al = minOf(1f, f * 5f) * (1f - ((f - 0.85f) / 0.15f).coerceAtLeast(0f))
            if (al <= 0.01f) continue
            val rad = (1.1f + 1.1f * (1f - f)) * tam[i] * esc * density
            drawCircle(met.copy(alpha = 0.25f * al), rad * 2.6f, Offset(px, py))
            drawCircle(met.copy(alpha = al), rad, Offset(px, py))
        }
        val kt = (k - 0.36f) / 0.64f
        if (kt <= 0f) return@with
        val img = Bussola.luopan(acab) ?: return@with
        val tamPx = Bussola.tamanhoDp(baseDp, AjustesEfeito.valor(EstiloTraco.BUSSOLA, "luopan")) * density
        val kv = (kt / 0.25f).coerceAtMost(1f)
        val cresce = 1f + 2.4f * (kv - 1f).pow(3) + 1.4f * (kv - 1f).pow(2) // sai com um pequeno "passa e volta"
        val al = if (kt < 0.78f) (kt / 0.1f).coerceAtMost(1f) else (1f - (kt - 0.78f) / 0.22f).coerceAtLeast(0f)
        val s = tamPx * cresce.coerceAtLeast(0f)
        if (s < 1f) return@with
        val sombra = if (escuro) Color.Black.copy(alpha = 0.45f * al) else Color(0xFF28190A).copy(alpha = 0.22f * al)
        val cs = Offset(cx, cy + s * 0.08f)
        drawCircle(Brush.radialGradient(0.45f to sombra, 1f to Color.Transparent, center = cs, radius = s * 0.66f), s * 0.66f, cs)
        drawImage(
            img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset((cx - s / 2f).roundToInt(), (cy - s / 2f).roundToInt()), dstSize = IntSize(s.roundToInt(), s.roundToInt()),
            alpha = al,
        )
        val kc = (kt - 0.12f) / 0.6f
        val colher = Bussola.colher ?: return@with
        if (kc <= 0f) return@with
        val sc = s * 0.78f
        val desce = (157f - 128f) / 256f * sc // a concha fica no centro do prato
        rotate(Bussola.giroColher(kc) * 180f / PI.toFloat(), Offset(cx, cy)) {
            drawImage(
                colher, srcOffset = IntOffset.Zero, srcSize = IntSize(colher.width, colher.height),
                dstOffset = IntOffset((cx - sc / 2f).roundToInt(), (cy - sc / 2f - desce).roundToInt()), dstSize = IntSize(sc.roundToInt(), sc.roundToInt()),
                alpha = al * (kc * 6f).coerceAtMost(1f),
            )
        }
    }
}

/** As camadas da Bússola no quadro (Android 13+): o bronze em relevo (máscara + shader) e os trigramas por cima. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasBussola(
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
    val ef = remember { Bussola.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    fun fica() = if (saindo.isEmpty()) 1f else Bussola.fica(1f - fade.value)
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            renderEffect = ef.efeito(density, base / density, tempo(), acabamento, animar).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value
            with(Bussola) {
                if (saindo.isNotEmpty()) mascara(saindo, base, sqrt(fica()))
                mascara(tracos + listOf(atual.toList()), base, opAtivos.value)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        relogio.value
        val agora = System.currentTimeMillis()
        with(Bussola) {
            var q = 0
            for (t in tracos) q += trigramas(t, base, opAtivos.value, agora, escuro, acabamento, animar, q)
            trigramas(atual.toList(), base, opAtivos.value, agora, escuro, acabamento, animar, q)
            val f = fica()
            var qs = 0
            if (saindo.isNotEmpty()) for (t in saindo) qs += trigramas(t, base, f * f, agora, escuro, acabamento, animar, qs)
        }
    }
}

/** Faíscas, luopan e colher da saída, por cima de tudo (vale também sem shader). */
@Composable
fun BussolaNoQuadro(apontar: ApontarBussola, relogio: State<Long>, espessura: Float, acabamento: Int, escuro: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        apontar.desenhar(this, relogio.value, espessura * TanabataLuz.ESCALA_ESPESSURA / density, escuro, acabamento)
    }
}
