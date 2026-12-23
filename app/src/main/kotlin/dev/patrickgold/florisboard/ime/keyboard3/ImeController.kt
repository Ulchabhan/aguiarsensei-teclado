/*
 * Copyright (C) 2026 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
import dev.patrickgold.florisboard.ime.text.key.KeyCode
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.keyboard3

import dev.patrickgold.florisboard.FlorisApplication
import android.icu.text.BreakIterator
import android.text.TextUtils
import android.view.KeyEvent
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.staticCompositionLocalOf
import dev.patrickgold.florisboard.FlorisImeService
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.ImeUiMode
import dev.patrickgold.florisboard.ime.clipboard.ClipboardManager
import dev.patrickgold.florisboard.ime.clipboard.provider.ClipboardItem
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import dev.patrickgold.florisboard.ime.editor.FlorisEditorInfo
import dev.patrickgold.florisboard.ime.editor.ImeOptions
import dev.patrickgold.florisboard.ime.editor.InputAttributes
import dev.patrickgold.florisboard.ime.io.StorageController
import dev.patrickgold.florisboard.ime.keyboard.IncognitoMode
import dev.patrickgold.florisboard.ime.keyboard3.extension.loadFoundationKeyboard
import dev.patrickgold.florisboard.ime.keyboard3.hint.FlickKeyHintPlacement
import dev.patrickgold.florisboard.ime.keyboard3.hint.LongPressKeyHintPlacement
import dev.patrickgold.florisboard.ime.keyboard3.touch.FnKeyArrangement
import dev.patrickgold.florisboard.ime.keyboard3.touch.InputShiftState
import dev.patrickgold.florisboard.ime.keyboard3.touch.ShiftKeyBehavior
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchModelCache
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchModelOptions
import dev.patrickgold.florisboard.ime.media.emoji.EmojiSuggestionType
import dev.patrickgold.florisboard.ime.nlp.BreakIterators
import dev.patrickgold.florisboard.ime.nlp.ClipboardSuggestionCandidate
import dev.patrickgold.florisboard.ime.nlp.SuggestionCandidate
import dev.patrickgold.florisboard.ime.text.key.KeyVariation
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.lib.devtools.flogDebug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.florisboard.lib.kotlin.collectIn
import org.k3lp.lib.text.K3Descriptor
import org.k3lp.lib.text.K3String
import org.k3lp.lib.text.K3StringOrDescriptor
import org.k3lp.lib.text.asK3String
import org.k3lp.model.K3Model
import org.k3lp.model.layer.K3LayerId
import org.k3lp.runtime.K3Content
import org.k3lp.runtime.K3InputMethod
import org.k3lp.runtime.K3SurroundingText
import org.k3lp.runtime.K3TextRange
import java.lang.ref.WeakReference
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * Provides the [ImeController] instance this composition tree is associated with.
 */
val LocalImeController = staticCompositionLocalOf<ImeController> {
    error("No IME controller is associated with this composition tree.")
}

