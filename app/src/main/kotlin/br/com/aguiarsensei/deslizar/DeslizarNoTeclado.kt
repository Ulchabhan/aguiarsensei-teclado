package br.com.aguiarsensei.deslizar

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import br.com.aguiarsensei.entrada.Entrada
import br.com.aguiarsensei.entrada.Modo
import br.com.aguiarsensei.palavras.Palavras
import dev.patrickgold.florisboard.FlorisApplication
import dev.patrickgold.florisboard.ime.keyboard3.touch.InputShiftState
import dev.patrickgold.florisboard.ime.keyboard3.touch.TouchKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.k3lp.lib.text.K3String
import org.k3lp.lib.text.asK3String

/**
 * Liga o motor [Deslizar] ao teclado de letras (ImeKeyboardBox + trackPointerInput):
 * - só no modo PT e com "deslizar" ligado (glide__enabled, padrão sim);
 * - o gesto começa numa LETRA e só vira deslizar quando o dedo anda mais que ~0,7 tecla
 *   (antes disso é toque normal; a tecla só sai ao soltar, então nada é digitado à toa);
 * - escreve a melhor palavra (com espaço antes, se precisa) e guarda as outras: a faixa de
 *   sugestões mostra-as enquanto a palavra está logo antes do cursor (tocar troca).
 */
object DeslizarNoTeclado {
    /** Rastro do dedo (px no teclado), desenhado por ImeKeyboardBox. */
    val rastro = mutableStateListOf<Offset>()

    /** Rastro que acabou de ser solto e está sumindo (0.0.34); [vezSumindo] dispara a animação. */
    val rastroSumindo = mutableStateListOf<Offset>()
    val vezSumindo = androidx.compose.runtime.mutableIntStateOf(0)

    /** Passa o rastro atual para o que some aos poucos (chamado ao soltar o dedo). */
    fun soltarRastro() {
        rastroSumindo.clear(); rastroSumindo.addAll(rastro)
        rastro.clear()
        vezSumindo.intValue++
    }

    /** Última palavra deslizada e as alternativas (para a faixa de sugestões). */
    @Volatile var ultimo: Pair<String, List<String>>? = null
        private set

    /**
     * O que o último deslize escreveu (com o espaço que ele pôs antes), enquanto nada mais foi
     * digitado (0.0.50): o ⌫ logo em seguida apaga a palavra inteira, não letra por letra.
     * Só vale para a palavra deslizada; digitada tecla a tecla, o ⌫ continua normal.
     */
    @Volatile var recemDeslizada: String? = null

    /** ⌫ logo depois de deslizar: quantos caracteres apagar (a palavra e o espaço posto antes), ou null. */
    fun apagarDeUmaVez(antes: CharSequence, selecionado: CharSequence): Int? {
        val r = recemDeslizada ?: return null
        recemDeslizada = null
        if (selecionado.isNotEmpty() || !antes.endsWith(r)) return null
        return r.codePointCount(0, r.length)
    }

    @Volatile private var motor: Deslizar? = null
    @Volatile private var assinatura: String? = null
    @Volatile var larguraTeclaPx: Float = 0f
        private set
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun ligado(): Boolean =
        Entrada.modo.value == Modo.PT && br.com.aguiarsensei.escrita.PrefsEscrita.deslizar.value

    /** A tecla é a barra de espaço? (0.1.15: deslizar nela move o cursor.) */
    fun ehEspaco(key: TouchKey?): Boolean = (key?.attrs?.output as? K3String)?.toText() == " "

    /** Deslizar na barra de espaço move o cursor? Segue o ajuste de gestos do FlorisBoard (padrão: sim). */
    fun cursorNaBarra(): Boolean {
        val floris by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        return floris.gestures.spaceBarSwipeLeft.get() ==
            dev.patrickgold.florisboard.ime.text.gestures.SwipeAction.MOVE_CURSOR_LEFT
    }

    /** Letra a–z que a tecla escreve (minúscula), ou null. */
    fun letra(key: TouchKey?): Char? {
        val out = key?.attrs?.output as? K3String ?: return null
        val t = out.toText()
        if (t.length != 1) return null
        val c = t[0].lowercaseChar()
        return if (c in 'a'..'z') c else null
    }

    /** Monta (fora da tela) o motor para as teclas atuais; só refaz se o teclado mudou. */
    fun preparar(ctx: Context, teclas: List<TouchKey>, tamanho: IntSize) {
        if (tamanho.width == 0 || tamanho.height == 0) return
        val centros = HashMap<Char, Pair<Float, Float>>()
        var somaLarg = 0f
        for (k in teclas) {
            val c = letra(k) ?: continue
            centros[c] = (k.bounds.center.x * tamanho.width) to (k.bounds.center.y * tamanho.height)
            somaLarg += k.bounds.width * tamanho.width
        }
        if (centros.size < 20) return // não é um teclado de letras
        val larg = somaLarg / centros.size
        val ass = centros.entries.sortedBy { it.key }.joinToString { "${it.key}${it.value.first.toInt()},${it.value.second.toInt()}" }
        if (ass == assinatura) return
        assinatura = ass
        larguraTeclaPx = larg
        val app = ctx.applicationContext
        br.com.aguiarsensei.escrita.PrefsEscrita.carregar(app)
        escopo.launch {
            Palavras.preparar(app)
            val m = Deslizar(centros, larg, Palavras.paraDeslizar())
            if (assinatura == ass) motor = m
        }
    }

    /** O dedo soltou: escolhe a palavra e escreve. */
    fun terminar(pontos: List<Offset>, shift: InputShiftState) {
        val m = motor ?: return
        val gesto = pontos.map { it.x to it.y }
        escopo.launch {
            // 0.1.3: pega 8 pelo gesto e reordena pelo contexto (palavra anterior + jeito do aluno).
            val antesDoGesto = withContext(Dispatchers.Main) {
                runCatching { FlorisApplication.getHack().imeController.snapshotState().content.surroundingText.textBefore.toString() }.getOrDefault("")
            }
            val achadas = m.sugerirComNota(gesto, 8)
                .map { (w, nota) -> w to nota + Palavras.notaContexto(antesDoGesto, w) }
                .sortedByDescending { it.second }.map { it.first }.take(5)
            if (achadas.isEmpty()) return@launch
            val maiusc: (String) -> String = when (shift) {
                InputShiftState.UNSHIFTED -> { s -> s }
                InputShiftState.CAPS_LOCK -> { s -> s.uppercase() }
                else -> { s -> s.replaceFirstChar { it.uppercaseChar() } }
            }
            val lista = achadas.map(maiusc)
            withContext(Dispatchers.Main) {
                val ime = runCatching { FlorisApplication.getHack().imeController }.getOrNull() ?: return@withContext
                ime.updateState {
                    val antes = state.content.surroundingText.textBefore
                    val espaco = antes.isNotEmpty() && (antes.last().isLetterOrDigit() || antes.last() in ".,!?;:")
                    ultimo = lista[0] to lista.drop(1)
                    val escrito = (if (espaco) " " else "") + lista[0]
                    // 0.1.3: aprende a palavra deslizada (só no celular), com a anterior como par.
                    if (podeAprender()) Palavras.aprender(antes.toString() + (if (espaco) " " else ""), lista[0])
                    emitText(escrito.asK3String())
                    recemDeslizada = escrito
                }
            }
        }
    }

    /** Alternativas para a faixa, se a palavra antes do cursor é a última deslizada. */
    fun alternativas(palavraAtual: String): List<String>? {
        val u = ultimo ?: return null
        if (palavraAtual != u.first) { ultimo = null; return null }
        return u.second.take(3)
    }
}
