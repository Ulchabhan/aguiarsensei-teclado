package br.com.aguiarsensei.escrita

import br.com.aguiarsensei.cosmeticos.CamadasTanabata
import androidx.compose.foundation.interaction.collectIsPressedAsState

import androidx.compose.runtime.CompositionLocalProvider

/*
 * Aguiar Sensei — painel de escrita à mão dentro do teclado.
 *
 * Fluxo: o aluno escreve no quadro; 0,4 s depois do último traço o reconhecedor
 * mostra os candidatos na faixa de cima (o melhor primeiro, marcado com ✓).
 * Tocar num candidato escreve o caractere e limpa o quadro.
 *
 * Modo automático (escolha do aluno, botão "⏱" no quadro): depois de um tempo
 * sem traço novo o melhor palpite é escrito sozinho e o quadro limpa, para
 * escrever frases inteiras rápido. Os palpites do último caractere continuam na
 * faixa ("Trocar:"); tocar num deles troca o caractere já escrito. Só apagamos o
 * que NÓS escrevemos: se o texto antes do cursor mudou, o toque apenas insere.
 *
 * Tela cheia (botão "⛶"): o quadro ocupa a maior parte da tela.
 *
 * Dica de ordem dos traços ([OrdemTracos]): quando o caractere escrito tem ordem ou
 * direção claramente diferente do gabarito, um quadradinho no canto do quadro aparece
 * devagar, refaz o caractere certo com o traço errado em destaque e some sozinho (não
 * recebe toque). "💡" na faixa repete. Nunca bloqueia nem apaga nada.
 */

import android.content.Context
import androidx.compose.runtime.DisposableEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import br.com.aguiarsensei.entrada.Jeito
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard3.ImeActions
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import dev.patrickgold.florisboard.ime.keyboard3.ui.ImeKeyButton
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.k3lp.lib.text.asK3String
import kotlin.math.min

private const val PREFS = "aguiarsensei"
private const val PAUSA_MS = 400L
/** O automático espera mais quando o quadro só tem um pedaço (亻, 讠, 彳…): falta o resto da letra. */
private const val ESPERA_PEDACO_MS = 700L


