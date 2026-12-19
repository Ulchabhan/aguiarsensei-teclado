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
import dev.patrickgold.florisboard.ime.editor.ImeOptions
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
        var motivo = ""
        var ultimoDiag = ""
        combine(imeController.activeState, Entrada.modo) { st, modo -> st to modo }
            .map { (st, modo) ->
                val attrs = st.editor.info.inputAttributes
                val endereco = attrs.variation == InputAttributes.Variation.URI
                val permitido = prefs.suggestion.enabled.get() &&
                    st.flags.imeUiMode == ImeUiMode.TEXT &&
                    !st.flags.isIncognitoMode &&
                    !st.editor.info.isRawInputEditor &&
                    attrs.type == InputAttributes.Type.TEXT &&
                    attrs.variation !in SEM_SUGESTAO &&
                    RegraCampo.sugere(RegraCampo.ehNavegador(st.editor.info.packageName), attrs.flagTextNoSuggestions, br.com.aguiarsensei.site.Site.linguaResposta,
                        teclaEnviar = st.editor.info.imeOptions.action == ImeOptions.Action.SEND) &&
                    !(endereco && RegraCampo.pareceEndereco(st.content.surroundingText.textBefore.toString())) &&
                    st.content.selection.isCollapsed()
                if (!permitido) {
                    // Diagnóstico (0.0.43): o motivo, sem texto; distinctUntilChanged evita repetir.
                    motivo = when {
                        !prefs.suggestion.enabled.get() -> "opcao_desligada"
                        st.flags.imeUiMode != ImeUiMode.TEXT -> "painel_${st.flags.imeUiMode}"
                        st.flags.isIncognitoMode -> "anonimo"
                        st.editor.info.isRawInputEditor -> "campo_cru"
                        attrs.type != InputAttributes.Type.TEXT -> "tipo_${attrs.type}"
                        attrs.variation in SEM_SUGESTAO -> "variacao_${attrs.variation}"
                        endereco && st.content.selection.isCollapsed() -> "endereco"
                        attrs.flagTextNoSuggestions -> "site_resposta_em_ingles"
                        else -> "selecao"
                    }
                }
                if (permitido) modo to st.content.surroundingText.textBefore.toString().takeLast(80) else null
            }
            .distinctUntilChanged()
            .collectLatest { par ->
                val lista = if (par == null) emptyList() else withContext(Dispatchers.Default) { Entrada.sugerir(par.second) }
                val diag = if (par == null) "bloqueado:$motivo" else "${par.first}:${if (lista.isEmpty()) 0 else lista.size}"
                if (diag != ultimoDiag) { ultimoDiag = diag; android.util.Log.d(br.com.aguiarsensei.palavras.Palavras.LOG, "sugestoes $diag") }
                if (lista.isEmpty()) {
                    nlpManager.clearSuggestions()
                } else {
                    nlpManager.suggestDirectly(lista.map {
                        WordSuggestionCandidate(text = it, confidence = 1.0, isEligibleForUserRemoval = false)
                    })
                }
                // Mostra a fileira de sugestões quando há o que sugerir; senão, os botões de ação.
                // Nos modos あ e 中 a fileira fica sempre (sem sugestão ela mostra os atalhos de iniciante).
                val mostrar = lista.isNotEmpty() || (par != null && par.first.temAtalhos)
                if (mostrar != mostrando) {
                    mostrando = mostrar
                    nlpManager.autoExpandCollapseSmartbarActions(if (mostrar) listOf(Unit) else emptyList<Unit>(), NlpInlineAutofill.suggestions.value)
                }
            }
    }
}
