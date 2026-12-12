package br.com.aguiarsensei.cosmeticos

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 👑 Orochi 八岐大蛇 (Teclado 0.0.51, cosmético do artefato "Yamata no Orochi", degrau Teclado inteiro).
 * O traço é o corpo da serpente: brasa larga por baixo que respira da cauda para a cabeça, corpo de
 * laca escura com um fio quente no meio e escamas de laca com borda de ouro (arte feita no VectorCraft,
 * res/drawable-nodpi/escama_orochi.png) em duas fileiras desencontradas. A ponta do dedo é uma brasa
 * que solta faíscas. Ao virar letra, uma onda de calor percorre o corpo (escamas em brasa e depois
 * cinza), saem serpentes de brasa e o selo 八 carimba. Aprovado na página de teste (artefato
 * "Orochi 八岐大蛇: teste"). Canvas comum, sem shader: funciona em qualquer Android.
 * Bronze, prata e ouro tingem as escamas. Ajustes do aluno em [AjustesEfeito.OROCHI].
 */
object Orochi {
    private val E = EstiloTraco.OROCHI
    private val CORPO = Color(0xFF2A0A06)
    private val LACA_SELO = Color(0xFF16100E)
    private val VERMELHO_SELO = Color(0xFFB8322A)
    val OURO_SELO = listOf(Color(0xFFA8743A), Color(0xFFD8DDE2), Color(0xFFE2B85A))

    @Volatile private var escama: ImageBitmap? = null
    @Volatile var mincho: Typeface? = null
        private set

