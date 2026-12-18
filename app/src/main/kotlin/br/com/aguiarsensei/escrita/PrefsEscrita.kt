package br.com.aguiarsensei.escrita

import android.content.Context
import android.provider.Settings
import br.com.aguiarsensei.visual.Movimento
import br.com.aguiarsensei.cosmeticos.Magia
import br.com.aguiarsensei.cosmeticos.Tanabata
import br.com.aguiarsensei.visual.Tempos
import br.com.aguiarsensei.visual.TipoSom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.hypot

/** Estilo do desenho do traço (só a aparência; o reconhecimento é o mesmo). */
enum class EstiloTraco(val rotulo: String, val explicacao: String, val cosmetico: String? = null) {
    SIMPLES("Simples", "Linha cheia, como caneta"),
    CONTORNO("Contorno", "Só a borda do traço, sem preenchimento"),
    BORDA("Com borda", "Tinta com borda clara: aparece sobre qualquer fundo"),
    PINCEL("Pincel", "Engrossa devagar e afina rápido, como pincel de caligrafia"),
    /** Cosmético do artefato Tanabata (0.0.44): só aparece desbloqueado (Desbloqueios). Substitui o Rasgo. */
    TANABATA("Tanabata 天の川", "Escrever vira desenhar uma constelação: rio de luz, nebulosa e estrelas", "ja-tanabata"),
    /** Cosmético do artefato Kitsune-men (0.0.46): fogo-fátuo azul que vira bolinhas de fogo. */
    KITSUNE("Kitsune-bi 狐火", "O traço acende como fogo-fátuo azul e vira bolinhas de fogo que flutuam", "ja-kitsune-men"),
    /** Cosmético do artefato Senbazuru (0.0.47): tira de papel dobrado que vira tsurus, selo 千 e som de papel. */
    SENBAZURU("Senbazuru 千羽鶴", "O traço vira uma tira de papel dobrado; a letra pronta vira tsurus que voam", "ja-senbazuru"),
    /** Cosmético do artefato Yamata no Orochi (0.0.51, teclado inteiro): corpo de escamas em brasa, serpentes, selo 八, tema, fundo vivo e sons. */
    OROCHI("Orochi 八岐大蛇", "O traço vira o corpo de escamas da serpente em brasa; a letra pronta solta serpentes de brasa", "ja-orochi"),
    /** Cosmético do artefato Taiji (0.1.8): nanquim que se espalha no papel com fios de qi; a letra pronta vira um pequeno taiji que gira. */
    TAIJI("Taiji 太极", "O traço é nanquim que se espalha no papel, com fios de qi em volta; a letra pronta vira um pequeno taiji que gira", "zh-taiji"),
    /** Cosmético do artefato Bússola chinesa (0.1.9): bronze em relevo com sulco de metal, trigramas e o luopan com a colher que aponta o sul. */
    BUSSOLA("Bússola 司南", "O traço vira bronze em relevo com um sulco de metal e trigramas ao lado; a letra pronta vira um luopan cuja colher aponta o sul", "zh-compass"),
    /** Cosmético do artefato Lanternas (0.1.10, feitiço): papel vermelho aceso por dentro; a letra pronta vira lanternas que sobem, selo 福 e som de vela. */
    LANTERNAS("Lanternas 灯笼", "O traço é papel vermelho de lanterna aceso por dentro; a letra pronta vira lanternas que sobem, com o selo 福", "zh-lanterns"),
    /** Cosmético do artefato Portão do Dragão (0.1.11, teclado inteiro): água de jade em filete de ouro; a carpa salta o portão e vira dragão; tema, molduras, letra própria, fundo vivo e sons. */
    DRAGAO("Portão do Dragão 龙门", "O traço é água de jade num filete de ouro; a letra pronta vira a carpa que salta o portão e se torna dragão", "zh-dragon-gate"),
    /** Cosmético do artefato Alice (0.1.12): a cauda listrada do Gato de Cheshire em gravura; o gato aparece e some, o sorriso por último. */
    ALICE("Alice", "O traço é a cauda listrada do Gato de Cheshire; a letra pronta vira o gato, que some e deixa o sorriso por último", "en-alice"),
    ;

