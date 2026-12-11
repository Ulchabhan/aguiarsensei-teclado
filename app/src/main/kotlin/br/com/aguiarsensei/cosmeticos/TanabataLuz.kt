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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Tanabata 2 (Teclado 0.0.45): o traço como LUZ, não como tinta. Feito na página de teste
 * (artefato "Tanabata: teste do traço") e aprovado pelo professor com estes ajustes:
 * espessura 6, brilho do rio 5%, nebulosa 40%, céu noturno 105%, estrelas 15%,
 * ponta incandescente 0,25 s, poeira estelar 5%.
 *
 * Caminho (o mesmo da página de teste):
 *  1. máscara: cada traço desenhado numa camada com R = luz, G = calor (a ponta, que esfria
 *     em [CALOR_S]), B = céu (o bolsão de noite, que demora mais a sumir que a luz);
 *  2. a máscara é desfocada em duas larguras (média e larga, RenderEffect) e somadas;
 *  3. um shader AGSL faz o bolsão de noite de borda de nuvem, a nebulosa violeta que flui
 *     (ruído fbm com domínio deformado) e as estrelas com reflexo em cruz que cintilam e derivam;
 *  4. por cima, o miolo nítido (branco-azulado, branco quando quente) em Canvas comum.
 * A poeira estelar continua em [PoeiraEstelar]. Android 13+ (RuntimeShader); antes disso,
 * o desenho simples de [Tanabata].
 */
object TanabataLuz {
    const val K_BRILHO = 0.05f
    const val K_NEBULOSA = 0.4f
    const val K_NOITE = 1.05f
    const val K_ESTRELAS = 0.15f
    const val CALOR_S = 0.25f
    const val K_POEIRA = 0.05f
    /** Espessura da página de teste (6) para a espessura padrão do teclado (5 dp). */
    const val ESCALA_ESPESSURA = 1.2f
    /** Desfoques da página de teste, em dp (sigma). */
    const val SIGMA_MEDIO_DP = 4.6f
    const val SIGMA_LARGO_DP = 17f

