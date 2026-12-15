package br.com.aguiarsensei.escrita

/*
 * Aguiar Sensei — reconhecimento de escrita à mão (chinês e japonês).
 *
 * Motor atual: ML Kit Digital Ink (Google, roda no aparelho; a internet só baixa
 * o modelo uma vez, ~20 MB por língua). Os traços NÃO saem do celular.
 *
 * Por cima do ML Kit aplicamos o nosso desempate (ver [reordenar]), medido no
 * laboratório com as amostras do professor (teclado-dados/, 2026-12-10).
 */

import android.content.Context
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class Ponto(val x: Float, val y: Float, val t: Long)

enum class Lingua(val tag: String, val rotulo: String, val arquivo: String) {
    ZH("zh-Hani-CN", "中文", "aguiarsensei/caracteres-zh.txt"),
    JA("ja", "日本語", "aguiarsensei/caracteres-ja.txt"),
}

sealed interface EstadoModelo {
    data object Baixando : EstadoModelo
    data object Pronto : EstadoModelo
    data class Falhou(val motivo: String) : EstadoModelo
}

object Reconhecedor {
    private val motores = mutableMapOf<Lingua, DigitalInkRecognizer>()
    private val curso = mutableMapOf<Lingua, Set<String>>()
    private var radicais: Set<String>? = null
    private val _estado = MutableStateFlow<Map<Lingua, EstadoModelo>>(emptyMap())
    val estado: StateFlow<Map<Lingua, EstadoModelo>> = _estado

    /** Baixa (uma vez) e abre o modelo da língua. Pode ser chamado várias vezes. */
    @Synchronized
    fun preparar(context: Context, lingua: Lingua) {
        if (curso[lingua] == null) curso[lingua] = lerLista(context, lingua.arquivo)
        if (radicais == null) radicais = lerLista(context, "aguiarsensei/radicais.txt")
        val atual = _estado.value[lingua]
        if (atual == EstadoModelo.Pronto || atual == EstadoModelo.Baixando) return
        val id = runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(lingua.tag) }.getOrNull()
        if (id == null) {
            mudar(lingua, EstadoModelo.Falhou("modelo indisponível"))
            return
        }
        val modelo = DigitalInkRecognitionModel.builder(id).build()
        mudar(lingua, EstadoModelo.Baixando)
        RemoteModelManager.getInstance().download(modelo, DownloadConditions.Builder().build())
            .addOnSuccessListener {
                synchronized(this) {
                    motores[lingua] = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(modelo).build())
                }
                mudar(lingua, EstadoModelo.Pronto)
            }
            .addOnFailureListener { e -> mudar(lingua, EstadoModelo.Falhou(e.message ?: "sem internet?")) }
    }

    private fun lerLista(context: Context, arquivo: String): Set<String> = runCatching {
        context.assets.open(arquivo).bufferedReader().use { r ->
            r.readText().trim().codePoints().toArray().map { String(Character.toChars(it)) }.toSet()
        }
    }.getOrDefault(emptySet())

    private fun mudar(lingua: Lingua, e: EstadoModelo) {
        _estado.value = _estado.value + (lingua to e)
    }

    /** Reconhece os traços e devolve os candidatos já reordenados (melhor primeiro). */
    /** [preContexto] = até 20 caracteres antes do cursor: o ML Kit usa para preferir o que forma palavra (só no aparelho). */
    suspend fun reconhecer(lingua: Lingua, tracos: List<List<Ponto>>, largura: Float, altura: Float, preContexto: String = ""): List<String> {
        val motor = synchronized(this) { motores[lingua] } ?: return emptyList()
        if (tracos.isEmpty()) return emptyList()
        val ink = Ink.builder().apply {
            for (t in tracos) {
                val b = Ink.Stroke.builder()
                for (p in t) b.addPoint(Ink.Point.create(p.x, p.y, p.t))
                addStroke(b.build())
            }
        }.build()
        val ctx = RecognitionContext.builder().setPreContext(preContexto.takeLast(20)).setWritingArea(WritingArea(largura, altura)).build()
        val brutos = suspendCancellableCoroutine { cont ->
            motor.recognize(ink, ctx)
                .addOnSuccessListener { r -> cont.resume(r.candidates.map { it.text }) }
                .addOnFailureListener { cont.resume(emptyList()) }
        }
        val c = curso[lingua].orEmpty()
        return reordenar(brutos, c, c + radicais.orEmpty())
    }

    /**
     * Nosso desempate sobre a lista do ML Kit. Regras (a favor do aluno):
     *  1. Tira letras bopomofo/zhuyin (ㄠ, ㄙ…): o curso não usa, e o Google confunde
     *     幺 com ㄠ e 厶 com ㄙ.
     *  2. Se o 1º palpite é RARO (fora do curso e não é radical) e um dos 3 primeiros
     *     está no curso, este sobe para o 1º lugar (ex.: 佷 → 很). Radicais como 幺 e 厶
     *     contam como conhecidos: o aluno escreve essas peças de propósito.
     *     Medido nas 112 amostras do professor: Google sozinho 103 em 1º, com isto 110.
     * O modo automático do painel escreve o 1º desta lista; os outros ficam em "Trocar:".
     */
    fun reordenar(brutos: List<String>, curso: Set<String>, conhecidos: Set<String>): List<String> {
        val limpos = brutos.map { it.trim() }.filter { it.isNotEmpty() && !temBopomofo(it) }.distinct()
        if (limpos.isEmpty() || curso.isEmpty()) return limpos
        val primeiro = limpos.first()
        if (estaNoCurso(primeiro, conhecidos)) return limpos
        val idx = limpos.take(3).indexOfFirst { temHan(it) && estaNoCurso(it, curso) }
        if (idx <= 0) return limpos
        return listOf(limpos[idx]) + limpos.filterIndexed { i, _ -> i != idx }
    }

    /** É uma letra que o aluno escreve sozinha (kana ou ideograma do curso)? Pedaços como 亻 e 讠 não são. */
    fun letraInteira(lingua: Lingua, s: String): Boolean = curso[lingua].isNullOrEmpty() || estaNoCurso(s, curso[lingua].orEmpty())

    /** Só um pedaço de letra (亻, 讠, 彳…: radical que não é letra do curso)? O automático espera mais. */
    fun soPedaco(lingua: Lingua, s: String): Boolean = radicais?.contains(s) == true && !letraInteira(lingua, s)

    private fun temHan(s: String) = s.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }

    private fun temBopomofo(s: String) = s.codePoints().anyMatch { it in 0x3100..0x312F || it in 0x31A0..0x31BF }

    /** Kana e sinais contam como "do curso"; ideogramas precisam estar na lista. */
    private fun estaNoCurso(s: String, curso: Set<String>): Boolean = s.codePoints().allMatch { cp ->
        val c = String(Character.toChars(cp))
        Character.UnicodeScript.of(cp) != Character.UnicodeScript.HAN || c in curso
    }
}
