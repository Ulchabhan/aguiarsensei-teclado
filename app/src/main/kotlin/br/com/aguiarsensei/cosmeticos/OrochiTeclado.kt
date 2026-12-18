package br.com.aguiarsensei.cosmeticos

import android.content.Context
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.PrefsEscrita
import br.com.aguiarsensei.visual.Movimento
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

/**
 * O teclado inteiro do Orochi (Teclado 0.0.51, degrau 👑): tema de laca (aguiar_orochi_noite / _dia,
 * gerados por tools/gerar-temas.cjs), letras Mincho nas teclas, sons próprios e o fundo vivo
 * "O gongo acorda" atrás das teclas. Vale enquanto o estilo de traço Orochi está em uso (desbloqueado)
 * e cada parte pode ser desligada nos ajustes do efeito.
 */
object TemaOrochi {
    /** O que está ligado agora. */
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

    /** Regra pura (OrochiTest): só com o Orochi em uso; cada parte segue o seu ajuste. */
    fun estadoPara(escolhido: EstiloTraco, desbloqueados: Map<String, Int>, valores: Map<String, Float>): Estado {
        if (Desbloqueios.emUso(escolhido, desbloqueados) != EstiloTraco.OROCHI) return Estado.DESLIGADO
        fun sim(id: String) = AjustesEfeito.valor(EstiloTraco.OROCHI, id, valores) < 0.5f
        val tema = sim("tema")
        return Estado(tema = tema, fundo = tema && sim("fundo"), fonte = tema && sim("fonte"), sons = sim("som"))
    }

    /**
     * Tema que deve ficar num lado (dia/noite) do FlorisBoard; null = não mexer. Só troca entre os
     * temas Aguiar (Washi/Sumi ⇄ Orochi): um tema escolhido à mão nas configurações avançadas fica. Puro.
     */
    fun temaPara(atual: String, orochi: Boolean, noite: Boolean): String? {
        val nosso = if (noite) "aguiar_sumi" else "aguiar_washi"
        val dele = if (noite) "aguiar_orochi_noite" else "aguiar_orochi_dia"
        return when {
            // Também vem direto do Portão do Dragão: os dois observadores rodam em qualquer ordem.
            orochi && (atual == nosso || atual == (if (noite) "aguiar_dragao_noite" else "aguiar_dragao_dia")) -> dele
            !orochi && atual == dele -> nosso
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
                    _estado.value = novo
                    sons = novo.sons
                    if (novo.sons) launch(Dispatchers.IO) { br.com.aguiarsensei.visual.SonsTeclado.prepararOrochi(app) }
                    aplicarTema(novo.tema)
                }
        }
    }

    private suspend fun aplicarTema(orochi: Boolean) {
        val floris by FlorisPreferenceStore
        val dia = floris.theme.dayThemeId
        val noite = floris.theme.nightThemeId
        temaPara(dia.get().componentId, orochi, noite = false)?.let { dia.set(extCoreTheme(it)) }
        temaPara(noite.get().componentId, orochi, noite = true)?.let { noite.set(extCoreTheme(it)) }
    }

    /** Mincho cortada (só as letras das teclas; o resto cai na fonte do celular). SIL OFL 1.1. */
    val MINCHO = FontFamily(Font(dev.patrickgold.florisboard.R.font.mincho_teclas, FontWeight.ExtraBold))
}

/**
 * Toques que acendem o fundo: as 3 últimas teclas (x, y em px do teclado, hora) e o gongo do Enviar.
 * Escrito no toque, lido só no desenho.
 */
object ToquesOrochi {
    val x = FloatArray(3); val y = FloatArray(3); val t = LongArray(3)
    var gx = 0f; var gy = 0f; var gt = 0L
    private var prox = 0
    @Volatile var ultimo = 0L
        private set

    fun tocar(px: Float, py: Float, gongo: Boolean, agora: Long = android.os.SystemClock.uptimeMillis()) {
        x[prox] = px; y[prox] = py; t[prox] = agora
        prox = (prox + 1) % 3
        if (gongo) { gx = px; gy = py; gt = agora }
        ultimo = agora
    }

    /** Idade 0..1 de um toque que dura [dur] ms (2 = apagado). Puro. */
    fun idade(t0: Long, agora: Long, dur: Int): Float = if (t0 == 0L || dur <= 0) 2f else ((agora - t0).toFloat() / dur).coerceIn(0f, 2f)
}

