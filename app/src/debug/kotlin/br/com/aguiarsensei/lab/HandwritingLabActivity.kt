package br.com.aguiarsensei.lab

/*
 * Aguiar Sensei — Laboratório de escrita à mão (Fase 0, "teste do 么").
 * SÓ na versão de teste (src/debug). Não faz parte do teclado.
 *
 * O professor escreve o caractere pedido com o dedo; a tela:
 *  1) reconhece com o ML Kit (Google, no aparelho) e mostra os candidatos;
 *  2) GUARDA os traços (pontos x, y, tempo, na ordem) num arquivo JSONL no
 *     armazenamento interno do app (files/lab/amostras.jsonl), para depois
 *     testarmos os outros motores (o nosso pela ordem dos traços, o
 *     cnn_chinese_hw…) com exatamente a mesma letra, no PC.
 * Nada sai do aparelho por esta tela (a internet só baixa o modelo do ML Kit).
 */

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private data class Pt(val x: Float, val y: Float, val t: Long)

/** Caracteres que costumam confundir (lista inicial; o professor pode digitar outro). */
private val ZH_TARGETS = listOf("么", "幺", "公", "云", "去", "厶", "乡", "我", "们", "你", "这", "很")
private val JA_TARGETS = listOf("ぬ", "め", "ね", "れ", "わ", "書", "読", "話", "飲", "曜")

private const val SAMPLES_PER_CHAR = 5

private class Engine(val tag: String) {
    var recognizer: DigitalInkRecognizer? = null
    var status by mutableStateOf("Preparando o modelo…")
}

class HandwritingLabActivity : ComponentActivity() {
    private val engines = mapOf("zh" to Engine("zh-Hani-CN"), "ja" to Engine("ja"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engines.values.forEach { prepare(it) }
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = Color.White) {
                    LabScreen(engines, ::saveSample)
                }
            }
        }
    }

    private fun prepare(e: Engine) {
        val id = runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(e.tag) }.getOrNull()
            ?: runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(e.tag.substringBefore('-')) }.getOrNull()
        if (id == null) {
            e.status = "Modelo ${e.tag} não existe no ML Kit."
            return
        }
        val model = DigitalInkRecognitionModel.builder(id).build()
        val manager = RemoteModelManager.getInstance()
        e.status = "Baixando o modelo (${id.languageTag}, ~20 MB)…"
        manager.download(model, DownloadConditions.Builder().build())
            .addOnSuccessListener {
                e.recognizer = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
                e.status = "Pronto (${id.languageTag})."
            }
            .addOnFailureListener { err -> e.status = "Falha ao baixar: ${err.message}" }
    }

    private fun saveSample(o: JSONObject) {
        val dir = File(filesDir, "lab").apply { mkdirs() }
        File(dir, "amostras.jsonl").appendText(o.toString() + "\n")
    }
}