    /**
     * Android 13+ e o shader compila (testado uma vez; se falhar, fica o desenho simples e o
     * motivo vai para o logcat, etiqueta AguiarTanabata — nunca derruba o teclado).
     */
    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarTanabata", "shader ok") }
            .onFailure { android.util.Log.e("AguiarTanabata", "shader falhou: " + it.message) }
            .isSuccess
    }

    private val MIOLO = Color(0xFFE3EFF4)
    private val MIOLO_OURO = Color(0xFFFFF6E6)

    /** Largura de cada trecho: devagar engrossa, rápido afina, e afina nas pontas (regra pura). */
    fun largura(base: Float, velPxMs: Float, u: Float, anterior: Float, densidade: Float): Float {
        val v = velPxMs / densidade.coerceAtLeast(0.5f)
        val alvo = base * (1.25f - v * 0.32f).coerceIn(0.55f, 1.25f)
        return anterior + (alvo - anterior) * 0.3f
    }

    fun afinar(u: Float) = minOf(1f, u / 0.12f, (1f - u) / 0.28f).coerceAtLeast(0.25f)

    /** Calor da ponta: 1 no instante do toque, cai em [CALOR_S] (regra pura). */
    fun calor(idadeMs: Long) = exp(-idadeMs / (CALOR_S * 1000f)).coerceIn(0f, 1f)

    /**
     * Desenha os traços na máscara (miolo = false) ou o miolo nítido (miolo = true).
     * [luz] e [ceu] de 0 a 1 (o traço que virou letra apaga a luz antes do céu).
     */
    fun DrawScope.tracos(
        ts: List<List<Ponto>>, base: Float, luz: Float, ceu: Float, agora: Long, quente: Boolean,
        miolo: Boolean, ouro: Boolean,
    ) {
        for (t in ts) {
            if (t.isEmpty()) continue
            if (t.size == 1) {
                val c = if (miolo) MIOLO.copy(alpha = luz) else Color(luz, luz, ceu, 1f)
                drawCircle(c, base * 0.5f, Offset(t[0].x, t[0].y))
                continue
            }
            var total = 0f
            for (i in 1 until t.size) total += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
            var s = 0f
            var w = base * 1.15f
            for (i in 1 until t.size) {
                val a = t[i - 1]; val b = t[i]
                val seg = hypot(b.x - a.x, b.y - a.y)
                w = largura(base, seg / (b.t - a.t).coerceAtLeast(1L), 0f, w, density)
                val u = (s + seg / 2) / total.coerceAtLeast(1f)
                val calor = if (quente) calor(agora - b.t) else 0f
                val c = if (miolo) {
                    lerp(MIOLO, if (ouro) MIOLO_OURO else Color.White, calor).copy(alpha = luz)
                } else {
                    Color(luz, calor * luz, ceu, 1f)
                }
                drawLine(c, Offset(a.x, a.y), Offset(b.x, b.y), w * afinar(u), StrokeCap.Round)
                s += seg
            }
        }
    }

    // AGSL: mesma conta do shader da página de teste, em pixels com y para baixo.
    private const val AGSL = """
uniform shader mask;
uniform float2 res;
uniform float tt;
uniform float dpr;
uniform float escuro;
uniform float acab;
uniform float kNeb;
uniform float kNoite;
uniform float kEst;
uniform float kBrilho;
uniform float anima;
float h1(float2 p){p=fract(p*float2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}
float vn(float2 p){float2 i=floor(p);float2 f=fract(p);f=f*f*(3.-2.*f);
 return mix(mix(h1(i),h1(i+float2(1,0)),f.x),mix(h1(i+float2(0,1)),h1(i+float2(1,1)),f.x),f.y);}
float fbm(float2 p){float s=0.;float a=.5;for(int i=0;i<5;i++){s+=a*vn(p);p=float2x2(1.6,1.2,-1.2,1.6)*p;a*=.5;}return s;}
float3 estrelas(float2 fp,float cel,float semente){
 float2 g=fp/cel;float2 id=floor(g);float3 c=float3(0);
 for(int y=-1;y<=1;y++){for(int x=-1;x<=1;x++){
  float2 cid=id+float2(float(x),float(y));float h=h1(cid+semente);
  if(h>=.42){
   float2 pos=(cid+.2+.6*float2(h1(cid*1.7+semente),h1(cid*2.3+semente)))*cel;
   float2 dd=fp-pos;float d=length(dd)/dpr;
   float tam=.6+1.6*h1(cid*3.1+semente);
   float tw=anima>.5?.55+.45*sin(tt*(1.3+2.4*h)+h*40.):.8;
   float glow=tam*.9/(d+.6);
   float nuc=smoothstep(tam*1.1,0.,d);
   float2 q=abs(dd)/dpr;
   float cruz=(exp(-q.y*1.6)*max(0.,1.-q.x/(tam*7.))+exp(-q.x*1.6)*max(0.,1.-q.y/(tam*7.)))*tam*.45;
   float b=(glow*glow*.5+nuc*1.4+cruz)*tw;
   float3 cor=acab>1.5?(h>.7?float3(1.):float3(1.,.86,.5)):(acab>.5?(h>.6?float3(1.):float3(.86,.9,1.)):(h>.8?float3(.62,.85,1.):float3(1.)));
   c+=cor*b;}
 }}
 return c;}
half4 main(float2 fp){
 float4 s=mask.eval(fp);
 float cob=s.b*10.;
 if(cob<.004&&s.r<.004)return half4(0);
 float2 p=fp/dpr/90.;float t=tt*.06*anima;
 float2 warp=float2(fbm(p*1.3+float2(t,-t)),fbm(p*1.3+float2(-t*.7,t+3.1)));
 float n=fbm(p*2.2+warp*1.8+float2(0.,t*2.));
 float noite=1.-exp(-cob*kNoite*(.75+.5*n));
 noite=smoothstep(0.,.85,noite);
 float a=clamp(noite,0.,1.)*(escuro>.5?.65:1.);
 float3 NOITE=float3(.045,.03,.13);
 float3 NEB=float3(.43,.29,.94);float3 NEB2=float3(.85,.35,.9);float3 RIO=float3(.56,.83,1.);
 float3 L=float3(0);
 float nb=s.r*4.3*(.2+1.8*n*n);
 L+=mix(NEB,NEB2,smoothstep(.5,.8,n))*nb*kNeb*1.2;
 float3 rio=(acab>.5&&acab<1.5)?mix(RIO,float3(.9,.93,1.),.4):RIO;
 L+=rio*s.r*3.5*kBrilho;
 L+=float3(1.)*s.g*3.*kBrilho;
 float zona=smoothstep(.05,.6,cob);
 if(zona>.001){
  float cel=(acab>1.5?15.:(acab>.5?19.:24.))*dpr;
  float2 deriva=float2(0.,tt*7.*anima)*dpr;
  L+=estrelas(fp-deriva,cel,0.)*zona*kEst;
  L+=estrelas(fp-deriva*.5,cel*1.9,7.)*zona*kEst*.6;
 }
 float3 luz=1.-exp(-L*1.15);
 return half4(half3(NOITE*a+luz),half(a));
}
"""

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    class Efeito {
        val shader = RuntimeShader(AGSL)

        private fun escala(k: Float) = ColorMatrixColorFilter(ColorMatrix().apply { setScale(k, k, k, k) })
        private val sete = escala(0.7f)
        private val tres = escala(0.3f)

        /** Monta o efeito do quadro: desfoque médio + largo somados, depois o shader. */
        fun efeito(densidade: Float, larg: Float, alt: Float, tempo: Float, escuro: Boolean, acab: Int, animar: Boolean): RenderEffect {
            fun raio(sigmaDp: Float) = ((sigmaDp * densidade - 0.5f) / 0.57735f).coerceAtLeast(1f)
            val medio = RenderEffect.createColorFilterEffect(
                tres, RenderEffect.createBlurEffect(raio(SIGMA_MEDIO_DP), raio(SIGMA_MEDIO_DP), Shader.TileMode.DECAL),
            )
            val largo = RenderEffect.createColorFilterEffect(
                sete, RenderEffect.createBlurEffect(raio(SIGMA_LARGO_DP), raio(SIGMA_LARGO_DP), Shader.TileMode.DECAL),
            )
            val soma = RenderEffect.createBlendModeEffect(largo, medio, BlendMode.PLUS)
            shader.setFloatUniform("res", larg, alt)
            shader.setFloatUniform("tt", tempo)
            shader.setFloatUniform("dpr", densidade)
            shader.setFloatUniform("escuro", if (escuro) 1f else 0f)
            shader.setFloatUniform("acab", acab.toFloat())
            val e = br.com.aguiarsensei.escrita.EstiloTraco.TANABATA
            shader.setFloatUniform("kNeb", AjustesEfeito.valor(e, "nebulosa"))
            shader.setFloatUniform("kNoite", AjustesEfeito.valor(e, "noite"))
            shader.setFloatUniform("kEst", AjustesEfeito.valor(e, "estrelas"))
            shader.setFloatUniform("kBrilho", AjustesEfeito.valor(e, "brilho"))
            shader.setFloatUniform("anima", if (animar) 1f else 0f)
            return RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "mask"), soma)
        }
    }
}

