package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 🔮 Lanternas 灯笼 (Aguiarsensei_teclado 0.1.10, cosmético do artefato "As lanternas do Festival
 * das Lanternas"). O traço é papel vermelho de lanterna aceso por dentro: miolo laranja, borda
 * vermelho-fundo, varetas de bambu vistas pelo papel, um filete do metal do acabamento na borda e,
 * no fundo escuro, um halo quente. Na ponta do dedo vai uma chama de vela. Ao virar letra a luz
 * recolhe em pequenas lanternas que sobem balançando e o selo 福 carimba ao lado da letra.
 * Som: vela em laço que segue o dedo, sopro com sino quando as lanternas sobem, carimbo no selo.
 * Aprovado na página de teste (artefato "Lanternas 灯笼: teste do traço") com os ajustes padrão.
 *
 * Arte: `res/drawable-nodpi/lanternas_lanterna.png` (VectorCraft, `arte-teclado/lanterna.vectorcraft`).
 * Sons: `res/raw/lanternas_vela.wav` e `lanternas_subir.wav` (SoundCraft, `arte-teclado/sons/sons-lanternas.session`).
 *
 * Caminho (Android 13+): máscara nítida (R = corpo, G = varetas, B = posição ao longo do traço) →
 * soma do R desfocado (quanto papel há em volta: o miolo acende) com G e B nítidos → shader AGSL.
 * Sem shader (ou nas amostras), [desenharSimples].
 */
object Lanternas {
    const val GANHO = 1.9f
    const val SIGMA_DP = 4.3f
    /** Duração da saída com animações normais (as lanternas somem lá em cima e o selo desbota). */
    const val SAIDA_MS = 2200
    /** Momento da saída (fração) em que o selo carimba e em que as lanternas fazem o sopro. */
    const val K_SELO = 0.42f
    const val K_SOPRO = 0.18f

    private val PAPEL_FUNDO = Color(0xFF7E0D10)
    private val PAPEL = Color(0xFFD9271A)
    private val MIOLO = Color(0xFFFF9A3D)
    private val VARETA = Color(0xFF5A0A0C)
    val SELO = Color(0xFFB3201A)

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarLanternas", "shader ok") }
            .onFailure { android.util.Log.e("AguiarLanternas", "shader falhou: " + it.message) }
            .isSuccess
    }

    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    fun suave(k: Float): Float {
        val x = k.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    /** Quanto da luz do papel ainda fica na saída: recolhe nos primeiros 40%. Puro. */
    fun fica(k: Float) = 1f - suave(k / 0.4f)

    /** Tamanho de cada lanterna em dp: acompanha a espessura, entre 26 e 52. Puro. */
    fun tamanhoLanternaDp(baseDp: Float) = (baseDp * 4.6f).coerceIn(26f, 52f)

    /** Tamanho do selo 福 em dp: entre 34 e 56, × ajuste. Puro. */
    fun tamanhoSeloDp(baseDp: Float, ajuste: Float) = (baseDp * 5.4f).coerceIn(34f, 56f) * ajuste

    /** Distância entre as varetas ao longo do traço, em dp. Puro. */
    fun passoVaretaDp(esc: Float) = 7f * esc

    /** "Passa e volta" do nascer da lanterna (0 → 1, com 1,1 no meio). Puro. */
    fun saiVolta(k: Float): Float {
        val x = k.coerceIn(0f, 1f) - 1f
        return 1f + 2.5f * x * x * x + 1.5f * x * x
    }

    // ---- arte -------------------------------------------------------------------------------
    @Volatile var lanterna: ImageBitmap? = null; private set

    fun preparar(ctx: Context) {
        if (lanterna == null) lanterna = runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.lanternas_lanterna)?.asImageBitmap()
        }.getOrNull()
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

    private fun afina(s: Float, total: Float) = minOf(1f, (s / total) / 0.05f, (1f - s / total) / 0.10f).coerceAtLeast(0.5f)

    /** Chama [bloco] a cada vareta: centro, tangente e posição (0 → 1) ao longo do traço. */
    private inline fun varetas(t: List<Ponto>, passo: Float, bloco: (x: Float, y: Float, tx: Float, ty: Float, u: Float) -> Unit) {
        val total = comprimento(t)
        if (total < passo) return
        var alvo = passo * 0.6f
        var s = 0f
        for (i in 1 until t.size) {
            val a = t[i - 1]; val b = t[i]
            val seg = hypot(b.x - a.x, b.y - a.y)
            while (seg > 0f && alvo <= s + seg && alvo < total - passo * 0.4f) {
                val f = (alvo - s) / seg
                bloco(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, (b.x - a.x) / seg, (b.y - a.y) / seg, alvo / total)
                alvo += passo
            }
            s += seg
        }
    }

    /** A máscara do shader: corpo (R), varetas (G) e a posição ao longo do traço (B). [k] < 1 apaga a luz. */
    fun DrawScope.mascara(ts: List<List<Ponto>>, base: Float, k: Float) {
        if (k <= 0.01f) return
        val esc = escala(base / density)
        val passo = passoVaretaDp(esc) * density
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) { drawCircle(Color(k, 0f, 0f), base * 0.85f, Offset(t[0].x, t[0].y)); continue }
            aoLongo(t) { a, b, s, seg, total ->
                val u = ((s + seg) / total).coerceIn(0f, 1f)
                drawLine(Color(k, 0f, u), Offset(a.x, a.y), Offset(b.x, b.y), base * 1.7f * afina(s, total), StrokeCap.Round)
            }
            val meia = base * 0.95f
            varetas(t, passo) { x, y, tx, ty, u ->
                drawLine(Color(k, k, u), Offset(x + ty * meia, y - tx * meia), Offset(x - ty * meia, y + tx * meia), 1.1f * esc * density, StrokeCap.Butt)
            }
        }
    }

    /**
     * Sem shader (Android 12 ou menos, amostras do ✎ Estilo e dos Ajustes): papel vermelho com borda
     * funda, miolo aceso, varetas e o filete de metal. [apagar] 1 → 0 ao sumir.
     */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, apagar: Float, acab: Int) {
        if (apagar <= 0.01f) return
        val met = Bussola.metal(acab)
        val esc = escala(base / density)
        val passo = passoVaretaDp(esc) * density
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                val o = Offset(t[0].x, t[0].y)
                drawCircle(PAPEL_FUNDO.copy(alpha = apagar), base * 0.8f, o)
                drawCircle(MIOLO.copy(alpha = 0.8f * apagar), base * 0.35f, o)
                continue
            }
            for (camada in 0..3) aoLongo(t) { a, b, s, _, total ->
                val (cor, w) = when (camada) {
                    0 -> met.copy(alpha = 0.85f) to base * 1.62f
                    1 -> PAPEL_FUNDO to base * 1.48f
                    2 -> PAPEL to base * 1.12f
                    else -> MIOLO.copy(alpha = 0.75f) to base * 0.5f
                }
                drawLine(cor.copy(alpha = cor.alpha * apagar), Offset(a.x, a.y), Offset(b.x, b.y), w * afina(s, total), StrokeCap.Round)
            }
            val meia = base * 0.7f
            varetas(t, passo) { x, y, tx, ty, _ ->
                drawLine(VARETA.copy(alpha = 0.45f * apagar), Offset(x + ty * meia, y - tx * meia), Offset(x - ty * meia, y + tx * meia), 1.1f * esc * density, StrokeCap.Butt)
            }
        }
    }

    /** Brilho quente redondo (chama, lanterna). */
    fun DrawScope.brilho(c: Offset, r: Float, a: Float) {
        if (a <= 0.005f || r < 1f) return
        drawCircle(
            Brush.radialGradient(
                0f to Color(1f, 0.75f, 0.35f, a.coerceAtMost(1f)), 0.4f to Color(1f, 0.47f, 0.16f, (a * 0.45f).coerceAtMost(1f)), 1f to Color(1f, 0.35f, 0.08f, 0f),
                center = c, radius = r,
            ),
            r, c,
        )
    }

    private val tintaSelo by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    } }

    /** O selo 福: papel vermelho, filete do metal do acabamento, o caractere vazado e falhas de tinta. */
    fun DrawScope.selo(c: Offset, s: Float, al: Float, acab: Int, escuro: Boolean) {
        if (al <= 0.01f || s < 2f) return
        val met = Bussola.metal(acab)
        withTransform({ translate(c.x, c.y); rotate(-5.7f, Offset.Zero) }) {
            drawRoundRect(SELO.copy(alpha = al), Offset(-s / 2, -s / 2), Size(s, s), CornerRadius(s * 0.12f))
            drawRoundRect(
                met.copy(alpha = 0.95f * al), Offset(-s * 0.41f, -s * 0.41f), Size(s * 0.82f, s * 0.82f), CornerRadius(s * 0.07f),
                style = Stroke(maxOf(1.5f, s * 0.05f)),
            )
            tintaSelo.textSize = s * 0.62f
            tintaSelo.color = if (escuro) android.graphics.Color.rgb(246, 234, 214) else android.graphics.Color.rgb(251, 243, 228)
            tintaSelo.alpha = (al * 255).roundToInt().coerceIn(0, 255)
            drawContext.canvas.nativeCanvas.drawText("福", 0f, s * 0.24f, tintaSelo)
            // falhas do carimbo: pontinhos na cor do papel do selo, mais claros
            for (i in 0 until 12) {
                val ang = (i * 2.39f) % 6.28f
                val d = s * (0.2f + 0.27f * ((i * 0.618f) % 1f))
                drawCircle(Color(1f, 0.9f, 0.85f, 0.35f * al), s * 0.016f * (1 + i % 3), Offset(kotlin.math.cos(ang) * d, sin(ang) * d))
            }
        }
    }

    // AGSL: a mesma conta da página de teste. Entrada: R = corpo desfocado, G = varetas e B = posição
    // ao longo do traço, nítidos. Saída pré-multiplicada (o fundo é o do teclado); no escuro o halo
    // vai com alfa 0, isto é, soma luz ao fundo.
    private const val AGSL = """
uniform shader mask;
uniform float tt;
uniform float dpr;
uniform float larg;
uniform float ganho;
uniform float escuro;
uniform float kBri;
uniform float kCha;
uniform float kVar;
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
 float corpo=smoothstep(.40,.47,a);
 float fl=1.;
 if(anima>.5){fl=1.+kCha*(.22*(vn(float2(tt*6.,m.b*5.))-.5)+.12*(vn(float2(tt*13.,3.))-.5));}
 float halo=smoothstep(.04,.42,a)*(1.-corpo);
 float3 fora=float3(0.);float foraA=0.;
 if(escuro>.5){fora=float3(1.,.42,.12)*halo*halo*.55*kBri*fl;}
 else{
  float ta=halo*.22*kBri*fl;
  float sa=.10*smoothstep(.2,.5,mask.eval(fp-float2(1.5,2.5)*esc*dpr).r*ganho)*(1.-corpo);
  fora=float3(1.,.78,.55)*ta;foraA=ta+sa*(1.-ta);
 }
 if(corpo<.003){return half4(half3(fora),half(foraA));}
 float2 q=fp/dpr;
 float3 borda=float3(.50,.05,.06);float3 meio=float3(.86,.15,.10);float3 miolo=float3(1.,.60,.24);
 float3 col=mix(borda,meio,smoothstep(.44,.66,a));
 col=mix(col,miolo,smoothstep(.66,1.15,a)*(.35+.65*kBri)*clamp(fl,0.,1.2));
 float fib=fbm(q*float2(.45,.12)/esc)*.6+fbm(q/(2.2*esc)+3.1)*.4;
 col*=.86+.24*fib;
 col*=1.-.5*m.g*kVar;
 float fil=smoothstep(.40,.43,a)*(1.-smoothstep(.45,.50,a));
 col=mix(col,float3(metal)*(.85+.3*vn(q*.6)),fil*.85);
 col=clamp(col,0.,1.);
 return half4(half3(col*corpo+fora*(1.-corpo)),half(corpo+foraA*(1.-corpo)));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)
        private fun matriz(vararg m: Float) = ColorMatrixColorFilter(ColorMatrix(m))
        private val soR = matriz(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        private val soGB = matriz(0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        fun efeito(densidade: Float, baseDp: Float, tempo: Float, acab: Int, escuro: Boolean, animar: Boolean): RenderEffect {
            val sigma = SIGMA_DP * escala(baseDp)
            val raio = ((sigma * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val luz = RenderEffect.createColorFilterEffect(soR, RenderEffect.createBlurEffect(raio, raio, Shader.TileMode.DECAL))
            val nitido = RenderEffect.createColorFilterEffect(soGB)
            val soma = RenderEffect.createBlendModeEffect(luz, nitido, BlendMode.PLUS)
            val e = EstiloTraco.LANTERNAS
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("escuro", if (escuro) 1f else 0f)
            shader.setFloatUniform("kBri", AjustesEfeito.valor(e, "brilho"))
            shader.setFloatUniform("kCha", AjustesEfeito.valor(e, "chama"))
            shader.setFloatUniform("kVar", AjustesEfeito.valor(e, "varetas"))
            shader.setFloatUniform("anima", if (animar) 1f else 0f)
            val m = Bussola.metal(acab)
            shader.setFloatUniform("metal", m.red, m.green, m.blue)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }
}

/**
 * A saída das Lanternas: lanternas que nascem ao longo da letra e sobem balançando, e o selo 福 ao
 * lado da letra. Arrays fixos; o tempo é o do relógio mágico.
 */
class SoltarLanternas(val capacidade: Int = 12) {
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val atraso = FloatArray(capacidade)
    private val fase = FloatArray(capacidade)
    private val tam = FloatArray(capacidade)
    private val sobe = FloatArray(capacidade)
    private var n = 0
    private var x1 = 0f
    private var y1 = 0f
    private var t0 = -1L
    private var semente = 1987

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun virar(tracos: List<List<Ponto>>, lanternas: Int, agoraMs: Long) {
        var mx = -Float.MAX_VALUE; var my = -Float.MAX_VALUE
        for (t in tracos) for (p in t) { mx = maxOf(mx, p.x); my = maxOf(my, p.y) }
        if (mx == -Float.MAX_VALUE) return
        x1 = mx; y1 = my
        val q = lanternas.coerceIn(0, capacidade)
        val pts = KitsuneBi.pontosAoLongo(tracos, q)
        n = pts.size
        for ((i, p) in pts.withIndex()) {
            x[i] = p.x; y[i] = p.y
            atraso[i] = 0.06f + (i.toFloat() / maxOf(1, q)) * 0.14f + sorteio() * 0.05f
            fase[i] = sorteio() * 6.28f; tam[i] = 0.85f + sorteio() * 0.3f; sobe[i] = 0.8f + sorteio() * 0.4f
        }
        t0 = agoraMs
    }

    fun parar() { t0 = -1L; n = 0 }

    fun desenhar(scope: DrawScope, agoraMs: Long, baseDp: Float, escuro: Boolean, acab: Int) = with(scope) {
        if (t0 < 0) return@with
        val k = (agoraMs - t0) / Lanternas.SAIDA_MS.toFloat()
        if (k >= 1f) { parar(); return@with }
        val esc = Lanternas.escala(baseDp)
        val tamPx = Lanternas.tamanhoLanternaDp(baseDp) * density
        val img = Lanternas.lanterna
        val kBri = AjustesEfeito.valor(EstiloTraco.LANTERNAS, "brilho")
        with(Lanternas) {
            for (i in 0 until n) {
                val kk = ((k - atraso[i]) / (1f - atraso[i])).coerceAtLeast(0f)
                if (kk <= 0f) continue
                val nasce = saiVolta((kk / 0.22f).coerceAtMost(1f))
                val sb = ((kk - 0.18f) / 0.82f).coerceAtLeast(0f)
                val subida = sb * sb * size.height * 0.55f * sobe[i]
                val bal = sin(fase[i] + agoraMs / 420f) * (4f + 6f * sb) * esc * density
                val c = Offset(x[i] + bal, y[i] - subida)
                val al = (kk / 0.08f).coerceAtMost(1f) * (1f - ((kk - 0.7f) / 0.3f).coerceAtLeast(0f))
                val s = tamPx * tam[i] * nasce.coerceAtLeast(0f)
                val tr = 0.85f + 0.15f * sin(agoraMs / 90f + fase[i] * 3f)
                brilho(c, s * 1.15f, (if (escuro) 0.55f else 0.30f) * al * tr * (0.5f + kBri))
                if (img != null && s > 1f) {
                    val giro = bal / density * 0.7f / esc
                    withTransform({ rotate(giro, c) }) {
                        drawImage(
                            img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                            dstOffset = IntOffset((c.x - s / 2f).roundToInt(), (c.y - s / 2f).roundToInt()), dstSize = IntSize(s.roundToInt(), s.roundToInt()),
                            alpha = al.coerceIn(0f, 1f),
                        )
                    }
                }
            }
            // selo 福 ao lado da letra (canto de baixo à direita): bate apertando e desbota no fim
            val ks = (k - Lanternas.K_SELO) / (1f - Lanternas.K_SELO)
            if (ks > 0f) {
                val s0 = tamanhoSeloDp(baseDp, AjustesEfeito.valor(EstiloTraco.LANTERNAS, "selo")) * density
                val bate = if (ks < 0.08f) 1.5f - 0.5f * (ks / 0.08f) else 1f - 0.03f * sin(((ks - 0.08f) / 0.12f).coerceAtMost(1f) * Math.PI.toFloat())
                val al = (ks / 0.05f).coerceAtMost(1f) * (1f - ((ks - 0.72f) / 0.28f).coerceAtLeast(0f))
                val cx = (x1 + s0 * 0.55f).coerceIn(s0 * 0.6f, size.width - s0 * 0.6f)
                val cy = (y1 - s0 * 0.3f).coerceIn(s0 * 0.6f, size.height - s0 * 0.6f)
                selo(Offset(cx, cy), s0 * bate, al * 0.94f, acab, escuro)
            }
        }
    }
}

/**
 * Sons das Lanternas (SoundCraft, `arte-teclado/sons/sons-lanternas.session`): vela em laço cujo
 * volume segue a velocidade do dedo, sopro com sino quando as lanternas sobem e o carimbo das teclas
 * no selo. Só toca com "Som das teclas" ligado e o ajuste "Som de vela e sino" em Ligado.
 */
object SomLanternas {
    @Volatile private var pool: SoundPool? = null
    private var idVela = 0
    private var idSubir = 0
    @Volatile private var pronto = false
    private var tocando = 0
    private var volAtual = 0f

    @Synchronized
    fun preparar(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
        p.setOnLoadCompleteListener { _, _, st -> if (st == 0) pronto = true }
        idVela = p.load(ctx.applicationContext, dev.patrickgold.florisboard.R.raw.lanternas_vela, 1)
        idSubir = p.load(ctx.applicationContext, dev.patrickgold.florisboard.R.raw.lanternas_subir, 1)
        pool = p
    }

    private fun volumeTeclas(): Float? {
        if (!AjustesEfeito.sim(EstiloTraco.LANTERNAS, "som")) return null
        val prefs by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        if (!prefs.inputFeedback.audioEnabled.get()) return null
        return prefs.inputFeedback.audioVolume.get() / 100f
    }

    /** Volume alvo da vela pela velocidade do dedo (dp por quadro de 16 ms). Puro. */
    fun alvo(dpPorQuadro: Float, volume: Float) = (minOf(1f, dpPorQuadro * 0.3f) * volume * 0.35f).coerceIn(0f, 1f)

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
        if (tocando == 0 && pronto) tocando = p.play(idVela, 0f, 0f, 1, -1, 1f)
        if (tocando != 0) p.setVolume(tocando, volAtual, volAtual)
    }

    fun parar() {
        val p = pool ?: return
        if (tocando != 0) { p.stop(tocando); tocando = 0 }
        volAtual = 0f
    }

    /** O sopro com sino quando as lanternas sobem e, depois, o carimbo do selo. */
    fun virar(comLanternas: Boolean) {
        val vol = volumeTeclas() ?: return
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        val ms = Lanternas.SAIDA_MS
        if (comLanternas) h.postDelayed({
            val p = pool
            if (p != null && pronto) p.play(idSubir, vol * 0.45f, vol * 0.45f, 1, 0, 0.96f + (System.nanoTime() % 80) / 1000f)
        }, (ms * Lanternas.K_SOPRO).toLong())
        h.postDelayed({ br.com.aguiarsensei.visual.SonsTeclado.tocar(br.com.aguiarsensei.visual.SomTecla.CARIMBO, vol * 0.8f) }, (ms * Lanternas.K_SELO).toLong())
    }
}

/** As camadas das Lanternas no quadro (Android 13+): o papel aceso (máscara + shader). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasLanternas(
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
    val ef = remember { Lanternas.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    fun fica() = if (saindo.isEmpty()) 1f else if (animar) Lanternas.fica(1f - fade.value) else fade.value
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            renderEffect = ef.efeito(density, base / density, tempo(), acabamento, escuro, animar).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value
            with(Lanternas) {
                if (saindo.isNotEmpty()) mascara(saindo, base, if (animar) sqrt(fica()) else fica())
                mascara(tracos + listOf(atual.toList()), base, opAtivos.value)
            }
        }
    }
}

/** Chama na ponta do dedo, lanternas, selo e som, por cima de tudo (vale também sem shader). */
@Composable
fun LanternasNoQuadro(soltar: SoltarLanternas, relogio: State<Long>, atual: List<Ponto>, espessura: Float, acabamento: Int, escuro: Boolean) {
    DisposableEffect(Unit) { onDispose { SomLanternas.parar() } }
    Canvas(Modifier.fillMaxSize()) {
        val agora = relogio.value
        val n = atual.size
        val vivo = n > 0 && System.currentTimeMillis() - atual[n - 1].t < 120
        val vel = if (n >= 2) {
            val a = atual[n - 2]; val b = atual[n - 1]
            hypot(b.x - a.x, b.y - a.y) / density / ((b.t - a.t).coerceAtLeast(1L) / 16.7f)
        } else 0f
        SomLanternas.escrever(if (vivo) vel else 0f)
        val base = espessura * TanabataLuz.ESCALA_ESPESSURA
        val kCha = AjustesEfeito.valor(EstiloTraco.LANTERNAS, "chama")
        if (n > 0 && kCha > 0f) with(Lanternas) {
            val p = atual[n - 1]
            val tr = 0.75f + 0.25f * sin(agora / 55f) * sin(agora / 131f)
            brilho(Offset(p.x, p.y), (base * 2.2f + 6f * density) * (0.9f + 0.1f * tr), (if (escuro) 0.6f else 0.35f) * kCha * 1.6f * tr)
        }
        soltar.desenhar(this, agora, base / density, escuro, acabamento)
    }
}
