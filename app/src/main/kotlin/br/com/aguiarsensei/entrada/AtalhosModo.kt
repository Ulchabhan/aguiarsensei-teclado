package br.com.aguiarsensei.entrada

/*
 * Aguiar Sensei — atalhos para iniciantes na barra de sugestões, quando não há o que sugerir.
 *   Com sugestões na barra, o modo あ ainda mostra ー e ゛゜小 à esquerda delas (compacto).
 *   Modo あ (romaji): ー (som longo), ゛゜小 (つ→っ→づ, は→ば→ぱ, や→ゃ), 「 」 e "? Como digitar".
 *   Modo 中 (pinyin): ü = v, 、 《 》 e "? Como digitar".
 *   Modo pīn (pinyin com tons): 1 ā, 2 á, 3 ǎ, 4 à, 5 neutro, ü e "? Como digitar".
 * "? Como digitar" troca os botões por uma linha de dicas que rola; "✕ Fechar" volta.
 */

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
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
private const val DICAS_PY =
    "Digite a sílaba e o número do tom: ni3 → nǐ, hao3 → hǎo  ·  1 ā  2 á  3 ǎ  4 à  5 ou 0 = neutro (ma5 → ma)  ·  " +
        "v vira ü: nv3 → nǚ  ·  a marca vai sozinha na vogal certa (gui4 → guì, dou1 → dōu)  ·  os botões 1–5 aqui em cima fazem o mesmo"
private const val DICAS_ZH =
    "Digite o pinyin sem tom: ni hao → nihao  ·  ü: tecla v (nü → nv → 女)  ·  " +
        "frase inteira junta: woxihuan… → 我喜欢…  ·  Espaço escolhe o 1º  ·  . , ? ! viram 。，？！"

@Composable
fun AtalhosModo(modo: Modo, compacto: Boolean = false) {
    val imeController = LocalImeController.current
    var vendoDicas by remember { mutableStateOf(false) }

    fun escrever(s: String) = imeController.updateStateBlocking { emitText(s.asK3String()) }
    /** Põe o tom [n] na sílaba antes do cursor (modo pīn); sem sílaba, não faz nada. */
    fun tom(n: Int) {
        val antes = imeController.snapshotState().content.surroundingText.textBefore
        val t = PinyinTons.tecla(antes, n.toString()) ?: return
        imeController.updateStateBlocking {
            repeat(t.apagar) { emitDescriptor(ImeActions.Backspace) }
            emitText(t.escrever.asK3String())
        }
    }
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
                text = when (modo) { Modo.ZH -> DICAS_ZH; Modo.PY -> DICAS_PY; else -> DICAS_JA },
            )
            return@Row
        }
        if (!modo.temAtalhos) return@Row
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
            Modo.PY -> {
                for ((n, rotulo) in listOf(1 to "1  ā", 2 to "2  á", 3 to "3  ǎ", 4 to "4  à", 5 to "5  neutro")) {
                    Atalho(rotulo, "Tom $n na última sílaba") { tom(n) }
                }
                Atalho("ü", "Letra ü (ou tecla v)") { escrever("ü") }
            }
            Modo.ZH -> {
                Atalho("ü = v", "A letra ü do pinyin se digita com v") { escrever("v") }
                Atalho("、", "Vírgula de enumeração") { escrever("、") }
                Atalho("《", "Abre título de obra") { escrever("《") }
                Atalho("》", "Fecha título de obra") { escrever("》") }
            }
            else -> return@Row
        }
        if (!compacto) Atalho("? Como digitar", "Mostrar dicas de como digitar") { vendoDicas = true }
    }
}

@Composable
private fun Atalho(texto: String, descricao: String, onClick: () -> Unit) {
    // Caixa do tamanho do texto (o estilo de "candidato" do tema é largo demais para 6–7 atalhos).
    val cor = LocalContentColor.current
    Box(
        modifier = Modifier
            .padding(horizontal = 3.dp, vertical = 5.dp)
            .fillMaxHeight()
            .widthIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, cor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descricao },
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = cor, fontSize = 18.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp))
    }
}
