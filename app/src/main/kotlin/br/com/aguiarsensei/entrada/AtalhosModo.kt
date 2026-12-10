package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — atalhos para iniciantes na barra de sugestões, quando não há o que sugerir.
 *   Com sugestões na barra, o modo あ ainda mostra ー e ゛゜小 à esquerda delas (compacto).
 *   Modo あ (romaji): ー (som longo), ゛゜小 (つ→っ→づ, は→ば→ぱ, や→ゃ), 「 」 e "? Como digitar".
 *   Modo 中 (pinyin): ü = v, 、 《 》 e "? Como digitar".
 * "? Como digitar" troca os botões por uma linha de dicas que rola; "✕ Fechar" volta.
 */

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.patrickgold.florisboard.ime.keyboard3.ImeActions
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggText
import org.k3lp.lib.text.asK3String

private const val DICAS_JA =
    "っ: repita a consoante (kitte → きって) ou toque ゛゜小 depois do つ  ·  ー: botão ー (ou a tecla - em ?123)  ·  " +
        "ん: nn (konnichiha → こんにちは)  ·  ゃゅょ: kya, sha, cho  ·  pequenos: x antes (xa → ぁ, xtu → っ)  ·  " +
        "が/ぱ: ga, pa ou ゛゜小  ·  を: wo  ·  katakana e kanji aparecem aqui em cima"
private const val DICAS_ZH =
    "Digite o pinyin sem tom: ni hao → nihao  ·  ü: tecla v (nü → nv → 女)  ·  " +
        "frase inteira junta: woxihuan… → 我喜欢…  ·  Espaço escolhe o 1º  ·  . , ? ! viram 。，？！"

@Composable
fun AtalhosModo(modo: Modo, compacto: Boolean = false) {
    val imeController = LocalImeController.current
    var vendoDicas by remember { mutableStateOf(false) }

    fun escrever(s: String) = imeController.updateStateBlocking { emitText(s.asK3String()) }
    fun variante() {
        val c = imeController.snapshotState().content.surroundingText.textBefore.lastOrNull() ?: return
        val v = Flick.variante(c) ?: return
        imeController.updateStateBlocking {
            emitDescriptor(ImeActions.Backspace)
            emitText(v.toString().asK3String())
        }
    }

    Row(
        modifier = if (compacto) Modifier.fillMaxHeight() else Modifier.fillMaxSize().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vendoDicas) {
            Atalho("✕ Fechar", "Fechar as dicas") { vendoDicas = false }
            SnyggText(
                elementName = FlorisImeUi.SmartbarCandidateWordText.elementName,
                modifier = Modifier.padding(horizontal = 8.dp),
                text = if (modo == Modo.ZH) DICAS_ZH else DICAS_JA,
            )
            return@Row
        }
        if (modo != Modo.JA && modo != Modo.ZH) return@Row
        if (!compacto) Atalho("? Como digitar", "Mostrar dicas de como digitar") { vendoDicas = true }
        when (modo) {
            Modo.JA -> {
                Atalho("ー", "Traço de som longo ー") {
                    // Passa pelo romaji, como a tecla "-": junta com o que estiver pendente.
                    val antes = imeController.snapshotState().content.surroundingText.textBefore
                    val t = Entrada.teclaJapones(antes, "-")
                    if (t == null) escrever("ー") else imeController.updateStateBlocking {
                        repeat(t.apagar) { emitDescriptor(ImeActions.Backspace) }
                        emitText(t.escrever.asK3String())
                    }
                }
                Atalho("゛゜小", "Muda o último kana: つ para っ ou づ, は para ば ou ぱ, や para ゃ") { variante() }
                if (compacto) return@Row
                Atalho("「", "Abre aspas japonesas") { escrever("「") }
                Atalho("」", "Fecha aspas japonesas") { escrever("」") }
            }
            Modo.ZH -> {
                Atalho("ü = v", "A letra ü do pinyin se digita com v") { escrever("v") }
                Atalho("、", "Vírgula de enumeração") { escrever("、") }
                Atalho("《", "Abre título de obra") { escrever("《") }
                Atalho("》", "Fecha título de obra") { escrever("》") }
            }
            else -> return@Row
        }
    }
}

@Composable
private fun Atalho(texto: String, descricao: String, onClick: () -> Unit) {
    SnyggBox(
        elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
        modifier = Modifier
            .padding(horizontal = 3.dp, vertical = 5.dp)
            .fillMaxHeight()
            .widthIn(min = 48.dp)
            .border(1.dp, Color.Gray.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
        clickAndSemanticsModifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = LocalContentColor.current, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp))
    }
}