@Composable
private fun LabScreen(engines: Map<String, Engine>, save: (JSONObject) -> Unit) {
    var lang by remember { mutableStateOf("zh") }
    var mode by remember { mutableStateOf("rapido") }
    var targetIdx by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf("") }
    var done by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<String?>(null) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val strokes = remember { mutableStateListOf<List<Pt>>() }
    val current = remember { mutableStateListOf<Pt>() }

    val targets = if (lang == "zh") ZH_TARGETS else JA_TARGETS
    val target = custom.trim().ifEmpty { targets[targetIdx % targets.size] }
    val engine = engines.getValue(lang)

    LaunchedEffect(lang) { targetIdx = 0; done = 0; result = null; strokes.clear() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Laboratório de escrita (teste)", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("中文", lang == "zh") { lang = "zh" }
            Choice("日本語", lang == "ja") { lang = "ja" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("Rápido", mode == "rapido") { mode = "rapido" }
            Choice("Caprichado", mode == "capricho") { mode = "capricho" }
        }
        Text(engine.status, fontSize = 15.sp, color = Color.DarkGray)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Escreva:", fontSize = 20.sp)
            Text(target, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Text("amostra ${done + 1} de $SAMPLES_PER_CHAR", fontSize = 16.sp, color = Color.DarkGray)
        }

        // Altura fixa: a área de escrita não pula quando o resultado aparece.
        Text(result ?: "Escreva no quadro e toque em “Reconhecer e guardar”.", fontSize = 18.sp, minLines = 3, maxLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { strokes.clear(); result = null },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text("Limpar", fontSize = 18.sp) }
            Button(
                enabled = strokes.isNotEmpty() && engine.recognizer != null,
                onClick = {
                    val rec = engine.recognizer ?: return@Button
                    val snapshot = strokes.toList()
                    val ink = Ink.builder().apply {
                        for (s in snapshot) {
                            val sb = Ink.Stroke.builder()
                            for (q in s) sb.addPoint(Ink.Point.create(q.x, q.y, q.t))
                            addStroke(sb.build())
                        }
                    }.build()
                    val ctx = RecognitionContext.builder()
                        .setPreContext("")
                        .setWritingArea(WritingArea(boxSize.width.toFloat(), boxSize.height.toFloat()))
                        .build()
                    rec.recognize(ink, ctx)
                        .addOnSuccessListener { r ->
                            val cands = r.candidates.map { it.text }
                            val rank = cands.indexOf(target)
                            result = (if (rank == 0) "✓ Acertou em 1º lugar" else if (rank > 0) "≈ Ficou em ${rank + 1}º lugar" else "✗ Não apareceu entre os candidatos") +
                                "\nCandidatos: " + cands.take(10).joinToString("  ")
                            val o = JSONObject()
                                .put("at", System.currentTimeMillis())
                                .put("lang", lang)
                                .put("target", target)
                                .put("mode", mode)
                                .put("w", boxSize.width).put("h", boxSize.height)
                                .put("strokes", JSONArray(snapshot.map { s -> JSONArray(s.map { q -> JSONArray(listOf(q.x.toDouble(), q.y.toDouble(), q.t)) }) }))
                                .put("mlkit", JSONArray(cands))
                            save(o)
                            strokes.clear()
                            done += 1
                            if (done >= SAMPLES_PER_CHAR) {
                                done = 0
                                if (custom.isBlank()) targetIdx += 1
                            }
                        }
                        .addOnFailureListener { err -> result = "Erro: ${err.message}" }
                },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text("Reconhecer e guardar", fontSize = 18.sp) }
        }

        // Área de escrita.
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .border(3.dp, Color.Black)
                .background(Color(0xFFFFFBF2))
                .onSizeChanged { boxSize = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        current.clear()
                        current.add(Pt(down.position.x, down.position.y, System.currentTimeMillis()))
                        down.consume()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            current.add(Pt(ch.position.x, ch.position.y, System.currentTimeMillis()))
                            ch.consume()
                        }
                        if (current.size > 0) strokes.add(current.toList())
                        current.clear()
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Guias: cruz pontilhada leve (como o papel quadriculado de caligrafia).
                drawLine(Color(0x22000000), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height.toFloat()), 2f)
                drawLine(Color(0x22000000), Offset(0f, size.height / 2f), Offset(size.width.toFloat(), size.height / 2f), 2f)
                val all = strokes + listOf(current.toList())
                for (s in all) {
                    if (s.isEmpty()) continue
                    val p = Path().apply {
                        moveTo(s[0].x, s[0].y)
                        for (q in s.drop(1)) lineTo(q.x, q.y)
                    }
                    drawPath(p, Color.Black, style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }

        OutlinedButton(
            onClick = { targetIdx += 1; done = 0; custom = ""; strokes.clear(); result = null },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("Pular para o próximo caractere", fontSize = 16.sp) }
        OutlinedTextField(
            value = custom,
            onValueChange = { custom = it.take(1); done = 0 },
            label = { Text("Outro caractere (opcional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Escreva como no dia a dia. As amostras ficam só neste celular, para comparar os motores depois.",
            fontSize = 14.sp,
            color = Color.DarkGray,
        )
    }
}

@Composable
private fun Choice(label: String, on: Boolean, onClick: () -> Unit) {
    if (on) Button(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text("✓ $label", fontSize = 16.sp) }
    else OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(label, fontSize = 16.sp) }
}
