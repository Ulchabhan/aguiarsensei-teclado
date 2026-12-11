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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import br.com.aguiarsensei.escrita.EstiloTraco
import br.com.aguiarsensei.escrita.Ponto
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 🔮 Senbazuru 千羽鶴 (Teclado 0.0.47, cosmético do artefato "Senbazuru, os mil tsurus").
 * O traço é uma tira de papel washi dobrada em sanfona: faces claras e sombreadas alternam nos
 * vincos, a luz desliza devagar pelas dobras e a ponta se desdobra sob o dedo. Uma borda fina e
 * uma sombra curta dão leitura em qualquer fundo. Ao virar letra, a tira vira tsurus de origami
 * que batem asas e voam, e o selo 千 carimba a letra. Som de papel ao escrever.
 * Aprovado na página de teste (artefato "Senbazuru 千羽鶴: teste do traço"). Canvas comum,
 * sem shader: funciona em qualquer Android. Os ajustes do aluno estão em [AjustesEfeito.SENBAZURU].
 */
object Senbazuru {
    private val E = EstiloTraco.SENBAZURU
    /** Papéis chiyogami: legíveis no washi claro e no sumi escuro. */
    val CORES = listOf(Color(0xFFC8413B), Color(0xFF2E5A8F), Color(0xFF4F7F52), Color(0xFF7A5A9E), Color(0xFFD9822B))
    private val SELO = Color(0xFFB8322A)
    private val OURO = Color(0xFFE8BE5A)

    fun corDoTraco(i: Int, cores: Int): Color = when (cores) {
        1 -> CORES[0]
        2 -> CORES[1]
        else -> CORES[i.mod(CORES.size)]
    }

    /** k < 1 escurece, k > 1 clareia em direção ao branco. Puro. */
    fun tom(c: Color, k: Float): Color = if (k >= 1f) {
        val f = (k - 1f).coerceIn(0f, 1f)
        Color(c.red + (1 - c.red) * f, c.green + (1 - c.green) * f, c.blue + (1 - c.blue) * f, c.alpha)
    } else {
        val f = k.coerceIn(0f, 1f)
        Color(c.red * f, c.green * f, c.blue * f, c.alpha)
    }

    @Volatile private var washi: ImageBitmap? = null
    private var pincelWashi: ShaderBrush? = null

    fun preparar(ctx: Context) {
        if (washi != null) return
        runCatching {
            BitmapFactory.decodeResource(ctx.resources, dev.patrickgold.florisboard.R.drawable.washi_senbazuru)?.asImageBitmap()
        }.getOrNull()?.let { washi = it; pincelWashi = ShaderBrush(ImageShader(it, TileMode.Repeated, TileMode.Repeated)) }
    }

    /** Um ponto do traço reamostrado: posição, distância percorrida, largura relativa, hora, fração e normal. */
    class Amostra(val x: Float, val y: Float, val s: Float, val w: Float, val t: Long, val u: Float) {
        var nx = 0f; var ny = 0f
    }

    /**
     * Reamostra o traço a cada [passo] px (devagar engrossa, rápido afina) e calcula as normais.
     * Puro (SenbazuruTest).
     */
    fun amostrar(t: List<Ponto>, passo: Float, densidade: Float): List<Amostra> {
        if (t.size < 2 || passo <= 0f) return emptyList()
        var total = 0f
        for (i in 1 until t.size) total += hypot(t[i].x - t[i - 1].x, t[i].y - t[i - 1].y)
        val out = ArrayList<Amostra>((total / passo).toInt() + 2)
        var s = 0f; var prox = 0f; var w = 1f
        for (i in 1 until t.size) {
            val a = t[i - 1]; val b = t[i]
            val seg = hypot(b.x - a.x, b.y - a.y)
            if (seg < 1e-3f) continue
            val v = seg / densidade / (b.t - a.t).coerceAtLeast(1L)
            w += ((1.15f - v * 0.25f).coerceIn(0.7f, 1.15f) - w) * 0.3f
            while (prox <= s + seg) {
                val f = (prox - s) / seg
                out += Amostra(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, prox, w, a.t + ((b.t - a.t) * f).toLong(), prox / total.coerceAtLeast(1f))
                prox += passo
            }
            s += seg
        }
        val l = t.last()
        out += Amostra(l.x, l.y, total, w, l.t, 1f)
        for (i in out.indices) {
            val a = out[maxOf(0, i - 1)]; val b = out[minOf(out.size - 1, i + 1)]
            val nx = -(b.y - a.y); val ny = b.x - a.x
            val n = hypot(nx, ny).takeIf { it > 0f } ?: 1f
            out[i].nx = nx / n; out[i].ny = ny / n
        }
        return out
    }