    val magico get() = cosmetico != null
}

/**
 * Preferências da escrita à mão (Teclado 0.0.31), guardadas só no celular ("aguiarsensei").
 * O painel, a camada da tela toda e a tela de ajustes observam os mesmos StateFlows: mudar
 * num lugar vale na hora nos outros, e tudo continua igual entre questões e ao reabrir.
 */
object PrefsEscrita {
    private const val PREFS = "aguiarsensei"
    private const val CHAVE_AUTO = "escrita_auto_ms"
    private const val CHAVE_CHEIA = "escrita_tela_cheia"
    private const val CHAVE_TRACO = "escrita_traco_dp"
    private const val CHAVE_DICAS = "escrita_dicas"
    private const val CHAVE_ESTILO = "escrita_estilo"
    private const val CHAVE_DESLIZAR = "deslizar_ligado"
    private const val CHAVE_MOVIMENTO = "movimento"
    private const val CHAVE_CORRIGIR = "corrigir_ligado"
    private const val CHAVE_APRENDER = "aprender_palavras"
    private const val CHAVE_TIPO_SOM = "som_tipo"

    /** Tempos do modo automático (0 = desligado), com o rótulo escrito por extenso. */
    val OPCOES_AUTO = listOf(0L to "não", 600L to "0,6 s", 1000L to "1 s", 1500L to "1,5 s")

    /** Espessura do traço (dp). */
    val OPCOES_TRACO = listOf(3f to "fino", 5f to "médio", 8f to "grosso", 12f to "bem grosso")

    private val _autoMs = MutableStateFlow(0L)
    private val _telaToda = MutableStateFlow(false)
    private val _tracoDp = MutableStateFlow(5f)
    private val _dicas = MutableStateFlow(true)
    private val _estilo = MutableStateFlow(EstiloTraco.SIMPLES)
    val autoMs: StateFlow<Long> = _autoMs
    val telaToda: StateFlow<Boolean> = _telaToda
    val tracoDp: StateFlow<Float> = _tracoDp
    val dicas: StateFlow<Boolean> = _dicas
    val estilo: StateFlow<EstiloTraco> = _estilo
    /** Deslizar para digitar no português (Teclado 0.0.33; antes dependia da opção de depuração do FlorisBoard). */
    private val _deslizar = MutableStateFlow(true)
    val deslizar: StateFlow<Boolean> = _deslizar
    /** Animações escolhidas pelo aluno (Teclado 0.0.34) e o que vale de fato (Android sem animações = paradas). */
    private val _movimentoEscolhido = MutableStateFlow(Movimento.NORMAL)
    val movimentoEscolhido: StateFlow<Movimento> = _movimentoEscolhido
    private val _movimento = MutableStateFlow(Movimento.NORMAL)
    val movimento: StateFlow<Movimento> = _movimento
    @Volatile private var escalaSistema = 1f
    /** Correção automática no português (Teclado 0.0.35; padrão ligada). */
    private val _corrigir = MutableStateFlow(true)
    val corrigir: StateFlow<Boolean> = _corrigir
    /** Aprender as palavras que o aluno usa (0.1.3; só no celular, Memoria.kt). */
    private val _aprender = MutableStateFlow(true)
    val aprender: StateFlow<Boolean> = _aprender
    /** Sons de papel e carimbo ou o clique do Android (Teclado 0.0.37). */
    private val _tipoSom = MutableStateFlow(TipoSom.PAPEL)
    val tipoSom: StateFlow<TipoSom> = _tipoSom

    @Volatile private var lido = false

