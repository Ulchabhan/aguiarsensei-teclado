package br.com.aguiarsensei.visual

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import dev.patrickgold.florisboard.R
import kotlin.random.Random

/** Que som as teclas fazem (Teclado 0.0.37). O liga/desliga é "Som das teclas", à parte. */
enum class TipoSom(val rotulo: String, val explicacao: String) {
    PAPEL("Papel e carimbo", "Toque leve de papel nas letras e um carimbo no Enviar"),
    ANDROID("Padrão do Android", "O clique de sempre do celular"),
}

/** Qual dos sons tocar para cada tecla. */
enum class SomTecla { LETRA, APAGAR, ESPACO, CARIMBO }

/** Som de cada tecla pela saída dela. Regra pura (VisualTest). */
fun somPara(saida: org.k3lp.lib.text.K3StringOrDescriptor?): SomTecla = when (saida) {
    dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Backspace,
    dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Delete -> SomTecla.APAGAR
    dev.patrickgold.florisboard.ime.keyboard3.ImeActions.Enter -> SomTecla.CARIMBO
    dev.patrickgold.florisboard.ime.keyboard3.interaction.InteractionTimingOptions.ASCII_SPACE -> SomTecla.ESPACO
    else -> SomTecla.LETRA
}

/**
 * Sons próprios do teclado, feitos no SoundCraft (arte-teclado/sons/sons-teclado.session):
 * ruído filtrado de 27–41 ms com queda rápida (papel) e um "tum" grave de 139 ms (carimbo).
 * SoundPool com até 4 vozes; cada toque varia o tom em ±4% para não soar como máquina.
 * Só toca se "Som das teclas" estiver ligado (quem chama confere) — volume da preferência.
 */
object SonsTeclado {
    @Volatile private var pool: SoundPool? = null
    private val ids = IntArray(SomTecla.entries.size)
    @Volatile private var prontos = 0
    /** Sons do Orochi (0.0.51): escama na letra, tum grave no espaço, estalo seco no apagar e o gongo no Enter. */
    private val idsOrochi = IntArray(SomTecla.entries.size)
    @Volatile private var prontosOrochi = 0
    @Volatile private var poolOrochi: SoundPool? = null
    /** Sons do Portão do Dragão (0.1.11): gota na letra, água funda no espaço, respingo no apagar e o sino no Enter. */
    private val idsDragao = IntArray(SomTecla.entries.size)
    @Volatile private var prontosDragao = 0
    @Volatile private var poolDragao: SoundPool? = null

    /** Ganho de base: os arquivos estão normalizados a 0 dBFS, alto demais para um toque. */
    private const val GANHO = 0.55f

    @Synchronized
    fun preparar(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        p.setOnLoadCompleteListener { _, _, status -> if (status == 0) prontos++ }
        val app = ctx.applicationContext
        ids[SomTecla.LETRA.ordinal] = p.load(app, R.raw.tecla_papel, 1)
        ids[SomTecla.APAGAR.ordinal] = p.load(app, R.raw.tecla_apagar, 1)
        ids[SomTecla.ESPACO.ordinal] = p.load(app, R.raw.tecla_espaco, 1)
        ids[SomTecla.CARIMBO.ordinal] = p.load(app, R.raw.tecla_carimbo, 1)
        pool = p
    }

    @Synchronized
    fun prepararOrochi(ctx: Context) {
        if (poolOrochi != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        p.setOnLoadCompleteListener { _, _, status -> if (status == 0) prontosOrochi++ }
        val app = ctx.applicationContext
        idsOrochi[SomTecla.LETRA.ordinal] = p.load(app, R.raw.orochi_tecla, 1)
        idsOrochi[SomTecla.APAGAR.ordinal] = p.load(app, R.raw.orochi_apagar, 1)
        idsOrochi[SomTecla.ESPACO.ordinal] = p.load(app, R.raw.orochi_espaco, 1)
        idsOrochi[SomTecla.CARIMBO.ordinal] = p.load(app, R.raw.orochi_gongo, 1)
        poolOrochi = p
    }

    /** Toca um som do Orochi (o selo do traço usa o espaço). */
    fun tocarOrochi(som: SomTecla, volume: Float): Boolean {
        val p = poolOrochi ?: return false
        if (prontosOrochi < idsOrochi.size) return false
        // O gongo é longo e cheio: um pouco mais baixo que as teclas.
        val v = (volume * GANHO * if (som == SomTecla.CARIMBO) 0.8f else 1f).coerceIn(0f, 1f)
        if (v < 0.01f) return true
        val tom = 1f + (Random.nextFloat() - 0.5f) * 0.08f
        p.play(idsOrochi[som.ordinal], v, v, 1, 0, tom)
        return true
    }

    @Synchronized
    fun prepararDragao(ctx: Context) {
        if (poolDragao != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        p.setOnLoadCompleteListener { _, _, status -> if (status == 0) prontosDragao++ }
        val app = ctx.applicationContext
        idsDragao[SomTecla.LETRA.ordinal] = p.load(app, R.raw.dragao_tecla, 1)
        idsDragao[SomTecla.APAGAR.ordinal] = p.load(app, R.raw.dragao_apagar, 1)
        idsDragao[SomTecla.ESPACO.ordinal] = p.load(app, R.raw.dragao_espaco, 1)
        idsDragao[SomTecla.CARIMBO.ordinal] = p.load(app, R.raw.dragao_sino, 1)
        poolDragao = p
    }

    /** Toca um som do Portão do Dragão. */
    fun tocarDragao(som: SomTecla, volume: Float): Boolean {
        val p = poolDragao ?: return false
        if (prontosDragao < idsDragao.size) return false
        // O sino é longo e cheio: um pouco mais baixo que as teclas.
        val v = (volume * GANHO * if (som == SomTecla.CARIMBO) 0.8f else 1f).coerceIn(0f, 1f)
        if (v < 0.01f) return true
        val tom = 1f + (Random.nextFloat() - 0.5f) * 0.08f
        p.play(idsDragao[som.ordinal], v, v, 1, 0, tom)
        return true
    }

    /** Para botões próprios (Enter do quadro de escrita): toca se o som e o tipo "papel" estiverem ligados. */
    fun tocarSeLigado(som: SomTecla) {
        if (br.com.aguiarsensei.escrita.PrefsEscrita.tipoSom.value != TipoSom.PAPEL) return
        val prefs by dev.patrickgold.florisboard.app.FlorisPreferenceStore
        if (!prefs.inputFeedback.audioEnabled.get()) return
        tocar(som, prefs.inputFeedback.audioVolume.get() / 100f)
    }

    /** Toca [som] com [volume] 0..1 (da preferência). Devolve false se ainda não carregou. */
    fun tocar(som: SomTecla, volume: Float): Boolean {
        if (br.com.aguiarsensei.cosmeticos.TemaOrochi.sons && tocarOrochi(som, volume)) return true
        if (br.com.aguiarsensei.cosmeticos.TemaDragao.sons && tocarDragao(som, volume)) return true
        val p = pool ?: return false
        if (prontos < ids.size) return false
        val v = (volume * GANHO).coerceIn(0f, 1f)
        if (v < 0.01f) return true
        val tom = 1f + (Random.nextFloat() - 0.5f) * 0.08f
        p.play(ids[som.ordinal], v, v, 1, 0, tom)
        return true
    }
}