@OptIn(ExperimentalAtomicApi::class)
class ImeController(
    storageController: StorageController,
    val clipboardManager: ClipboardManager, // TODO ClipboardController
    initialState: ImeState = ImeState(),
    val touchModelCache: TouchModelCache = TouchModelCache(),
) : K3InputMethod<ImeState, ImeEditor, ImeController.UpdateImeStateScope>(
    initialState = initialState,
) {
    private val prefs by FlorisPreferenceStore
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val breakIterators = BreakIterators()
    private val expectedContentQueue = ExpectedContentQueue()

    /** Aguiar Sensei: a última coisa escrita foi uma sugestão + espaço automático. */
    @Volatile
    private var espacoDaSugestao = false
    /** Aguiar Sensei 0.0.35: última correção automática (digitada, corrigida+separador), para o ⌫ desfazer. */
    private var ultimaCorrecao: Pair<String, String>? = null
    /** Aguiar Sensei 0.1.13: hora do último espaço digitado (dois seguidos, rápidos, viram ponto). */
    private var ultimoEspaco = 0L
    private var emitInterceptor = AtomicReference<EmitInterceptor?>(null)

    val activeTouchModelOptions = combine<Any, TouchModelOptions>(
        prefs.keyboard.numberRow.asFlow(),
        prefs.keyboard.fnKeyEnabled.asFlow(),
        prefs.keyboard.fnKeyArrangement.asFlow(),
        prefs.keyboard.longPressKeyHintEnabled.asFlow(),
        prefs.keyboard.longPressKeyHintPlacement.asFlow(),
        prefs.keyboard.multiTapHighlightEnabled.asFlow(),
        prefs.keyboard.flickKeyHintEnabled.asFlow(),
        prefs.keyboard.flickKeyHintPlacement.asFlow(),
    ) { values ->
        TouchModelOptions(
            showNumberRow = values[0] as Boolean,
            fnKeyEnabled = values[1] as Boolean,
            fnKeyArrangement = values[2] as FnKeyArrangement,
            longPressKeyHintEnabled = values[3] as Boolean,
            longPressKeyHintPlacement = values[4] as LongPressKeyHintPlacement,
            multiTapHighlightEnabled = values[5] as Boolean,
            flickKeyHintEnabled = values[6] as Boolean,
            flickKeyHintPlacement = values[7] as FlickKeyHintPlacement,
        )
    }.stateIn(scope, SharingStarted.Eagerly, TouchModelOptions.Default)

    // TODO check if we can implement this differently
    val activeSmartbarVisibleDynamicActionsCount = MutableStateFlow(0)

    init {
        combine(
            prefs.devtools.enabled.asFlow(),
            prefs.devtools.showDragAndDropHelpers.asFlow(),
        ) { devtoolsEnabled, showDragAndDropHelpers ->
            devtoolsEnabled && showDragAndDropHelpers
        }.collectIn(scope) { showDragAndDropHelpers ->
            updateState {
                state = state.copy(
                    flags = state.flags
                        .withDebugShowDragAndDropHelpers(showDragAndDropHelpers),
                )
            }
        }

        // TODO proper stateful compilation
        scope.launch {
            loadFoundationKeyboard(this@ImeController, storageController.activeStorage.value)
        }
    }

    fun onHardwareKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) {
            return false
        }
        return when (keyCode) {
            // TODO KeyEvent.KEYCODE_SPACE (auto-commit candidate)
            KeyEvent.KEYCODE_DEL -> true
            KeyEvent.KEYCODE_FORWARD_DEL -> true
            // TODO KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT
            else -> false
        }
    }

    fun onHardwareKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) {
            return false
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_DEL -> {
                updateStateBlocking {
                    emitBackspace()
                }
                true
            }
            KeyEvent.KEYCODE_FORWARD_DEL -> {
                updateStateBlocking {
                    emitForwardDelete()
                }
                true
            }
            // TODO KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT
            else -> false
        }
    }

    fun setEmitInterceptor(interceptor: EmitInterceptor?) {
        emitInterceptor.store(interceptor)
    }

    fun snapshotState(): ImeState = activeState.value

    // TODO evaluate if we can move to a clean coroutine-based approach in FlorisBoard
    //  for now this helper can be used to update the state from non-suspending contexts
    inline fun updateStateBlocking(crossinline function: UpdateImeStateScope.() -> Unit) {
        runBlocking {
            updateState(function)
        }
    }

    override fun updateStateScopeOf(state: ImeState): UpdateImeStateScope {
        return UpdateImeStateScope(state)
    }

    inner class UpdateImeStateScope(
        state: ImeState,
    ) : UpdateStateScope<ImeState, ImeEditor>(state) {
        fun handleStartInputView(
            ic: WeakReference<InputConnection>,
            info: FlorisEditorInfo,
        ) {
            val newTouchLayerId: K3LayerId
            val keyVariation: KeyVariation
            when (info.inputAttributes.type) {
                InputAttributes.Type.NUMBER -> {
                    keyVariation = KeyVariation.NORMAL
                    newTouchLayerId = ImeLayerIds.Numpad
                }
                InputAttributes.Type.PHONE -> {
                    keyVariation = KeyVariation.NORMAL
                    newTouchLayerId = ImeLayerIds.Telpad
                }
                InputAttributes.Type.TEXT -> {
                    keyVariation = when (info.inputAttributes.variation) {
                        InputAttributes.Variation.EMAIL_ADDRESS,
                        InputAttributes.Variation.WEB_EMAIL_ADDRESS,
                            -> {
                            KeyVariation.EMAIL_ADDRESS
                        }
                        InputAttributes.Variation.PASSWORD,
                        InputAttributes.Variation.VISIBLE_PASSWORD,
                        InputAttributes.Variation.WEB_PASSWORD,
                            -> {
                            KeyVariation.PASSWORD
                        }
                        InputAttributes.Variation.URI -> {
                            KeyVariation.URI
                        }
                        else -> {
                            KeyVariation.NORMAL
                        }
                    }
                    newTouchLayerId = ImeLayerIds.Base
                }
                else -> {
                    keyVariation = KeyVariation.NORMAL
                    newTouchLayerId = ImeLayerIds.Base
                }
            }
            val initialSelection = info.initialSelection
            val initialSurrounding = K3SurroundingText(
                textBefore = info.getInitialTextBeforeCursor(20)?.toString() ?: "",
                textSelected = info.getInitialSelectedText()?.toString() ?: "",
                textAfter = info.getInitialTextAfterCursor(20)?.toString() ?: "",
            )

            val rememberCapsLockState = prefs.typing.rememberCapsLockState.get() &&
                state.flags.inputShiftState == InputShiftState.CAPS_LOCK

            // Aguiar Sensei: a tela toda, se o aluno a deixou ligada, volta a valer neste campo novo.
            br.com.aguiarsensei.escrita.CamadaTelaToda.pausada.value = false

            state = state.copy(
                editor = ImeEditor(ic, info),
                touchLayerId = when {
                    rememberCapsLockState && newTouchLayerId.isTextLayer() -> ImeLayerIds.Caps
                    else -> newTouchLayerId
                },
                flags = state.flags
                    .withKeyVariation(keyVariation)
                    .withImeUiMode(
                        when {
                            // Aguiar Sensei: a questão seguinte abre do jeito que o aluno escreveu essa língua
                            // por último (quadro ✍ ou teclado), em vez de sempre voltar às letras.
                            info.inputAttributes.type == InputAttributes.Type.TEXT &&
                                keyVariation != KeyVariation.PASSWORD &&
                                br.com.aguiarsensei.entrada.Jeito.abrirNaEscrita(FlorisApplication.getHack()) -> ImeUiMode.HANDWRITING
                            state.flags.imeUiMode != ImeUiMode.CLIPBOARD || prefs.clipboard.historyHideOnNextTextField.get() -> ImeUiMode.TEXT
                            else -> state.flags.imeUiMode
                        }
                    )
                    .withActionsOverflowVisible(false)
                    .withActionsEditorVisible(false)
                    .withInputShiftState(
                        when {
                            rememberCapsLockState -> InputShiftState.CAPS_LOCK
                            else -> InputShiftState.UNSHIFTED
                        }
                    )
                    .withComposingEnabled(
                        when (newTouchLayerId) {
                            ImeLayerIds.Numpad, ImeLayerIds.Telpad -> false
                            else -> keyVariation != KeyVariation.PASSWORD &&
                                // TODO review if this is the correct approach for composing region support detection
                                //  important: for codemirror6 in browsers, it is important that composing is disabled,
                                //  else all sorts of weird behavior starts to occur
                                info.isRichInputEditor &&
                                info.inputAttributes.flagTextAutoCorrect
                        }
                    )
                    .withIncognitoMode(
                        when (prefs.suggestion.incognitoMode.get()) {
                            IncognitoMode.FORCE_OFF -> false
                            IncognitoMode.FORCE_ON -> true
                            IncognitoMode.DYNAMIC_ON_OFF -> {
                                info.imeOptions.flagNoPersonalizedLearning ||
                                    prefs.suggestion.forceIncognitoModeFromDynamic.get()
                            }
                        }
                    )
            )
            resetContent(initialSelection, initialSurrounding)
            expectedContentQueue.clear()
        }

        fun handleUpdateSelection(newSelection: K3TextRange) {
            val content = expectedContentQueue.popUntilOrNull { it.selection == newSelection }
            if (content != null) {
                flogDebug { "DEDUPLICATED!!1" }
            } else {
                resetContent(newSelection, state.editor.getSurroundingText(50, 10))
                expectedContentQueue.push(state.content)
            }
            // Aguiar Sensei 0.0.38: campo que esvaziou no site = exercício novo → pergunta a língua.
            // Só com o cursor no início pergunta ao campo de verdade (a cópia guardada pode estar atrasada).
            val vazio = newSelection.start == 0 && newSelection.end == 0 &&
                state.editor.getSurroundingText(1, 1).let { it.textBefore.isEmpty() && it.textAfter.isEmpty() }
            br.com.aguiarsensei.site.Site.aoMudarTexto(FlorisApplication.getHack(), state.editor.info.packageName, vazio)
        }

        override fun emit(value: K3StringOrDescriptor) {
            // Aguiar Sensei 0.0.50: outra tecla depois do deslize: o ⌫ volta a apagar letra por letra.
            if (value is K3String) br.com.aguiarsensei.deslizar.DeslizarNoTeclado.recemDeslizada = null
            // Aguiar Sensei: pontuação logo após uma sugestão ocupa o lugar do espaço automático ("você." e não "você .").
            val espacoDaSugestaoAntes = espacoDaSugestao
            if (espacoDaSugestao) {
                espacoDaSugestao = false
                if (value in PONTUACAO_JUNTA && state.content.surroundingText.textBefore.endsWith(" ")) {
                    emitBackspace()
                }
            }
            val interceptor = emitInterceptor.load()
            if (interceptor != null) {
                interceptor.onEmit(value)
                return
            }
            // Aguiar Sensei 0.0.35: correção automática no português ao digitar espaço ou pontuação.
            if (value is K3String) {
                ultimaCorrecao = null
                val sep = value.toText()
                val separador = sep.length == 1 && sep[0] in SEPARADORES_CORRECAO
                // 0.1.16: onde o dedo tocou em cada letra da palavra que acabou; qualquer coisa que não é letra encerra a palavra.
                val toques = if (separador) br.com.aguiarsensei.palavras.Toques.daPalavra(
                    br.com.aguiarsensei.palavras.Palavras.palavraAtual(state.content.surroundingText.textBefore),
                ) else null
                if (!(sep.length == 1 && sep[0].isLetter())) br.com.aguiarsensei.palavras.Toques.limpar()
                val motivo = if (separador) motivoSemCorrecao() else null
                if (separador && motivo != null) android.util.Log.d(br.com.aguiarsensei.palavras.Palavras.LOG, "correcao: nao tenta ($motivo)")
                // 0.1.3: aprende a palavra que acabou (só no celular). Se houver correção, aprende a corrigida (abaixo).
                val aprende = separador && podeAprender()
                if (aprende && motivo != null) br.com.aguiarsensei.palavras.Palavras.aprender(state.content.surroundingText.textBefore)
                // 0.1.13: dois espaços seguidos = ponto final ("Oi  " → "Oi. "). A opção existia e não fazia nada.
                if (sep == " " && motivo == null && prefs.correction.doubleSpacePeriod.get() && !espacoDaSugestaoAntes) {
                    val t = state.content.surroundingText.textBefore
                    if (t.length >= 2 && t.last() == ' ' && t[t.length - 2].isLetterOrDigit() && ultimoEspaco.let { android.os.SystemClock.uptimeMillis() - it < 700 }) {
                        emitBackspace()
                        emitText(". ".asK3String())
                        ultimoEspaco = 0L
                        return
                    }
                }
                ultimoEspaco = if (sep == " ") android.os.SystemClock.uptimeMillis() else 0L
                if (separador && motivo == null) {
                    val antes = state.content.surroundingText.textBefore
                    val c = br.com.aguiarsensei.palavras.Palavras.corrigir(antes, sep[0], toques)
                    android.util.Log.d(br.com.aguiarsensei.palavras.Palavras.LOG, "correcao: " + when {
                        c == null -> "nada a corrigir"
                        !antes.endsWith(c.first) -> "texto do campo nao confere"
                        else -> "corrigiu"
                    })
                    if (aprende) br.com.aguiarsensei.palavras.Palavras.aprender(antes, c?.takeIf { antes.endsWith(it.first) }?.second?.substringAfterLast(' '))
                    if (c != null && antes.endsWith(c.first)) {
                        repeat(c.first.codePointCount(0, c.first.length)) { emitBackspace() }
                        emitText(c.second.asK3String())
                        super.emit(value)
                        ultimaCorrecao = c.first to (c.second + sep)
                        return
                    }
                }
            }
            // Aguiar Sensei: modos japonês (romaji vira kana) e chinês (pinyin; espaço escolhe o 1º hanzi).
            if (value is K3String && !state.editor.info.isRawInputEditor) {
                val troca = br.com.aguiarsensei.entrada.Entrada.tecla(
                    state.content.surroundingText.textBefore, value.toText(),
                )
                if (troca != null) {
                    repeat(troca.apagar) { emitBackspace() }
                    emitText(troca.escrever.asK3String())
                    return
                }
            }
            super.emit(value)
        }

        override fun emitText(value: K3String) {
            // Sugestão, deslize, correção: o texto não veio letra por letra do dedo.
            if (value.toText().length > 1) br.com.aguiarsensei.palavras.Toques.limpar()
            marcarRegiaoAntiga()
            super.emitText(value)
            state.editor.regiaoAntiga = null
            expectedContentQueue.push(state.content)
            reevaluateInputShiftState()
        }

        override fun emitDescriptor(descriptor: K3Descriptor) {
            espacoDaSugestao = false
            if (descriptor == ImeActions.Backspace) br.com.aguiarsensei.palavras.Toques.apagarUltimo()
            // Aguiar Sensei 0.0.35: ⌫ logo depois de uma correção volta a palavra como foi digitada.
            val correcao = ultimaCorrecao
            ultimaCorrecao = null
            // Aguiar Sensei 0.0.50: ⌫ logo depois de deslizar apaga a palavra deslizada inteira.
            val deslizada = if (descriptor == ImeActions.Backspace) {
                br.com.aguiarsensei.deslizar.DeslizarNoTeclado.apagarDeUmaVez(
                    state.content.surroundingText.textBefore, state.content.surroundingText.textSelected,
                )
            } else {
                br.com.aguiarsensei.deslizar.DeslizarNoTeclado.recemDeslizada = null; null
            }
            if (deslizada != null) {
                repeat(deslizada) { emitBackspace() }
                return
            }
            if (descriptor == ImeActions.Backspace && correcao != null &&
                state.content.surroundingText.textBefore.endsWith(correcao.second)
            ) {
                repeat(correcao.second.codePointCount(0, correcao.second.length)) { emitBackspace() }
                emitText(correcao.first.asK3String())
                br.com.aguiarsensei.palavras.Corretor.manter(correcao.first)
                return
            }
            val windowController = FlorisImeService.windowControllerOrNull()
            when (descriptor) {
                // TODO once k3lp supports this remove
                ImeActions.Delete -> emitForwardDelete()
                // TODO evaluate use of modern cursor anchor API instead of sending raw key events
                ImeActions.ArrowDown -> state.editor.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_DOWN)
                ImeActions.ArrowLeft -> state.editor.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_LEFT)
                ImeActions.ArrowRight -> state.editor.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_RIGHT)
                ImeActions.ArrowUp -> state.editor.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_UP)
                // TODO clipboard manager needs a rewrite to match the new state paradigm
                ImeActions.ClipboardCopy -> {
                    if (state.editor.info.isRichInputEditor) {
                        val text = state.content.surroundingText.textSelected
                        if (text.isNotEmpty()) {
                            clipboardManager.addNewPlaintext(text)
                        }
                    } else {
                        state.editor.performClipboardCopy()
                    }
                }
                ImeActions.ClipboardCut -> {
                    if (state.editor.info.isRichInputEditor) {
                        val text = state.content.surroundingText.textSelected
                        if (text.isNotEmpty()) {
                            clipboardManager.addNewPlaintext(text)
                            emitBackspace()
                        }
                    } else {
                        state.editor.performClipboardCut()
                    }
                }
                ImeActions.ClipboardPaste -> {
                    if (state.editor.info.isRichInputEditor) {
                        emitClipboardItem(clipboardManager.primaryClip)
                    } else {
                        state.editor.performClipboardPaste()
                    }
                }
                ImeActions.ClipboardClearHistory -> clipboardManager.clearHistory()
                ImeActions.ClipboardClearFullHistory -> clipboardManager.clearFullHistory()
                ImeActions.ClipboardClearPrimaryClip -> {
                    if (prefs.clipboard.clearPrimaryClipAffectsHistoryIfUnpinned.get()) {
                        clipboardManager.primaryClip?.let { clipboardManager.deleteClip(it, onlyIfUnpinned = true) }
                    }
                    clipboardManager.updatePrimaryClip(null)
                    // TODO we have no ref here:
                    //  appContext.showShortToastSync(R.string.clipboard__cleared_primary_clip)
                }
                ImeActions.SelectAll -> state.editor.performSelectAll()
                ImeActions.Share -> {
                    val text = state.content.surroundingText.textSelected
                    if (text.isNotEmpty()) {
                        state.editor.performTextShare()
                    }
                }
                ImeActions.ShowImeWindow -> FlorisImeService.showUi()
                ImeActions.HideImeWindow -> FlorisImeService.hideUi()
                ImeActions.ShowTextPanel -> {
                    if (state.flags.imeUiMode == ImeUiMode.HANDWRITING) {
                        br.com.aguiarsensei.entrada.Jeito.alunoEscolheuEscrita(FlorisApplication.getHack(), false)
                    }
                    state = state.copy(
                        flags = state.flags.withImeUiMode(ImeUiMode.TEXT),
                    )
                }
                ImeActions.ShowMediaPanel -> {
                    state = state.copy(
                        flags = state.flags.withImeUiMode(ImeUiMode.MEDIA),
                    )
                }
                ImeActions.ShowClipboardPanel -> {
                    state = state.copy(
                        flags = state.flags.withImeUiMode(ImeUiMode.CLIPBOARD),
                    )
                }
                ImeActions.ShowHandwritingPanel -> {
                    br.com.aguiarsensei.entrada.Jeito.alunoEscolheuEscrita(FlorisApplication.getHack(), true)
                    state = state.copy(
                        flags = state.flags.withImeUiMode(ImeUiMode.HANDWRITING),
                    )
                }
                ImeActions.Undo -> state.editor.performUndo()
                ImeActions.Redo -> state.editor.performRedo()
                ImeActions.Settings -> FlorisImeService.launchSettings()
                ImeActions.ShowInputMethodPicker -> FlorisImeService.showImePicker()
                ImeActions.SwitchToPrevInputMethod -> FlorisImeService.switchToPrevInputMethod()
                ImeActions.SwitchToNextInputMethod -> FlorisImeService.switchToNextInputMethod()
                ImeActions.ShowSubtypePicker -> {} // TODO
                ImeActions.SwitchToPrevSubtype -> {} // TODO
                ImeActions.SwitchToNextSubtype -> {} // TODO
                ImeActions.ToggleActionsEditor -> {
                    state = state.copy(
                        flags = state.flags
                            .withActionsEditorVisible(!state.flags.isActionsEditorVisible),
                    )
                }
                ImeActions.ToggleActionsOverflow -> {
                    state = state.copy(
                        flags = state.flags
                            .withActionsOverflowVisible(!state.flags.isActionsOverflowVisible),
                    )
                }
                ImeActions.ToggleCompactLayout -> windowController?.actions?.toggleCompactLayout()
                ImeActions.ToggleFloatingWindow -> windowController?.actions?.toggleFloatingWindow()
                ImeActions.ToggleResizeMode -> windowController?.editor?.toggleEnabled()
                ImeActions.CompactLayoutToLeft -> windowController?.actions?.compactLayoutToLeft()
                ImeActions.CompactLayoutToRight -> windowController?.actions?.compactLayoutToRight()
                ImeActions.ExternalVoiceInput -> FlorisImeService.switchToVoiceInputMethod()
                else -> super.emitDescriptor(descriptor)
            }
            reevaluateInputShiftState()
        }

        override fun emitBackspace() {
            marcarRegiaoAntiga()
            super.emitBackspace()
            state.editor.regiaoAntiga = null
            expectedContentQueue.push(state.content)
        }

        /** 0.1.4: diz ao editor o trecho antes do cursor que o motor vai trocar (edição relativa, ImeEditor). */
        private fun marcarRegiaoAntiga() {
            state.editor.regiaoAntiga =
                if (state.content.selection.isNotCollapsed()) null else state.content.surroundingText.textBefore
        }

        override fun emitEnter() {
            val info = state.editor.info
            val isShiftPressed = false // TODO inputEventDispatcher.isPressed(KeyCode.SHIFT)
            if (info.imeOptions.flagNoEnterAction || info.inputAttributes.flagTextMultiLine && isShiftPressed) {
                emitEnterKey()
            } else {
                when (val action = info.imeOptions.action) {
                    ImeOptions.Action.UNSPECIFIED,
                    ImeOptions.Action.DONE,
                    ImeOptions.Action.GO,
                    ImeOptions.Action.NEXT,
                    ImeOptions.Action.PREVIOUS,
                    ImeOptions.Action.SEARCH,
                    ImeOptions.Action.SEND -> emitEnterAction(action)
                    else -> emitEnterKey()
                }
            }
        }

        fun emitEnterKey() {
            val info = state.editor.info
            if (info.isRawInputEditor) {
                state.editor.sendDownUpKeyEvent(KeyEvent.KEYCODE_ENTER)
            } else {
                emitText(NEWLINE_SEQ)
            }
        }

        fun emitEnterAction(action: ImeOptions.Action) {
            state.editor.performEditorAction(action)
        }

        fun emitForwardDelete() {
            // TODO request additional text if too low on context length
            if (state.content.selection.isNotCollapsed()) {
                emitBackspace()
            } else {
                val newSurroundingText = state.content.surroundingText.copy(
                    textAfter = state.content.surroundingText.textAfter.let { text ->
                        // TODO unicode
                        if (text.isEmpty()) text else text.substring(1)
                    },
                )
                state = state.copy(
                    content = state.content.copy(
                        surroundingText = newSurroundingText,
                    ),
                )
                state.editor.deleteSurroundingText(
                    charsBefore = 0,
                    charsAfter = 1, // TODO
                )
            }
        }

        fun emitCandidate(candidate: SuggestionCandidate) {
//            scope.launch {
//                candidate.sourceProvider?.notifySuggestionAccepted(subtypeManager.activeSubtype, candidate)
//            }
            when (candidate) {
                is ClipboardSuggestionCandidate -> emitClipboardItem(candidate.clipboardItem)
                else -> emitCompletion(candidate)
            }
        }

        fun emitClipboardItem(item: ClipboardItem?): Boolean {
            return item != null && when (item.type) {
                ItemType.TEXT -> {
                    val text = item.text?.asK3String()
                    if (text != null) {
                        emitText(text)
                        true
                    } else {
                        false
                    }
                }
                ItemType.IMAGE, ItemType.VIDEO -> {
                    state.editor.performClipboardPasteMedia(item)
                }
            }.also {
                if (prefs.clipboard.historyHideOnPaste.get()) {
                    state = state.copy(
                        flags = state.flags.withImeUiMode(ImeUiMode.TEXT)
                    )
                }
            }
        }

        /**
         * Aguiar Sensei 0.0.35: corrige só no modo português, com a opção ligada, e não em senha,
         * e-mail, endereço, campo "sem sugestões" nem em campo do navegador/site que pediu
         * autocorrect="off" (resposta de exercício do Aguiar Sensei: o erro do aluno tem de aparecer).
         */
        /**
         * 0.1.3: pode aprender a palavra do aluno aqui? Só no modo português, com a opção ligada, fora
         * de senha/e-mail/endereço, modo anônimo e campo que pediu "sem sugestões" (inclui as
         * respostas do site). Nada é enviado: fica em Memoria, no celular.
         */
        fun podeAprender(): Boolean {
            if (!br.com.aguiarsensei.escrita.PrefsEscrita.aprender.value) return false
            if (br.com.aguiarsensei.entrada.Entrada.modo.value != br.com.aguiarsensei.entrada.Modo.PT) return false
            val info = state.editor.info
            if (info.isRawInputEditor || state.flags.isIncognitoMode || state.flags.imeUiMode != ImeUiMode.TEXT) return false
            val attrs = info.inputAttributes
            return attrs.type == dev.patrickgold.florisboard.ime.editor.InputAttributes.Type.TEXT &&
                attrs.variation !in SEM_CORRECAO && !attrs.flagTextNoSuggestions
        }

        /** Por que NÃO corrigir aqui (null = pode). Só o motivo vai para o log de diagnóstico. */
        private fun motivoSemCorrecao(): String? {
            if (!br.com.aguiarsensei.escrita.PrefsEscrita.corrigir.value) return "opcao_desligada"
            if (br.com.aguiarsensei.entrada.Entrada.modo.value != br.com.aguiarsensei.entrada.Modo.PT) return "modo_${br.com.aguiarsensei.entrada.Entrada.modo.value}"
            val info = state.editor.info
            if (info.isRawInputEditor) return "campo_cru"
            if (state.flags.imeUiMode != ImeUiMode.TEXT) return "painel"
            val attrs = info.inputAttributes
            if (attrs.type != dev.patrickgold.florisboard.ime.editor.InputAttributes.Type.TEXT) return "tipo_${attrs.type}"
            if (attrs.variation in SEM_CORRECAO) return "variacao_${attrs.variation}"
            // 0.0.43: regra comum com a barra de sugestões (br.com.aguiarsensei.palavras.RegraCampo).
            return br.com.aguiarsensei.palavras.RegraCampo.motivoSemCorrecao(
                br.com.aguiarsensei.palavras.RegraCampo.ehNavegador(info.packageName),
                attrs.flagTextNoSuggestions, attrs.flagTextAutoCorrect,
            )
        }

        fun emitCompletion(candidate: SuggestionCandidate): Boolean {
            ultimaCorrecao = null
            val text = candidate.text.toString()
            if (text.isEmpty() || state.editor.info.isRawInputEditor) return false
            // Aguiar Sensei: troca o pedaço de palavra antes do cursor pela sugestão e põe um espaço.
            val antes = state.content.surroundingText.textBefore.toString()
            val troca = br.com.aguiarsensei.entrada.Entrada.escolher(antes, text)
            // 0.1.3: escolha de propósito conta em dobro (o "“palavra”" mantido também).
            if (podeAprender()) br.com.aguiarsensei.palavras.Palavras.aprender(
                antes, text.removePrefix(br.com.aguiarsensei.palavras.Palavras.ASPAS_ABRE).removeSuffix(br.com.aguiarsensei.palavras.Palavras.ASPAS_FECHA), 2,
            )
            repeat(troca.apagar) { emitBackspace() }
            if (troca.escrever.endsWith(" ") && state.editor.info.inputAttributes.variation ==
                dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.URI) {
                // 0.1.14: a barra de endereço do Chrome corta o espaço final de um texto inserido de uma vez.
                emitText(troca.escrever.dropLast(1).asK3String())
                emitText(" ".asK3String())
            } else {
                emitText(troca.escrever.asK3String())
            }
            espacoDaSugestao = troca.escrever.endsWith(" ")
            return true
//            val content = activeContent
//            return if (content.composing.isValid) {
//                phantomSpace.setActive(showComposingRegion = false, candidate = candidate)
//                super.finalizeComposingText(text)
//            } else {
//                val isPhantomSpaceActive = phantomSpace.determine(text)
//                phantomSpace.setActive(showComposingRegion = false, candidate = candidate)
//                return if (isPhantomSpaceActive) {
//                    super.commitText("$SPACE$text")
//                } else {
//                    super.commitText(text)
//                }.also {
//                    // handled in finalizeComposingText if content.composing.isValid
//                    updateLastCommitPosition()
//                }
//            }
        }

        override fun switchTouchLayer(newTouchLayerId: K3LayerId) {
            if (newTouchLayerId.isTextLayer()) {
                super.switchTouchLayer(state.flags.inputShiftState.correspondingLayerId)
            } else {
                super.switchTouchLayer(newTouchLayerId)
            }
        }

        fun cycleInputShiftState(isDoubleTap: Boolean) {
            val shiftKeyBehavior = prefs.typing.shiftKeyBehavior.get()
            val oldInputShiftState = state.flags.inputShiftState
            val newInputShiftState = when (shiftKeyBehavior) {
                ShiftKeyBehavior.CAPSLOCK_BY_DOUBLE_TAP -> when {
                    isDoubleTap -> InputShiftState.CAPS_LOCK
                    oldInputShiftState == InputShiftState.UNSHIFTED -> InputShiftState.SHIFTED_MANUAL
                    else -> InputShiftState.UNSHIFTED
                }
                ShiftKeyBehavior.CAPSLOCK_BY_CYCLE -> when (oldInputShiftState) {
                    InputShiftState.UNSHIFTED -> InputShiftState.SHIFTED_MANUAL
                    InputShiftState.SHIFTED_MANUAL -> InputShiftState.CAPS_LOCK
                    InputShiftState.SHIFTED_AUTOMATIC -> InputShiftState.UNSHIFTED
                    InputShiftState.CAPS_LOCK -> InputShiftState.UNSHIFTED
                }
            }
            state = state.copy(
                touchLayerId = newInputShiftState.correspondingLayerId,
                flags = state.flags.withInputShiftState(newInputShiftState),
            )
        }

        fun revertCycleInputShiftState(
            newTouchLayerId: K3LayerId,
            newInputShiftState: InputShiftState,
        ) {
            state = state.copy(
                touchLayerId = newTouchLayerId,
                flags = state.flags.withInputShiftState(newInputShiftState),
            )
        }

        fun reevaluateInputShiftState() {
            val isPeekOngoing = false // TODO
            if (state.flags.inputShiftState == InputShiftState.CAPS_LOCK || isPeekOngoing) return
            // Aguiar Sensei 0.1.15: regra própria (br.com.aguiarsensei.palavras.Maiuscula) — mensagem sem
            // pedido do campo também começa frase com maiúscula no português, e "ex."/"pág." não contam.
            val shift = prefs.typing.autoCapitalization.get() && maiusculaAgora()
            val inputShiftState = when {
                shift -> InputShiftState.SHIFTED_AUTOMATIC
                else -> InputShiftState.UNSHIFTED
            }
            val touchLayerId = when {
                state.touchLayerId.isTextLayer() -> inputShiftState.correspondingLayerId
                else -> state.touchLayerId
            }
            state = state.copy(
                touchLayerId = touchLayerId,
                flags = state.flags.withInputShiftState(inputShiftState),
            )
        }

        /** ⌫ segurado há mais de ~1,5 s: apaga a última palavra inteira (0.1.15). Com texto selecionado, apaga a seleção. */
        fun apagarPalavraAntes() {
            br.com.aguiarsensei.deslizar.DeslizarNoTeclado.recemDeslizada = null
            br.com.aguiarsensei.palavras.Toques.limpar()
            espacoDaSugestao = false
            ultimaCorrecao = null
            val n = if (state.content.surroundingText.textSelected.isNotEmpty()) 1
            else br.com.aguiarsensei.palavras.Apagar.palavra(state.content.surroundingText.textBefore)
            if (n == 0) return
            repeat(n) { emitBackspace() }
            reevaluateInputShiftState()
        }

        private fun maiusculaAgora(): Boolean {
            val attrs = state.editor.info.inputAttributes
            if (attrs.type != InputAttributes.Type.TEXT) return false
            val M = br.com.aguiarsensei.palavras.Maiuscula
            val doCampo = when (attrs.capsMode) {
                InputAttributes.CapsMode.ALL -> br.com.aguiarsensei.palavras.Maiuscula.Pedido.TUDO
                InputAttributes.CapsMode.WORDS -> br.com.aguiarsensei.palavras.Maiuscula.Pedido.PALAVRAS
                InputAttributes.CapsMode.SENTENCES -> br.com.aguiarsensei.palavras.Maiuscula.Pedido.FRASE
                InputAttributes.CapsMode.NONE -> br.com.aguiarsensei.palavras.Maiuscula.Pedido.NADA
            }
            val mensagem = attrs.flagTextMultiLine || attrs.variation in VARIACOES_MENSAGEM
            val pedido = M.pedido(
                doCampo,
                br.com.aguiarsensei.entrada.Entrada.modo.value == br.com.aguiarsensei.entrada.Modo.PT,
                mensagem,
            )
            return M.deve(state.content.surroundingText.textBefore, pedido)
        }

        override fun resetContent(newSelection: K3TextRange, newSurrounding: K3SurroundingText) {
            super.resetContent(newSelection, newSurrounding)
            reevaluateInputShiftState()
        }

        override fun resetContent() {
            super.resetContent()
            reevaluateInputShiftState()
        }

        fun handleFinishInputView() {
            resetContent()
            state = state.copy(editor = ImeEditor.Disconnected)
            expectedContentQueue.clear()
        }

        override fun evaluateCompositionOf(
            model: K3Model,
            selection: K3TextRange,
            surroundingText: K3SurroundingText
        ): K3TextRange? {
            if (selection.isNotCollapsed() || !state.flags.isComposingEnabled) {
                return null
            }
            // TODO rework how we get the primary locale
            val locale = FlorisLocale.fromTag(model.locales.getOrElse(0) { "" })
            return breakIterators.word(locale) {
                it.setText(surroundingText.textBefore)
                val end = it.last()
                val isWord = it.ruleStatus != BreakIterator.WORD_NONE
                if (isWord) {
                    val start = it.previous().let { pos ->
                        // Include Emoji indicator in local composing. This is required so that emoji suggestion indicator
                        // can be detected in the composing text.
                        (pos - 1).takeIf { updatedPos ->
                            surroundingText.textBefore.getOrNull(updatedPos) == EmojiSuggestionType.LEADING_COLON.prefix.first()
                        } ?: pos
                    }
                    val offset = (selection.min - surroundingText.textBefore.length).coerceAtLeast(0)
                    K3TextRange(start + offset, end + offset)
                } else {
                    null
                }
            }
        }
    }

    companion object {
        private val NEWLINE_SEQ = "\n".asK3String()
        private val PONTUACAO_JUNTA = ".,!?;:".map { it.toString().asK3String() }.toSet()
        private const val SEPARADORES_CORRECAO = " .,!?;:"
        /** Campos de mensagem: no português começam a frase com maiúscula mesmo sem o pedido do campo (0.1.15). */
        private val VARIACOES_MENSAGEM = setOf(
            InputAttributes.Variation.LONG_MESSAGE,
            InputAttributes.Variation.SHORT_MESSAGE,
            InputAttributes.Variation.EMAIL_SUBJECT,
        )
        private val SEM_CORRECAO = setOf(
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.PASSWORD,
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.VISIBLE_PASSWORD,
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.WEB_PASSWORD,
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.EMAIL_ADDRESS,
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.WEB_EMAIL_ADDRESS,
            dev.patrickgold.florisboard.ime.editor.InputAttributes.Variation.URI,
        )
    }
}

enum class OperationUnit {
    CHARACTERS,
    WORDS;
}

enum class OperationScope {
    BEFORE_CURSOR,
    AFTER_CURSOR;
}

fun interface EmitInterceptor {
    fun onEmit(value: K3StringOrDescriptor)
}

private class ExpectedContentQueue {
    private val list = mutableListOf<K3Content>()

    fun popUntilOrNull(predicate: (K3Content) -> Boolean): K3Content? {
        while (list.isNotEmpty()) {
            val item = list[0]
            if (predicate(item)) return item
            list.removeAt(0)
        }
        return null
    }

    fun push(item: K3Content) {
        list.add(item)
    }

    fun clear() {
        list.clear()
    }
}

fun K3Content.cursorCapsMode(inputAttributes: InputAttributes): InputAttributes.CapsMode {
    return InputAttributes.CapsMode.fromFlags(
        TextUtils.getCapsMode(surroundingText.textBefore, surroundingText.textBefore.length, inputAttributes.raw)
    )
}
