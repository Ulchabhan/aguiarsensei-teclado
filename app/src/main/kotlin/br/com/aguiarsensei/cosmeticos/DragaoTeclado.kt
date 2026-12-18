package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.PrefsEscrita
import br.com.aguiarsensei.visual.Movimento
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.extension.extCoreTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * O teclado inteiro do Portão do Dragão (Teclado 0.1.11, degrau 👑): temas aguiar_dragao_noite / _dia
 * (tools/gerar-temas.cjs, com as teclas transparentes), molduras ornadas nas teclas ([MoldurasDragao]),
 * a Letra do Portão, sons próprios e o fundo vivo das carpas. Mesmo desenho do [TemaOrochi].
 */
object TemaDragao {
    data class Estado(val tema: Boolean, val fundo: Boolean, val fonte: Boolean, val sons: Boolean) {
        companion object { val DESLIGADO = Estado(false, false, false, false) }
    }

    private val _estado = MutableStateFlow(Estado.DESLIGADO)
    val estado: StateFlow<Estado> = _estado
    /** Lido no toque de cada tecla (SonsTeclado), sem coletar fluxo. */
    @Volatile var sons = false
        private set

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    @Volatile private var iniciado = false

    /** Regra pura (DragaoTest): só com o Dragão em uso; cada parte segue o seu ajuste. */
    fun estadoPara(escolhido: EstiloTraco, desbloqueados: Map<String, Int>, valores: Map<String, Float>): Estado {
        if (Desbloqueios.emUso(escolhido, desbloqueados) != EstiloTraco.DRAGAO) return Estado.DESLIGADO
        fun sim(id: String) = AjustesEfeito.valor(EstiloTraco.DRAGAO, id, valores) < 0.5f
        val tema = sim("tema")
        return Estado(tema = tema, fundo = tema && sim("fundo"), fonte = tema && sim("fonte"), sons = sim("som"))
    }

    /**
     * Tema que deve ficar num lado (dia/noite); null = não mexer. Só troca entre temas Aguiar. Aceita
     * vir direto do Orochi: os dois observadores rodam em qualquer ordem. Puro.
     */
    fun temaPara(atual: String, dragao: Boolean, noite: Boolean): String? {
        val lado = if (noite) "noite" else "dia"
        val nosso = if (noite) "aguiar_sumi" else "aguiar_washi"
        val dele = "aguiar_dragao_$lado"
        return when {
            dragao && (atual == nosso || atual == "aguiar_orochi_$lado") -> dele
            !dragao && atual == dele -> nosso
            else -> null
        }
    }

    fun iniciar(ctx: Context) {
        if (iniciado) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(ctx)) { val app = ctx.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { iniciar(app) }; return }
        iniciado = true
        val app = ctx.applicationContext
        PrefsEscrita.carregar(app)
        Desbloqueios.carregar(app)
        AjustesEfeito.carregar(app)
        escopo.launch {
            combine(PrefsEscrita.estilo, Desbloqueios.mapa, AjustesEfeito.valores) { e, m, v -> estadoPara(e, m, v) }
                .distinctUntilChanged()
                .collect { novo ->
                    if (novo.tema) kotlinx.coroutines.withContext(Dispatchers.IO) { MoldurasDragao.preparar(app) }
                    _estado.value = novo
                    sons = novo.sons
                    if (novo.sons) launch(Dispatchers.IO) { br.com.aguiarsensei.visual.SonsTeclado.prepararDragao(app) }
                    val floris by FlorisPreferenceStore
                    val dia = floris.theme.dayThemeId
                    val noite = floris.theme.nightThemeId
                    temaPara(dia.get().componentId, novo.tema, noite = false)?.let { dia.set(extCoreTheme(it)) }
                    temaPara(noite.get().componentId, novo.tema, noite = true)?.let { noite.set(extCoreTheme(it)) }
                }
        }
    }

    /** Letra do Portão: desenho próprio (pincel de bico largo). O que ela não tem cai na fonte do celular. */
    val LETRA = FontFamily(Font(R.font.letra_portao))
}

/** Qual moldura cada tecla usa. */
enum class Moldura { LACA, JADE, SELO, MARFIM }

/**
 * Molduras das teclas em 9 partes: laca negra (letras), jade (funções), laca vermelha (Enviar) e marfim
 * (tema claro), com chanfro de ouro e nuvens nos cantos. Enquanto a imagem não carrega, um fundo liso.
 */
object MoldurasDragao {
    /** Canto de 16 dp = 1/3 da imagem: o caracol inteiro fica no canto e não estica nas teclas largas. */
    private const val CANTO_DP = 16f
    private var imagens by mutableStateOf<Map<Moldura, ImageBitmap>>(emptyMap())

    /** Puro (DragaoTest). */
    fun para(enviar: Boolean, funcao: Boolean, noite: Boolean) = when {
        enviar -> Moldura.SELO
        funcao -> Moldura.JADE
        noite -> Moldura.LACA
        else -> Moldura.MARFIM
    }