/**
 * "O gongo acorda" (variante C aprovada na página de teste): laca com um brilho de seda a cada 9 s que
 * acende pontinhos de ouro (nashiji), relevo de escamas bem leve com o corpo em brasa de uma serpente
 * passando por baixo a cada 14 s, uma brasa sob a tecla tocada (600 ms) e uma onda de ouro que corre o
 * teclado no Enviar (900 ms). Um shader AGSL de uma passada, a meia resolução e 30 quadros por
 * segundo, que para quando o teclado está escondido. "Menos": quadro parado e só a brasa curta do
 * toque (250 ms). "Paradas": tudo parado. Android 12 ou menos: degradê de laca parado.
 * Só enfeite: as teclas têm fundo próprio por cima e nada depende disto para ser lido.
 */
object FundoOrochi {
    const val ESCALA = 0.5f
    const val INTERVALO_MS = 33L

    val disponivel: Boolean by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@lazy false
        runCatching { RuntimeShader(AGSL) }.onFailure { android.util.Log.w("Orochi", "fundo vivo: shader recusado, fica o degradê parado", it) }.isSuccess
    }

    /** Duração da brasa de um toque, em ms, por nível de animação. Puro. */
    fun duracaoToque(m: Movimento) = when (m) {
        Movimento.NORMAL -> 600
        Movimento.MENOS -> 250
        Movimento.PARADO -> 0
    }

    /** Tempo do shader em segundos, num ciclo longo (1260 s = 10× o mmc de 9 e 14) para não perder precisão. */
    fun tempo(ms: Long): Float = (ms % 1_260_000L) / 1000f

    const val AGSL = """
uniform float2 R; uniform float T; uniform float DARK; uniform float VIVO;
uniform float3 P0; uniform float3 P1; uniform float3 P2; uniform float3 G;
float h(float2 p){ return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float n(float2 p){ float2 i = floor(p); float2 f = fract(p); f = f*f*(3.0-2.0*f);
  return mix(mix(h(i), h(i+float2(1.0,0.0)), f.x), mix(h(i+float2(0.0,1.0)), h(i+float2(1.0,1.0)), f.x), f.y); }
float fbm(float2 p){ float a = 0.5; float s = 0.0; for (int i = 0; i < 3; i++) { s += a*n(p); p *= 2.03; a *= 0.5; } return s; }
float toque(float3 k, float2 fc){ if (k.z >= 1.0) return 0.0; float d = length((fc-k.xy)/R.y); float a = 1.0-k.z;
  return exp(-d*d/(0.004+k.z*0.02))*a*a; }
half4 main(float2 fc){
  float2 uv = fc/R; float asp = R.x/R.y; float2 q = float2(uv.x*asp, uv.y);
  float prof = fbm(q*2.2 + float2(T*0.008, 0.0));
  float3 col = DARK > 0.5 ? mix(float3(0.047,0.031,0.027), float3(0.11,0.052,0.04), uv.y*0.55+prof*0.45)
                          : mix(float3(0.89,0.84,0.755), float3(0.835,0.775,0.675), uv.y*0.5+prof*0.35);
  if (VIVO < 0.5) return half4(half3(col), 1.0);
  float ph = mod(T/9.0, 1.0)*2.4-0.7;
  float dd = dot(q, normalize(float2(1.0,0.45)))/asp + (fbm(q*3.0+T*0.05)-0.5)*0.14;
  float sx = (dd-ph)*4.5; float seda = exp(-sx*sx);
  float ouro = 0.0; float2 c = floor(fc/4.0); float r = h(c);
  if (r > 0.984) ouro = (0.10+seda*1.5)*(0.65+0.35*sin(T*1.7+r*80.0));
  float2 s = float2(26.0, 18.0); float2 p = fc/s; float row = floor(p.y); p.x += mod(row, 2.0)*0.5;
  float2 f = fract(p)-float2(0.5, 0.0); float de = length(float2(f.x, f.y*1.25));
  float borda = 1.0-smoothstep(0.0, 0.07, abs(de-0.56));
  float hx = mod(T/14.0, 1.0)*2.0-0.5; float yc = 0.5+0.3*sin(uv.x*4.5+T*0.22); float dy = uv.y-yc;
  float brasa = exp(-dy*dy/0.018)*smoothstep(hx-1.0, hx-0.55, uv.x)*(1.0-smoothstep(hx-0.1, hx+0.03, uv.x));
  float pr = toque(P0, fc)+toque(P1, fc)+toque(P2, fc);
  float gw = 0.0; if (G.z < 1.0) { float d = length((fc-G.xy)/R.y); float gx = (d-G.z*1.7)/0.05; gw = exp(-gx*gx)*(1.0-G.z); }
  float3 em = float3(1.0,0.42,0.12); float3 au = float3(1.0,0.82,0.45);
  if (DARK > 0.5) {
    col += seda*float3(0.11,0.075,0.045) + au*ouro;
    col += au*borda*0.03 + em*brasa*(0.06+borda*0.5);
    col += em*pr*(0.22+borda*0.7);
    col += au*gw*(0.12+borda*0.9);
  } else {
    col += seda*float3(0.08,0.065,0.04) + (au-0.45)*ouro*0.6;
    col -= float3(0.05,0.06,0.07)*borda; col = mix(col, col*float3(1.06,0.9,0.76), brasa*(0.35+borda*0.5));
    col = mix(col, col*float3(1.07,0.9,0.74), pr*0.8); col = mix(col, float3(0.78,0.56,0.2), gw*(0.15+borda*0.6));
  }
  return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
}

/** O fundo vivo atrás das teclas, se o Orochi estiver em uso com "Fundo vivo" ligado. */
@Composable
fun FundoOrochiSeLigado(modifier: Modifier, noite: Boolean) {
    val estado by TemaOrochi.estado.collectAsState()
    if (!estado.fundo) return
    if (FundoOrochi.disponivel && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        FundoOrochiVivo(modifier, noite)
    } else {
        val cores = if (noite) listOf(Color(0xFF0C0807), Color(0xFF1C0D0A)) else listOf(Color(0xFFE3D6C1), Color(0xFFD5C6AC))
        Canvas(modifier) { drawRect(Brush.verticalGradient(cores)) }
    }
}

private val NOMES_TOQUE = arrayOf("P0", "P1", "P2")

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun FundoOrochiVivo(modifier: Modifier, noite: Boolean) {
    val movimento by PrefsEscrita.movimento.collectAsState()
    val view = LocalView.current
    val relogio = remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    val shader = remember { RuntimeShader(FundoOrochi.AGSL) }
    val pincel = remember(shader) { ShaderBrush(shader) }
    LaunchedEffect(movimento) {
        if (movimento == Movimento.PARADO) return@LaunchedEffect
        var ult = 0L
        while (true) {
            // Escondido (o teclado fechou): não pede quadros.
            if (!view.isShown) { delay(500); continue }
            delay(FundoOrochi.INTERVALO_MS)
            val agora = android.os.SystemClock.uptimeMillis()
            // "Menos": quadro parado; só redesenha enquanto a brasa curta de um toque está acesa.
            if (movimento == Movimento.MENOS && agora - ToquesOrochi.ultimo > 300 && ult >= ToquesOrochi.ultimo + 300) continue
            ult = agora
            relogio.longValue = agora
        }
    }
    Box(modifier) {
        Canvas(
            Modifier
                .layout { m, c ->
                    // Meia resolução: o desenho tem metade do tamanho e a camada é esticada ×2.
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
            val normal = movimento == Movimento.NORMAL
            val k = FundoOrochi.ESCALA
            shader.setFloatUniform("R", size.width, size.height)
            shader.setFloatUniform("T", if (normal) FundoOrochi.tempo(agora) else 4.5f)
            shader.setFloatUniform("DARK", if (noite) 1f else 0f)
            shader.setFloatUniform("VIVO", 1f)
            val dur = FundoOrochi.duracaoToque(movimento)
            for (i in 0..2) {
                val idade = ToquesOrochi.idade(ToquesOrochi.t[i], agora, dur)
                shader.setFloatUniform(NOMES_TOQUE[i], ToquesOrochi.x[i] * k, ToquesOrochi.y[i] * k, idade)
            }
            val ig = if (normal) ToquesOrochi.idade(ToquesOrochi.gt, agora, 900) else 2f
            shader.setFloatUniform("G", ToquesOrochi.gx * k, ToquesOrochi.gy * k, ig)
            drawRect(pincel)
        }
    }
}
