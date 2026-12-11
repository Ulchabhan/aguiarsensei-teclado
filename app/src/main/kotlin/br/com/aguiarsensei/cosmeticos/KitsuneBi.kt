package br.com.aguiarsensei.cosmeticos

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 🖋 Kitsune-bi 狐火 (Teclado 0.0.46, cosmético do artefato "Kitsune-men, a máscara de raposa").
 * O traço acende como fogo-fátuo: chamas azuis e frias sobem tremulando de um fio de luz que
 * cintila (o miolo não é sólido, mas nunca cai abaixo de 70%: a letra fica legível). Quando vira
 * letra, o fogo se recolhe e se junta em bolinhas (onibi) que sobem em ziguezague e se apagam.
 * Feito na página de teste (artefato "Kitsune-bi 狐火: teste do traço"), aprovado com os ajustes
 * padrão: chamas 100%, tremor 100%, brilho 100%, névoa 100%, faíscas 40%, 4 bolinhas.
 *
 * Mesmo caminho do [TanabataLuz]: máscara (R luz, G calor, B céu) → desfoque médio em R/G e
 * largo em B → shader AGSL (cada ponto procura o traço logo ABAIXO dele por um caminho torto de
 * ruído: são as chamas) → miolo nítido em Canvas. Tudo escala com a espessura do aluno.
 * Android 13+; antes disso, [desenharSimples].
 */
