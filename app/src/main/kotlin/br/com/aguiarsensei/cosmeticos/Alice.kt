package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import dev.patrickgold.florisboard.R
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 🖋 Alice (Aguiarsensei_teclado 0.1.12, cosmético do artefato "Alice no País das Maravilhas").
 * O traço é a cauda listrada do Gato de Cheshire, em gravura vitoriana: pelo na borda, fios de
 * buril e um filete do metal do acabamento; as listras somem e voltam. Ao virar letra a escrita
 * some a partir da ponta da cauda, o gato aparece e desaparece na ordem do livro ("beginning with
 * the end of the tail, and ending with the grin"): cauda, corpo, olhos e, por último, o sorriso.
 * Degrau Traço: sem som e sem selo. Aprovado na página de teste ("Alice: teste do traço").
 *
 * Arte: `res/drawable-nodpi/alice_*.webp`, feita por código (escultura 3D gravada em linhas):
 * `../arte-teclado/alice/gato.html` + `gerar.mjs`.
 *
 * Caminho (Android 13+): máscara nítida (R = corpo, G = buril, B = listras) → soma do R desfocado
 * com G e B nítidos → shader AGSL; o gato é outro shader, com as três camadas da arte.
 */
object Alice {
    // O ajuste em 50% dá a aparência aprovada pelo professor (listras 0,9 e buril 0,6); 0% desliga e 100% é o máximo.
    fun forcaListras(v: Float) = 1f - (1f - v.coerceIn(0f, 1f)).pow(3.3219f)
    fun forcaBuril(v: Float) = 1f - (1f - v.coerceIn(0f, 1f)).pow(1.3219f)

    const val GANHO = 1.9f
    const val SIGMA_DP = 4.6f
    /** A saída mais longa (ajuste "Quanto o sorriso demora" em 100%). */
    const val SAIDA_MAX_MS = 3800
    const val LARG_ARTE = 756f
    const val ALT_ARTE = 720f

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL); RuntimeShader(AGSL_GATO) }
            .onSuccess { android.util.Log.i("AguiarAlice", "shader ok") }
            .onFailure { android.util.Log.e("AguiarAlice", "shader falhou: " + it.message) }
            .isSuccess
    }

    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    fun ss(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Duração da saída, do ajuste do sorriso (0 → 1). Puro. */
    fun saidaMs(fica: Float) = 2400 + (1400 * fica.coerceIn(0f, 1f)).roundToInt()

    /** Quanto da escrita já sumiu (0 → 1), da ponta da cauda em diante. Puro. */
    fun escritaSumida(ms: Float) = ss(0f, 900f, ms)

    /** Corpo, olhos e sorriso num instante da saída. */
    class Momento(val corpo: Float, val olhos: Float, val sorriso: Float)

    /** Puro (AliceTest). */
    fun momento(ms: Float, fica: Float): Momento {
        val total = saidaMs(fica).toFloat()
        val fimCorpo = total - (1400f * fica + 500f)
        return Momento(
            corpo = 1.15f * if (ms < 1250f) ss(350f, 1150f, ms) else 1f - ss(1300f, fimCorpo, ms),
            olhos = ss(250f, 600f, ms) * (1f - ss(fimCorpo - 140f, fimCorpo + 120f, ms)),
            sorriso = ss(450f, 800f, ms) * (1f - ss(total - 420f, total, ms)),
        )
    }

    // ---- arte -------------------------------------------------------------------------------
    class Arte(val gato: Bitmap, val olhos: Bitmap, val sorriso: Bitmap)
    @Volatile private var dia: Arte? = null
    @Volatile private var noite: Arte? = null

    fun arte(escuro: Boolean) = if (escuro) noite else dia

    /** Só a arte do tema em uso (~6,5 MB); a do outro tema é solta. Chamar fora da linha da tela. */
    @Synchronized
    fun preparar(ctx: Context, escuro: Boolean) {
        if (arte(escuro) != null) return
        fun ler(id: Int) = BitmapFactory.decodeResource(ctx.resources, id)
        val nova = runCatching {
            Arte(
                ler(if (escuro) R.drawable.alice_gato_noite else R.drawable.alice_gato_dia),
                ler(R.drawable.alice_olhos),
                ler(if (escuro) R.drawable.alice_sorriso_noite else R.drawable.alice_sorriso_dia),
            )
        }.getOrNull()
        if (escuro) { noite = nova; dia = null } else { dia = nova; noite = null }
    }

    // ---- a cauda ----------------------------------------------------------------------------
    fun comprimento(t: List<Ponto>): Float {
        var s = 0f
        for (i in 1 until t.size) s += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
        return s
    }

    private fun hz(n: Float): Float { val v = sin(n * 127.1f + 11.7f) * 43758.547f; return v - floor(v) }

    /** Pontos a cada [passo] px a partir de [ini]: x, y, tangente x, tangente y, distância (5 números por ponto). Puro. */
    fun amostrar(t: List<Ponto>, passo: Float, ini: Float): FloatArray {
        val total = comprimento(t)
        val n = if (total <= ini || passo <= 0f) 0 else ((total - ini) / passo).toInt() + 1
        val q = FloatArray(n * 5)
        var k = 0; var acc = 0f; var prox = ini
        for (i in 1 until t.size) {
            val a = t[i - 1]; val b = t[i]
            val seg = hypot(b.x - a.x, b.y - a.y)
            while (seg > 0f && prox <= acc + seg && k < n) {
                val f = (prox - acc) / seg
                q[k * 5] = a.x + (b.x - a.x) * f; q[k * 5 + 1] = a.y + (b.y - a.y) * f; q[k * 5 + 4] = prox
                k++; prox = ini + k * passo
            }
            acc += seg
        }
        for (i in 0 until k) {
            val a = maxOf(0, i - 2) * 5; val b = minOf(k - 1, i + 2) * 5
            val dx = q[b] - q[a]; val dy = q[b + 1] - q[a + 1]
            val l = hypot(dx, dy).let { if (it < 1e-3f) 1f else it }
            q[i * 5 + 2] = dx / l; q[i * 5 + 3] = dy / l
        }
        return if (k == n) q else q.copyOf(k * 5)
    }

    private const val NIVEIS = 8
    private val faixas = Array(NIVEIS + 1) { Path() }
    private val fios = Path()

    private fun largura(d: Float, ini: Float, total: Float, base: Float) =
        minOf(1f, 0.45f + (d - ini) / (base * 4f), 0.62f + (total - d) / (base * 3f)).coerceAtLeast(0.4f)

    /** Para cada traço: quanto dele (0 → 1) já sumiu quando [q] da escrita inteira sumiu. Puro. */
    fun sumidoPorTraco(comprimentos: List<Float>, q: Float): List<Float> {
        val tot = comprimentos.sum()
        var acc = 0f
        return comprimentos.map { l ->
            val v = if (q >= 1f) 1f else if (l > 0f) ((q * tot - acc) / l).coerceIn(0f, 1f) else if (q * tot > acc) 1f else 0f
            acc += l
            v
        }
    }

    private fun corPelo(escuro: Boolean) = if (escuro) Color(0.80f, 0.73f, 0.88f) else Color(0.105f, 0.078f, 0.15f)

    /** Pelos soltos da borda (por baixo do corpo e fora do shader, para ficarem nítidos). */
    fun DrawScope.pelos(ts: List<List<Ponto>>, base: Float, k: Float, sumida: Float, escuro: Boolean, kPelo: Float) {
        if (k <= 0.01f || kPelo <= 0f) return
        val e = escala(base / density) * density
        val dp = 2f * e
        val w = base * 0.8f
        val some = sumidoPorTraco(ts.map { comprimento(it) }, sumida)
        fios.reset()
        for ((ti, t) in ts.withIndex()) {
            if (t.size < 2 || some[ti] >= 1f) continue
            val total = comprimento(t); val ini = some[ti] * total
            val q = amostrar(t, dp, ini)
            for (i in 0 until q.size / 5) {
                val x0 = q[i * 5]; val y0 = q[i * 5 + 1]; val tx = q[i * 5 + 2]; val ty = q[i * 5 + 3]; val d = q[i * 5 + 4]
                val n = (d / dp).roundToInt(); val ww = w * largura(d, ini, total, base)
                for (lado in 0..1) {
                    val l = lado * 2 - 1
                    val c = (1.2f + 3.2f * hz(n * 2f + l)) * e * (0.4f + 1.2f * kPelo)
                    val nx = -ty * l; val ny = tx * l
                    val x = x0 + nx * ww * 0.8f; val y = y0 + ny * ww * 0.8f
                    val m = ww * 0.2f + c * 0.5f; val f = ww * 0.2f + c * 0.65f
                    fios.moveTo(x, y)
                    fios.quadraticTo(x + nx * m + tx * c * 0.5f, y + ny * m + ty * c * 0.5f, x + nx * f + tx * c * 1.7f, y + ny * f + ty * c * 1.7f)
                }
            }
        }
        drawPath(fios, corPelo(escuro).copy(alpha = 0.8f * k), style = Stroke(0.85f * sqrt(e * density)))
    }

    /** A máscara do shader: corpo (R), fios de buril (G) e listras (B). [sumida] apaga a partir do começo. */
    fun DrawScope.mascara(ts: List<List<Ponto>>, base: Float, k: Float, sumida: Float, tempo: Float, escuro: Boolean, kSome: Float, kBuril: Float) {
        if (k <= 0.01f) return
        val e = escala(base / density) * density
        val dp = 2f * e
        val w = base * 0.8f
        val per = 24f * e
        val some = sumidoPorTraco(ts.map { comprimento(it) }, sumida)
        for (f in faixas) f.reset()
        fios.reset()
        for ((ti, t) in ts.withIndex()) {
            if (t.isEmpty() || some[ti] >= 1f) continue
            val total = comprimento(t)
            if (t.size == 1 || total < 3f) { drawCircle(Color(k, 0f, 0f), base * 0.95f, Offset(t[0].x, t[0].y)); continue }
            val ini = some[ti] * total
            val q = amostrar(t, dp, ini)
            val n = q.size / 5
            for (i in 1 until n) drawLine(
                Color(k, 0f, 0f), Offset(q[i * 5 - 5], q[i * 5 - 4]), Offset(q[i * 5], q[i * 5 + 1]),
                2f * w * largura(q[i * 5 + 4], ini, total, base), StrokeCap.Round,
            )
            for (i in 0 until n) {
                val x0 = q[i * 5]; val y0 = q[i * 5 + 1]; val tx = q[i * 5 + 2]; val ty = q[i * 5 + 3]; val d = q[i * 5 + 4]
                val v = 0.5f + 0.5f * sin(d * 0.016f / e - tempo * 1.3f)
                val visivel = 1f - kSome * v * v * v
                val l = sin(d / per * 6.2832f) * 0.9f + (if (escuro) 0.2f else 0.42f) + (hz(floor(d / per)) - 0.5f) * 0.5f
                val nivel = ((l * 1.6f).coerceIn(0f, 1f) * visivel * NIVEIS).roundToInt()
                if (nivel > 0) {
                    faixas[nivel].moveTo(x0 - ty * w * 2.1f, y0 + tx * w * 2.1f)
                    faixas[nivel].quadraticTo(x0 + tx * w * 1.1f, y0 + ty * w * 1.1f, x0 + ty * w * 2.1f, y0 - tx * w * 2.1f)
                }
                if (kBuril > 0f) for (j in 0..1) {
                    val m = (d / dp).roundToInt()
                    val o = hz(m * 3f + j * 57f) * 2f - 1f
                    val c = (5f + 5f * hz(m + j * 31f)) * e
                    val x = x0 - ty * o * w * 0.8f; val y = y0 + tx * o * w * 0.8f
                    fios.moveTo(x, y)
                    fios.lineTo(x + tx * c - ty * o * c * 0.32f, y + ty * c + tx * o * c * 0.32f)
                }
            }
        }
        val soma = androidx.compose.ui.graphics.BlendMode.Plus
        for (i in 1..NIVEIS) drawPath(faixas[i], Color(0f, 0f, 0.784f * k * i / NIVEIS), style = Stroke(dp * 1.25f), blendMode = soma)
        if (kBuril > 0f) drawPath(fios, Color(0f, 0.8f * k, 0f), style = Stroke(0.75f * sqrt(e * density)), blendMode = soma)
    }

    /** Sem shader (Android 12 ou menos, amostras): contorno, filete, pelo creme e listras. [apagar] 1 → 0 ao sumir. */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, apagar: Float, acab: Int, escuro: Boolean) {
        if (apagar <= 0.01f) return
        val e = escala(base / density) * density
        val claro = if (escuro) Color(0.93f, 0.87f, 0.90f) else Color(0.90f, 0.80f, 0.84f)
        val lis = if (escuro) Color(0.30f, 0.20f, 0.47f) else Color(0.14f, 0.10f, 0.22f)
        val camadas = listOf(corPelo(escuro) to 1.75f, Bussola.metal(acab) to 1.5f, claro to 1.3f)
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) { drawCircle(corPelo(escuro).copy(alpha = apagar), base * 0.8f, Offset(t[0].x, t[0].y)); continue }
            val total = comprimento(t)
            val q = amostrar(t, 2f * e, 0f)
            for ((cor, larg) in camadas) for (i in 1 until q.size / 5) drawLine(
                cor.copy(alpha = apagar), Offset(q[i * 5 - 5], q[i * 5 - 4]), Offset(q[i * 5], q[i * 5 + 1]),
                base * larg * largura(q[i * 5 + 4], 0f, total, base), StrokeCap.Round,
            )
            for (i in 0 until q.size / 5) {
                if (sin(q[i * 5 + 4] / (24f * e) * 6.2832f) < -0.15f) continue
                val m = base * 0.62f * largura(q[i * 5 + 4], 0f, total, base)
                val nx = q[i * 5 + 3] * m; val ny = q[i * 5 + 2] * m
                drawLine(lis.copy(alpha = apagar), Offset(q[i * 5] - nx, q[i * 5 + 1] + ny), Offset(q[i * 5] + nx, q[i * 5 + 1] - ny), 2.4f * e, StrokeCap.Butt)
            }
        }
    }

    private const val RUIDO = """
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
"""

    // AGSL: a mesma conta da página de teste (y para baixo). Saída pré-multiplicada: o fundo é o do
    // teclado; no escuro o luar violeta vai com alfa 0 (soma luz ao fundo).
    private const val AGSL = """
uniform shader mask;
uniform float dpr;
uniform float larg;
uniform float ganho;
uniform float escuro;
uniform float kLis;
uniform float kPel;
uniform float kBur;
uniform half3 metal;
$RUIDO
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<4;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
half4 main(float2 fp){
 float esc=clamp(larg/6.,.6,2.2);
 half4 m=mask.eval(fp);
 float a0=m.r*ganho;
 float som=0.;
 float3 fora=float3(0.);
 if(escuro>.5){fora=float3(.20,.14,.42)*smoothstep(.02,.4,a0)*.45;}
 else{som=.14*smoothstep(.1,.6,mask.eval(fp-float2(1.5,2.5)*esc*dpr).r*ganho);}
 if(a0<.18){return half4(half3(fora),half(som));}
 float2 q=fp/dpr;float h=1.5*dpr;
 float2 g=float2(mask.eval(fp+float2(h,0.)).r-mask.eval(fp-float2(h,0.)).r,mask.eval(fp+float2(0.,h)).r-mask.eval(fp-float2(0.,h)).r);
 float2 nn=g/(length(g)+1e-3);float2 tg=float2(-nn.y,nn.x);
 float fio=vn(float2(dot(q,tg)*1.15/esc,dot(q,nn)*.22/esc))*.7+vn(q*1.3/esc)*.3;
 float a=clamp(a0+(fio-.5)*.22*kPel*(1.-smoothstep(.75,1.1,a0)),0.,1.3);
 float corpo=smoothstep(.36,.44,a);
 float3 tinta=mix(float3(.105,.078,.15),float3(.965,.91,.82),escuro);
 float vol=smoothstep(.40,1.05,a);
 float luz=clamp(.5+.5*dot(nn,float2(.6,.8))*(1.-vol*.7),0.,1.);
 float manchas=fbm(q*.06+3.);
 float3 clara=mix(float3(.93,.86,.87),float3(.88,.70,.76),manchas*.8);float3 funda=float3(.40,.31,.52);
 float3 lisC=float3(.12,.085,.19);
 if(escuro>.5){clara=mix(float3(.96,.91,.86),float3(.86,.78,.93),manchas);funda=float3(.47,.38,.64);lisC=mix(float3(.19,.12,.33),float3(.33,.22,.50),luz);}
 float3 col=mix(funda,clara,clamp(.10+.55*vol+.55*luz,0.,1.));
 float lis=smoothstep(.18,.50,m.b+(fio-.5)*.5*step(.02,m.b))*kLis;
 col=mix(col,lisC,lis);
 float3 lin;
 if(escuro>.5){lin=mix(col*.55,mix(col,float3(1.,.95,.88),.55*lis),lis);}
 else{lin=mix(mix(col,tinta,.75),float3(.62,.50,.70),lis*.75);}
 col=mix(col,lin,m.g*kBur);
 float fil=smoothstep(.47,.53,a)*(1.-smoothstep(.60,.72,a));
 col=mix(col,float3(metal)*(.75+.5*vn(q*.6)),fil*.6*(.35+.65*luz));
 float con=1.-smoothstep(.43,.52,a);col=mix(col,tinta,con*mix(.9,.5,escuro));
 col=clamp(col,0.,1.);
 return half4(half3(col*corpo+fora*(1.-corpo)),half(corpo+som*(1.-corpo)));
}
"""

    // O gato, nas coordenadas da arte (756 × 720). A ordem do sumiço vai de 0 (a boca) a 1 (a ponta da cauda).
    private const val AGSL_GATO = """
uniform shader gato;
uniform shader olhos;
uniform shader sorriso;
uniform half3 metal;
uniform float kg;
uniform float ko;
uniform float ks;
uniform float forca;
$RUIDO
half4 main(float2 fp){
 float2 w=float2(fp.x/.6-570.,560.-fp.y/.6)/300.;
 float d=length(float2(w.x*.85,w.y+.35))/2.1*.62;
 float cau=w.y>.45?smoothstep(1.03,1.07,w.x):smoothstep(1.12,1.24,w.x+max(0.,-1.2-w.y)*.6);
 float ord=mix(d,.66+.34*clamp((w.y+1.9)/3.3,0.,1.),cau);
 ord=max(ord+(vn(w*9.+40.)*.6+vn(w*26.+90.)*.4-.5)*.16,0.);
 float v=(1.-smoothstep(kg-.05,kg+.05,ord*.95+.05))*smoothstep(0.,.06,kg);
 float pe=smoothstep(-2.12,-1.72,w.y+.12*vn(w*8.+20.));
 float4 c=float4(gato.eval(fp))*v*pe;
 float4 e=float4(olhos.eval(fp));float l=dot(e.rgb,float3(.4,.45,.15));
 e.rgb=min(mix(e.rgb,float3(metal)*l*1.55*e.a+float3(max(0.,l-.8)),.75*step(.02,l)),float3(e.a));
 e*=ko;float4 s=float4(sorriso.eval(fp))*ks;
 c=e+c*(1.-e.a);c=s+c*(1.-s.a);
 return half4(c*forca);
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)
        private fun matriz(vararg m: Float) = ColorMatrixColorFilter(ColorMatrix(m))
        private val soR = matriz(1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        private val soGB = matriz(0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        fun efeito(densidade: Float, baseDp: Float, acab: Int, escuro: Boolean): RenderEffect {
            val sigma = SIGMA_DP * escala(baseDp)
            val raio = ((sigma * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val corpo = RenderEffect.createColorFilterEffect(soR, RenderEffect.createBlurEffect(raio, raio, Shader.TileMode.DECAL))
            val soma = RenderEffect.createBlendModeEffect(corpo, RenderEffect.createColorFilterEffect(soGB), BlendMode.PLUS)
            val e = EstiloTraco.ALICE
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("escuro", if (escuro) 1f else 0f)
            shader.setFloatUniform("kLis", forcaListras(AjustesEfeito.valor(e, "listras")))
            shader.setFloatUniform("kPel", AjustesEfeito.valor(e, "pelo"))
            shader.setFloatUniform("kBur", forcaBuril(AjustesEfeito.valor(e, "buril")))
            val m = Bussola.metal(acab)
            shader.setFloatUniform("metal", m.red, m.green, m.blue)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }

    /** O pincel do gato; refaz as entradas só quando a arte muda de tema. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class PincelGato {
        private val shader = RuntimeShader(AGSL_GATO)
        private val tinta = Paint(Paint.ANTI_ALIAS_FLAG)
        private var da: Arte? = null

        fun tinta(a: Arte, m: Momento, forca: Float, acab: Int): Paint {
            if (da !== a) {
                for ((nome, b) in listOf("gato" to a.gato, "olhos" to a.olhos, "sorriso" to a.sorriso)) {
                    shader.setInputShader(nome, BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
                }
                da = a
            }
            val c = Bussola.metal(acab)
            shader.setFloatUniform("metal", c.red, c.green, c.blue)
            shader.setFloatUniform("kg", m.corpo)
            shader.setFloatUniform("ko", m.olhos)
            shader.setFloatUniform("ks", m.sorriso)
            shader.setFloatUniform("forca", forca)
            tinta.shader = shader
            return tinta
        }
    }
}

/** A saída da Alice: o gato no lugar da letra. O tempo é o do relógio mágico. */
class SoltarGato {
    private var cx = 0f
    private var cy = 0f
    private var t0 = -1L
    private var forca = 1f
    private var pincel: Any? = null
    private val comum = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val alvo = RectF()

    fun virar(tracos: List<List<Ponto>>, agoraMs: Long) {
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (t in tracos) for (p in t) { x0 = minOf(x0, p.x); y0 = minOf(y0, p.y); x1 = maxOf(x1, p.x); y1 = maxOf(y1, p.y) }
        if (x1 < x0) return
        cx = (x0 + x1) / 2f; cy = (y0 + y1) / 2f
        t0 = agoraMs; forca = 1f
    }

    /** [ocupado]: o aluno já começou a próxima letra; o gato vira um fantasma para não atrapalhar. */
    fun desenhar(scope: DrawScope, agoraMs: Long, escuro: Boolean, acab: Int, ocupado: Boolean) = with(scope) {
        if (t0 < 0) return@with
        val fica = AjustesEfeito.valor(EstiloTraco.ALICE, "fica")
        val ms = (agoraMs - t0).toFloat()
        if (ms >= Alice.saidaMs(fica)) { t0 = -1L; return@with }
        val arte = Alice.arte(escuro) ?: return@with
        val tam = AjustesEfeito.valor(EstiloTraco.ALICE, "gato")
        if (tam < 0.05f) return@with
        forca += ((if (ocupado) 0.2f else 1f) - forca) * 0.18f
        val h = minOf(size.height * 0.96f, size.width * 0.9f, 420f * density) * tam
        val w = h * Alice.LARG_ARTE / Alice.ALT_ARTE
        val x = if (w >= size.width) size.width / 2f else cx.coerceIn(w / 2f, size.width - w / 2f)
        val y = (if (h >= size.height) size.height / 2f else cy.coerceIn(h / 2f, size.height - h / 2f)) + sin(agoraMs / 700f) * 2f * density
        val m = Alice.momento(ms, fica)
        val c = drawContext.canvas.nativeCanvas
        c.save()
        c.translate(x - w / 2f, y - h / 2f)
        c.scale(w / Alice.LARG_ARTE, w / Alice.LARG_ARTE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Alice.disponivel) {
            val p = pincel as? Alice.PincelGato ?: Alice.PincelGato().also { pincel = it }
            c.drawRect(0f, 0f, Alice.LARG_ARTE, Alice.ALT_ARTE, p.tinta(arte, m, forca, acab))
        } else {
            // Android 12 ou menos: as três camadas só esmaecem, na mesma ordem.
            alvo.set(0f, 0f, Alice.LARG_ARTE, Alice.ALT_ARTE)
            for ((b, k) in listOf(arte.gato to m.corpo, arte.olhos to m.olhos, arte.sorriso to m.sorriso)) {
                comum.alpha = (k * forca * 255).roundToInt().coerceIn(0, 255)
                if (comum.alpha > 0) c.drawBitmap(b, null, alvo, comum)
            }
        }
        c.restore()
    }
}

/** As camadas da Alice no quadro (Android 13+): pelos soltos e, por cima, a cauda (máscara + shader). */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasAlice(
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
    val ef = remember { Alice.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    fun sumida() = if (animar) Alice.escritaSumida((1f - fade.value) * Alice.SAIDA_MAX_MS) else 0f
    fun forca() = if (animar) 1f else fade.value
    Canvas(Modifier.fillMaxSize()) {
        val kPelo = AjustesEfeito.valor(EstiloTraco.ALICE, "pelo")
        with(Alice) {
            if (saindo.isNotEmpty()) pelos(saindo, base, forca(), sumida(), escuro, kPelo)
            pelos(tracos + listOf(atual.toList()), base, opAtivos.value, 0f, escuro, kPelo)
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            renderEffect = ef.efeito(density, base / density, acabamento, escuro).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val kSome = if (animar) AjustesEfeito.valor(EstiloTraco.ALICE, "some") else 0f
            val kBuril = AjustesEfeito.valor(EstiloTraco.ALICE, "buril")
            with(Alice) {
                if (saindo.isNotEmpty()) mascara(saindo, base, forca(), sumida(), tempo(), escuro, kSome, kBuril)
                mascara(tracos + listOf(atual.toList()), base, opAtivos.value, 0f, tempo(), escuro, kSome, kBuril)
            }
        }
    }
}

/** O gato por cima de tudo (vale também sem shader). */
@Composable
fun AliceNoQuadro(soltar: SoltarGato, relogio: State<Long>, tracos: List<List<Ponto>>, atual: List<Ponto>, acabamento: Int, escuro: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        soltar.desenhar(this, relogio.value, escuro, acabamento, ocupado = atual.isNotEmpty() || tracos.isNotEmpty())
    }
}