    fun carregar(ctx: Context) {
        if (lido) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(ctx)) { val app = ctx.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { carregar(app) }; return }
        val p = prefs(ctx)
        _autoMs.value = p.getLong(CHAVE_AUTO, 0L)
        _telaToda.value = p.getBoolean(CHAVE_CHEIA, false)
        _tracoDp.value = p.getFloat(CHAVE_TRACO, 5f)
        _dicas.value = p.getBoolean(CHAVE_DICAS, true)
        _estilo.value = runCatching { EstiloTraco.valueOf(p.getString(CHAVE_ESTILO, null)!!) }.getOrDefault(EstiloTraco.SIMPLES)
        _deslizar.value = p.getBoolean(CHAVE_DESLIZAR, true)
        _corrigir.value = p.getBoolean(CHAVE_CORRIGIR, true)
        _aprender.value = p.getBoolean(CHAVE_APRENDER, true)
        _tipoSom.value = runCatching { TipoSom.valueOf(p.getString(CHAVE_TIPO_SOM, null)!!) }.getOrDefault(TipoSom.PAPEL)
        if (_tipoSom.value == TipoSom.PAPEL) br.com.aguiarsensei.visual.SonsTeclado.preparar(ctx)
        _movimentoEscolhido.value = runCatching { Movimento.valueOf(p.getString(CHAVE_MOVIMENTO, null)!!) }.getOrDefault(Movimento.NORMAL)
        escalaSistema = runCatching {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
        _movimento.value = Tempos.efetivo(_movimentoEscolhido.value, escalaSistema)
        lido = true
    }

    private fun prefs(ctx: Context) = br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS)

    fun mudarAuto(ctx: Context, v: Long) { _autoMs.value = v; prefs(ctx).edit().putLong(CHAVE_AUTO, v).apply() }
    fun mudarTelaToda(ctx: Context, v: Boolean) { _telaToda.value = v; prefs(ctx).edit().putBoolean(CHAVE_CHEIA, v).apply() }
    fun mudarTraco(ctx: Context, v: Float) { _tracoDp.value = v; prefs(ctx).edit().putFloat(CHAVE_TRACO, v).apply() }
    fun mudarDicas(ctx: Context, v: Boolean) { _dicas.value = v; prefs(ctx).edit().putBoolean(CHAVE_DICAS, v).apply() }
    fun mudarDeslizar(ctx: Context, v: Boolean) { _deslizar.value = v; prefs(ctx).edit().putBoolean(CHAVE_DESLIZAR, v).apply() }
    fun mudarTipoSom(ctx: Context, v: TipoSom) {
        _tipoSom.value = v
        if (v == TipoSom.PAPEL) br.com.aguiarsensei.visual.SonsTeclado.preparar(ctx)
        prefs(ctx).edit().putString(CHAVE_TIPO_SOM, v.name).apply()
    }
    fun mudarCorrigir(ctx: Context, v: Boolean) { _corrigir.value = v; prefs(ctx).edit().putBoolean(CHAVE_CORRIGIR, v).apply() }
    fun mudarAprender(ctx: Context, v: Boolean) { _aprender.value = v; prefs(ctx).edit().putBoolean(CHAVE_APRENDER, v).apply() }
    fun mudarMovimento(ctx: Context, v: Movimento) {
        _movimentoEscolhido.value = v
        _movimento.value = Tempos.efetivo(v, escalaSistema)
        prefs(ctx).edit().putString(CHAVE_MOVIMENTO, v.name).apply()
    }
    fun mudarEstilo(ctx: Context, v: EstiloTraco) { _estilo.value = v; prefs(ctx).edit().putString(CHAVE_ESTILO, v.name).apply() }

    fun rotuloAuto(ms: Long) = OPCOES_AUTO.firstOrNull { it.first == ms }?.second ?: "não"
    fun rotuloTraco(dp: Float) = OPCOES_TRACO.firstOrNull { it.first == dp }?.second ?: "médio"

    /** Próximo tempo do automático (o botão do quadro passa por eles em ciclo). */
    fun proximoAuto(ms: Long): Long {
        val i = OPCOES_AUTO.indexOfFirst { it.first == ms }
        return OPCOES_AUTO[(i + 1) % OPCOES_AUTO.size].first
    }

    /**
     * Largura de cada trecho no estilo PINCEL: devagar = mais grosso (até 1,5×),
     * rápido = mais fino (até 0,45×). [velocidade] em px/ms. Regra pura (PrefsEscritaTest).
     */
    fun larguraPincel(base: Float, velocidade: Float, densidade: Float): Float {
        val v = velocidade / densidade.coerceAtLeast(0.5f) // dp/ms
        return base * (1.5f - v * 0.9f).coerceIn(0.45f, 1.5f)
    }
}