object KitsuneBi {
    const val K_CHAMA = 1f
    const val K_TREMOR = 1f
    const val K_BRILHO = 1f
    const val K_NEVOA = 1f
    const val K_FAISCAS = 0.4f
    const val BOLINHAS = 4
    /** Ganho da amostra do desfoque médio (o traço fino desfocado é fraco; a página usava 3,4 num desfoque mais largo). */
    const val GANHO = 1.8f

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarKitsune", "shader ok") }
            .onFailure { android.util.Log.e("AguiarKitsune", "shader falhou: " + it.message) }
            .isSuccess
    }

    // Cores (as mesmas da página de teste).
    val CORPO = Color(0xFF2E8CFF)
    val PONTA = Color(0xFF524DFF)
    private val NEVOA = Color(0xFF08122A)
    fun perto(acab: Int) = when (acab) {
        2 -> Color(0xFFBFFFF7)
        1 -> Color(0xFFD1EBFF)
        else -> Color(0xFF8CF2FF)
    }

    /** Escala do fogo pela espessura do aluno (6 na página = espessura padrão 5 dp × 1,2). */
    fun escala(baseDp: Float) = (baseDp / 6f).coerceIn(0.6f, 2.2f)

    /** Ruído 1D suave, 0..1 (cintilar do fio). Puro. */
    fun ruido(x: Float): Float {
        val i = floor(x)
        val f = x - i
        fun h(n: Float): Float { val s = sin(n * 127.1f) * 43758.547f; return s - floor(s) }
        val u = f * f * (3f - 2f * f)
        return h(i) + (h(i + 1f) - h(i)) * u
    }

    /** Brilho do fio num ponto do traço: 0,7..1 com animação, 0,9 parado. Puro. */
    fun cintilar(sDp: Float, tempo: Float, esc: Float, animar: Boolean) =
        if (animar) 0.7f + 0.3f * ruido(sDp / (5f * esc) + tempo * 7f) else 0.9f

    /**
     * [n] pontos espalhados por igual ao longo de todos os traços (onde nascem as bolinhas). Puro.
     */
    fun pontosAoLongo(tracos: List<List<Ponto>>, n: Int): List<Offset> {
        if (n <= 0) return emptyList()
        val comp = tracos.map { t -> (1 until t.size).sumOf { hypot(t[it].x - t[it - 1].x, t[it].y - t[it - 1].y).toDouble() }.toFloat() }
        val total = comp.sum()
        if (total <= 0f) return tracos.firstOrNull { it.isNotEmpty() }?.let { listOf(Offset(it[0].x, it[0].y)) } ?: emptyList()
        val saida = ArrayList<Offset>(n)
        for (k in 0 until n) {
            var alvo = (k + 0.5f) / n * total
            for ((ti, t) in tracos.withIndex()) {
                if (alvo > comp[ti]) { alvo -= comp[ti]; continue }
                var s = 0f
                for (i in 1 until t.size) {
                    val seg = hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
                    if (s + seg >= alvo) {
                        val f = (alvo - s) / seg.coerceAtLeast(1e-3f)
                        saida += Offset(t[i - 1].x + (t[i].x - t[i - 1].x) * f, t[i - 1].y + (t[i].y - t[i - 1].y) * f)
                        break
                    }
                    s += seg
                }
                break
            }
        }
        return saida
    }

    /** O fio de luz (miolo), nítido e cintilando; [luz] 0..1 (apaga ao virar letra). */
    fun DrawScope.fio(ts: List<List<Ponto>>, base: Float, luz: Float, agora: Long, tempo: Float, acab: Int, animar: Boolean) {
        if (luz <= 0.01f) return
        val esc = escala(base / density)
        val frio = lerp(perto(acab), Color.White, 0.45f)
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) { drawCircle(frio.copy(alpha = luz), base * 0.5f, Offset(t[0].x, t[0].y)); continue }
            var total = 0f
            for (i in 1 until t.size) total += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
            var s = 0f
            var w = base * 1.1f
            for (i in 1 until t.size) {
                val a = t[i - 1]; val b = t[i]
                val seg = hypot(b.x - a.x, b.y - a.y)
                w = TanabataLuz.largura(base, seg / (b.t - a.t).coerceAtLeast(1L), 0f, w, density)
                val u = (s + seg / 2) / total.coerceAtLeast(1f)
                val quente = if (animar) TanabataLuz.calor(agora - b.t) else 0f
                val al = luz * cintilar((s + seg / 2) / density, tempo, esc, animar)
                drawLine(lerp(frio, Color.White, quente).copy(alpha = al), Offset(a.x, a.y), Offset(b.x, b.y), w * TanabataLuz.afinar(u), StrokeCap.Round)
                s += seg
            }
        }
    }

    /**
     * Sem shader (Android 12 ou menos, amostras do ✎ Estilo e dos Ajustes): halo azul em
     * camadas e o fio claro. [fundoClaro] põe a névoa escura por baixo para o azul aparecer.
     */
    fun DrawScope.desenharSimples(ts: List<List<Ponto>>, base: Float, alfa: Float, acab: Int, fundoClaro: Boolean) {
        if (alfa <= 0.01f) return
        val caminhos = ts.filter { it.isNotEmpty() }.map { t ->
            Path().apply { moveTo(t[0].x, t[0].y); for (p in t.drop(1)) lineTo(p.x, p.y); if (t.size == 1) lineTo(t[0].x + 0.1f, t[0].y) }
        }
        fun passa(cor: Color, larg: Float) {
            for (c in caminhos) drawPath(
                c, cor,
                style = androidx.compose.ui.graphics.drawscope.Stroke(larg, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
            )
        }
        if (fundoClaro) passa(NEVOA.copy(alpha = 0.35f * alfa), base * 4.2f)
        passa(PONTA.copy(alpha = 0.22f * alfa), base * 3.2f)
        passa(CORPO.copy(alpha = 0.45f * alfa), base * 2.1f)
        passa(perto(acab).copy(alpha = 0.8f * alfa), base * 1.35f)
        passa(lerp(perto(acab), Color.White, 0.6f).copy(alpha = alfa), base * 0.75f)
    }

    // AGSL: a mesma conta da página de teste, em pixels com y para baixo (as chamas sobem = y menor).
    private const val AGSL = """
uniform shader mask;
uniform float tt;
uniform float dpr;
uniform float larg;
uniform float escuro;
uniform float acab;
uniform float kChama;
uniform float kTremor;
uniform float kBrilho;
uniform float kNevoa;
uniform float ganho;
uniform float anima;
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<4;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
half4 main(float2 fp){
 float4 s=mask.eval(fp);
 float cob=s.b*7.;
 if(cob<.004)return half4(0);
 float t=tt*anima;
 float esc=clamp(larg/6.,.6,2.2);
 float H=(14.+22.*esc)*kChama*dpr;
 float f=0.;
 for(int i=0;i<8;i++){
  float k=float(i)/7.;
  float wob=(vn(float2(fp.x/dpr/(10.*esc),fp.y/dpr/(16.*esc)+t*2.4)+float(i)*.31)-.5)*k*(10.*esc)*dpr*kTremor;
  float mm=clamp(mask.eval(fp+float2(-wob,k*H)).r*ganho,0.,1.);
  f=max(f,mm*(1.-k*.8));
 }
 float ln=fbm(float2(fp.x/dpr/(9.*esc),fp.y/dpr/(14.*esc)+t*3.1));
 float fogo=smoothstep(.22,.8,f*(.3+1.15*ln));
 float nev=1.-exp(-cob*kNevoa*(.8+.4*ln));
 nev=smoothstep(0.,.9,nev);
 float a=nev*(escuro>.5?.55:.9);
 float3 NEV=float3(.03,.07,.14);
 float3 PONTA=float3(.32,.30,1.);float3 CORPO=float3(.18,.55,1.);float3 PERTO=float3(.55,.95,1.);
 float3 VERDE=float3(.42,1.,.82);
 if(acab>1.5){PERTO=float3(.75,1.,.97);VERDE=float3(.6,1.,.75);}
 if(acab>.5&&acab<1.5){CORPO=float3(.4,.62,1.);PERTO=float3(.82,.92,1.);}
 float3 cf=mix(PONTA,CORPO,smoothstep(0.,.5,fogo));
 cf=mix(cf,PERTO,smoothstep(.55,1.,fogo));
 cf=mix(cf,VERDE,.18*smoothstep(.5,.9,ln));
 float3 L=cf*fogo*1.9*kBrilho;
 L+=CORPO*clamp(s.r*ganho,0.,1.)*.5*kBrilho;
 L+=float3(1.)*s.g*1.2*kBrilho;
 float3 luz=1.-exp(-L*1.2);
 return half4(half3(NEV*a+luz),half(a));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)

        private fun matriz(vararg m: Float) = ColorMatrixColorFilter(ColorMatrix(m))
        // Médio: só luz e calor. Largo: só o céu (a névoa). O alfa fica, para somar direito.
        private val soLuz = matriz(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)
        private val soCeu = matriz(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

        fun efeito(densidade: Float, baseDp: Float, tempo: Float, escuro: Boolean, acab: Int, animar: Boolean): RenderEffect {
            fun raio(sigmaDp: Float) = ((sigmaDp * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val medio = RenderEffect.createColorFilterEffect(
                soLuz, RenderEffect.createBlurEffect(raio(TanabataLuz.SIGMA_MEDIO_DP), raio(TanabataLuz.SIGMA_MEDIO_DP), Shader.TileMode.DECAL),
            )
            val largo = RenderEffect.createColorFilterEffect(
                soCeu, RenderEffect.createBlurEffect(raio(TanabataLuz.SIGMA_LARGO_DP), raio(TanabataLuz.SIGMA_LARGO_DP), Shader.TileMode.DECAL),
            )
            val soma = RenderEffect.createBlendModeEffect(largo, medio, BlendMode.PLUS)
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("larg", baseDp)
            shader.setFloatUniform("escuro", if (escuro) 1f else 0f)
            shader.setFloatUniform("acab", acab.toFloat())
            val e = br.com.aguiarsensei.escrita.EstiloTraco.KITSUNE
            shader.setFloatUniform("kChama", AjustesEfeito.valor(e, "chama"))
            shader.setFloatUniform("kTremor", AjustesEfeito.valor(e, "tremor"))
            shader.setFloatUniform("kBrilho", AjustesEfeito.valor(e, "brilho"))
            shader.setFloatUniform("kNevoa", AjustesEfeito.valor(e, "nevoa"))
            shader.setFloatUniform("ganho", GANHO)
            shader.setFloatUniform("anima", if (animar) 1f else 0f)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }
}

/**
 * Faíscas da ponta do dedo e as bolinhas de fogo (onibi) que nascem quando o traço vira letra.
 * Arrays fixos, sem alocar por quadro. Velocidades em dp/s × densidade.
 */
class Onibi(val capacidade: Int = 120) {
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val vx = FloatArray(capacidade)
    private val vy = FloatArray(capacidade)
    private val vida = FloatArray(capacidade)
    private val dur = FloatArray(capacidade)
    private val tam = FloatArray(capacidade)
    private val fase = FloatArray(capacidade)
    private val bola = BooleanArray(capacidade)
    private var proxima = 0
    private var ultimo = 0L
    private var relogio = 0f
    private var acumulado = 0f
    private var semente = 777
    private var px = Float.NaN
    private var py = Float.NaN

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun vivas(): Int = vida.count { it > 0f }
    fun bolinhas(): Int = (0 until capacidade).count { vida[it] > 0f && bola[it] }

    private fun emitir(ex: Float, ey: Float, evx: Float, evy: Float, duracao: Float, tamanho: Float, eBola: Boolean) {
        val i = proxima
        proxima = (proxima + 1) % capacidade
        x[i] = ex; y[i] = ey; vx[i] = evx; vy[i] = evy; vida[i] = duracao; dur[i] = duracao
        tam[i] = tamanho; bola[i] = eBola; fase[i] = sorteio() * 6.28f
    }

    fun passo(agoraMs: Long, ponta: Offset?, densidade: Float, taxa: Float = KitsuneBi.K_FAISCAS) {
        val dt = if (ultimo == 0L) 0f else ((agoraMs - ultimo) / 1000f).coerceIn(0f, 0.05f)
        ultimo = agoraMs
        relogio += dt
        for (i in 0 until capacidade) {
            if (vida[i] <= 0f) continue
            vida[i] -= dt
            if (bola[i]) {
                vx[i] = sin(relogio * 2.4f + fase[i]) * 26f * densidade
                vy[i] = vy[i] * 0.995f - 4f * densidade * dt
            } else {
                val fr = 1f - 1.6f * dt
                vx[i] *= fr; vy[i] = vy[i] * fr - 30f * densidade * dt
            }
            x[i] += vx[i] * dt; y[i] += vy[i] * dt
        }
        if (ponta == null || taxa <= 0f) { px = Float.NaN; return }
        val andou = if (px.isNaN()) 0f else hypot(ponta.x - px, ponta.y - py)
        px = ponta.x; py = ponta.y
        acumulado += (dt * 30f + andou / (8f * densidade)) * taxa
        while (acumulado >= 1f) {
            acumulado -= 1f
            val ang = (-PI / 2).toFloat() + (sorteio() - 0.5f) * 1.6f
            val vel = (30f + sorteio() * 60f) * densidade
            emitir(ponta.x, ponta.y, cos(ang) * vel, sin(ang) * vel, 0.35f + sorteio() * 0.45f, (4f + sorteio() * 6f) * densidade, false)
        }
    }

    /** O traço virou letra: [n] bolinhas espalhadas pela letra, do tamanho da espessura do aluno. */
    fun virarBolinhas(tracos: List<List<Ponto>>, densidade: Float, baseDp: Float, n: Int = AjustesEfeito.valor(br.com.aguiarsensei.escrita.EstiloTraco.KITSUNE, "bolinhas").toInt()) {
        val esc = KitsuneBi.escala(baseDp)
        for (p in KitsuneBi.pontosAoLongo(tracos, n)) {
            emitir(p.x, p.y, 0f, -(18f + sorteio() * 16f) * densidade, 1.2f + sorteio() * 0.4f, (44f + sorteio() * 12f) * esc * densidade, true)
        }
    }

    fun desenhar(scope: DrawScope, acab: Int, fundoClaro: Boolean) = with(scope) {
        val claro = KitsuneBi.perto(acab)
        val fundo = Color(0xFF08122A)
        for (i in 0 until capacidade) {
            if (vida[i] <= 0f) continue
            val f = (vida[i] / dur[i]).coerceIn(0f, 1f)
            val c = Offset(x[i], y[i])
            if (!bola[i]) {
                val al = sqrt(f)
                val r = tam[i] * (0.3f + 0.7f * f) / 2f
                if (fundoClaro) drawCircle(fundo.copy(alpha = 0.3f * al), r * 1.3f, c)
                drawCircle(KitsuneBi.CORPO.copy(alpha = 0.45f * al), r, c)
                drawCircle(lerp(claro, Color.White, 0.5f).copy(alpha = al), r * 0.35f, c)
                continue
            }
            // Bolinha de fogo: a bola embaixo e a língua de chama para cima, tremulando.
            val al = minOf(1f, (1f - f) * 6f) * f.pow(0.6f) * (0.85f + 0.15f * sin(relogio * 18f + fase[i] * 7f))
            val s = tam[i] * (0.7f + 0.3f * f)
            val centro = Offset(c.x, c.y + 0.16f * s)
            if (fundoClaro) drawCircle(
                Brush.radialGradient(listOf(fundo.copy(alpha = 0.7f * al), Color.Transparent), centro, s * 0.42f), s * 0.42f, centro,
            )
            drawCircle(Brush.radialGradient(listOf(KitsuneBi.CORPO.copy(alpha = 0.55f * al), Color.Transparent), centro, s * 0.4f), s * 0.4f, centro)
            val balanco = sin(relogio * 9f + fase[i]) * 0.06f * s
            val rb = 0.17f * s
            val lingua = Path().apply {
                moveTo(centro.x - rb, centro.y)
                quadraticTo(centro.x - rb * 0.9f, centro.y - 0.35f * s, centro.x + balanco, centro.y - 0.62f * s)
                quadraticTo(centro.x + rb * 0.9f, centro.y - 0.35f * s, centro.x + rb, centro.y)
                close()
            }
            drawPath(
                lingua,
                Brush.verticalGradient(
                    listOf(KitsuneBi.PONTA.copy(alpha = 0f), KitsuneBi.CORPO.copy(alpha = 0.8f * al), claro.copy(alpha = al)),
                    startY = centro.y - 0.62f * s, endY = centro.y,
                ),
            )
            drawCircle(
                Brush.radialGradient(
                    listOf(Color.White.copy(alpha = al), claro.copy(alpha = al), KitsuneBi.CORPO.copy(alpha = 0.9f * al), KitsuneBi.CORPO.copy(alpha = 0f)),
                    centro, rb * 1.25f,
                ),
                rb * 1.25f, centro,
            )
        }
    }
}

/**
 * As camadas do Kitsune-bi no quadro (Android 13+): máscara com o fogo e a névoa e o fio por cima.
 * O traço que virou letra: o fogo apaga depressa (fade⁴, vira as bolinhas) e a névoa devagar (fade^0,4).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasKitsune(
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
    val ef = remember { KitsuneBi.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA // em px, como no Tanabata
    fun tempo() = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            renderEffect = ef.efeito(density, base / density, tempo(), escuro, acabamento, animar).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value
            val agora = System.currentTimeMillis()
            val f = fade.value
            with(TanabataLuz) {
                if (saindo.isNotEmpty()) tracos(saindo, base, f.pow(4), f.pow(0.4f), agora, animar, miolo = false, ouro = false)
                tracos(tracos + listOf(atual.toList()), base, opAtivos.value, 1f, agora, animar, miolo = false, ouro = false)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val t = tempo()
        val agora = System.currentTimeMillis()
        with(KitsuneBi) {
            if (saindo.isNotEmpty()) fio(saindo, base, fade.value.pow(4), agora, t, acabamento, animar)
            fio(tracos + listOf(atual.toList()), base, opAtivos.value, agora, t, acabamento, animar)
        }
    }
}