    /** Comprimento de cada dobra, em px (nunca menor que 7 dp). */
    fun dobraPx(base: Float, dobra: Float, densidade: Float) = maxOf(7f * densidade, base * dobra * 1.6f)

    private val face by lazy { Path() }

    /**
     * Desenha uma tira de papel. [base] = espessura do aluno em px. [abrir] = é o traço que o dedo
     * está fazendo (a ponta se desdobra). [tempo] em segundos (a luz desliza nas dobras).
     */
    fun DrawScope.tira(
        t: List<Ponto>, cor: Color, alfa: Float, agora: Long, tempo: Float, abrir: Boolean,
        base: Float, acab: Int, escuro: Boolean, animar: Boolean, valores: Map<String, Float> = AjustesEfeito.valores.value,
    ) {
        if (alfa <= 0.01f || t.isEmpty()) return
        val papel = AjustesEfeito.valor(E, "papel", valores)
        val larg = base * papel
        if (t.size == 1) { drawCircle(cor.copy(alpha = alfa), larg / 2, Offset(t[0].x, t[0].y)); return }
        val L = dobraPx(base, AjustesEfeito.valor(E, "dobra", valores), density)
        val pts = amostrar(t, L / 4f, density)
        if (pts.size < 2) return
        val esq = FloatArray(pts.size * 2); val dir = FloatArray(pts.size * 2)
        for ((i, p) in pts.withIndex()) {
            val afina = minOf(1f, p.u / 0.06f, (1f - p.u) / 0.1f).coerceAtLeast(0.35f)
            val fr = (p.s / L) % 1f
            val vinco = abs(fr - 0.5f) * 2f
            var w = larg * p.w * afina * (1f - 0.08f * vinco)
            if (abrir && animar) w *= ((agora - p.t) / 140f).coerceIn(0.15f, 1f)
            esq[i * 2] = p.x + p.nx * w / 2; esq[i * 2 + 1] = p.y + p.ny * w / 2
            dir[i * 2] = p.x - p.nx * w / 2; dir[i * 2 + 1] = p.y - p.ny * w / 2
        }
        val contorno = Path().apply {
            moveTo(esq[0], esq[1])
            for (i in 1 until pts.size) lineTo(esq[i * 2], esq[i * 2 + 1])
            for (i in pts.size - 1 downTo 0) lineTo(dir[i * 2], dir[i * 2 + 1])
            close()
        }
        // Sombra curta por baixo (duas cópias deslocadas, sem desfoque).
        val sombra = if (escuro) Color.Black.copy(alpha = 0.45f * alfa) else Color(0xFF3C2814).copy(alpha = 0.16f * alfa)
        translate(1.2f * density, 2f * density) { drawPath(contorno, sombra) }
        translate(2f * density, 3.2f * density) { drawPath(contorno, sombra) }
        // Faces da sanfona.
        val k = AjustesEfeito.valor(E, "sombra", valores)
        val mov = if (animar) AjustesEfeito.valor(E, "luz", valores) else 0f
        for (i in 1 until pts.size) {
            val sm = (pts[i - 1].s + pts[i].s) / 2f
            val fi = floor(sm / L).toInt()
            val fr = (sm / L) % 1f
            val par = if (fi % 2 == 0) 1f else -1f
            val luz = sin(tempo * 1.4f - fi * 0.55f) * 0.07f * mov
            val c = tom(cor, 1f + (par * 0.15f + (fr - 0.5f) * par * 0.26f) * k + luz).copy(alpha = alfa)
            face.reset()
            face.moveTo(esq[i * 2 - 2], esq[i * 2 - 1]); face.lineTo(esq[i * 2], esq[i * 2 + 1])
            face.lineTo(dir[i * 2], dir[i * 2 + 1]); face.lineTo(dir[i * 2 - 2], dir[i * 2 - 1]); face.close()
            drawPath(face, c)
            drawPath(face, c, style = Stroke(0.8f, join = StrokeJoin.Round)) // fecha as frestas
        }
        // Vincos.
        val vincoCor = Color(0xFF140C08).copy(alpha = (0.28f * minOf(1.5f, k) * alfa))
        val vincoW = maxOf(0.8f, base * 0.12f)
        for (i in 1 until pts.size) {
            if (floor(pts[i].s / L) != floor(pts[i - 1].s / L)) {
                drawLine(vincoCor, Offset(esq[i * 2], esq[i * 2 + 1]), Offset(dir[i * 2], dir[i * 2 + 1]), vincoW)
            }
        }
        // Fibras do washi.
        val fibras = AjustesEfeito.valor(E, "fibras", valores)
        val pincel = pincelWashi
        if (pincel != null && fibras > 0f) {
            clipPath(contorno) { drawRect(pincel, alpha = (alfa * fibras * 2f).coerceIn(0f, 1f), blendMode = BlendMode.Multiply) }
        }
        // Prata: mica que cintila. Ouro: lascas de folha de ouro.
        if (acab > 0) {
            var i = 2
            while (i < pts.size) {
                val p = pts[i]
                val h = abs(sin(i * 12.9898f + t.size * 0.37f) * 43758.5f) % 1f
                if (h >= (if (acab == 2) 0.55f else 0.45f)) {
                    val lado = (h - 0.5f) * larg * 0.6f
                    val x = p.x + p.nx * lado; val y = p.y + p.ny * lado
                    if (acab == 2) {
                        val r = base * 0.32f * (0.6f + h * 0.6f)
                        face.reset()
                        face.moveTo(x - r, y - r * 0.4f); face.lineTo(x + r * 0.7f, y - r * 0.8f)
                        face.lineTo(x + r, y + r * 0.5f); face.lineTo(x - r * 0.4f, y + r * 0.7f); face.close()
                        drawPath(face, OURO.copy(alpha = 0.9f * alfa))
                    } else {
                        val tw = if (mov > 0f) 0.4f + 0.6f * maxOf(0f, sin(tempo * 3f + i)) else 0.7f
                        drawCircle(Color.White.copy(alpha = tw * alfa), base * 0.16f, Offset(x, y))
                    }
                }
                i += 3
            }
        }
        // Borda (leitura no papel claro).
        drawPath(
            contorno,
            if (escuro) Color(0xFFFFF8EB).copy(alpha = 0.35f * alfa) else Color(0xFF241A12).copy(alpha = 0.55f * alfa),
            style = Stroke(1f * density, join = StrokeJoin.Round),
        )
    }