/** 人 de exemplo para as amostras: um traço lento e um rápido (o pincel mostra a diferença). */
fun amostraTracos(w: Float, h: Float): List<List<Ponto>> {
    fun traco(pts: List<Pair<Float, Float>>, msPorPonto: Long) =
        pts.mapIndexed { i, (x, y) -> Ponto(x * w, y * h, i * msPorPonto) }
    val esq = (0..12).map { i -> val k = i / 12f; (0.52f - 0.34f * k * k) to (0.12f + 0.78f * k) }
    val dir = (0..12).map { i -> val k = i / 12f; (0.50f + 0.36f * k) to (0.42f + 0.48f * k * (2 - k)) }
    return listOf(traco(esq, 14), traco(dir, 30))
}

private fun caminho(t: List<Ponto>) = Path().apply {
    moveTo(t[0].x, t[0].y)
    if (t.size == 1) lineTo(t[0].x + 0.1f, t[0].y)
    for (q in t.drop(1)) lineTo(q.x, q.y)
}

/**
 * Desenha os traços no estilo escolhido. [tinta] é a cor do traço; [borda] a cor da borda
 * clara do estilo BORDA (e do halo na tela toda). Para o CONTORNO o chamador precisa
 * desenhar numa camada própria (graphicsLayer com CompositingStrategy.Offscreen): o miolo
 * é apagado com BlendMode.Clear, então o fundo (o site, na tela toda) aparece por dentro.
 */
