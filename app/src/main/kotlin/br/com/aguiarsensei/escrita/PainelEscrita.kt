package br.com.aguiarsensei.escrita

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
 * direção claramente diferente do gabarito, a animação da ordem sugerida toca sozinha
 * no quadro, destacando o traço errado, e some no próximo toque; "💡" na faixa repete.
 * Nunca bloqueia nem apaga nada.
 */

import android.content.Context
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
import kotlinx.coroutines.withContext
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.k3lp.lib.text.asK3String
import kotlin.math.min

private const val PREFS = "aguiarsensei"
private const val CHAVE_LINGUA = "escrita_lingua"
private const val CHAVE_AUTO = "escrita_auto_ms"
private const val CHAVE_CHEIA = "escrita_tela_cheia"
private const val PAUSA_MS = 400L

/** Tempos do modo automático (0 = desligado), com o rótulo escrito por extenso. */
private val OPCOES_AUTO = listOf(0L to "Auto: não", 600L to "Auto: 0,6 s", 1000L to "Auto: 1 s", 1500L to "Auto: 1,5 s")

@Composable
fun PainelEscrita(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imeController = LocalImeController.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    var lingua by remember {
        mutableStateOf(runCatching { Lingua.valueOf(prefs.getString(CHAVE_LINGUA, "ZH")!!) }.getOrDefault(Lingua.ZH))
    }
    var autoMs by remember { mutableLongStateOf(prefs.getLong(CHAVE_AUTO, 0L)) }
    var telaCheia by remember { mutableStateOf(prefs.getBoolean(CHAVE_CHEIA, false)) }
    val estados by Reconhecedor.estado.collectAsState()
    val estado = estados[lingua]
    LaunchedEffect(lingua) {
        prefs.edit().putString(CHAVE_LINGUA, lingua.name).apply()
        Reconhecedor.preparar(context.applicationContext, lingua)
        withContext(Dispatchers.IO) { OrdemTracos.preparar(context.applicationContext, lingua) }
    }

    val tracos = remember { mutableStateListOf<List<Ponto>>() }
    val atual = remember { mutableStateListOf<Ponto>() }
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

    fun limparQuadro() {
        tracos.clear(); atual.clear(); candidatos = emptyList(); versao++
    }

    fun esquecerUltimo() {
        ultimo = null; trocaveis = emptyList()
        ultimosTracos = emptyList(); dicas = emptyList(); vendoDica = false
    }

    fun escrever(texto: String, palpites: List<String>) {
        imeController.updateStateBlocking { emitText(texto.asK3String()) }
        ultimo = texto
        trocaveis = palpites
        ultimosTracos = tracos.toList()
        dicas = OrdemTracos.dicas(lingua, texto, ultimosTracos)
        vendoDica = dicas.isNotEmpty() // mostra sozinha; some no próximo toque no quadro
        if (vendoDica) dicaVez++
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
        dicas = OrdemTracos.dicas(lingua, novo, ultimosTracos)
        vendoDica = dicas.isNotEmpty()
        if (vendoDica) dicaVez++
    }

    // Reconhece depois de uma pausa curta; no modo automático, escreve o melhor depois do tempo escolhido.
    LaunchedEffect(versao, lingua, estado, autoMs) {
        if (tracos.isEmpty()) {
            candidatos = emptyList(); return@LaunchedEffect
        }
        delay(PAUSA_MS)
        if (atual.isNotEmpty()) return@LaunchedEffect // ainda escrevendo
        val achados = Reconhecedor.reconhecer(lingua, tracos.toList(), tamanho.width.toFloat(), tamanho.height.toFloat())
        candidatos = achados
        if (autoMs > 0 && achados.isNotEmpty()) {
            delay((autoMs - PAUSA_MS).coerceAtLeast(0))
            if (atual.isNotEmpty()) return@LaunchedEffect
            escrever(achados.first(), achados)
        }
    }

    val alturaLinha = FlorisImeSizing.keyboardRowBaseHeight
    val espessura = with(LocalDensity.current) { 5.dp.toPx() }
    val alturaPainel = if (telaCheia) {
        (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    } else {
        FlorisImeSizing.imeUiHeight()
    }
    val mostrandoTroca = candidatos.isEmpty() && trocaveis.isNotEmpty()

    // Na tela cheia o campo de texto fica escondido atrás do quadro: mostramos o fim da frase aqui.
    var previa by remember { mutableStateOf("") }
    LaunchedEffect(telaCheia) {
        while (telaCheia) {
            previa = runCatching {
                imeController.snapshotState().content.surroundingText.textBefore.toString().takeLast(16)
            }.getOrDefault("")
            delay(300)
        }
    }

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
                    SnyggText(
                        elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                        text = "Trocar:",
                    )
                    trocaveis.take(10).forEach { c ->
                        Candidato(c, destaque = c == ultimo, descricao = if (c == ultimo) "$c, já escrito" else "Trocar o último por $c") {
                            trocar(c)
                        }
                    }
                }
                else -> {
                    val aviso = when {
                        estado is EstadoModelo.Baixando -> "Baixando o reconhecimento (${lingua.rotulo}), só desta vez…"
                        estado is EstadoModelo.Falhou -> "Não consegui baixar o reconhecimento. Verifique a internet."
                        tracos.isEmpty() -> "Escreva um caractere no quadro"
                        else -> "Reconhecendo…"
                    }
                    SnyggText(elementName = FlorisImeUi.SmartbarCandidateWordText.elementName, modifier = Modifier.padding(horizontal = 12.dp), text = aviso)
                }
            }
        }

        // Quadro de escrita.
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
                        vendoDica = false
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
                for (t in tracos + listOf(atual.toList())) {
                    if (t.isEmpty()) continue
                    val p = Path().apply {
                        moveTo(t[0].x, t[0].y)
                        if (t.size == 1) lineTo(t[0].x + 0.1f, t[0].y)
                        for (q in t.drop(1)) lineTo(q.x, q.y)
                    }
                    drawPath(p, cor, style = Stroke(width = espessura, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            val gabarito = ultimo?.let { OrdemTracos.gabarito(lingua, it) }
            if (vendoDica && gabarito != null) {
                DicaNoQuadro(ultimo!!, gabarito, dicas, espessura, dicaVez)
            }
            if (telaCheia) {
                Text(
                    text = if (previa.isBlank()) "Texto: (vazio)" else "Texto: …$previa",
                    color = cor.copy(alpha = 0.75f),
                    fontSize = 20.sp,
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)
                        .semantics { contentDescription = "Texto já escrito: $previa" },
                )
            }
            // Ajustes rápidos no canto do quadro (por cima dos traços, sempre com texto).
            Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val rotuloAuto = OPCOES_AUTO.firstOrNull { it.first == autoMs }?.second ?: "Auto: não"
                SnyggButton(
                    elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                    onClick = {
                        val i = OPCOES_AUTO.indexOfFirst { it.first == autoMs }
                        autoMs = OPCOES_AUTO[(i + 1) % OPCOES_AUTO.size].first
                        prefs.edit().putLong(CHAVE_AUTO, autoMs).apply()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.heightIn(min = 44.dp).semantics {
                        contentDescription = "$rotuloAuto. Toque para mudar o tempo de escrever sozinho"
                    },
                ) { Rotulo("⏱ $rotuloAuto") }
                SnyggButton(
                    elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                    onClick = {
                        telaCheia = !telaCheia
                        prefs.edit().putBoolean(CHAVE_CHEIA, telaCheia).apply()
                        limparQuadro()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) { Rotulo(if (telaCheia) "⛶ Menor" else "⛶ Tela cheia") }
            }
        }

        // Linha de baixo: voltar ao teclado, língua, desfazer traço, usar/espaço, apagar.
        SnyggRow(
            elementName = FlorisImeUi.MediaBottomRow.elementName,
            modifier = Modifier.fillMaxWidth().height(alturaLinha * 0.9f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ImeKeyButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                output = ImeActions.ShowTextPanel,
                modifier = Modifier.fillMaxHeight(),
            )
            SnyggButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                onClick = {
                    lingua = if (lingua == Lingua.ZH) Lingua.JA else Lingua.ZH
                    limparQuadro(); esquecerUltimo()
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1.3f).fillMaxHeight().semantics { contentDescription = "Trocar língua da escrita, agora ${lingua.rotulo}" },
            ) { Rotulo(lingua.rotulo) }
            SnyggButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                onClick = {
                    if (tracos.isNotEmpty()) {
                        tracos.removeAt(tracos.lastIndex); versao++
                    }
                },
                enabled = tracos.isNotEmpty(),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(0.8f).fillMaxHeight().semantics { contentDescription = "Desfazer o último traço" },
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
                modifier = Modifier.weight(1.3f).fillMaxHeight().semantics {
                    contentDescription = "Espaço; se houver palpite, escreve o melhor"
                },
            ) { Rotulo(if (candidatos.isNotEmpty()) "✓ Usar" else "Espaço") }
            ImeKeyButton(
                elementName = FlorisImeUi.MediaBottomRowButton.elementName,
                output = ImeActions.Backspace,
                modifier = Modifier.fillMaxHeight(),
            )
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

/**
 * Mostra, por cima do quadro, a ordem sugerida: cada traço do gabarito aparece na
 * sua vez, com o número e um ponto no começo. O traço que o aluno errou fica mais
 * grosso, com o número num círculo, uma seta no fim e mais tempo na animação; o
 * texto diz qual é. A cor nunca é a única informação. Some quando o aluno toca no
 * quadro (para escrever o próximo); a faixa "💡" repete a animação.
 */
@Composable
private fun DicaNoQuadro(caractere: String, gabarito: List<List<P>>, dicas: List<Dica>, espessura: Float, vez: Int) {
    val cor = LocalContentColor.current
    val errados = tracosErrados(dicas)
    // Peso de tempo: o traço errado demora o dobro para chamar a atenção sem alarde.
    val pesos = gabarito.indices.map { if ((it + 1) in errados) 2f else 1f }
    val inicios = pesos.runningFold(0f) { a, b -> a + b }
    val total = inicios.last()
    val progresso = remember(vez) { Animatable(0f) }
    LaunchedEffect(vez) {
        progresso.snapTo(0f)
        progresso.animateTo(total, tween(durationMillis = (total * 550).toInt(), easing = LinearEasing))
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val lado = min(size.width, size.height) * 0.74f
            val ox = (size.width - lado) / 2f
            val oy = (size.height - lado) / 2f + lado * 0.07f
            fun ponto(p: P) = Offset(ox + p.x * lado, oy + p.y * lado)
            val tinta = android.graphics.Paint().apply {
                isAntiAlias = true
                textSize = lado * 0.07f
                isFakeBoldText = true
                textAlign = android.graphics.Paint.Align.CENTER
                color = cor.toArgb()
            }
            gabarito.forEachIndexed { k, t ->
                val errado = (k + 1) in errados
                val inteiro = Path().apply { moveTo(ponto(t[0]).x, ponto(t[0]).y); t.drop(1).forEach { lineTo(ponto(it).x, ponto(it).y) } }
                drawPath(inteiro, cor.copy(alpha = 0.14f), style = Stroke(width = espessura * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val f = ((progresso.value - inicios[k]) / pesos[k]).coerceIn(0f, 1f)
                if (f <= 0f) return@forEachIndexed
                val ate = f * (t.size - 1)
                val parcial = Path().apply {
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
                    parcial, cor.copy(alpha = if (errado) 0.95f else 0.5f),
                    style = Stroke(width = espessura * (if (errado) 2.4f else 1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val inicio = ponto(t[0])
                drawCircle(cor.copy(alpha = if (errado) 1f else 0.6f), radius = espessura * (if (errado) 1.9f else 1.4f), center = inicio)
                val num = Offset(inicio.x - lado * 0.07f, inicio.y - lado * 0.05f)
                tinta.alpha = if (errado) 255 else 160
                drawContext.canvas.nativeCanvas.drawText("${k + 1}", num.x, num.y + tinta.textSize * 0.35f, tinta)
                if (errado) {
                    // Círculo em volta do número e seta no fim: o traço a corrigir.
                    drawCircle(cor, radius = tinta.textSize * 0.85f, center = num, style = Stroke(width = espessura * 0.6f))
                    if (f >= 1f && t.size >= 2) {
                        val fim = ponto(t.last()); val antes = ponto(t[t.size - 2])
                        val dx = fim.x - antes.x; val dy = fim.y - antes.y
                        val d = kotlin.math.hypot(dx, dy).takeIf { it > 0f } ?: 1f
                        val ux = dx / d; val uy = dy / d
                        val tam = espessura * 4f
                        for (s in listOf(1f, -1f)) {
                            val px = fim.x - ux * tam + -uy * tam * 0.6f * s
                            val py = fim.y - uy * tam + ux * tam * 0.6f * s
                            drawLine(cor, fim, Offset(px, py), strokeWidth = espessura * 1.2f, cap = StrokeCap.Round)
                        }
                    }
                }
            }
        }
        Text(
            text = textoDica(caractere, dicas),
            color = cor,
            fontSize = 16.sp,
            maxLines = 2,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 52.dp, end = 10.dp),
        )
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