    /** Todos os traços, cada um na sua cor de papel. */
    fun DrawScope.tiras(
        ts: List<List<Ponto>>, base: Float, alfa: Float, agora: Long, tempo: Float, ultimoAberto: Boolean,
        acab: Int, escuro: Boolean, animar: Boolean,
    ) {
        val v = AjustesEfeito.valores.value
        val cores = AjustesEfeito.valor(E, "cores", v).toInt()
        for ((i, t) in ts.withIndex()) {
            if (t.isEmpty()) continue
            tira(t, corDoTraco(i, cores), alfa, agora, tempo, ultimoAberto && i == ts.lastIndex, base, acab, escuro, animar, v)
        }
    }

    // ===== Tsuru de origami (em unidades do tamanho, virado para a direita) =====
    private val tri by lazy { Path() }
    private fun DrawScope.triangulo(cor: Color, borda: Color, vararg p: Float) {
        tri.reset(); tri.moveTo(p[0], p[1]); tri.lineTo(p[2], p[3]); tri.lineTo(p[4], p[5]); tri.close()
        drawPath(tri, cor)
        drawPath(tri, borda, style = Stroke(0.025f))
    }

    fun DrawScope.tsuru(c: Offset, s: Float, asa: Float, cor: Color, al: Float, ang: Float, vira: Boolean) {
        if (al <= 0.01f) return
        val borda = Color(0xFF1E140E).copy(alpha = 0.55f * al)
        withTransform({
            translate(c.x, c.y)
            rotate(ang * 57.2958f, Offset.Zero)
            scale(if (vira) -s else s, s, Offset.Zero)
        }) {
            triangulo(tom(cor, 0.75f).copy(alpha = al), borda, 0.02f, -0.02f, 0.2f, -0.02f, 0.1f, -0.62f * asa * 0.8f) // asa de trás
            triangulo(tom(cor, 0.85f).copy(alpha = al), borda, -0.22f, 0f, 0.32f, 0f, 0f, 0.16f) // corpo
            triangulo(tom(cor, 1.05f).copy(alpha = al), borda, 0.2f, -0.01f, 0.3f, 0.03f, 0.58f, -0.4f) // pescoço
            triangulo(tom(cor, 0.9f).copy(alpha = al), borda, 0.58f, -0.4f, 0.66f, -0.37f, 0.54f, -0.34f) // cabeça
            triangulo(tom(cor, 1.0f).copy(alpha = al), borda, -0.18f, -0.01f, -0.3f, 0.03f, -0.6f, -0.34f) // cauda
            triangulo(tom(cor, 1.18f).copy(alpha = al), borda, -0.14f, 0f, 0.18f, 0f, 0.03f, -0.72f * asa) // asa da frente
        }
    }

