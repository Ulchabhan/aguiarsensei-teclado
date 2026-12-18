/*
 * Copyright (C) 2026 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.ime.keyboard3.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.core.DisplayLanguageNamesIn
import dev.patrickgold.florisboard.ime.keyboard.FlorisImeSizing
import dev.patrickgold.florisboard.ime.keyboard.SpaceBarMode
import dev.patrickgold.florisboard.ime.keyboard3.ImeIcons
import dev.patrickgold.florisboard.ime.keyboard3.ImeLayerIds
import dev.patrickgold.florisboard.ime.keyboard3.LocalImeController
import dev.patrickgold.florisboard.ime.keyboard3.interaction.LongPress
import dev.patrickgold.florisboard.ime.keyboard3.interaction.rememberPointerTracker
import dev.patrickgold.florisboard.ime.keyboard3.interaction.trackPointerInput
import dev.patrickgold.florisboard.ime.keyboard3.touch.InputShiftState
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchKey
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchLayer
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchModel
import dev.patrickgold.florisboard.ime.theme.FlorisImeUi
import dev.patrickgold.florisboard.ime.theme.ImeUiAttrs
import dev.patrickgold.florisboard.ime.theme.putAttr
import dev.patrickgold.florisboard.ime.window.LocalWindowController
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.jetpref.datastore.model.collectAsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.florisboard.lib.compose.toMm
import org.florisboard.lib.snygg.SnyggQueryAttributes
import org.florisboard.lib.snygg.SnyggSelector
import org.florisboard.lib.snygg.ui.SnyggBox
import org.k3lp.lib.text.K3String
import org.k3lp.lib.text.K3StringOrDescriptor
import org.k3lp.lib.text.asK3String

@Composable
fun ImeKeyboardBox(
    modifier: Modifier = Modifier,
) {
    val prefs by FlorisPreferenceStore
    val density = LocalDensity.current
    val imeController = LocalImeController.current
    val windowController = LocalWindowController.current

    val imeState by imeController.activeState.collectAsState()
    val model by remember { derivedStateOf { imeState.model } }
    val touchLayerId by remember { derivedStateOf { imeState.touchLayerId } }
    val inputShiftState by remember { derivedStateOf { imeState.flags.inputShiftState } }

    val windowSpec by windowController.activeWindowSpec.collectAsState()
    val keyMarginHPx by remember {
        derivedStateOf { with(density) { windowSpec.keyMarginH.toPx() } }
    }
    val keyMarginVPx by remember {
        derivedStateOf { with(density) { windowSpec.keyMarginV.toPx() } }
    }

    val touchModelOptions by imeController.activeTouchModelOptions.collectAsState()
    var activeTouchModel by remember {
        mutableStateOf(imeController.touchModelCache.getFor(model, touchModelOptions) ?: TouchModel.Empty)
    }
    LaunchedEffect(model, touchModelOptions) {
        activeTouchModel = withContext(Dispatchers.Default) {
            imeController.touchModelCache.getOrComputeFor(model, touchModelOptions)
        }
    }

    val spaceBarMode by prefs.keyboard.spaceBarMode.collectAsState()
    val displayLanguageNamesIn by prefs.localization.displayLanguageNamesIn.collectAsState()
    // Aguiar Sensei: a barra de espaço mostra o MODO de digitação (Português / 日本語 / 中文), não o layout.
    val modoEntrada by br.com.aguiarsensei.entrada.Entrada.modo.collectAsState()
    val spaceBarDisplayOverride = remember(model, spaceBarMode, displayLanguageNamesIn, modoEntrada) {
        when (spaceBarMode) {
            SpaceBarMode.NOTHING -> K3String.Empty
            SpaceBarMode.CURRENT_LANGUAGE -> modoEntrada.espaco.asK3String()
            SpaceBarMode.SPACE_BAR_KEY -> ImeIcons.SpaceBar
        }
    }

    val devtoolsEnabled by prefs.devtools.enabled.collectAsState()
    val debugShowTouchBoundaries by prefs.devtools.showKeyTouchBoundaries.collectAsState()

    BoxWithConstraints {
        val deviceWidthMm = remember(constraints.maxWidth) {
            with(density) { constraints.maxWidth.toDp().toMm().toInt() }
        }
        val activeTouchKeyboard = remember(activeTouchModel, deviceWidthMm) {
            activeTouchModel.selectKeyboard(deviceWidthMm)
        }
        // TODO this launched effect is a hack, there must be a better way
        LaunchedEffect(activeTouchKeyboard) {
            imeController.updateState {
                state = state.copy(effRowCount = activeTouchKeyboard.rowCount)
            }
        }
        val activeTouchLayer = remember(activeTouchKeyboard, touchLayerId) {
            if (touchLayerId == ImeLayerIds.Caps) {
                activeTouchKeyboard.layers[touchLayerId]
                    ?: activeTouchKeyboard.layers[ImeLayerIds.Shift]
                    ?: activeTouchKeyboard.layers[ImeLayerIds.Base]
            } else {
                activeTouchKeyboard.layers[touchLayerId]
                    ?: activeTouchKeyboard.layers[ImeLayerIds.Base]

            } ?: TouchLayer.Empty
        }

        val pointerTracker = rememberPointerTracker(activeTouchKeyboard)
        val trackedOutputPointer by pointerTracker.trackedOutputPointer.collectAsState()
        val trackedPeekPointer by pointerTracker.trackedPeekPointer.collectAsState()
        val trackedMultiTapSeq by pointerTracker.trackedMultiTapSeq.collectAsState()

        // Aguiar Sensei: o deslizar precisa das teclas atuais e do tamanho do teclado.
        val contexto = androidx.compose.ui.platform.LocalContext.current
        var tamanhoTeclado by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
        val teclaAtual by rememberUpdatedState<(androidx.compose.ui.geometry.Offset) -> TouchKey?>(
            { p -> activeTouchKeyboard.findKey(touchLayerId, p) },
        )
        LaunchedEffect(activeTouchLayer, tamanhoTeclado) {
            br.com.aguiarsensei.deslizar.DeslizarNoTeclado.preparar(contexto, activeTouchLayer.keys, tamanhoTeclado)
        }
        // Aguiar Sensei 0.0.34: o rastro tem a cor do carimbo do tema (glide-trail) e, ao soltar,
        // some em 180 ms (90 ms em "menos", na hora em "paradas").
        val corRastro = org.florisboard.lib.snygg.ui.rememberSnyggThemeQuery(FlorisImeUi.GlideTrail.elementName)
            .foreground(Color(0xFFC0281E))
        val sumirRastro = remember { androidx.compose.animation.core.Animatable(0f) }
        val vezRastro = br.com.aguiarsensei.deslizar.DeslizarNoTeclado.vezSumindo.intValue
        LaunchedEffect(vezRastro) {
            if (vezRastro == 0) return@LaunchedEffect
            val ms = br.com.aguiarsensei.visual.Tempos.rastro(br.com.aguiarsensei.escrita.PrefsEscrita.movimento.value)
            sumirRastro.snapTo(1f)
            sumirRastro.animateTo(0f, androidx.compose.animation.core.tween(ms))
            br.com.aguiarsensei.deslizar.DeslizarNoTeclado.rastroSumindo.clear()
        }

        // Aguiar Sensei 0.0.51: o fundo vivo do Orochi acende sob a tecla tocada e o Enviar soa o gongo.
        val teclaApertada = trackedOutputPointer?.downKey
        LaunchedEffect(teclaApertada) {
            val k = teclaApertada ?: return@LaunchedEffect
            // 0.1.11: o fundo das carpas (Portão do Dragão) usa os mesmos toques.
            if (!br.com.aguiarsensei.cosmeticos.TemaOrochi.estado.value.fundo && !br.com.aguiarsensei.cosmeticos.TemaDragao.estado.value.fundo) return@LaunchedEffect
            val b = k.bounds
            br.com.aguiarsensei.cosmeticos.ToquesOrochi.tocar(
                (b.topLeft.x + b.width / 2f) * tamanhoTeclado.width,
                (b.topLeft.y + b.height / 2f) * tamanhoTeclado.height,
                gongo = k.attrs.output == dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Enter,
            )
        }
        val temaController = dev.patrickgold.florisboard.ime.theme.LocalThemeController.current
        val modoTema by temaController.effectiveThemeMode.collectAsState(dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.NIGHT)

        val keyboardRowHeightDp = FlorisImeSizing.keyboardRowBaseHeight
        val peekLineWidthPx = with(density) { 8.dp.toPx() }

        Box(
            modifier = modifier
                .layout { measurable, constraints ->
                    val effConstraints = Constraints.fixed(
                        width = constraints.maxWidth,
                        height = with(density) {
                            (keyboardRowHeightDp * activeTouchKeyboard.rowCount).roundToPx()
                        },
                    )
                    val placeable = measurable.measure(effConstraints)
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }
                .onSizeChanged { tamanhoTeclado = it }
                .trackPointerInput(pointerTracker, model, teclaEm = { teclaAtual })
                .drawWithContent {
                    drawContent()
                    // Aguiar Sensei: rastro do deslizar (vermelho do carimbo, translúcido).
                    val rastro = br.com.aguiarsensei.deslizar.DeslizarNoTeclado.rastro
                    val sumindo = br.com.aguiarsensei.deslizar.DeslizarNoTeclado.rastroSumindo
                    val alfaSumindo = sumirRastro.value
                    for ((pontos, alfa) in listOf(rastro to 1f, sumindo to alfaSumindo)) {
                        if (pontos.size < 2 || alfa <= 0f) continue
                        val p = androidx.compose.ui.graphics.Path().apply {
                            moveTo(pontos[0].x, pontos[0].y)
                            for (i in 1 until pontos.size) lineTo(pontos[i].x, pontos[i].y)
                        }
                        drawPath(
                            p, corRastro.copy(alpha = 0.55f * alfa),
                            style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                        )
                    }
                    trackedPeekPointer?.let { trackedPeekPointer ->
                        val peekLine = trackedPeekPointer.peekLine
                        if (peekLine != null) {
                            drawLine(
                                color = Color.Red, // TODO customizable
                                start = peekLine.start,
                                end = peekLine.end,
                                strokeWidth = peekLineWidthPx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
        ) {
            br.com.aguiarsensei.cosmeticos.FundoOrochiSeLigado(
                Modifier.matchParentSize(),
                noite = modoTema == dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.NIGHT,
            )
            br.com.aguiarsensei.cosmeticos.FundoDragaoSeLigado(
                Modifier.matchParentSize(),
                noite = modoTema == dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.NIGHT,
            )
            for (touchKey in activeTouchLayer.keys) {
                if (touchKey.attrs.gap) {
                    continue
                }
                val touchKey by rememberUpdatedState(touchKey)
                val isPressed by remember {
                    derivedStateOf {
                        trackedOutputPointer?.downKey == touchKey ||
                            trackedPeekPointer?.let {
                                it.peekKey == touchKey || it.downKey.isShiftKey && touchKey.isShiftKey
                            } == true
                    }
                }
                val longPress by remember {
                    derivedStateOf {
                        trackedOutputPointer?.takeIf { it.downKey == touchKey }?.longPress ?: LongPress.None
                    }
                }
                val multiTapIndex by remember {
                    derivedStateOf {
                        trackedMultiTapSeq?.takeIf { it.touchKey == touchKey }?.multiTapIndex ?: -1
                    }
                }
                ImeKeyboardKeyBox(
                    touchKey = touchKey,
                    displayOverride = when {
                        touchKey.isSuitableForSpaceBarDisplayOverride -> spaceBarDisplayOverride
                        else -> null
                    },
                    isPressed = isPressed,
                    longPress = longPress,
                    multiTapIndex = multiTapIndex,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val effConstraints = Constraints.fixed(
                                width = (constraints.maxWidth * touchKey.bounds.width - 2 * keyMarginHPx).fastRoundToInt(),
                                height = (constraints.maxHeight * touchKey.bounds.height - 2 * keyMarginVPx).fastRoundToInt(),
                            )
                            val placeable = measurable.measure(effConstraints)
                            val offset = IntOffset(
                                x = (constraints.maxWidth * touchKey.bounds.topLeft.x + keyMarginHPx).fastRoundToInt(),
                                y = (constraints.maxHeight * touchKey.bounds.topLeft.y + keyMarginVPx).fastRoundToInt(),
                            )
                            layout(placeable.width, placeable.height) { placeable.place(offset) }
                        },
                    inputShiftState = inputShiftState,
                    noite = modoTema == dev.patrickgold.florisboard.ime.theme.EffectiveThemeMode.NIGHT,
                )
                if (devtoolsEnabled && debugShowTouchBoundaries) {
                    Box(
                        modifier = Modifier
                            .layoutNormalized(touchKey.hitbox)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    color = Color.Red,
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImeKeyboardKeyBox(
    touchKey: TouchKey,
    displayOverride: K3StringOrDescriptor?,
    isPressed: Boolean,
    longPress: LongPress,
    multiTapIndex: Int,
    inputShiftState: InputShiftState,
    noite: Boolean,
    modifier: Modifier = Modifier,
) {
    val display = displayOverride ?: touchKey.display
    val output = touchKey.attrs.output
    val layerId = touchKey.attrs.layerId
    val attributes: SnyggQueryAttributes = remember(output, layerId, inputShiftState) {
        buildMap {
            if (output != null) {
                putAttr(ImeUiAttrs.Output, output)
            }
            if (layerId != null) {
                putAttr(ImeUiAttrs.TargetLayer, layerId)
            }
            putAttr(ImeUiAttrs.ShiftState, inputShiftState)
        }
    }
    // TODO some keys an be disabled (copy cut etc)
    val selector = if (isPressed) SnyggSelector.PRESSED else SnyggSelector.NONE
    val multiTapKeys = touchKey.multiTapKeys
    // Aguiar Sensei 0.0.34: a tecla afunda 1,5 dp e encolhe 3% (90 ms ao apertar, 140 ms ao soltar).
    // Em "menos"/"paradas" só a cor do tema muda. graphicsLayer: só redesenha a camada da tecla.
    val movimento by br.com.aguiarsensei.escrita.PrefsEscrita.movimento.collectAsState()
    val afundar by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPressed && movimento == br.com.aguiarsensei.visual.Movimento.NORMAL) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            durationMillis = if (isPressed) br.com.aguiarsensei.visual.Tempos.descer(movimento)
            else br.com.aguiarsensei.visual.Tempos.subir(movimento),
            easing = br.com.aguiarsensei.visual.Tempos.SUAVE,
        ),
        label = "tecla",
    )

    // Aguiar Sensei 0.0.51: letras Mincho com o Orochi (Snygg sem fonte própria herda o estilo de texto).
    val orochi by br.com.aguiarsensei.cosmeticos.TemaOrochi.estado.collectAsState()
    // Aguiar Sensei 0.1.11: Letra do Portão e molduras ornadas (por baixo do fundo da tecla, que neste tema é transparente).
    val dragao by br.com.aguiarsensei.cosmeticos.TemaDragao.estado.collectAsState()
    val moldura = br.com.aguiarsensei.cosmeticos.MoldurasDragao.para(
        enviar = output == dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Enter,
        funcao = layerId != null || br.com.aguiarsensei.visual.somPara(output) == br.com.aguiarsensei.visual.SomTecla.APAGAR,
        noite = noite,
    )
    androidx.compose.material3.ProvideTextStyle(
        if (orochi.fonte) androidx.compose.ui.text.TextStyle(fontFamily = br.com.aguiarsensei.cosmeticos.TemaOrochi.MINCHO)
        else if (dragao.fonte) androidx.compose.ui.text.TextStyle(fontFamily = br.com.aguiarsensei.cosmeticos.TemaDragao.LETRA)
        else androidx.compose.material3.LocalTextStyle.current,
    ) {
    SnyggBox(
        FlorisImeUi.Key.elementName,
        attributes = attributes,
        selector = selector,
        modifier = modifier.graphicsLayer {
            val a = afundar
            if (a != 0f) {
                translationY = a * br.com.aguiarsensei.visual.Tempos.AFUNDA_DP.dp.toPx()
                val e = 1f - a * br.com.aguiarsensei.visual.Tempos.ENCOLHE
                scaleX = e; scaleY = e
            }
        }.then(
            if (dragao.tema) Modifier.drawBehind { with(br.com.aguiarsensei.cosmeticos.MoldurasDragao) { moldura(moldura) } } else Modifier,
        ),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .scaleToFitHorizontally(),
        ) {
            if (touchKey.shouldOverrideDisplayWithMultiTapKeys) {
                for ((index, multiTapKey) in multiTapKeys.withIndex()) {
                    Display3(
                        modifier = if (touchKey.shouldHighlightPendingMultiTapKey && index == multiTapIndex) {
                            Modifier.background(Color.Red) // TODO customizable
                        } else Modifier,
                        display = multiTapKey.display,
                    )
                }
            } else if (output == dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Enter && displayOverride == null) {
                br.com.aguiarsensei.visual.ConteudoEnter(pressionada = isPressed) { Display3(display) }
            } else {
                Display3(display)
            }
        }
        if (touchKey.longPressKeyHint != null) {
            Display3(
                elementName = FlorisImeUi.KeyHint.elementName,
                attributes = attributes,
                modifier = Modifier
                    .align(touchKey.longPressKeyHintPlacement.alignment)
                    .scaleToFitHorizontally(),
                display = touchKey.longPressKeyHint,
            )
        }
        // TODO flick hints
    }
    }
    LongPressBox(
        longPress = longPress,
        longPressSimpleDisplayOverride = multiTapKeys.getOrNull(multiTapIndex)?.display,
        attributes = attributes,
    )
}