fun DrawScope.desenharTracos(
    tracos: List<List<Ponto>>,
    estilo: EstiloTraco,
    larg: Float,
    tinta: Color,
    borda: Color,
    comHalo: Boolean = false,
    magia: Magia? = null,
    ultimoAberto: Boolean = false,
) {
    val validos = tracos.filter { it.isNotEmpty() }
    val cap = StrokeCap.Round
    val join = StrokeJoin.Round
    when (estilo) {
        EstiloTraco.SIMPLES, EstiloTraco.BORDA -> {
            val halo = estilo == EstiloTraco.BORDA || comHalo
            if (halo) for (t in validos) drawPath(caminho(t), borda, style = Stroke(larg + 5.dp.toPx(), cap = cap, join = join))
            for (t in validos) drawPath(caminho(t), tinta, style = Stroke(larg, cap = cap, join = join))
        }
        EstiloTraco.CONTORNO -> {
            val fora = (larg * 2.2f).coerceAtLeast(9.dp.toPx())
            val linha = (fora * 0.18f).coerceIn(1.5f.dp.toPx(), 3.dp.toPx())
            if (comHalo) for (t in validos) drawPath(caminho(t), borda, style = Stroke(fora + 4.dp.toPx(), cap = cap, join = join))
            for (t in validos) drawPath(caminho(t), tinta, style = Stroke(fora, cap = cap, join = join))
            for (t in validos) drawPath(caminho(t), Color.Black, style = Stroke(fora - 2 * linha, cap = cap, join = join), blendMode = BlendMode.Clear)
        }
        EstiloTraco.SENBAZURU -> with(br.com.aguiarsensei.cosmeticos.Senbazuru) {
            // Ao virar letra o papel some depressa (fade^2,2): os tsurus nascem dele.
            val apagar = magia?.apagar ?: 1f
            tiras(
                validos, larg, apagar * apagar * kotlin.math.sqrt(apagar), System.currentTimeMillis(), magia?.tempo ?: 0f, ultimoAberto,
                magia?.acabamento ?: 0, escuro = tinta.luminance() > 0.5f, animar = magia?.animar ?: false,
            )
        }
        EstiloTraco.OROCHI -> with(br.com.aguiarsensei.cosmeticos.Orochi) {
            // Tinta clara = fundo escuro: a brasa soma luz. Sem magia (amostras): parado, em bronze.
            corpos(validos, larg, escuro = tinta.luminance() > 0.5f, magia = magia, ultimoAberto = ultimoAberto)
        }
        EstiloTraco.BUSSOLA -> with(br.com.aguiarsensei.cosmeticos.Bussola) {
            // Sem shader (Android 12 ou menos, amostras): faixa de bronze com o sulco de metal.
            desenharSimples(validos, larg, magia?.apagar ?: 1f, magia?.acabamento ?: 0)
        }
        EstiloTraco.LANTERNAS -> with(br.com.aguiarsensei.cosmeticos.Lanternas) {
            // Sem shader (Android 12 ou menos, amostras): papel vermelho com miolo aceso e varetas.
            desenharSimples(validos, larg, magia?.apagar ?: 1f, magia?.acabamento ?: 0)
        }
        EstiloTraco.DRAGAO -> with(br.com.aguiarsensei.cosmeticos.Dragao) {
            // Sem shader (Android 12 ou menos, amostras): água de jade com o filete de metal.
            desenharSimples(validos, larg, magia?.apagar ?: 1f, magia?.acabamento ?: 0, escuro = tinta.luminance() > 0.5f)
        }
        EstiloTraco.ALICE -> with(br.com.aguiarsensei.cosmeticos.Alice) {
            // Sem shader (Android 12 ou menos, amostras): a cauda com contorno, filete e listras. A saída dura 3,8 s: a escrita some no começo dela.
            desenharSimples(validos, larg, magia?.let { if (it.animar) 1f - escritaSumida((1f - it.apagar) * SAIDA_MAX_MS) else it.apagar } ?: 1f, magia?.acabamento ?: 0, escuro = tinta.luminance() > 0.5f)
        }
        EstiloTraco.TAIJI -> with(br.com.aguiarsensei.cosmeticos.Taiji) {
            // Sem shader (Android 12 ou menos, amostras): franja de água e nanquim com largura de pincel.
            desenharSimples(validos, larg, magia?.apagar ?: 1f, escuro = tinta.luminance() > 0.5f)
        }
        EstiloTraco.KITSUNE -> with(br.com.aguiarsensei.cosmeticos.KitsuneBi) {
            // Sem shader (Android 12 ou menos, amostras): halo azul em camadas e o fio claro.
            desenharSimples(validos, larg, magia?.apagar ?: 1f, magia?.acabamento ?: 0, tinta.luminance() < 0.5f)
        }
        EstiloTraco.TANABATA -> with(Tanabata) {
            // Sem magia (amostras, ajustes): parado, em bronze.
            desenhar(validos, larg, magia ?: Magia(0f, 0, animar = false), ultimoAberto)
        }
        EstiloTraco.PINCEL -> {
            val d = density
            for (fase in if (comHalo) listOf(true, false) else listOf(false)) {
                for (t in validos) {
                    if (t.size == 1) {
                        drawCircle(if (fase) borda else tinta, (larg * 1.5f + if (fase) 5.dp.toPx() else 0f) / 2, Offset(t[0].x, t[0].y))
                        continue
                    }
                    var w = larg * 1.5f
                    for (i in 1 until t.size) {
                        val a = t[i - 1]; val b = t[i]
                        val dt = (b.t - a.t).coerceAtLeast(1L).toFloat()
                        val alvo = PrefsEscrita.larguraPincel(larg, hypot(b.x - a.x, b.y - a.y) / dt, d)
                        w += (alvo - w) * 0.35f // suaviza: a largura muda aos poucos
                        drawLine(
                            if (fase) borda else tinta, Offset(a.x, a.y), Offset(b.x, b.y),
                            strokeWidth = w + if (fase) 5.dp.toPx() else 0f, cap = cap,
                        )
                    }
                }
            }
        }
    }
}