    private val tinta by lazy { Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        color = android.graphics.Color.rgb(255, 246, 238)
    } }

    /** O selo 千: entra apertando (130 ms), fica e desbota nos últimos 450 ms. */
    fun DrawScope.selo(c: Offset, idadeMs: Long, durMs: Long) {
        if (idadeMs < 0 || idadeMs > durMs) return
        val ent = (idadeMs / 130f).coerceIn(0f, 1f)
        val sai = ((durMs - idadeMs) / 450f).coerceIn(0f, 1f)
        val al = ent * sai * 0.92f
        val sc = 1f + 0.35f * (1 - ent) * (1 - ent)
        val s = 34f * density
        withTransform({ translate(c.x, c.y); rotate(-3.4f, Offset.Zero); scale(sc, sc, Offset.Zero) }) {
            drawRoundRect(SELO.copy(alpha = al), Offset(-s / 2, -s / 2), Size(s, s), CornerRadius(5 * density))
            drawRoundRect(
                Color(0xFFFFF0E6).copy(alpha = 0.85f * al), Offset(-s / 2 + 3 * density, -s / 2 + 3 * density),
                Size(s - 6 * density, s - 6 * density), CornerRadius(3 * density), style = Stroke(1.5f * density),
            )
            tinta.textSize = s * 0.68f
            tinta.alpha = (al * 255).toInt()
            drawContext.canvas.nativeCanvas.drawText("千", 0f, s * 0.24f, tinta)
        }
    }
}

