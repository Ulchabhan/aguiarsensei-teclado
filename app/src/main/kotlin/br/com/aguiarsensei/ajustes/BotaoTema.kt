package br.com.aguiarsensei.ajustes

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
import dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.ime.theme.LocalThemeController
import org.florisboard.lib.snygg.ui.SnyggBox
import org.florisboard.lib.snygg.ui.SnyggText

/**
 * Botão ☀/🌙 na faixa de cima do teclado (Aguiarsensei_teclado 0.1.1): mostra o tema em uso e,
 * com um toque, troca para o outro. A escolha fica fixa (Diurno ou Noturno); para voltar a seguir
 * o site ou o celular, Ajustes do teclado › Tema — o aviso escrito diz isso.
 */
@Composable
fun BotaoTema(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val modoTema by LocalThemeController.current.effectiveThemeMode.collectAsState(EffectiveThemeMode.DAY)
    val noite = modoTema == EffectiveThemeMode.NIGHT
    val agora = if (noite) "noturno (escuro)" else "diurno (claro)"
    val depois = if (noite) "diurno (claro)" else "noturno (escuro)"
    SnyggBox(
        elementName = FlorisImeUi.SmartbarCandidateWord.elementName,
        modifier = modifier
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .fillMaxHeight()
            .widthIn(min = 48.dp)
            .border(1.5.dp, Color.Gray.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
        clickAndSemanticsModifier = Modifier
            .clickable(role = Role.Button) {
                TemaTeclado.trocarRapido(context.applicationContext, noite)
            }
            .semantics { contentDescription = "Tema do teclado: $agora. Toque para mudar para $depois." },
        contentAlignment = Alignment.Center,
    ) {
        SnyggText(elementName = FlorisImeUi.SmartbarCandidateWordText.elementName, text = if (noite) "🌙" else "☀")
    }
}