    @Synchronized
    fun preparar(ctx: Context) {
        if (imagens.isNotEmpty()) return
        imagens = listOf(
            Moldura.LACA to R.drawable.dragao_tecla, Moldura.JADE to R.drawable.dragao_tecla_f,
            Moldura.SELO to R.drawable.dragao_tecla_ent, Moldura.MARFIM to R.drawable.dragao_tecla_dia,
        ).mapNotNull { (m, id) -> BitmapFactory.decodeResource(ctx.resources, id)?.let { m to it.asImageBitmap() } }.toMap()
    }

    fun DrawScope.moldura(qual: Moldura) {
        val img = imagens[qual]
        if (img == null) {
            val cor = when (qual) {
                Moldura.LACA -> Color(0xFF1A120E); Moldura.JADE -> Color(0xFF0F3B38)
                Moldura.SELO -> Color(0xFF9A1A12); Moldura.MARFIM -> Color(0xFFF3E9D2)
            }
            drawRoundRect(cor, cornerRadius = CornerRadius(8f * density))
            return
        }
        val w = size.width.roundToInt(); val h = size.height.roundToInt()
        val c = minOf((CANTO_DP * density).roundToInt(), w / 2, h / 2)
        val s = img.width / 3
        val sx = intArrayOf(0, s, img.width - s, img.width); val sy = intArrayOf(0, s, img.height - s, img.height)
        val dx = intArrayOf(0, c, w - c, w); val dy = intArrayOf(0, c, h - c, h)
        for (j in 0..2) for (i in 0..2) {
            val dw = dx[i + 1] - dx[i]; val dh = dy[j + 1] - dy[j]
            if (dw <= 0 || dh <= 0) continue
            drawImage(
                img, srcOffset = IntOffset(sx[i], sy[j]), srcSize = IntSize(sx[i + 1] - sx[i], sy[j + 1] - sy[j]),
                dstOffset = IntOffset(dx[i], dy[j]), dstSize = IntSize(dw, dh),
            )
        }
    }
}

/**
 * Fundo "Carpas" (variante B, escolhida pelo professor): laca com reflexos de água, duas carpas em
 * sombra que passam a cada 16 s, brasas de ouro e um anel de água na tecla tocada. Mesmas regras de
 * bateria do [FundoOrochi]: meia resolução, 30 quadros por segundo, para quando o teclado se esconde.
 */
