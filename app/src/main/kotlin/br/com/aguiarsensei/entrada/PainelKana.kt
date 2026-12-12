package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — teclado de kana "flick" (modo "かな"), no lugar das letras.
 *
 *   ◀  あ か さ ⌫
 *   ▶  た な は 空白
 *   ー ま や ら ⏎
 *  ABC ゛゜小 わ 、。 Dicas
 *
 * Tocar escreve o kana do centro; deslizar escolhe o da direção (あ: ←い ↑う え→ お↓); tocar de
 * novo a mesma tecla logo depois passa para o próximo. Com "Dicas: sim" (padrão) cada tecla mostra
 * os 4 kana das direções em letra menor — para quem está aprendendo. Enquanto o dedo está na tecla,
 * o centro mostra o kana que vai sair (sempre em texto, nunca só cor).
 * A faixa de cima tem o botão de modo e os kanji/katakana do dicionário (as mesmas do modo あ).
 */

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard3.ImeActions
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggColumn
import org.florisboard.lib.snygg.ui.SnyggRow
import org.florisboard.lib.snygg.ui.SnyggText
import org.k3lp.lib.text.asK3String

private const val PREFS = "aguiarsensei_entrada"
private const val CHAVE_DICAS = "kana_dicas"
private const val TOQUE_REPETIDO_MS = 1000L

private val NOMES_DIRECAO = mapOf(
    Direcao.ESQUERDA to "esquerda", Direcao.CIMA to "cima", Direcao.DIREITA to "direita", Direcao.BAIXO to "baixo",
)