@Composable
fun PainelEscrita(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imeController = LocalImeController.current
    val prefs = remember { br.com.aguiarsensei.Armazenamento.prefs(context, PREFS) }

    val linguaObservada by Jeito.linguaEscrita.collectAsState()
    val lingua = linguaObservada ?: remember { Jeito.linguaEscrita(context) }
    // Ajustes da escrita: os mesmos da tela "Escrita à mão e aparência" (PrefsEscrita), guardados no celular.
    remember { PrefsEscrita.carregar(context) }
    val autoMs by PrefsEscrita.autoMs.collectAsState()
    val telaTodaLigada by PrefsEscrita.telaToda.collectAsState()
    val pausada by CamadaTelaToda.pausada
    val telaCheia = telaTodaLigada && !pausada
    val tracoDp by PrefsEscrita.tracoDp.collectAsState()
    val dicasLigadas by PrefsEscrita.dicas.collectAsState()
    val estiloEscolhido by PrefsEscrita.estilo.collectAsState()
    // Cosméticos (0.0.44): um estilo de artefato só vale desbloqueado; senão, o Simples.
    remember { br.com.aguiarsensei.cosmeticos.Desbloqueios.carregar(context) }
    val desbloqueados by br.com.aguiarsensei.cosmeticos.Desbloqueios.mapa.collectAsState()
    val estilo = br.com.aguiarsensei.cosmeticos.Desbloqueios.emUso(estiloEscolhido, desbloqueados)
    val acabamento = estilo.cosmetico?.let { desbloqueados[it] } ?: 0
    val temaController = dev.patrickgold.florisboard.ime.theme.LocalThemeController.current
    val modoTema by temaController.effectiveThemeMode.collectAsState(dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.DAY)
    val noturno = modoTema == dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.NIGHT
    val estados by Reconhecedor.estado.collectAsState()
    val estado = estados[lingua]
    LaunchedEffect(lingua) {
        Reconhecedor.preparar(context.applicationContext, lingua)
        withContext(Dispatchers.IO) { OrdemTracos.preparar(context.applicationContext, lingua) }
    }

    val tracos = remember { mutableStateListOf<List<Ponto>>() }
    val movimentoRasgo by PrefsEscrita.movimento.collectAsState()
    // Traço sumindo (0.0.41): opTracos esmaece o traço atual no fim da espera do automático;
    // "saindo" guarda o traço que acabou de virar letra enquanto ele termina de sumir.
    val opTracos = remember { Animatable(1f) }
    var saindo by remember { mutableStateOf<List<List<Ponto>>>(emptyList()) }
    val opSaindo = remember { Animatable(0f) }
    val tarefaSaindo = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    val atual = remember { mutableStateListOf<Ponto>() }
    // Traço mágico (cosméticos, 0.0.44): cintila, respira e solta poeira estelar só com as animações
    // normais e enquanto há traço na tela; o relógio é lido só dentro do Canvas.
    val animarMagia = estilo.magico && movimentoRasgo == br.com.aguiarsensei.visual.Movimento.NORMAL
    val luzTanabata = estilo == EstiloTraco.TANABATA && br.com.aguiarsensei.cosmeticos.TanabataLuz.disponivel
    val luzKitsune = estilo == EstiloTraco.KITSUNE && br.com.aguiarsensei.cosmeticos.KitsuneBi.disponivel
    val luzTaiji = estilo == EstiloTraco.TAIJI && br.com.aguiarsensei.cosmeticos.Taiji.disponivel
    val luzBussola = estilo == EstiloTraco.BUSSOLA && br.com.aguiarsensei.cosmeticos.Bussola.disponivel
    val luzLanternas = estilo == EstiloTraco.LANTERNAS && br.com.aguiarsensei.cosmeticos.Lanternas.disponivel
    val luzDragao = estilo == EstiloTraco.DRAGAO && br.com.aguiarsensei.cosmeticos.Dragao.disponivel
    val luzAlice = estilo == EstiloTraco.ALICE && br.com.aguiarsensei.cosmeticos.Alice.disponivel
    val luzMagica = luzTanabata || luzKitsune || luzTaiji || luzBussola || luzLanternas || luzDragao || luzAlice
    val onibi = remember { br.com.aguiarsensei.cosmeticos.Onibi() }
    val tsurus = remember { br.com.aguiarsensei.cosmeticos.Tsurus() }
    val brasas = remember { br.com.aguiarsensei.cosmeticos.BrasasOrochi() }
    val recolherTaiji = remember { br.com.aguiarsensei.cosmeticos.RecolherTaiji() }
    val apontarBussola = remember { br.com.aguiarsensei.cosmeticos.ApontarBussola() }
    val soltarLanternas = remember { br.com.aguiarsensei.cosmeticos.SoltarLanternas() }
    val soltarDragao = remember { br.com.aguiarsensei.cosmeticos.SoltarDragao() }
    val soltarGato = remember { br.com.aguiarsensei.cosmeticos.SoltarGato() }
    remember { br.com.aguiarsensei.cosmeticos.AjustesEfeito.carregar(context) }
    LaunchedEffect(estilo) {
        if (estilo == EstiloTraco.SENBAZURU) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Senbazuru.preparar(context.applicationContext)
            br.com.aguiarsensei.cosmeticos.SomSenbazuru.preparar(context.applicationContext)
        }
        if (estilo == EstiloTraco.LANTERNAS) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Lanternas.preparar(context.applicationContext)
            br.com.aguiarsensei.cosmeticos.SomLanternas.preparar(context.applicationContext)
        }
        if (estilo == EstiloTraco.DRAGAO) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Dragao.preparar(context.applicationContext)
            br.com.aguiarsensei.cosmeticos.SomDragao.preparar(context.applicationContext)
        }
        if (estilo == EstiloTraco.BUSSOLA) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Bussola.preparar(context.applicationContext)
        }
        if (estilo == EstiloTraco.TAIJI) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Taiji.preparar(context.applicationContext)
        }
        if (estilo == EstiloTraco.OROCHI) withContext(Dispatchers.IO) {
            br.com.aguiarsensei.cosmeticos.Orochi.preparar(context.applicationContext)
            br.com.aguiarsensei.cosmeticos.SomOrochi.preparar(context.applicationContext)
        }
    }
    // A arte da Alice muda com o tema (gravura de dia, raspada na tinta à noite): só a do tema em uso fica na memória.
    LaunchedEffect(estilo, noturno) {
        if (estilo == EstiloTraco.ALICE) withContext(Dispatchers.IO) { br.com.aguiarsensei.cosmeticos.Alice.preparar(context.applicationContext, noturno) }
    }
    val poeira = remember { br.com.aguiarsensei.cosmeticos.PoeiraEstelar() }
    val relogio = br.com.aguiarsensei.cosmeticos.relogioMagico(
        animarMagia && (tracos.isNotEmpty() || atual.isNotEmpty() || saindo.isNotEmpty()),
    )
    fun magia(apagar: Float = 1f) = br.com.aguiarsensei.cosmeticos.Magia(
        (relogio.value % 1_000_000L) / 1000f, acabamento, animarMagia, apagar, subida = 1f - apagar,
    )
    // Escolha do estilo do traço aberta dentro do teclado (0.0.40).
    var escolhendoEstilo by remember { mutableStateOf(false) }
    var versao by remember { mutableIntStateOf(0) } // muda a cada traço começado/terminado
    var candidatos by remember { mutableStateOf<List<String>>(emptyList()) }
    var tamanho by remember { mutableStateOf(IntSize.Zero) }
    // O que o painel escreveu por último e os palpites dele (para poder trocar).
    var ultimo by remember { mutableStateOf<String?>(null) }
    var trocaveis by remember { mutableStateOf<List<String>>(emptyList()) }
    // Dica sutil de ordem/direção dos traços do último caractere (vazia = nada a dizer).
    var ultimosTracos by remember { mutableStateOf<List<List<Ponto>>>(emptyList()) }
    var dicas by remember { mutableStateOf<List<Dica>>(emptyList()) }
    var vendoDica by remember { mutableStateOf(false) }
    var dicaVez by remember { mutableIntStateOf(0) } // muda para (re)tocar a animação
    // Emenda (0.1.6): os candidatos da faixa já incluem o último escrito (可 + resto = 哥) e o SUBSTITUEM.
    var emendando by remember { mutableStateOf<String?>(null) }

    val escopo = rememberCoroutineScope()

    // Resultado do último caractere, guardado no histórico só quando ele "assenta" (o aluno
    // escreve o próximo ou fecha o quadro). Se trocar pelo outro palpite, vale o novo.
    var pendente by remember { mutableStateOf<Triple<Lingua, String, Boolean>?>(null) }

    fun assentar() {
        val p = pendente ?: return
        pendente = null
        val entrou = HistoricoOrdem.registrar(context.applicationContext, p.first, p.second, p.third)
        if (!entrou) return
        // Conectado ao site: o caractere (só ele) vai para a página Revisar.
        val lg = if (p.first == Lingua.JA) "ja" else "zh"
        val foi = br.com.aguiarsensei.site.Site.enviarOrdem(context, lg, p.second)
        if (dicasLigadas) {
            val fim = if (foi) " Vai para a página Revisar do site." else " Vale revisar."
            br.com.aguiarsensei.aviso.Aviso.mostrar("Ordem dos traços de ${p.second}: diferente em 2 das últimas 3 vezes.$fim", longo = true)
        }
    }
    DisposableEffect(Unit) { onDispose { assentar() } }

    /** Confere a ordem fora da linha da tela (com traço partido testa vários pares). */
    fun conferirOrdem(caractere: String) {
        val tr = ultimosTracos
        val lg = lingua
        pendente = null
        escopo.launch {
            val d = withContext(Dispatchers.Default) { OrdemTracos.julgar(lg, caractere, tr) }
            // Só vale se o aluno não escreveu nem trocou nada nesse meio-tempo.
            if (ultimo == caractere && ultimosTracos === tr) {
                if (d != null) pendente = Triple(lg, caractere, d.isNotEmpty())
                if (dicasLigadas && !d.isNullOrEmpty()) {
                    dicas = d; vendoDica = true; dicaVez++
                }
            }
        }
    }

    fun limparQuadro() {
        tracos.clear(); atual.clear(); candidatos = emptyList(); emendando = null; versao++
    }

    fun esquecerUltimo() {
        ultimo = null; trocaveis = emptyList()
        ultimosTracos = emptyList(); dicas = emptyList(); vendoDica = false
    }

    // A troca automática pode mudar a língua com o quadro aberto: começa limpo.
    LaunchedEffect(lingua) { limparQuadro(); esquecerUltimo() }
    // Dicionário do desempate pela palavra (少+し), carregado uma vez em segundo plano.
    LaunchedEffect(lingua) {
        if (!ContextoPalavra.pronto(lingua)) withContext(Dispatchers.IO) { ContextoPalavra.preparar(context.applicationContext, lingua) }
    }

    // Associação (联想, chinês): depois de 学, a faixa sugere 学生 / 学习 / 学校…; tocar escreve só
    // o que falta e já sugere a próxima. Lê só os últimos caracteres antes do cursor, nada sai do aparelho.
    val estadoIme by imeController.activeState.collectAsState()
    val antesDoCursor = estadoIme.content.surroundingText.textBefore.toString().takeLast(8)
    var associacaoPronta by remember { mutableStateOf(br.com.aguiarsensei.entrada.Associacao.pronto()) }
    LaunchedEffect(lingua) {
        if (lingua == Lingua.ZH && !associacaoPronta) {
            withContext(Dispatchers.IO) { br.com.aguiarsensei.entrada.Associacao.preparar(context.applicationContext) }
            associacaoPronta = br.com.aguiarsensei.entrada.Associacao.pronto()
        }
    }
    val seguintes = remember(antesDoCursor, lingua, associacaoPronta) {
        if (lingua == Lingua.ZH && associacaoPronta) br.com.aguiarsensei.entrada.Associacao.sugerir(antesDoCursor) else emptyList()
    }

    fun continuar(palavra: String) {
        assentar()
        val antes = imeController.snapshotState().content.surroundingText.textBefore.toString()
        val resto = br.com.aguiarsensei.entrada.Associacao.resto(antes, palavra)
        imeController.updateStateBlocking { emitText(resto.asK3String()) }
        esquecerUltimo() // o "Trocar:" era do caractere escrito à mão; agora vale a palavra
    }

    /** Sai da tela toda SÓ neste campo: na próxima questão ela volta (a preferência continua). */
    fun sairDaTelaToda() {
        CamadaTelaToda.pausada.value = true
        limparQuadro()
    }

    /** O traço que virou letra passa para a camada "saindo" e termina de sumir (JeitoDeSumir). */
    fun soltarTracos() {
        if (tracos.isEmpty()) return
        val de = opTracos.value
        saindo = tracos.toList()
        if (animarMagia) {
            val dens = context.resources.displayMetrics.density
            if (estilo == EstiloTraco.KITSUNE) onibi.virarBolinhas(saindo, dens, tracoDp * br.com.aguiarsensei.cosmeticos.TanabataLuz.ESCALA_ESPESSURA)
            else if (estilo == EstiloTraco.SENBAZURU) {
                val aj = br.com.aguiarsensei.cosmeticos.AjustesEfeito
                val comSelo = aj.sim(EstiloTraco.SENBAZURU, "selo")
                tsurus.virar(
                    saindo, aj.valor(EstiloTraco.SENBAZURU, "tsurus").toInt(), aj.valor(EstiloTraco.SENBAZURU, "cores").toInt(),
                    dens, tracoDp, relogio.value, comSelo,
                )
                br.com.aguiarsensei.cosmeticos.SomSenbazuru.dobrar(comSelo)
            }
            else if (estilo == EstiloTraco.OROCHI) {
                val aj = br.com.aguiarsensei.cosmeticos.AjustesEfeito
                val comSelo = aj.sim(EstiloTraco.OROCHI, "selo")
                brasas.virar(saindo, aj.valor(EstiloTraco.OROCHI, "serpentes").toInt(), dens, tracoDp, relogio.value, comSelo)
                if (comSelo) br.com.aguiarsensei.cosmeticos.SomOrochi.selo()
            }
            else if (estilo == EstiloTraco.BUSSOLA) {
                apontarBussola.virar(saindo, br.com.aguiarsensei.cosmeticos.AjustesEfeito.valor(EstiloTraco.BUSSOLA, "faiscas").toInt(), relogio.value)
            }
            else if (estilo == EstiloTraco.LANTERNAS) {
                val n = br.com.aguiarsensei.cosmeticos.AjustesEfeito.valor(EstiloTraco.LANTERNAS, "lanternas").toInt()
                soltarLanternas.virar(saindo, n, relogio.value)
                br.com.aguiarsensei.cosmeticos.SomLanternas.virar(n > 0)
            }
            else if (estilo == EstiloTraco.DRAGAO) {
                val aj = br.com.aguiarsensei.cosmeticos.AjustesEfeito
                val comSelo = aj.sim(EstiloTraco.DRAGAO, "selo")
                soltarDragao.virar(saindo, relogio.value, comSelo, aj.valor(EstiloTraco.DRAGAO, "dragao"))
                br.com.aguiarsensei.cosmeticos.SomDragao.virar(comSelo)
            }
            else if (estilo == EstiloTraco.ALICE) soltarGato.virar(saindo, relogio.value)
            else if (estilo == EstiloTraco.TAIJI) {
                recolherTaiji.virar(saindo, br.com.aguiarsensei.cosmeticos.AjustesEfeito.valor(EstiloTraco.TAIJI, "gotas").toInt(), relogio.value)
            }
            else poeira.subirAoCeu(saindo, dens)
        }
        tarefaSaindo[0]?.cancel()
        tarefaSaindo[0] = escopo.launch {
            opSaindo.snapTo(de)
            opTracos.snapTo(1f)
            val ms = br.com.aguiarsensei.visual.Tempos.sumir(movimentoRasgo, br.com.aguiarsensei.visual.JeitoDeSumir.doEstilo(estilo))
            if (ms > 0) opSaindo.animateTo(0f, tween(ms, easing = LinearEasing))
            saindo = emptyList()
        }
    }

    /**
     * O caractere anterior, se outro palpite dele casar melhor com o desenho agora que se sabe o que
     * vem depois ([texto]): 小 → 少 antes de し. null = fica. Só calcula se algum forma palavra melhor.
     */
    fun trocaDoAnterior(antesTxt: String, texto: String): String? {
        val u = ultimo ?: return null
        if (!antesTxt.endsWith(u) || Emenda.letras(u).size != 1) return null
        val lg = lingua
        val base = antesTxt.removeSuffix(u)
        fun palavra(c: String) = ContextoPalavra.combina(base + c, texto) { ContextoPalavra.conhece(lg, it) }
        val deU = palavra(u)
        val outros = trocaveis.filter { it != u }.take(ContextoPalavra.PALPITES).filter { palavra(it) > deU }
        if (outros.isEmpty()) return null
        return Forma.escolher(ultimosTracos.semTempo(), listOf(u) + outros, ::palavra) { OrdemTracos.gabarito(lg, it) }?.takeIf { it != u }
    }

    /** A pausa caiu no meio da letra: [texto] já inclui o último escrito e fica no lugar dele. */
    fun escreverEmenda(velho: String, texto: String, palpites: List<String>) {
        val antesTxt = imeController.snapshotState().content.surroundingText.textBefore.toString()
        val soAcrescenta = texto.startsWith(velho)
        if (antesTxt.endsWith(velho)) {
            if (!soAcrescenta) pendente = null // o pedaço não era uma letra: não vai para o histórico
            imeController.updateStateBlocking {
                if (!soAcrescenta) repeat(velho.codePointCount(0, velho.length)) { emitDescriptor(ImeActions.Backspace) }
                emitText((if (soAcrescenta) texto.removePrefix(velho) else texto).asK3String())
            }
        } else {
            imeController.updateStateBlocking { emitText(texto.removePrefix(velho).asK3String()) }
        }
        assentar()
        ultimo = texto
        trocaveis = palpites
        ultimosTracos = ultimosTracos + tracos.toList()
        dicas = emptyList(); vendoDica = false
        conferirOrdem(texto)
        soltarTracos()
        limparQuadro()
    }

    fun escrever(texto: String, palpites: List<String>) {
        emendando?.let { escreverEmenda(it, texto, palpites); return }
        // Desempate pela palavra: se o anterior (escrito pelo painel) tinha outro palpite que forma
        // palavra com este (小 → 少 antes de し), troca o anterior junto.
        val antesTxt = imeController.snapshotState().content.surroundingText.textBefore.toString()
        val troca = trocaDoAnterior(antesTxt, texto)
        val velho = ultimo
        if (troca != null && velho != null) {
            pendente = null // o anterior mudou: não vai para o histórico de ordem como estava
            imeController.updateStateBlocking {
                repeat(velho.codePointCount(0, velho.length)) { emitDescriptor(ImeActions.Backspace) }
                emitText(troca.asK3String())
            }
            br.com.aguiarsensei.aviso.Aviso.mostrar("Troquei $velho por $troca: forma a palavra $troca$texto.")
        }
        assentar() // o caractere anterior ficou: vai para o histórico
        imeController.updateStateBlocking { emitText(texto.asK3String()) }
        ultimo = texto
        trocaveis = palpites
        ultimosTracos = tracos.toList()
        dicas = emptyList(); vendoDica = false
        conferirOrdem(texto) // aparece sozinha no canto e some sozinha
        soltarTracos()
        limparQuadro()
    }

    /** Troca o último caractere escrito pelo painel — só se ele ainda está antes do cursor. */
    fun trocar(novo: String) {
        val velho = ultimo
        if (velho == null || velho == novo) return
        val antes = imeController.snapshotState().content.surroundingText.textBefore.toString()
        imeController.updateStateBlocking {
            if (antes.endsWith(velho)) {
                repeat(velho.codePointCount(0, velho.length)) { emitDescriptor(ImeActions.Backspace) }
            }
            emitText(novo.asK3String())
        }
        ultimo = novo
        dicas = emptyList(); vendoDica = false
        conferirOrdem(novo)
    }

    // Reconhece depois de uma pausa curta; no modo automático, escreve o melhor depois do tempo escolhido.
    LaunchedEffect(versao, lingua, estado, autoMs) {
        opTracos.snapTo(1f) // voltou a escrever: o traço volta inteiro
        if (tracos.isEmpty()) {
            candidatos = emptyList(); emendando = null; return@LaunchedEffect
        }
        delay(PAUSA_MS)
        if (atual.isNotEmpty()) return@LaunchedEffect // ainda escrevendo
        val antesTxt = imeController.snapshotState().content.surroundingText.textBefore.toString()
        val brutos = Reconhecedor.reconhecer(lingua, tracos.toList(), tamanho.width.toFloat(), tamanho.height.toFloat(), antesTxt)
        val lg = lingua
        val agora = tracos.toList()
        // O palpite que melhor casa com o desenho sobe para o 1º lugar (✓); formar palavra só ajuda a desempatar.
        val melhor = withContext(Dispatchers.Default) {
            Forma.escolher(
                agora.semTempo(), brutos.take(ContextoPalavra.PALPITES),
                palavra = { c -> ContextoPalavra.combina(antesTxt, c) { ContextoPalavra.conhece(lg, it) } },
            ) { OrdemTracos.gabarito(lg, it) }
        }
        var achados = if (melhor == null || melhor == brutos.firstOrNull()) brutos else listOf(melhor) + brutos.filter { it != melhor }

        // Emenda: o automático escreveu um pedaço (可) e o aluno continuou a mesma letra (哥)?
        val velho = ultimo
        val tracosVelhos = ultimosTracos
        var novaEmenda: String? = null
        if (velho != null && achados.isNotEmpty() && tracosVelhos.isNotEmpty() && antesTxt.endsWith(velho) &&
            agora.first().first().t - tracosVelhos.last().last().t <= Emenda.PAUSA_MAX_MS && tracosVelhos.size + agora.size <= Emenda.TRACOS_MAX
        ) {
            val todos = tracosVelhos + agora
            val juntos = Reconhecedor.reconhecer(lg, todos, tamanho.width.toFloat(), tamanho.height.toFloat(), antesTxt.removeSuffix(velho))
            val junto = juntos.firstOrNull()
            if (junto != null) {
                val v = withContext(Dispatchers.Default) {
                    Emenda.julgar(Emenda.medir(todos.semTempo(), tracosVelhos.size, velho, brutos.first(), junto) { OrdemTracos.gabarito(lg, it) })
                }
                val separados = achados.take(3).map { velho + it }
                if (v != Emenda.Veredito.NAO) novaEmenda = velho
                if (v == Emenda.Veredito.SIM) achados = (juntos.take(3) + separados).distinct()
                if (v == Emenda.Veredito.TALVEZ) achados = (separados.take(1) + junto + separados.drop(1)).distinct()
            }
        }
        if (atual.isNotEmpty()) return@LaunchedEffect // recomeçou a escrever enquanto reconhecia
        emendando = novaEmenda
        candidatos = achados
        if (autoMs > 0 && achados.isNotEmpty()) {
            val pedaco = if (novaEmenda == null && Reconhecedor.soPedaco(lg, achados.first())) ESPERA_PEDACO_MS else 0L
            val (antes, esmaece) = br.com.aguiarsensei.visual.Tempos.esmaecer(movimentoRasgo, (autoMs - PAUSA_MS).coerceAtLeast(0) + pedaco)
            delay(antes)
            if (atual.isNotEmpty()) return@LaunchedEffect
            if (esmaece > 0) {
                opTracos.animateTo(br.com.aguiarsensei.visual.Tempos.OPACIDADE_ANTES_DE_SUMIR, tween(esmaece.toInt(), easing = LinearEasing))
            }
            if (atual.isNotEmpty()) return@LaunchedEffect
            escrever(achados.first(), achados)
        }
    }

    val alturaLinha = FlorisImeSizing.keyboardRowBaseHeight
    val espessura = with(LocalDensity.current) { tracoDp.dp.toPx() }
    // Na tela toda a linha de baixo fica um pouco mais alta: é ela que o aluno usa o tempo todo.
    val alturaBaixo = if (telaCheia) alturaLinha * 1.15f else alturaLinha * 0.9f
    val alturaPainel = if (telaCheia) {
        alturaLinha + alturaBaixo
    } else {
        FlorisImeSizing.imeUiHeight()
    }
    val mostrandoSeguintes = tracos.isEmpty() && seguintes.isNotEmpty()
    val mostrandoTroca = candidatos.isEmpty() && (trocaveis.isNotEmpty() || mostrandoSeguintes)

    SnyggColumn(
        elementName = FlorisImeUi.Media.elementName,
        modifier = modifier.fillMaxWidth().height(alturaPainel),
    ) {
        // Faixa de candidatos (do que está no quadro) ou, se o quadro está vazio, do último escrito.
        SnyggRow(
            elementName = FlorisImeUi.SmartbarCandidatesRow.elementName,
            modifier = Modifier.fillMaxWidth().height(alturaLinha).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                candidatos.isNotEmpty() -> candidatos.take(10).forEachIndexed { i, c ->
                    Candidato(c, destaque = i == 0, descricao = if (i == 0) "Melhor palpite: $c" else c) {
                        escrever(c, candidatos)
                    }
                }
                mostrandoTroca -> {
                    if (dicas.isNotEmpty()) {
                        val rotuloDica = if (dicas.any { it is Dica.Ordem }) "💡 Ordem dos traços" else "💡 Direção do traço"
                        SnyggBox(
                            elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
                            modifier = Modifier.fillMaxHeight(),
                            clickAndSemanticsModifier = Modifier
                                .clickable { vendoDica = true; dicaVez++ }
                                .semantics { contentDescription = "$rotuloDica: toque para ver de novo no quadro" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = rotuloDica,
                                color = LocalContentColor.current,
                                fontSize = 15.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                    if (trocaveis.isNotEmpty()) {
                        SnyggText(
                            elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            text = "Trocar:",
                        )
                        // Com a associação na faixa, poucas trocas, para "Continuar:" aparecer sem rolar.
                        trocaveis.take(if (mostrandoSeguintes) 4 else 10).forEach { c ->
                            Candidato(c, destaque = c == ultimo, descricao = if (c == ultimo) "$c, já escrito" else "Trocar o último por $c") {
                                trocar(c)
                            }
                        }
                    }
                    if (mostrandoSeguintes) {
                        SnyggText(
                            elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                            text = "Continuar:",
                        )
                        seguintes.forEach { w ->
                            Candidato(w, destaque = false, descricao = "Continuar com a palavra $w") { continuar(w) }
                        }
                    }
                }
                else -> {
                    val aviso = when {
                        estado is EstadoModelo.Baixando -> "Baixando o reconhecimento (${lingua.rotulo}), só desta vez…"
                        estado is EstadoModelo.Falhou -> "Não consegui baixar o reconhecimento. Verifique a internet."
                        tracos.isEmpty() -> "Escreva no quadro: um ou mais caracteres"
                        else -> "Reconhecendo…"
                    }
                    SnyggText(elementName = FlorisImeUi.SmartbarCandidateWordText.elementName, modifier = Modifier.padding(horizontal = 12.dp), text = aviso)
                    // Interruptor das dicas de ordem: aqui na faixa (quadro vazio), para não tomar espaço do quadro.
                    if (tracos.isEmpty()) {
                        val rotulo = if (dicasLigadas) "💡 Dicas: sim" else "💡 Dicas: não"
                        SnyggBox(
                            elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
                            modifier = Modifier
                                .padding(vertical = 4.dp)
                                .fillMaxHeight()
                                .border(1.5.dp, Color.Gray.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                            clickAndSemanticsModifier = Modifier
                                .clickable(role = Role.Button) {
                                    val ligar = !dicasLigadas
                                    PrefsEscrita.mudarDicas(context, ligar)
                                    if (!ligar) { dicas = emptyList(); vendoDica = false }
                                }
                                .semantics {
                                    contentDescription = if (dicasLigadas) {
                                        "Dicas de ordem dos traços ligadas. Toque para desligar"
                                    } else {
                                        "Dicas de ordem dos traços desligadas. Toque para ligar"
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = rotulo,
                                color = LocalContentColor.current,
                                fontSize = 15.sp,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        // Quadro de escrita.
        if (!telaCheia) {
            SnyggBox(
                elementName = FlorisImeUi.MediaEmojiKey.elementName,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { tamanho = it }
                    .semantics { contentDescription = "Quadro de escrita à mão" }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            atual.clear()
                            atual.add(Ponto(down.position.x, down.position.y, System.currentTimeMillis()))
                            down.consume()
                            versao++ // cancela um reconhecimento/escrita automática pendente enquanto escreve
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                atual.add(Ponto(ch.position.x, ch.position.y, System.currentTimeMillis()))
                                ch.consume()
                            }
                            if (atual.isNotEmpty()) tracos.add(atual.toList())
                            atual.clear()
                            versao++
                        }
                    },
            ) {
                val cor = LocalContentColor.current
                Canvas(Modifier.fillMaxSize()) {
                    val guia = cor.copy(alpha = 0.12f)
                    drawLine(guia, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2f)
                    drawLine(guia, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 2f)
                }
                // Tanabata em luz (0.0.45, Android 13+): máscara + desfoque + shader, miolo por cima.
                if (luzTanabata) {
                    CamadasTanabata(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzKitsune) {
                    br.com.aguiarsensei.cosmeticos.CamadasKitsune(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzLanternas) {
                    br.com.aguiarsensei.cosmeticos.CamadasLanternas(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzDragao) {
                    br.com.aguiarsensei.cosmeticos.CamadasDragao(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzAlice) {
                    br.com.aguiarsensei.cosmeticos.CamadasAlice(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzBussola) {
                    br.com.aguiarsensei.cosmeticos.CamadasBussola(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                if (luzTaiji) {
                    br.com.aguiarsensei.cosmeticos.CamadasTaiji(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, espessura, acabamento, noturno, animarMagia)
                }
                // Traço que acabou de virar letra, sumindo (por baixo do traço novo).
                if (!luzMagica && saindo.isNotEmpty()) {
                    // O traço mágico apaga por partes (o rio antes, as estrelas sobem): sem alfa da camada.
                    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = if (estilo.magico) 1f else opSaindo.value }) {
                        desenharTracos(saindo, estilo, espessura, cor, if (noturno) COR_TINTA else Color.White, magia = magia(opSaindo.value))
                    }
                }
                // Camada própria: o estilo "Contorno" apaga o miolo do traço sem apagar as guias.
                if (!luzMagica) Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = opTracos.value }) {
                    val bordaClara = if (noturno) COR_TINTA else Color.White
                    desenharTracos(tracos + listOf(atual.toList()), estilo, espessura, cor, bordaClara, magia = magia(), ultimoAberto = atual.isNotEmpty())
                }
                if (animarMagia && estilo == EstiloTraco.KITSUNE) OnibiNoQuadro(onibi, relogio, atual, acabamento, !noturno)
                else if (animarMagia && estilo == EstiloTraco.SENBAZURU) br.com.aguiarsensei.cosmeticos.TsurusNoQuadro(tsurus, relogio, atual)
                else if (animarMagia && estilo == EstiloTraco.OROCHI) br.com.aguiarsensei.cosmeticos.BrasasNoQuadro(brasas, relogio, atual, acabamento, noturno, animarMagia)
                else if (animarMagia && estilo == EstiloTraco.TAIJI) br.com.aguiarsensei.cosmeticos.TaijiNoQuadro(recolherTaiji, relogio, espessura, acabamento, noturno)
                else if (animarMagia && estilo == EstiloTraco.BUSSOLA) br.com.aguiarsensei.cosmeticos.BussolaNoQuadro(apontarBussola, relogio, espessura, acabamento, noturno)
                else if (animarMagia && estilo == EstiloTraco.LANTERNAS) br.com.aguiarsensei.cosmeticos.LanternasNoQuadro(soltarLanternas, relogio, atual, espessura, acabamento, noturno)
                else if (animarMagia && estilo == EstiloTraco.DRAGAO) br.com.aguiarsensei.cosmeticos.DragaoNoQuadro(soltarDragao, relogio, atual, espessura, acabamento, noturno)
                else if (animarMagia && estilo == EstiloTraco.ALICE) br.com.aguiarsensei.cosmeticos.AliceNoQuadro(soltarGato, relogio, tracos, atual, acabamento, noturno)
                else if (animarMagia) PoeiraNoQuadro(poeira, relogio, atual, acabamento, !noturno)
                val gabarito = ultimo?.let { OrdemTracos.gabarito(lingua, it) }
                if (vendoDica && gabarito != null) {
                    DicaMini(
                        ultimo!!, gabarito, dicas, dicaVez,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 8.dp),
                    ) { vendoDica = false }
                }
                // Ajustes rápidos no canto do quadro (por cima dos traços, sempre com texto).
                FlowRow(
                    modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val rotuloAuto = "Auto: " + PrefsEscrita.rotuloAuto(autoMs)
                    SnyggButton(
                        elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                        onClick = { PrefsEscrita.mudarAuto(context, PrefsEscrita.proximoAuto(autoMs)) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp).semantics {
                            contentDescription = "$rotuloAuto. Toque para mudar o tempo de escrever sozinho"
                        },
                    ) { Rotulo("⏱ $rotuloAuto") }
                    SnyggButton(
                        elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                        onClick = {
                            // Liga e fica ligada (também nas próximas questões); os ajustes desligam.
                            PrefsEscrita.mudarTelaToda(context, true)
                            CamadaTelaToda.pausada.value = false
                            limparQuadro()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp).semantics {
                            contentDescription = "Escrever na tela toda, vendo a questão por baixo"
                        },
                    ) { Rotulo("⛶ Tela toda") }
                    SnyggButton(
                        elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                        onClick = { escolhendoEstilo = true },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp).semantics {
                            contentDescription = "Estilo do traço: ${estilo.rotulo}. Toque para escolher outro"
                        },
                    ) { Rotulo("✎ Estilo") }
                    SnyggButton(
                        elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                        onClick = { br.com.aguiarsensei.ajustes.TemaTeclado.trocarRapido(context, noturno) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp).semantics {
                            contentDescription = "Tema do teclado: " + (if (noturno) "noturno (escuro)" else "diurno (claro)") + ". Toque para mudar"
                        },
                    ) { Rotulo(if (noturno) "🌙 Noite" else "☀ Dia") }
                    SnyggButton(
                        elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                        onClick = { br.com.aguiarsensei.ajustes.AjustesActivity.abrir(context) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 44.dp).semantics {
                            contentDescription = "Ajustes da escrita: estilo e espessura do traço, tema, tela toda"
                        },
                    ) { Rotulo("⚙ Ajustes") }
                }
                if (escolhendoEstilo) {
                    // Por cima do quadro, no mesmo fundo dele (tema claro ou escuro do teclado).
                    SnyggBox(elementName = FlorisImeUi.MediaEmojiKey.elementName, modifier = Modifier.matchParentSize()) {
                        EscolhaEstilo(
                            estilo, tracoDp,
                            texto = LocalContentColor.current,
                            borda = if (noturno) COR_TINTA else Color.White,
                            escolher = { PrefsEscrita.mudarEstilo(context, it); escolhendoEstilo = false },
                            fechar = { escolhendoEstilo = false },
                        )
                    }
                }
            }

        } else {
            // Tela toda: o quadro vira uma camada transparente acima do teclado (CamadaTelaToda).
            val densidade = LocalDensity.current
            val linguaAgora = androidx.compose.runtime.rememberUpdatedState(lingua)
            // O conteúdo é refeito a cada recomposição e lido por um estado (0.0.48): antes ele era
            // instalado uma vez só e guardava o estilo, o tema e o acabamento do momento em que a tela
            // toda abriu — trocar o estilo pelo ✎ Estilo não mudava o desenho até sair e entrar de novo.
            val conteudoTelaToda: @Composable BoxScope.() -> Unit = {
                    val esp = with(densidade) { (tracoDp * 1.4f).dp.toPx() }
                    // Tinta escura com borda clara no tema claro; tinta clara com borda escura no noturno.
                    val tinta = if (noturno) COR_PAPEL else COR_TINTA
                    val clara = if (noturno) COR_TINTA else Color.White
                    val toqueMax = with(densidade) { CamadaTelaToda.TOQUE_MAX_DP.dp.toPx() }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .onSizeChanged { tamanho = it }
                            .semantics { contentDescription = "Escrita na tela toda. Um toque rápido com o quadro vazio sai" }
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    val vazio = tracos.isEmpty()
                                    val t0 = System.currentTimeMillis()
                                    var longe = 0f
                                    atual.clear()
                                    atual.add(Ponto(down.position.x, down.position.y, t0))
                                    down.consume()
                                    versao++
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        longe = maxOf(longe, (ch.position - down.position).getDistance())
                                        atual.add(Ponto(ch.position.x, ch.position.y, System.currentTimeMillis()))
                                        ch.consume()
                                    }
                                    val dur = System.currentTimeMillis() - t0
                                    if (CamadaTelaToda.ehToqueDeSair(vazio, dur, longe / toqueMax * CamadaTelaToda.TOQUE_MAX_DP)) {
                                        atual.clear()
                                        sairDaTelaToda()
                                    } else {
                                        if (atual.isNotEmpty()) tracos.add(atual.toList())
                                        atual.clear()
                                        versao++
                                    }
                                }
                            },
                    ) {
                        // Moldura da área de escrita (tracejada, no vermelho do carimbo).
                        Canvas(Modifier.fillMaxSize()) {
                            val borda = 2.dp.toPx()
                            drawRoundRect(
                                COR_CARIMBO.copy(alpha = 0.55f),
                                topLeft = Offset(borda, borda),
                                size = androidx.compose.ui.geometry.Size(size.width - 2 * borda, size.height - 2 * borda),
                                cornerRadius = CornerRadius(18.dp.toPx()),
                                style = Stroke(width = borda, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                            )
                        }
                        if (luzTanabata) {
                            // Sobre o site: o fundo de baixo é desconhecido, então o bolsão usa a noite inteira.
                            CamadasTanabata(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, false, animarMagia)
                        }
                        if (luzKitsune) {
                            br.com.aguiarsensei.cosmeticos.CamadasKitsune(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, false, animarMagia)
                        }
                        if (luzLanternas) {
                            br.com.aguiarsensei.cosmeticos.CamadasLanternas(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, noturno, animarMagia)
                        }
                        if (luzDragao) {
                            br.com.aguiarsensei.cosmeticos.CamadasDragao(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, noturno, animarMagia)
                        }
                        if (luzAlice) {
                            br.com.aguiarsensei.cosmeticos.CamadasAlice(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, noturno, animarMagia)
                        }
                        if (luzBussola) {
                            br.com.aguiarsensei.cosmeticos.CamadasBussola(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, noturno, animarMagia)
                        }
                        if (luzTaiji) {
                            // Sobre o site: nanquim escuro de dia e gofun claro à noite, como a tinta da tela toda.
                            br.com.aguiarsensei.cosmeticos.CamadasTaiji(tracos, atual, saindo, opSaindo.asState(), opTracos.asState(), relogio, esp, acabamento, noturno, animarMagia)
                        }
                        if (!luzMagica && saindo.isNotEmpty()) {
                            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = if (estilo.magico) 1f else opSaindo.value }) {
                                desenharTracos(saindo, estilo, esp, tinta, clara.copy(alpha = 0.9f), comHalo = estilo == EstiloTraco.SIMPLES, magia = magia(opSaindo.value))
                            }
                        }
                        // Traços numa camada própria (o "Contorno" deixa o site aparecer por dentro do traço).
                        if (!luzMagica) Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = opTracos.value }) {
                            // "Simples" ganha um halo fino: sem ele a tinta some sobre texto do site da mesma cor.
                            desenharTracos(tracos + listOf(atual.toList()), estilo, esp, tinta, clara.copy(alpha = 0.9f), comHalo = estilo == EstiloTraco.SIMPLES, magia = magia(), ultimoAberto = atual.isNotEmpty())
                        }
                        // Sobre o site o fundo é desconhecido: as bolinhas levam a névoa escura para aparecer.
                        if (animarMagia && estilo == EstiloTraco.KITSUNE) OnibiNoQuadro(onibi, relogio, atual, acabamento, true)
                        else if (animarMagia && estilo == EstiloTraco.SENBAZURU) br.com.aguiarsensei.cosmeticos.TsurusNoQuadro(tsurus, relogio, atual)
                        else if (animarMagia && estilo == EstiloTraco.OROCHI) br.com.aguiarsensei.cosmeticos.BrasasNoQuadro(brasas, relogio, atual, acabamento, false, animarMagia)
                        else if (animarMagia && estilo == EstiloTraco.TAIJI) br.com.aguiarsensei.cosmeticos.TaijiNoQuadro(recolherTaiji, relogio, esp, acabamento, noturno)
                        else if (animarMagia && estilo == EstiloTraco.BUSSOLA) br.com.aguiarsensei.cosmeticos.BussolaNoQuadro(apontarBussola, relogio, esp, acabamento, noturno)
                        else if (animarMagia && estilo == EstiloTraco.LANTERNAS) br.com.aguiarsensei.cosmeticos.LanternasNoQuadro(soltarLanternas, relogio, atual, esp, acabamento, noturno)
                        else if (animarMagia && estilo == EstiloTraco.DRAGAO) br.com.aguiarsensei.cosmeticos.DragaoNoQuadro(soltarDragao, relogio, atual, esp, acabamento, noturno)
                        else if (animarMagia && estilo == EstiloTraco.ALICE) br.com.aguiarsensei.cosmeticos.AliceNoQuadro(soltarGato, relogio, tracos, atual, acabamento, noturno)
                        else if (animarMagia) PoeiraNoQuadro(poeira, relogio, atual, acabamento, false)
                        // Faixa de cima numa linha só (0.0.36): aviso à esquerda ocupa o que sobra e quebra
                        // em 2 linhas se precisar; botões à direita com tamanho fixo — nada fica por cima de nada.
                        Row(
                            modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(Modifier.weight(1f)) {
                                if (tracos.isEmpty() && atual.isEmpty()) {
                                    Text(
                                        text = "✍ Escreva em qualquer lugar. Um toque rápido sai.",
                                        color = Color.White,
                                        fontSize = 16.sp,
                                        maxLines = 2,
                                        modifier = Modifier
                                            .background(COR_TINTA.copy(alpha = 0.88f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            // Botões em duas linhas à direita (0.0.40): Auto + Sair em cima, Estilo embaixo.
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val rotuloAuto = "Auto: " + PrefsEscrita.rotuloAuto(autoMs)
                                    BotaoCamada("⏱ $rotuloAuto", "$rotuloAuto. Toque para mudar o tempo de escrever sozinho") {
                                        PrefsEscrita.mudarAuto(context, PrefsEscrita.proximoAuto(autoMs))
                                    }
                                    BotaoCamada("✕ Sair", "Sair da escrita na tela toda (volta na próxima questão)") { sairDaTelaToda() }
                                }
                                BotaoCamada("✎ Estilo", "Estilo do traço: ${estilo.rotulo}. Toque para escolher outro") { escolhendoEstilo = true }
                            }
                        }
                        if (escolhendoEstilo) {
                            Box(
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(start = 8.dp, end = 8.dp, top = 118.dp)
                                    .fillMaxWidth()
                                    .background(COR_TINTA.copy(alpha = 0.95f), RoundedCornerShape(18.dp)),
                            ) {
                                EscolhaEstilo(
                                    estilo, tracoDp,
                                    texto = Color.White,
                                    borda = COR_TINTA,
                                    escolher = { PrefsEscrita.mudarEstilo(context, it); escolhendoEstilo = false },
                                    fechar = { escolhendoEstilo = false },
                                )
                            }
                        }
                        val ult = ultimo
                        val gab = ult?.let { OrdemTracos.gabarito(linguaAgora.value, it) }
                        if (vendoDica && ult != null && gab != null) {
                            DicaMini(ult, gab, dicas, dicaVez, modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) { vendoDica = false }
                        }
                    }
                }
            val conteudoVivo = androidx.compose.runtime.rememberUpdatedState(conteudoTelaToda)
            DisposableEffect(Unit) {
                CamadaTelaToda.conteudo.value = { conteudoVivo.value(this) }
                onDispose { CamadaTelaToda.conteudo.value = null }
            }
        }

        // Linha de baixo (a mesma nos dois modos), na ordem de um teclado comum:
        // trocas à esquerda · espaço largo no meio · apagar e ENVIAR (carimbo vermelho) à direita.
        SnyggRow(
            elementName = FlorisImeUi.MediaBottomRow.elementName,
            modifier = Modifier.fillMaxWidth().height(alturaBaixo),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ImeKeyButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                output = ImeActions.ShowTextPanel,
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Voltar ao teclado de letras" },
            ) { Rotulo("ABC") }
            SnyggButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                onClick = {
                    Jeito.alunoTrocouLinguaDoQuadro(context, if (lingua == Lingua.ZH) Lingua.JA else Lingua.ZH)
                },
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Trocar língua da escrita, agora ${lingua.rotulo}" },
            ) { Rotulo(lingua.rotulo) }
            SnyggButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                onClick = {
                    if (tracos.isNotEmpty()) {
                        tracos.removeAt(tracos.lastIndex); versao++
                    }
                },
                enabled = tracos.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.weight(1f).fillMaxHeight().semantics { contentDescription = "Desfazer o último traço" },
            ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, tint = LocalContentColor.current) }
            SnyggButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                onClick = {
                    val melhor = candidatos.firstOrNull()
                    if (melhor != null) {
                        escrever(melhor, candidatos)
                    } else {
                        imeController.updateStateBlocking { emitText(" ".asK3String()) }
                        esquecerUltimo()
                    }
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(2.0f).fillMaxHeight().semantics {
                    contentDescription = if (candidatos.isNotEmpty()) "Usar o melhor palpite" else "Espaço"
                },
            ) { Rotulo(if (candidatos.isNotEmpty()) "✓ Usar" else "Espaço") }
            ImeKeyButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                output = ImeActions.Backspace,
                modifier = Modifier.weight(1.2f).fillMaxHeight().semantics { contentDescription = "Apagar" },
            )
            // Enter com a mesma cara da tecla do teclado (0.0.36): carimbo vermelho, ação em palavra
            // ("Enviar" com o selo 送, "OK", "Ir"…) e as mesmas margens dos outros botões da linha.
            val toqueEnter = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val enterApertado by toqueEnter.collectIsPressedAsState()
            val corEnter = if (noturno) COR_CARIMBO_NOITE else COR_CARIMBO
            val tintaEnter = if (noturno) COR_TINTA else Color.White
            Box(
                modifier = Modifier
                    .weight(1.8f)
                    .fillMaxHeight()
                    .padding(horizontal = 3.dp, vertical = 5.dp)
                    .background(if (enterApertado) corEnter.copy(alpha = 0.82f) else corEnter, RoundedCornerShape(10.dp))
                    .clickable(interactionSource = toqueEnter, indication = null, role = Role.Button) {
                        br.com.aguiarsensei.visual.SonsTeclado.tocarSeLigado(br.com.aguiarsensei.visual.SomTecla.CARIMBO)
                        candidatos.firstOrNull()?.let { escrever(it, candidatos) }
                        imeController.updateStateBlocking { emitDescriptor(ImeActions.Enter) }
                        esquecerUltimo()
                    }
                    .semantics { contentDescription = "Enter: confirma a resposta; se houver palpite, escreve o melhor antes" },
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalContentColor provides tintaEnter) {
                    br.com.aguiarsensei.visual.ConteudoEnter(pressionada = enterApertado) {
                        Text("↵", color = tintaEnter, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Traços do GABARITO (1, 2, …) que o aluno errou: fora de ordem ou ao contrário. */
internal fun tracosErrados(dicas: List<Dica>): Set<Int> = dicas.flatMap { d ->
    when (d) {
        is Dica.Ordem -> d.fora.map { it.second }
        is Dica.Invertido -> listOf(d.traco)
    }
}.toSet()

/** Frase curta e concreta sobre o que mudar (sempre em palavras, nunca só cor). */
internal fun textoDica(caractere: String, dicas: List<Dica>): String {
    val partes = mutableListOf<String>()
    val ordem = dicas.filterIsInstance<Dica.Ordem>().flatMap { it.fora }.sortedBy { it.second }
    when {
        ordem.size == 2 && ordem[0].first == ordem[1].second && ordem[1].first == ordem[0].second ->
            partes += "Os traços ${ordem[0].second} e ${ordem[1].second} ficaram trocados."
        ordem.size in 1..2 -> ordem.forEach { (aluno, gab) -> partes += "Atenção ao traço $gab: você o fez em ${aluno}º." }
        ordem.size > 2 -> partes += "Atenção aos traços ${ordem.take(4).joinToString(", ") { "${it.second}" }}: a ordem ficou diferente."
    }
    val inv = dicas.filterIsInstance<Dica.Invertido>().map { it.traco }.sorted()
    if (inv.size == 1) partes += "Traço ${inv[0]}: comece pelo ponto."
    if (inv.size > 1) partes += "Traços ${inv.joinToString(", ")}: comece pelo ponto."
    return "$caractere — " + partes.joinToString(" ")
}

/** Tinta e carimbo do curso (os mesmos do site). */
private val COR_TINTA = Color(0xFF17191F)
private val COR_CARIMBO = Color(0xFFC0281E)
private val COR_CARIMBO_NOITE = Color(0xFFE24A3E)
private val COR_PAPEL = Color(0xFFF4EFE6)

/** Botão da camada da tela toda: pílula escura com texto (alvo de 48 dp), legível sobre qualquer página. */
@Composable
private fun BotaoCamada(texto: String, descricao: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .background(COR_TINTA.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descricao }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, color = Color.White, fontSize = 17.sp, maxLines = 1) }
}

/** Cor de destaque do traço errado (laranja-avermelhado legível no tema claro e no escuro). */
private val COR_DESTAQUE = Color(0xFFE4572E)

/**
 * Dica mini, flutuando no canto direito do quadro: aparece devagar, refaz o caractere
 * na ordem certa (o traço errado em cor de destaque E mais grosso, com o ponto de
 * início — nunca só cor) e some sozinha. Não recebe toque: o aluno continua
 * escrevendo por cima sem perder o fio. Para leitor de tela, o texto vai na descrição.
 */
@Composable
private fun DicaMini(
    caractere: String,
    gabarito: List<List<P>>,
    dicas: List<Dica>,
    vez: Int,
    modifier: Modifier = Modifier,
    aoTerminar: () -> Unit,
) {
    val cor = LocalContentColor.current
    val errados = tracosErrados(dicas)
    val pesos = gabarito.indices.map { if ((it + 1) in errados) 2.5f else 1f }
    val inicios = pesos.runningFold(0f) { a, b -> a + b }
    val total = inicios.last()
    val opacidade = remember(vez) { Animatable(0f) }
    val progresso = remember(vez) { Animatable(0f) }
    LaunchedEffect(vez) {
        opacidade.animateTo(1f, tween(350))
        progresso.animateTo(total, tween(durationMillis = (total * 320).toInt(), easing = LinearEasing))
        delay(1200)
        opacidade.animateTo(0f, tween(700))
        aoTerminar()
    }
    val descricao = textoDica(caractere, dicas)
    Canvas(
        modifier
            .size(92.dp)
            .graphicsLayer { alpha = opacidade.value }
            .semantics { contentDescription = "Dica de ordem dos traços: $descricao" },
    ) {
        val raio = CornerRadius(14.dp.toPx())
        drawRoundRect(cor.copy(alpha = 0.07f), cornerRadius = raio)
        drawRoundRect(cor.copy(alpha = 0.25f), cornerRadius = raio, style = Stroke(width = 1.dp.toPx()))
        val lado = size.minDimension * 0.76f
        val o = (size.minDimension - lado) / 2f
        fun ponto(p: P) = Offset(o + p.x * lado, o + p.y * lado)
        val fino = 2.2.dp.toPx()
        gabarito.forEachIndexed { k, t ->
            val errado = (k + 1) in errados
            val f = ((progresso.value - inicios[k]) / pesos[k]).coerceIn(0f, 1f)
            if (f <= 0f) return@forEachIndexed
            val ate = f * (t.size - 1)
            val caminho = Path().apply {
                moveTo(ponto(t[0]).x, ponto(t[0]).y)
                var i = 1
                while (i <= ate.toInt() && i < t.size) { lineTo(ponto(t[i]).x, ponto(t[i]).y); i++ }
                val resto = ate - ate.toInt()
                if (ate.toInt() + 1 < t.size && resto > 0f) {
                    val a = ponto(t[ate.toInt()]); val b = ponto(t[ate.toInt() + 1])
                    lineTo(a.x + (b.x - a.x) * resto, a.y + (b.y - a.y) * resto)
                }
            }
            drawPath(
                caminho,
                if (errado) COR_DESTAQUE else cor.copy(alpha = 0.8f),
                style = Stroke(width = if (errado) fino * 1.9f else fino, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            if (errado) drawCircle(COR_DESTAQUE, radius = fino * 1.6f, center = ponto(t[0]))
        }
    }
}

@Composable
private fun Candidato(texto: String, destaque: Boolean, descricao: String, onClick: () -> Unit) {
    SnyggBox(
        elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
        modifier = Modifier.fillMaxHeight().widthIn(min = 52.dp),
        clickAndSemanticsModifier = Modifier
            .clickable(onClick = onClick)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (destaque) "✓$texto" else texto,
            color = LocalContentColor.current,
            fontSize = 26.sp,
            fontWeight = if (destaque) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

/** Rótulo de botão em uma linha só, na cor do tema (claro ou escuro). */
@Composable
private fun Rotulo(texto: String) {
    Text(text = texto, color = LocalContentColor.current, fontSize = 17.sp, maxLines = 1, softWrap = false)
}

/** Faíscas e bolinhas de fogo do Kitsune-bi por cima dos traços. Lê o relógio só no desenho. */
@Composable
private fun OnibiNoQuadro(
    onibi: br.com.aguiarsensei.cosmeticos.Onibi,
    relogio: androidx.compose.runtime.State<Long>,
    atual: List<Ponto>,
    acabamento: Int,
    fundoClaro: Boolean,
) {
    Canvas(Modifier.fillMaxSize()) {
        val ponta = atual.lastOrNull()?.let { Offset(it.x, it.y) }
        onibi.passo(relogio.value, ponta, density, br.com.aguiarsensei.cosmeticos.AjustesEfeito.valor(EstiloTraco.KITSUNE, "faiscas"))
        onibi.desenhar(this, acabamento, fundoClaro)
    }
}

/** Poeira estelar por cima dos traços (fora da camada que esmaece). Lê o relógio só no desenho. */
@Composable
private fun PoeiraNoQuadro(
    poeira: br.com.aguiarsensei.cosmeticos.PoeiraEstelar,
    relogio: androidx.compose.runtime.State<Long>,
    atual: List<Ponto>,
    acabamento: Int,
    fundoClaro: Boolean,
) {
    Canvas(Modifier.fillMaxSize()) {
        val ponta = atual.lastOrNull()?.let { Offset(it.x, it.y) }
        poeira.passo(relogio.value, ponta, density, br.com.aguiarsensei.cosmeticos.AjustesEfeito.valor(EstiloTraco.TANABATA, "poeira"))
        poeira.desenhar(this, acabamento, fundoClaro)
    }
}