/**
 * As camadas do Tanabata no quadro (Android 13+): a máscara com o efeito de luz e o miolo nítido
 * por cima. [saindo] é o traço que virou letra; [fade] vai de 1 a 0 enquanto ele some
 * (a luz apaga em fade³, o céu em fade^0,35, como na página de teste). [opAtivos] é o
 * esmaecer do automático antes de virar letra.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun CamadasTanabata(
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
    val ef = remember { TanabataLuz.Efeito() }
    val base = espessura * TanabataLuz.ESCALA_ESPESSURA
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val tempo = if (animar) (relogio.value % 1_000_000L) / 1000f else 0f
            renderEffect = ef.efeito(density, size.width, size.height, tempo, escuro, acabamento, animar).asComposeRenderEffect()
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            relogio.value // redesenha a cada quadro (o calor esfria)
            val agora = System.currentTimeMillis()
            val f = fade.value
            val op = opAtivos.value
            with(TanabataLuz) {
                if (saindo.isNotEmpty()) tracos(saindo, base, f.pow(3), f.pow(0.35f), agora, animar, miolo = false, ouro = acabamento == 2)
                tracos(tracos + listOf(atual.toList()), base, op, 1f, agora, animar, miolo = false, ouro = acabamento == 2)
            }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        relogio.value
        val agora = System.currentTimeMillis()
        val f = fade.value
        val op = opAtivos.value
        with(TanabataLuz) {
            if (saindo.isNotEmpty()) tracos(saindo, base, f.pow(3), 0f, agora, animar, miolo = true, ouro = acabamento == 2)
            tracos(tracos + listOf(atual.toList()), base, op, 0f, agora, animar, miolo = true, ouro = acabamento == 2)
        }
    }
}