@Composable
fun PainelKana(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val imeController = LocalImeController.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var dicas by remember { mutableStateOf(prefs.getBoolean(CHAVE_DICAS, true)) }

    // Sugestões de kanji/katakana a partir do texto antes do cursor (mesma conta do modo あ).
    val estado by imeController.activeState.collectAsState()
    val antes = estado.content.surroundingText.textBefore.toString().takeLast(40)
    var candidatos by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(antes) {
        candidatos = withContext(Dispatchers.Default) { Entrada.sugerirJapones(antes) }
    }

    // Toque repetido na mesma tecla: あ → い → う…
    var ultimaTecla by remember { mutableStateOf<TeclaKana?>(null) }
    var ultimoIndice by remember { mutableIntStateOf(0) }
    var ultimoTempo by remember { mutableLongStateOf(0L) }
    var ultimoTexto by remember { mutableStateOf("") }

    fun textoAntes() = imeController.snapshotState().content.surroundingText.textBefore.toString()
    fun escrever(s: String, apagar: Int = 0) = imeController.updateStateBlocking {
        repeat(apagar) { emitDescriptor(ImeActions.Backspace) }
        if (s.isNotEmpty()) emitText(s.asK3String())
    }
    fun acao(a: org.k3lp.lib.text.K3Descriptor) {
        ultimaTecla = null
        imeController.updateStateBlocking { emitDescriptor(a) }
    }

    fun soltar(t: TeclaKana, d: Direcao) {
        val agora = SystemClock.uptimeMillis()
        val repetido = d == Direcao.CENTRO && t == ultimaTecla && agora - ultimoTempo < TOQUE_REPETIDO_MS &&
            ultimoTexto.isNotEmpty() && textoAntes().endsWith(ultimoTexto)
        if (repetido) {
            ultimoIndice = (ultimoIndice + 1) % t.ciclo.size
            val novo = t.ciclo[ultimoIndice]
            escrever(novo, apagar = ultimoTexto.length)
            ultimoTexto = novo
        } else {
            val s = t.em(d)
            if (s.isEmpty()) { ultimaTecla = null; return }
            escrever(s)
            ultimoIndice = t.ciclo.indexOf(s).coerceAtLeast(0)
            ultimoTexto = s
        }
        // Depois de um deslize, o próximo toque começa do zero.
        ultimaTecla = if (d == Direcao.CENTRO) t else null
        ultimoTempo = agora
    }

    fun variante() {
        ultimaTecla = null
        val c = textoAntes().lastOrNull() ?: return
        val v = Flick.variante(c) ?: return
        escrever(v.toString(), apagar = 1)
    }

    val alturaLinha = FlorisImeSizing.keyboardRowBaseHeight
    SnyggColumn(
        elementName = FlorisImeUi.Media.elementName,
        modifier = modifier.fillMaxWidth().height(FlorisImeSizing.imeUiHeight()),
    ) {
        // Faixa de cima: modo + kanji/katakana (ou a explicação do deslize).
        SnyggRow(
            elementName = FlorisImeUi.SmartbarCandidatesRow.elementName,
            modifier = Modifier.fillMaxWidth().height(alturaLinha).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotaoModo()
            br.com.aguiarsensei.ajustes.BotaoTema()
            if (candidatos.isEmpty()) {
                SnyggText(
                    elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    text = "Toque: あ   Deslize: ←い ↑う え→ お↓",
                )
            } else {
                candidatos.forEach { c ->
                    SnyggBox(
                        elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
                        modifier = Modifier.fillMaxHeight().widthIn(min = 52.dp),
                        clickAndSemanticsModifier = Modifier
                            .clickable(role = Role.Button) {
                                ultimaTecla = null
                                val trecho = Entrada.trechoJapones(textoAntes(), c)
                                escrever(c, apagar = trecho.codePointCount(0, trecho.length))
                            }
                            .semantics { contentDescription = "Trocar por $c" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(c, color = LocalContentColor.current, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    }
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)) {
            val esquerda = listOf<Pair<String, () -> Unit>>(
                "◀" to { acao(ImeActions.ArrowLeft) },
                "▶" to { acao(ImeActions.ArrowRight) },
                "ー" to { ultimaTecla = null; escrever("ー") },
            )
            val descEsquerda = listOf("Mover o cursor para a esquerda", "Mover o cursor para a direita", "Traço de som longo ー")
            for (i in 0 until 3) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    TeclaAcao(esquerda[i].first, descEsquerda[i], onClick = esquerda[i].second)
                    Flick.LINHAS[i].forEach { t -> TeclaFlick(t, dicas) { d -> soltar(t, d) } }
                    when (i) {
                        0 -> TeclaAcao("⌫", "Apagar (segure para apagar vários)", repetir = true) { acao(ImeActions.Backspace) }
                        1 -> TeclaAcao("空白", "Espaço", tamanho = 17.sp) { ultimaTecla = null; escrever(" ") }
                        else -> TeclaAcao("⏎", "Enter, nova linha") { acao(ImeActions.Enter) }
                    }
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                TeclaAcao("ABC", "Voltar ao teclado de letras", tamanho = 17.sp) {
                    Entrada.trocar(context.applicationContext, Modo.PT)
                    br.com.aguiarsensei.aviso.Aviso.mostrar("Digitação: ${Modo.PT.nome}")
                }
                TeclaAcao("゛゜小", "Muda o último kana: つ, っ, づ; は, ば, ぱ; や, ゃ", tamanho = 18.sp) { variante() }
                TeclaFlick(Flick.WA, dicas) { d -> soltar(Flick.WA, d) }
                TeclaFlick(Flick.PONTUACAO, dicas) { d -> soltar(Flick.PONTUACAO, d) }
                TeclaAcao(if (dicas) "Dicas:\nsim" else "Dicas:\nnão", "Dicas nas teclas: ${if (dicas) "ligadas" else "desligadas"}. Toque para trocar", tamanho = 14.sp) {
                    dicas = !dicas
                    prefs.edit().putBoolean(CHAVE_DICAS, dicas).apply()
                }
            }
        }
    }
}

/** Tecla de kana: toque ou deslize. Com [dicas], mostra os kana das 4 direções em letra menor. */
@Composable
private fun RowScope.TeclaFlick(t: TeclaKana, dicas: Boolean, onSoltar: (Direcao) -> Unit) {
    var dir by remember { mutableStateOf<Direcao?>(null) } // null = dedo fora da tecla
    val limiar = with(LocalDensity.current) { 22.dp.toPx() }
    val opcoes = NOMES_DIRECAO.entries.filter { t.em(it.key).isNotEmpty() }
        .joinToString(", ") { "${it.value} ${t.em(it.key)}" }
    SnyggBox(
        elementName = FlorisImeUi.Key.elementName,
        selector = if (dir != null) SnyggSelector.PRESSED else SnyggSelector.NONE,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(2.dp)
            .semantics { contentDescription = "Tecla ${t.centro}. Deslize: $opcoes" }
            .pointerInput(t) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    var d = Direcao.CENTRO
                    dir = d
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        d = Flick.direcao(ch.position.x - down.position.x, ch.position.y - down.position.y, limiar)
                        dir = d
                        ch.consume()
                    }
                    dir = null
                    onSoltar(d)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val cor = LocalContentColor.current
        val agora = dir?.let { t.em(it).ifEmpty { null } } ?: t.centro
        Text(agora, color = cor, fontSize = if (dicas) 22.sp else 26.sp, lineHeight = if (dicas) 22.sp else 26.sp, fontWeight = if (dir != null && dir != Direcao.CENTRO) FontWeight.Bold else FontWeight.Normal)
        if (dicas) {
            val pequeno = cor.copy(alpha = 0.7f)
            Text(t.em(Direcao.ESQUERDA), color = pequeno, fontSize = 12.sp, lineHeight = 12.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp))
            Text(t.em(Direcao.CIMA), color = pequeno, fontSize = 11.sp, lineHeight = 11.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 2.dp))
            Text(t.em(Direcao.DIREITA), color = pequeno, fontSize = 12.sp, lineHeight = 12.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp))
            Text(t.em(Direcao.BAIXO), color = pequeno, fontSize = 11.sp, lineHeight = 11.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
        }
    }
}

/** Tecla de ação (texto sempre escrito). Com [repetir], segurar repete (apagar). */
@Composable
private fun RowScope.TeclaAcao(
    rotulo: String,
    descricao: String,
    tamanho: TextUnit = 22.sp,
    repetir: Boolean = false,
    onClick: () -> Unit,
) {
    var apertada by remember { mutableStateOf(false) }
    SnyggBox(
        elementName = FlorisImeUi.Key.elementName,
        attributes = mapOf(), // tecla comum
        selector = if (apertada) SnyggSelector.PRESSED else SnyggSelector.NONE,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .padding(2.dp)
            .semantics { contentDescription = descricao; this.role = Role.Button }
            .pointerInput(repetir) {
                coroutineScope {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        apertada = true
                        val job = if (repetir) launch {
                            onClick(); delay(450)
                            while (true) { onClick(); delay(70) }
                        } else null
                        val up = waitForUpOrCancellation()
                        job?.cancel()
                        apertada = false
                        if (!repetir && up != null) onClick()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(rotulo, color = LocalContentColor.current, fontSize = tamanho, lineHeight = tamanho * 1.1f, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