object FundoDragao {
    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }
            .onSuccess { android.util.Log.i("AguiarDragao", "fundo ok") }
            .onFailure { android.util.Log.e("AguiarDragao", "fundo recusado, fica o degradê parado", it) }.isSuccess
    }

    /** Duração do anel de um toque, em ms, por nível de animação. Puro. */
    fun duracaoToque(m: Movimento) = when (m) {
        Movimento.NORMAL -> 700
        Movimento.MENOS -> 250
        Movimento.PARADO -> 0
    }

    /** Segundos num ciclo de 1600 s (100 passagens das carpas): a volta não dá salto nelas. Puro. */
    fun tempo(ms: Long): Float = (ms % 1_600_000L) / 1000f

    const val AGSL = """
uniform float2 R; uniform float T; uniform float DARK;
uniform float3 P0; uniform float3 P1; uniform float3 P2; uniform float3 MT;
float h(float2 p){ return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float n(float2 p){ float2 i = floor(p); float2 f = fract(p); f = f*f*(3.0-2.0*f);
  return mix(mix(h(i), h(i+float2(1.0,0.0)), f.x), mix(h(i+float2(0.0,1.0)), h(i+float2(1.0,1.0)), f.x), f.y); }
float fbm(float2 p){ float a = 0.5; float s = 0.0; for (int i = 0; i < 3; i++) { s += a*n(p); p *= 2.03; a *= 0.5; } return s; }
float anel(float3 k, float2 fc){ if (k.z >= 1.0) return 0.0; float d = length((fc-k.xy)/R.y); float r = 0.03+k.z*0.22; float a = 1.0-k.z;
  return exp(-(d-r)*(d-r)/0.0006)*a*a; }
float peixe(float2 p, float2 c, float ang, float s){ float2 d = p-c; float ca = cos(ang); float sa = sin(ang);
  d = float2(ca*d.x+sa*d.y, -sa*d.x+ca*d.y)/s;
  float corpo = length(d*float2(1.0,2.6))-0.5; float2 t = d-float2(-0.62,0.0);
  float cauda = max(max(abs(t.y)+t.x*0.9, -t.x-0.28), t.x-0.05);
  return 1.0-smoothstep(-0.04, 0.08, min(corpo, cauda)); }
float brasas(float2 q, float t){ float2 g = float2(q.x*9.0, q.y*5.0+t*0.35); float2 id = floor(g); float2 f = fract(g)-0.5; float r = h(id);
  float2 off = float2(h(id+3.1)-0.5, h(id+7.7)-0.5)*0.6+float2(sin(t*0.8+r*6.0)*0.12, 0.0);
  return (1.0-smoothstep(0.0, 0.07, length(f-off)))*step(0.82, r)*(0.5+0.5*sin(t*3.0+r*40.0)); }
half4 main(float2 fc){
  float2 uv = fc/R; float asp = R.x/R.y; float2 q = float2(uv.x*asp, uv.y);
  float prof = fbm(q*2.0+float2(T*0.01, 0.0)); float luz = (1.0-uv.y)*0.4+prof*0.5;
  float3 col = DARK > 0.5 ? mix(float3(0.030,0.020,0.016), float3(0.075,0.045,0.032), luz)
                          : mix(float3(0.15,0.075,0.045), float3(0.22,0.11,0.06), luz);
  float c = 1.0-abs(n(q*7.0+float2(T*0.12, -T*0.08))*2.0-1.0); float cau = c*c*c*c;
  float ph = fract(T/16.0);
  float2 c1 = float2(-0.25+ph*(asp+0.5), 0.45+0.12*sin(ph*9.0)); float2 c2 = c1+float2(-0.22, 0.16+0.05*sin(ph*7.0));
  float carpa = peixe(q, c1, 0.12*cos(ph*9.0), 0.11)+peixe(q, c2, 0.1*cos(ph*7.0+1.0), 0.085)*0.8;
  float rg = anel(P0, fc)+anel(P1, fc)+anel(P2, fc);
  float3 jade = float3(0.35,0.85,0.72);
  col += jade*cau*0.05; col -= float3(0.06,0.045,0.03)*carpa;
  col += MT*brasas(q, T)*0.9; col += jade*rg*0.25;
  return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
}

/** O fundo vivo das carpas atrás das teclas, se o Dragão estiver em uso com "Fundo vivo" ligado. */
@Composable
fun FundoDragaoSeLigado(modifier: Modifier, noite: Boolean) {
    val estado by TemaDragao.estado.collectAsState()
    if (!estado.fundo) return
    if (FundoDragao.disponivel && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        FundoDragaoVivo(modifier, noite)
    } else {
        val cores = if (noite) listOf(Color(0xFF130B08), Color(0xFF080504)) else listOf(Color(0xFF381C0F), Color(0xFF26130B))
        Canvas(modifier) { drawRect(Brush.verticalGradient(cores)) }
    }
}

private val NOMES_TOQUE_DRAGAO = arrayOf("P0", "P1", "P2")

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun FundoDragaoVivo(modifier: Modifier, noite: Boolean) {
    val movimento by PrefsEscrita.movimento.collectAsState()
    val desbloqueados by Desbloqueios.mapa.collectAsState()
    val metal = Bussola.metal(desbloqueados["zh-dragon-gate"] ?: 0)
    val view = LocalView.current
    val relogio = remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    val shader = remember { RuntimeShader(FundoDragao.AGSL) }
    val pincel = remember(shader) { ShaderBrush(shader) }
    LaunchedEffect(movimento) {
        if (movimento == Movimento.PARADO) return@LaunchedEffect
        var ult = 0L
        while (true) {
            if (!view.isShown) { delay(500); continue }
            delay(FundoOrochi.INTERVALO_MS)
            val agora = android.os.SystemClock.uptimeMillis()
            // "Menos": quadro parado; só redesenha enquanto o anel curto de um toque está aceso.
            if (movimento == Movimento.MENOS && agora - ToquesOrochi.ultimo > 300 && ult >= ToquesOrochi.ultimo + 300) continue
            ult = agora
            relogio.longValue = agora
        }
    }
    Box(modifier) {
        Canvas(
            Modifier
                .layout { m, c ->
                    val w = (c.maxWidth * FundoOrochi.ESCALA).toInt().coerceAtLeast(1)
                    val h = (c.maxHeight * FundoOrochi.ESCALA).toInt().coerceAtLeast(1)
                    val p = m.measure(Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { p.place(0, 0) }
                }
                .graphicsLayer {
                    scaleX = 1f / FundoOrochi.ESCALA; scaleY = 1f / FundoOrochi.ESCALA
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            val agora = relogio.longValue
            val k = FundoOrochi.ESCALA
            shader.setFloatUniform("R", size.width, size.height)
            shader.setFloatUniform("T", if (movimento == Movimento.NORMAL) FundoDragao.tempo(agora) else 7f)
            shader.setFloatUniform("DARK", if (noite) 1f else 0f)
            shader.setFloatUniform("MT", metal.red, metal.green, metal.blue)
            val dur = FundoDragao.duracaoToque(movimento)
            for (i in 0..2) {
                shader.setFloatUniform(NOMES_TOQUE_DRAGAO[i], ToquesOrochi.x[i] * k, ToquesOrochi.y[i] * k, ToquesOrochi.idade(ToquesOrochi.t[i], agora, dur))
            }
            drawRect(pincel)
        }
    }
}