/** Tsurus que nascem da letra e o selo. Arrays fixos; velocidades em dp/s × densidade. */
class Tsurus(val capacidade: Int = 16) {
    private val x = FloatArray(capacidade)
    private val y = FloatArray(capacidade)
    private val vx = FloatArray(capacidade)
    private val vy = FloatArray(capacidade)
    private val t0 = LongArray(capacidade)
    private val vida = LongArray(capacidade)
    private val tam = FloatArray(capacidade)
    private val fase = FloatArray(capacidade)
    private val cor = IntArray(capacidade)
    private val vivo = BooleanArray(capacidade)
    private var proxima = 0
    private var ultimo = 0L
    private var semente = 4242
    private var seloX = 0f; private var seloY = 0f; private var seloT0 = 0L; private var seloDur = 0L

    private fun sorteio(): Float {
        semente = semente * 1103515245 + 12345
        return ((semente ushr 8) and 0xFFFF) / 65535f
    }

    fun vivos(): Int = vivo.count { it }
    fun temSelo(agora: Long) = seloDur > 0 && agora - seloT0 <= seloDur

    /**
     * O traço virou letra: [n] tsurus de pontos espalhados pela letra (cada um na cor do traço de
     * onde saiu) e, se [comSelo], o selo 千 ao lado da letra (dentro do quadro, ao desenhar).
     */
    fun virar(tracos: List<List<Ponto>>, n: Int, cores: Int, densidade: Float, baseDp: Float, agora: Long, comSelo: Boolean) {
        val esc = (baseDp / 6f).coerceIn(0.7f, 2.2f)
        // Ponto de cada tsuru ao longo de todos os traços, lembrando de qual traço veio (a cor).
        val total = tracos.sumOf { t -> (1 until t.size).sumOf { hypot(t[it].x - t[it - 1].x, t[it].y - t[it - 1].y).toDouble() } }.toFloat()
        val pts = KitsuneBi.pontosAoLongo(tracos, n)
        for ((k, p) in pts.withIndex()) {
            val i = proxima; proxima = (proxima + 1) % capacidade
            var alvo = (k + 0.5f) / n * total
            var qual = 0
            for ((ti, t) in tracos.withIndex()) {
                val l = (1 until t.size).sumOf { hypot(t[it].x - t[it - 1].x, t[it].y - t[it - 1].y).toDouble() }.toFloat()
                if (alvo > l) { alvo -= l; continue }
                qual = ti; break
            }
            x[i] = p.x; y[i] = p.y
            vx[i] = (if (sorteio() < 0.5f) -1f else 1f) * (25f + sorteio() * 25f) * densidade
            vy[i] = -(40f + sorteio() * 30f) * densidade
            t0[i] = agora + k * 70L
            vida[i] = 1300L + (sorteio() * 300).toLong()
            tam[i] = (32f + sorteio() * 10f) * esc * densidade
            fase[i] = sorteio() * 6.28f
            cor[i] = qual
            vivo[i] = true
        }
        corModo = cores
        if (comSelo) {
            var mx = -1e9f; var my = -1e9f
            for (t in tracos) for (p in t) { mx = maxOf(mx, p.x); my = maxOf(my, p.y) }
            seloX = mx + 18f * densidade
            seloY = my + 6f * densidade
            seloT0 = agora + 260L; seloDur = 1500L
        }
    }

    private var corModo = 0

    fun passo(agora: Long, densidade: Float) {
        val dt = if (ultimo == 0L) 0f else ((agora - ultimo) / 1000f).coerceIn(0f, 0.05f)
        ultimo = agora
        for (i in 0 until capacidade) {
            if (!vivo[i]) continue
            val e = agora - t0[i]
            if (e < 0) continue
            if (e > vida[i]) { vivo[i] = false; continue }
            x[i] += vx[i] * dt + sin(e / 1000f * 3f + fase[i]) * 12f * densidade * dt
            y[i] += vy[i] * dt
            vy[i] -= 8f * densidade * dt
        }
    }

