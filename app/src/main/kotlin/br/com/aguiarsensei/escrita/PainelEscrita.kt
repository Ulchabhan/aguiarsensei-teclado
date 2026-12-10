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
 */

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import kotlinx.coroutines.delay
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggButton
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.k3lp.lib.text.asK3String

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
    }

    val tracos = remember { mutableStateListOf<List<Ponto>>() }
    val atual = remember { mutableStateListOf<Ponto>() }
    var versao by remember { mutableIntStateOf(0) } // muda a cada traço começado/terminado
    var candidatos by remember { mutableStateOf<List<String>>(emptyList()) }
    var tamanho by remember { mutableStateOf(IntSize.Zero) }
    // O que o painel escreveu por último e os palpites dele (para poder trocar).
    var ultimo by remember { mutableStateOf<String?>(null) }
    var trocaveis by remember { mutableStateOf<List<String>>(emptyList()) }

    fun limparQuadro() {
        tracos.clear(); atual.clear(); candidatos = emptyList(); versao++
    }

    fun esquecerUltimo() {
        ultimo = null; trocaveis = emptyList()
    }

    fun escrever(texto: String, palpites: List<String>) {
        imeController.updateStateBlocking { emitText(texto.asK3String()) }
        ultimo = texto
        trocaveis = palpites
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