    /** Bronze (sépia apagada), prata (cinza claro) e ouro (a arte como é). */
    private val FILTROS: List<ColorFilter?> = listOf(
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            0.393f * 0.78f, 0.769f * 0.78f, 0.189f * 0.78f, 0f, 0f,
            0.349f * 0.74f, 0.686f * 0.74f, 0.168f * 0.74f, 0f, 0f,
            0.272f * 0.70f, 0.534f * 0.70f, 0.131f * 0.70f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))),
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            0.45f, 0.885f, 0.116f, 0f, 30f,
            0.45f, 0.885f, 0.116f, 0f, 34f,
            0.45f, 0.885f, 0.116f, 0f, 40f,
            0f, 0f, 0f, 1f, 0f,
        ))),
        null,
    )

    fun preparar(ctx: Context) {
        if (escama == null) runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.escama_orochi)?.asImageBitmap()
        }.getOrNull()?.let { escama = it }
        if (mincho == null) mincho = runCatching {
            androidx.core.content.res.ResourcesCompat.getFont(ctx.applicationContext, dev.patrickgold.florisboard.R.font.mincho_teclas)
        }.getOrNull()
    }

    /**
     * Frente da onda de calor (0..1,35 ao longo do traço) a partir de [apagar] (1 → 0 em
     * [br.com.aguiarsensei.visual.Tempos.sumir]); null = traço vivo. A onda leva ~2/3 do tempo:
     * o resto é das serpentes e do selo. Puro (OrochiTest).
     */
    fun frente(apagar: Float?): Float? = if (apagar == null || apagar >= 1f) null else ((1f - apagar) * 2.07f).coerceAtMost(1.35f)

    /** 1 = escama inteira, 0 = virou cinza (a frente já passou). Puro. */
    fun viva(u: Float, fim: Float?) = if (fim == null) 1f else (1f - (fim - u) / 0.28f).coerceIn(0f, 1f)

    /** Brasa da onda de calor em volta da frente. Puro. */
    fun calor(u: Float, fim: Float?) = if (fim == null) 0f else (1f - abs(fim - u) * 5f).coerceIn(0f, 1f)

    /** Largura do corpo: 1,9× a espessura do aluno, afinando na cauda e na cabeça. Puro. */
    fun largura(base: Float, w: Float, u: Float) = base * 1.9f * w * minOf(1f, u / 0.08f, (1f - u) / 0.12f).coerceAtLeast(0.3f)

    private val trecho by lazy { Path() }
    private fun trecho(pts: List<Senbazuru.Amostra>, i: Int, j: Int): Path {
        trecho.reset()
        trecho.moveTo(pts[i].x, pts[i].y)
        for (q in i + 1..j) trecho.lineTo(pts[q].x, pts[q].y)
        return trecho
    }

    private val inteiro by lazy { Path() }
    private fun inteiro(pts: List<Senbazuru.Amostra>): Path {
        inteiro.reset()
        inteiro.moveTo(pts[0].x, pts[0].y)
        for (q in 1 until pts.size) inteiro.lineTo(pts[q].x, pts[q].y)
        return inteiro
    }

    /**
     * Um corpo. [base] = espessura do aluno em px. [escuro] = fundo escuro por baixo (a brasa soma luz).
     * [fim] = frente da onda de calor ([frente]).
     */
    fun DrawScope.corpo(
        t: List<Ponto>, base: Float, escuro: Boolean, tempo: Float, animar: Boolean,
        vivo: Boolean, fim: Float?, acab: Int, valores: Map<String, Float> = AjustesEfeito.valores.value,
    ) {
        if (t.isEmpty()) return
        val pts = Senbazuru.amostrar(t, maxOf(2f, base * 0.45f), density)
        if (pts.size < 2) {
            if (fim == null) drawCircle(CORPO, base * 0.8f, Offset(t[0].x, t[0].y))
            return
        }
        val brasa = AjustesEfeito.valor(E, "brasa", valores)
        val respira = AjustesEfeito.valor(E, "respira", valores)
        fun onda(s: Float) = if (animar) 0.5f + 0.5f * sin(tempo * 2.2f - s / (base * 5f)) else 0.5f
        // 1) brasa por baixo: um caminho só por camada, para os pedaços não se somarem em discos onde
        // se encostam (funciona sobre qualquer fundo). O pulso ao longo do corpo fica no fio quente.
        val pulso = if (animar) sin(tempo * 2.2f) else 0f
        val geral = if (fim == null) 1f else (1f - fim / 1.35f).coerceIn(0f, 1f)
        val intensBrasa = brasa * (0.55f + 0.45f * respira * pulso) * geral
        if (intensBrasa > 0.01f) {
            val caminho = inteiro(pts)
            val w = largura(base, 1f, 0.5f)
            val g = if (escuro) 96f / 255f else 80f / 255f
            drawPath(caminho, Color(1f, g, 28f / 255f, ((if (escuro) 0.16f else 0.10f) * intensBrasa).coerceIn(0f, 1f)), style = Stroke(w * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(caminho, Color(1f, g, 28f / 255f, ((if (escuro) 0.36f else 0.2f) * intensBrasa).coerceIn(0f, 1f)), style = Stroke(w * 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val passo = 6
        var i: Int
        // 2) corpo e fio quente
        i = 0
        while (i < pts.size - 1) {
            val j = minOf(pts.size - 1, i + passo)
            val p = pts[minOf(pts.size - 1, i + passo / 2)]
            val v = viva(p.u, fim)
            if (v > 0f) {
                val w = largura(base, p.w, p.u)
                drawPath(trecho(pts, i, j), CORPO.copy(alpha = v), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val h = calor(p.u, fim)
                val quente = (0.25f + 0.65f * brasa * (0.6f + 0.4f * respira * (onda(p.s) * 2f - 1f)) + h).coerceIn(0f, 1f) * v
                drawPath(trecho(pts, i, j), Color(1f, (120f + h * 90f) / 255f, 40f / 255f, quente), style = Stroke(w * 0.42f, cap = StrokeCap.Butt, join = StrokeJoin.Round))
            }
            i += passo
        }
        // 3) escamas, da cauda para a cabeça (a da frente cobre a de trás)
        val img = escama
        if (img != null) {
            val tamanho = AjustesEfeito.valor(E, "escama", valores)
            val d = base * tamanho
            val filtro = FILTROS[acab.coerceIn(0, 2)]
            val iw = img.width.toFloat(); val ih = img.height.toFloat()
            var prox = 0f
            for (p in pts) {
                if (p.s < prox) continue
                prox = p.s + d
                val v = viva(p.u, fim)
                if (v <= 0f) continue
                val w = largura(base, p.w, p.u)
                val comp = minOf(w * 1.25f, base * 1.85f * tamanho)
                val lado = w * 0.66f
                val ang = atan2(-p.nx, p.ny)
                val filas = if (w > base * 0.7f) 2 else 1
                for (f in 0 until filas) {
                    val fila = if (filas == 1) 0f else if (f == 0) -1f else 1f
                    val off = fila * w * 0.2f
                    val desl = if (fila == 1f) d * 0.5f else 0f
                    val x = p.x + p.nx * off + cos(ang) * desl
                    val y = p.y + p.ny * off + sin(ang) * desl
                    withTransform({
                        translate(x, y)
                        rotate(ang * 57.29578f, Offset.Zero)
                        scale(comp / iw, lado / ih, Offset.Zero)
                    }) {
                        drawImage(img, Offset(-iw * 0.55f, -ih / 2f), alpha = v, colorFilter = filtro)
                    }
                }
            }
        }
        // Onda de calor: as escamas ficam em brasa logo antes de virar cinza.
        if (fim != null && escuro) {
            var k = 0
            while (k < pts.size) {
                val p = pts[k]
                val h = calor(p.u, fim)
                if (h > 0.05f) drawCircle(Color(1f, 150f / 255f, 60f / 255f, h * 0.35f), largura(base, p.w, p.u) * 0.7f, Offset(p.x, p.y), blendMode = BlendMode.Plus)
                k += 3
            }
        }
        // Cabeça: brasa na ponta do dedo enquanto escreve.
        if (vivo) {
            val p = pts.last()
            val r = base * 1.3f
            drawCircle(
                Brush.radialGradient(
                    0f to Color(1f, 220f / 255f, 150f / 255f, 0.9f), 0.35f to Color(1f, 120f / 255f, 40f / 255f, 0.55f), 1f to Color(1f, 60f / 255f, 20f / 255f, 0f),
                    center = Offset(p.x, p.y), radius = r,
                ),
                r, Offset(p.x, p.y), blendMode = if (escuro) BlendMode.Plus else BlendMode.SrcOver,
            )
        }
    }

    /** Todos os traços (o último, se o dedo ainda está nele, com a brasa na cabeça). */
    fun DrawScope.corpos(
        ts: List<List<Ponto>>, base: Float, escuro: Boolean, magia: Magia?, ultimoAberto: Boolean,
    ) {
        val v = AjustesEfeito.valores.value
        val fim = frente(magia?.apagar)
        val tempo = magia?.tempo ?: 0f
        val animar = magia?.animar ?: false
        for ((i, t) in ts.withIndex()) {
            if (t.isEmpty()) continue
            corpo(t, base, escuro, tempo, animar, ultimoAberto && i == ts.lastIndex, fim, magia?.acabamento ?: 0, v)
        }
    }

    private val tinta by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER } }

    /** O selo 八: laca negra, borda vermelha e o caractere em ouro. Entra apertando (130 ms) e desbota. */
    fun DrawScope.selo(c: Offset, idadeMs: Long, durMs: Long, acab: Int, animar: Boolean) {
        if (idadeMs < 0 || idadeMs > durMs) return
        val ent = if (animar) (idadeMs / 130f).coerceIn(0f, 1f) else 1f
        val sai = ((durMs - idadeMs) / 450f).coerceIn(0f, 1f)
        val al = ent * sai
        val sc = 1f + 0.35f * (1 - ent) * (1 - ent)
        val s = 34f * density
        val ouro = OURO_SELO[acab.coerceIn(0, 2)]
        withTransform({ translate(c.x, c.y); rotate(-2.9f, Offset.Zero); scale(sc, sc, Offset.Zero) }) {
            drawRoundRect(LACA_SELO.copy(alpha = al), Offset(-s / 2, -s / 2), Size(s, s), CornerRadius(6 * density))
            drawRoundRect(VERMELHO_SELO.copy(alpha = al), Offset(-s / 2, -s / 2), Size(s, s), CornerRadius(6 * density), style = Stroke(2.5f * density))
            drawRoundRect(
                ouro.copy(alpha = al), Offset(-s / 2 + 4 * density, -s / 2 + 4 * density),
                Size(s - 8 * density, s - 8 * density), CornerRadius(3 * density), style = Stroke(1.2f * density),
            )
            tinta.typeface = mincho ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)
            tinta.textSize = s * 0.66f
            tinta.color = android.graphics.Color.argb((al * 255).toInt(), (ouro.red * 255).toInt(), (ouro.green * 255).toInt(), (ouro.blue * 255).toInt())
            drawContext.canvas.nativeCanvas.drawText("八", 0f, s * 0.23f, tinta)
        }
    }
}

/**
 * Faíscas da ponta do dedo, serpentes de brasa que saem da letra pronta e o selo 八.
 * Arrays fixos (nada alocado por quadro); velocidades em dp/s × densidade.
 */
class BrasasOrochi(private val maxFaiscas: Int = 48, private val maxSerpentes: Int = 8) {
    private val fx = FloatArray(maxFaiscas); private val fy = FloatArray(maxFaiscas)
    private val fvx = FloatArray(maxFaiscas); private val fvy = FloatArray(maxFaiscas)
    private val ft0 = LongArray(maxFaiscas); private val fvida = LongArray(maxFaiscas)
    private val fr = FloatArray(maxFaiscas); private val fouro = BooleanArray(maxFaiscas)
    private val fviva = BooleanArray(maxFaiscas)
    private var proxF = 0

    private val RASTRO = 16
    private val sx = FloatArray(maxSerpentes); private val sy = FloatArray(maxSerpentes)
    private val sang = FloatArray(maxSerpentes); private val sv = FloatArray(maxSerpentes)
    private val st0 = LongArray(maxSerpentes); private val svida = LongArray(maxSerpentes)
    private val sph = FloatArray(maxSerpentes); private val sesc = FloatArray(maxSerpentes)
    private val srx = FloatArray(maxSerpentes * RASTRO); private val sry = FloatArray(maxSerpentes * RASTRO)
    private val sn = IntArray(maxSerpentes)
    private val sviva = BooleanArray(maxSerpentes)

    private var seloX = 0f; private var seloY = 0f; private var seloT0 = 0L; private var seloDur = 0L
    private var ultimo = 0L
    private var acumulado = 0f
    private var pontaAntes: Offset? = null
    private var semente = 8080

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun vivas(): Int = fviva.count { it } + sviva.count { it }

    /**
     * O traço virou letra: [n] serpentes saem de pontos espalhados pela letra (para cima, uma para
     * cada lado) e, se [comSelo], o selo 八 aparece ao lado da letra 320 ms depois.
     */
    fun virar(tracos: List<List<Ponto>>, n: Int, densidade: Float, baseDp: Float, agora: Long, comSelo: Boolean) {
        val esc = (baseDp / 6f).coerceIn(0.7f, 2f)
        val pts = KitsuneBi.pontosAoLongo(tracos, n.coerceIn(0, maxSerpentes))
        for ((k, p) in pts.withIndex()) {
            val i = k % maxSerpentes
            sx[i] = p.x; sy[i] = p.y
            sang[i] = (-Math.PI / 2).toFloat() + (if (k % 2 == 1) 1f else -1f) * (0.3f + sorteio() * 0.6f)
            sv[i] = (70f + sorteio() * 30f) * densidade
            st0[i] = agora + k * 90L
            svida[i] = 1400L + (sorteio() * 300).toLong()
            sph[i] = sorteio() * 6f
            sesc[i] = esc * densidade
            sn[i] = 0
            sviva[i] = true
        }
        if (comSelo) {
            var mx = -1e9f; var my = -1e9f
            for (t in tracos) for (p in t) { mx = maxOf(mx, p.x); my = maxOf(my, p.y) }
            seloX = mx + 20f * densidade
            seloY = my + 6f * densidade
            seloT0 = agora + 320L; seloDur = 1600L
        }
    }

    /** Um quadro: faíscas pela velocidade da ponta do dedo ([forca] = ajuste "faiscas"), física de tudo. */
    fun passo(agora: Long, ponta: Offset?, densidade: Float, forca: Float, acab: Int) {
        val dt = if (ultimo == 0L) 0f else ((agora - ultimo) / 1000f).coerceIn(0f, 0.05f)
        ultimo = agora
        val antes = pontaAntes
        if (ponta != null && dt > 0f) {
            val v = if (antes != null) hypot(ponta.x - antes.x, ponta.y - antes.y) / densidade / dt / 60f else 0f
            acumulado += v * forca * 0.5f
            while (acumulado > 1f) {
                acumulado -= 1f
                val i = proxF; proxF = (proxF + 1) % maxFaiscas
                val a = (-Math.PI / 2).toFloat() + (sorteio() - 0.5f) * 1.6f
                val vel = (30f + sorteio() * 60f) * densidade
                fx[i] = ponta.x; fy[i] = ponta.y; fvx[i] = cos(a) * vel; fvy[i] = sin(a) * vel
                ft0[i] = agora; fvida[i] = 500L + (sorteio() * 500).toLong()
                fr[i] = (0.8f + sorteio() * 1.4f) * densidade; fouro[i] = acab == 2 && sorteio() < 0.4f
                fviva[i] = true
            }
        }
        pontaAntes = ponta
        for (i in 0 until maxFaiscas) {
            if (!fviva[i]) continue
            val e = agora - ft0[i]
            if (e > fvida[i]) { fviva[i] = false; continue }
            fvy[i] += -20f * densidade * dt; fvx[i] *= 0.98f
            fx[i] += fvx[i] * dt + sin(e * 0.02f + i) * 0.3f * densidade
            fy[i] += fvy[i] * dt
        }
        for (i in 0 until maxSerpentes) {
            if (!sviva[i]) continue
            val e = agora - st0[i]
            if (e < 0) continue
            if (e > svida[i]) { sviva[i] = false; continue }
            sang[i] += sin(e * 0.009f + sph[i]) * 0.06f
            sx[i] += cos(sang[i]) * sv[i] * dt
            sy[i] += sin(sang[i]) * sv[i] * dt
            val b = i * RASTRO
            if (sn[i] == RASTRO) {
                System.arraycopy(srx, b + 1, srx, b, RASTRO - 1); System.arraycopy(sry, b + 1, sry, b, RASTRO - 1)
                sn[i] = RASTRO - 1
            }
            srx[b + sn[i]] = sx[i]; sry[b + sn[i]] = sy[i]; sn[i]++
        }
    }

    fun desenhar(scope: DrawScope, agora: Long, escuro: Boolean, acab: Int, animar: Boolean) = with(scope) {
        val modo = if (escuro) BlendMode.Plus else BlendMode.SrcOver
        for (i in 0 until maxFaiscas) {
            if (!fviva[i]) continue
            val k = 1f - (agora - ft0[i]).toFloat() / fvida[i]
            val cor = if (fouro[i]) Color(1f, 215f / 255f, 120f / 255f, k) else Color(1f, (90f + k * 110f) / 255f, 30f / 255f, k)
            drawCircle(cor, fr[i] * (0.5f + k * 0.5f), Offset(fx[i], fy[i]), blendMode = modo)
        }
        for (i in 0 until maxSerpentes) {
            if (!sviva[i] || sn[i] < 2) continue
            val e = agora - st0[i]
            if (e < 0) continue
            val k = minOf(1f, e / 200f) * minOf(1f, (svida[i] - e) / 400f)
            val b = i * RASTRO; val n = sn[i]; val s = sesc[i]
            for (j in 1 until n) {
                val f = j.toFloat() / n
                drawLine(
                    Color(1f, (80f + f * 120f) / 255f, 30f / 255f, (k * f * if (escuro) 0.9f else 0.75f).coerceIn(0f, 1f)),
                    Offset(srx[b + j - 1], sry[b + j - 1]), Offset(srx[b + j], sry[b + j]), (1f + f * 3.2f) * s,
                    cap = StrokeCap.Round, blendMode = modo,
                )
            }
            // Cabeça: brasa clara com dois olhos escuros.
            val hx = srx[b + n - 1]; val hy = sry[b + n - 1]; val a = sang[i]
            withTransform({ translate(hx, hy); rotate(a * 57.29578f, Offset.Zero) }) {
                drawOval(Color(1f, 200f / 255f, 120f / 255f, k), Offset(-3.4f * s, -2.4f * s), Size(6.8f * s, 4.8f * s))
            }
            for (o in intArrayOf(-1, 1)) {
                drawCircle(Color(60f / 255f, 10f / 255f, 0f, k), 0.6f * s, Offset(hx + cos(a + o * 1.2f) * 1.6f * s, hy + sin(a + o * 1.2f) * 1.6f * s))
            }
        }
        if (seloDur > 0) with(Orochi) {
            selo(Offset(minOf(size.width - 28f * density, seloX), minOf(size.height - 28f * density, seloY)), agora - seloT0, seloDur, acab, animar)
        }
    }
}

/**
 * Som das brasas ao escrever (arte-teclado: sons-orochi.session no SoundCraft): ruído rosa grave com
 * estalos, em laço, cujo volume segue a velocidade do dedo. O selo soa com o espaço grave do Orochi.
 * Só toca com "Som das teclas" ligado e o ajuste "Sons do Orochi" em Ligado.
 */
object SomOrochi {
    @Volatile private var pool: SoundPool? = null
    private var id = 0
    @Volatile private var pronto = false
    private var tocando = 0
    private var volAtual = 0f

    @Synchronized
    fun preparar(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        ).build()
        p.setOnLoadCompleteListener { _, _, st -> if (st == 0) pronto = true }
        id = p.load(ctx.applicationContext, dev.patrickgold.florisboard.R.raw.orochi_brasas_loop, 1)
        pool = p
    }

    fun volumeTeclas(): Float? {
        if (!AjustesEfeito.sim(EstiloTraco.OROCHI, "som")) return null
        val prefs by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        if (!prefs.inputFeedback.audioEnabled.get()) return null
        return prefs.inputFeedback.audioVolume.get() / 100f
    }

    /** Volume alvo pela velocidade do dedo (dp por quadro de 16 ms). Puro. */
    fun alvo(dpPorQuadro: Float, volume: Float) = (minOf(0.35f, dpPorQuadro * 0.12f) * volume).coerceIn(0f, 1f)

    fun escrever(dpPorQuadro: Float) {
        val p = pool ?: return
        val vol = volumeTeclas()
        val alvo = if (vol == null) 0f else alvo(dpPorQuadro, vol)
        volAtual += (alvo - volAtual) * 0.3f
        if (volAtual < 0.005f && alvo == 0f) {
            if (tocando != 0) { p.stop(tocando); tocando = 0 }
            volAtual = 0f
            return
        }
        if (tocando == 0 && pronto) tocando = p.play(id, 0f, 0f, 1, -1, 1f)
        if (tocando != 0) p.setVolume(tocando, volAtual, volAtual)
    }

    fun parar() {
        val p = pool ?: return
        if (tocando != 0) { p.stop(tocando); tocando = 0 }
        volAtual = 0f
    }

    /** O selo carimba com o "tum" grave do espaço do Orochi. */
    fun selo() {
        val vol = volumeTeclas() ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            br.com.aguiarsensei.visual.SonsTeclado.tocarOrochi(br.com.aguiarsensei.visual.SomTecla.ESPACO, vol * 0.9f)
        }, 320L)
    }
}

/** Faíscas, serpentes, selo e som das brasas por cima do quadro. Lê o relógio só no desenho. */
@Composable
fun BrasasNoQuadro(brasas: BrasasOrochi, relogio: State<Long>, atual: List<Ponto>, acabamento: Int, escuro: Boolean, animar: Boolean) {
    DisposableEffect(Unit) { onDispose { SomOrochi.parar() } }
    Canvas(Modifier.fillMaxSize()) {
        val agora = relogio.value
        val n = atual.size
        val vel = if (n >= 2) {
            val a = atual[n - 2]; val b = atual[n - 1]
            hypot(b.x - a.x, b.y - a.y) / density / ((b.t - a.t).coerceAtLeast(1L) / 16.7f)
        } else 0f
        SomOrochi.escrever(if (n > 0 && System.currentTimeMillis() - atual[n - 1].t < 120) vel else 0f)
        val ponta = atual.lastOrNull()?.let { Offset(it.x, it.y) }
        brasas.passo(agora, ponta, density, AjustesEfeito.valor(EstiloTraco.OROCHI, "faiscas"), acabamento)
        brasas.desenhar(this, agora, escuro, acabamento, animar)
    }
}