    fun desenhar(scope: DrawScope, agora: Long) = with(scope) {
        with(Senbazuru) {
            for (i in 0 until capacidade) {
                if (!vivo[i]) continue
                val e = agora - t0[i]
                if (e < 0) continue
                val nasce = (e / 220f).coerceIn(0f, 1f)
                val f = 1f - e.toFloat() / vida[i]
                val asa = sin(e / 1000f * 18f + fase[i])
                tsuru(
                    Offset(x[i], y[i]), tam[i] * (0.35f + 0.65f * nasce), asa, corDoTraco(cor[i], corModo),
                    nasce * minOf(1f, f * 3f), if (vx[i] < 0) 0.15f else -0.15f, vx[i] < 0,
                )
            }
            if (seloDur > 0) selo(Offset(minOf(size.width - 28f * density, seloX), minOf(size.height - 28f * density, seloY)), agora - seloT0, seloDur)
        }
    }
}

/**
 * Som do papel (arte-teclado/sons/sons-senbazuru.session no SoundCraft): ruído rosa filtrado em
 * laço, cujo volume segue a velocidade do dedo. As dobras e o carimbo reusam os sons das teclas.
 * Só toca com "Som das teclas" ligado e o ajuste "Som de papel" em Ligado.
 */
object SomSenbazuru {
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
        id = p.load(ctx.applicationContext, dev.patrickgold.florisboard.R.raw.senbazuru_papel, 1)
        pool = p
    }

    private fun volumeTeclas(): Float? {
        if (!AjustesEfeito.sim(EstiloTraco.SENBAZURU, "som")) return null
        val prefs by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        if (!prefs.inputFeedback.audioEnabled.get()) return null
        return prefs.inputFeedback.audioVolume.get() / 100f
    }

    /** Volume alvo pela velocidade do dedo (dp por quadro de 16 ms). Puro. */
    fun alvo(dpPorQuadro: Float, volume: Float) = (minOf(1f, dpPorQuadro * 0.36f) * volume * 0.5f).coerceIn(0f, 1f)

    /** Chamado a cada quadro: [dpPorQuadro] = 0 quando o dedo saiu. */
    fun escrever(dpPorQuadro: Float) {
        val p = pool ?: return
        val vol = volumeTeclas()
        val alvo = if (vol == null) 0f else alvo(dpPorQuadro, vol)
        volAtual += (alvo - volAtual) * 0.35f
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

    /** Dobras (três estalos de papel) e, depois, o carimbo do selo. */
    fun dobrar(comSelo: Boolean) {
        val vol = volumeTeclas() ?: return
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        for (i in 0 until 3) h.postDelayed({ br.com.aguiarsensei.visual.SonsTeclado.tocar(br.com.aguiarsensei.visual.SomTecla.LETRA, vol * 0.8f) }, i * 60L)
        if (comSelo) h.postDelayed({ br.com.aguiarsensei.visual.SonsTeclado.tocar(br.com.aguiarsensei.visual.SomTecla.CARIMBO, vol) }, 260L)
    }
}

/** Tsurus, selo e som do papel por cima do quadro. Lê o relógio só no desenho. */
@Composable
fun TsurusNoQuadro(tsurus: Tsurus, relogio: State<Long>, atual: List<Ponto>) {
    DisposableEffect(Unit) { onDispose { SomSenbazuru.parar() } }
    Canvas(Modifier.fillMaxSize()) {
        val agora = relogio.value
        val n = atual.size
        val vel = if (n >= 2) {
            val a = atual[n - 2]; val b = atual[n - 1]
            hypot(b.x - a.x, b.y - a.y) / density / ((b.t - a.t).coerceAtLeast(1L) / 16.7f)
        } else 0f
        SomSenbazuru.escrever(if (n > 0 && System.currentTimeMillis() - atual[n - 1].t < 120) vel else 0f)
        tsurus.passo(agora, density)
        tsurus.desenhar(this, agora)
    }
}
