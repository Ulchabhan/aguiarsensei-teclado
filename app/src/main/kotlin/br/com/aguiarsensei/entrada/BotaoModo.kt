package br.com.aguiarsensei.entrada

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggText

/**
 * Botão na barra de sugestões que mostra e troca o modo de digitação ("PT" ↔ "あ").
 * Contorno cinza (serve no tema claro e no escuro); ao trocar, um aviso escrito diz o modo novo.
 */
@Composable
fun BotaoModo() {
    val context = LocalContext.current
    val modo by Entrada.modo.collectAsState()
    val proximo = Modo.entries[(modo.ordinal + 1) % Modo.entries.size]
    SnyggBox(
        elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
        modifier = Modifier
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .fillMaxHeight()
            .widthIn(min = 52.dp)
            .border(1.5.dp, Color.Gray.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
        clickAndSemanticsModifier = Modifier
            .clickable(role = Role.Button) {
                Entrada.trocar(context.applicationContext, proximo)
                Toast.makeText(context, "Digitação: ${proximo.nome}", Toast.LENGTH_SHORT).show()
            }
            .semantics { contentDescription = "Modo de digitação: ${modo.nome}. Toque para mudar para ${proximo.nome}." },
        contentAlignment = Alignment.Center,
    ) {
        SnyggText(elementName = FlorisImeUi.SmartbarCandidateWordText.elementName, text = modo.rotulo)
    }
}
