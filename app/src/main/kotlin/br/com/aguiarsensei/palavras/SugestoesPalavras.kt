package br.com.aguiarsensei.palavras

/*
 * Liga o motor [Palavras] à barra de sugestões do FlorisBoard (Smartbar).
 * A cada mudança do texto antes do cursor calcula até 3 palavras (fora da thread da tela)
 * e as entrega ao NlpManager; o toque numa delas é tratado em ImeController.emitCompletion.
 * Não sugere em senhas, e-mails, endereços web, campos que pedem "sem sugestões",
 * nem no modo anônimo.
 */

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import dev.patrickgold.florisboard.ime.nlp.WordSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.NlpInlineAutofill
import dev.patrickgold.florisboard.nlpManager
import kotlinx.coroutines.Dispatchers
import br.com.aguiarsensei.entrada.Entrada
import br.com.aguiarsensei.entrada.Modo
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val SEM_SUGESTAO = setOf(
    InputAttributes.Variation.PASSWORD,
    InputAttributes.Variation.VISIBLE_PASSWORD,
    InputAttributes.Variation.WEB_PASSWORD,
    InputAttributes.Variation.EMAIL_ADDRESS,
    InputAttributes.Variation.WEB_EMAIL_ADDRESS,
    InputAttributes.Variation.URI,
)

@Composable
fun SugestoesPalavras() {
    val context = LocalContext.current
    val imeController = LocalImeController.current
    val nlpManager by context.nlpManager()
    val prefs by FlorisPreferenceStore

    LaunchedEffect(imeController) {
        withContext(Dispatchers.IO) {
            Entrada.carregar(context.applicationContext)
            Entrada.preparar(context.applicationContext)
        }
        var mostrando = false
        combine(imeController.activeState, Entrada.modo) { st, modo -> st to modo }
            .map { (st, modo) ->
                val attrs = st.editor.info.inputAttributes
                val permitido = prefs.suggestion.enabled.get() &&
                    st.flags.imeUiMode == ImeUiMode.TEXT &&
                    !st.flags.isIncognitoMode &&
                    !st.editor.info.isRawInputEditor &&
                    attrs.type == InputAttributes.Type.TEXT &&
                    attrs.variation !in SEM_SUGESTAO &&
                    !attrs.flagTextNoSuggestions &&
                    st.content.selection.isCollapsed()
                if (permitido) modo to st.content.surroundingText.textBefore.toString().takeLast(80) else null
            }
            .distinctUntilChanged()
            .collectLatest { par ->
                val lista = if (par == null) emptyList() else withContext(Dispatchers.Default) { Entrada.sugerir(par.second) }
                if (lista.isEmpty()) {
                    nlpManager.clearSuggestions()
                } else {
                    nlpManager.suggestDirectly(lista.map {
                        WordSuggestionCandidate(text = it, confidence = 1.0, isEligibleForUserRemoval = false)
                    })
                }
                // Mostra a fileira de sugestões quando há o que sugerir; senão, os botões de ação.
                // Nos modos あ e 中 a fileira fica sempre (sem sugestão ela mostra os atalhos de iniciante).
                val mostrar = lista.isNotEmpty() || (par != null && (par.first == Modo.JA || par.first == Modo.ZH))
                if (mostrar != mostrando) {
                    mostrando = mostrar
                    nlpManager.autoExpandCollapseSmartbarActions(if (mostrar) listOf(Unit) else emptyList<Unit>(), NlpInlineAutofill.suggestions.value)
                }
            }
    }
}
