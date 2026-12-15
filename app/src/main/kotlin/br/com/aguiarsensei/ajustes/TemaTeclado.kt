package br.com.aguiarsensei.ajustes

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.theme.PreferredThemeMode
import dev.patrickgold.florisboard.ime.extension.extCoreTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** O que o aluno escolheu para o tema do teclado. */
enum class EscolhaTema(val rotulo: String, val explicacao: String) {
    SITE("Igual ao site", "Claro ou escuro, como o tema que você usa no site Aguiar Sensei"),
    DIA("Diurno (claro)", "Sempre claro"),
    NOITE("Noturno (escuro)", "Sempre escuro"),
    CELULAR("Igual ao celular", "Segue o modo escuro do Android"),
}

/**
 * Tema diurno/noturno do teclado (Teclado 0.0.31). Quando a escolha é [EscolhaTema.SITE], o
 * tema vem com a língua do exercício (`tema`: "claro" | "escuro" em /api/teclado) e é aplicado
 * na preferência de tema do FlorisBoard (`theme__mode`). Antes de o site dizer, segue o celular.
 */
object TemaTeclado {
    private const val PREFS = "aguiarsensei"
    private const val CHAVE_ESCOLHA = "tema_escolha"
    private const val CHAVE_SITE = "tema_site"

    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _escolha = MutableStateFlow(EscolhaTema.SITE)
    val escolha: StateFlow<EscolhaTema> = _escolha
    @Volatile private var lido = false

    private fun prefs(ctx: Context) = br.com.aguiarsensei.Armazenamento.prefs(ctx, PREFS)

    fun carregar(ctx: Context) {
        if (lido) return
        if (!br.com.aguiarsensei.Armazenamento.liberado(ctx)) { val app = ctx.applicationContext; br.com.aguiarsensei.Armazenamento.quandoLiberado(app) { carregar(app) }; return }
        _escolha.value = runCatching { EscolhaTema.valueOf(prefs(ctx).getString(CHAVE_ESCOLHA, null)!!) }.getOrDefault(EscolhaTema.SITE)
        lido = true
        usarTemasAguiar()
    }

    /**
     * Teclado 0.0.34: quem ainda está nos temas de fábrica do FlorisBoard passa para Washi (dia)
     * e Sumi (noite), as cores do site. Um tema escolhido à mão nas configurações avançadas fica.
     */
    private fun usarTemasAguiar() {
        escopo.launch {
            val floris by FlorisPreferenceStore
            val dia = floris.theme.dayThemeId
            val noite = floris.theme.nightThemeId
            if (dia.get().componentId == "floris_day") dia.set(extCoreTheme("aguiar_washi"))
            if (noite.get().componentId == "floris_night") noite.set(extCoreTheme("aguiar_sumi"))
        }
    }

    /** Regra pura (TemaTecladoTest). */
    fun modoPara(escolha: EscolhaTema, temaDoSite: String?): PreferredThemeMode = when (escolha) {
        EscolhaTema.DIA -> PreferredThemeMode.ALWAYS_DAY
        EscolhaTema.NOITE -> PreferredThemeMode.ALWAYS_NIGHT
        EscolhaTema.CELULAR -> PreferredThemeMode.FOLLOW_SYSTEM
        EscolhaTema.SITE -> when (temaDoSite) {
            "escuro" -> PreferredThemeMode.ALWAYS_NIGHT
            "claro" -> PreferredThemeMode.ALWAYS_DAY
            else -> PreferredThemeMode.FOLLOW_SYSTEM
        }
    }

    /** Botão ☀/🌙 do teclado: troca para o tema oposto ao que está na tela. Regra pura (TemaTecladoTest). */
    fun alternar(noiteAgora: Boolean): EscolhaTema = if (noiteAgora) EscolhaTema.DIA else EscolhaTema.NOITE

    /** Troca rápida dentro do teclado, com o aviso escrito do que aconteceu. */
    fun trocarRapido(ctx: Context, noiteAgora: Boolean) {
        escolher(ctx, alternar(noiteAgora))
        val depois = if (noiteAgora) "diurno (claro)" else "noturno (escuro)"
        br.com.aguiarsensei.aviso.Aviso.mostrar("Tema $depois. Para voltar a seguir o site: Ajustes do teclado › Tema.", longo = true)
    }

    fun escolher(ctx: Context, e: EscolhaTema) {
        carregar(ctx)
        _escolha.value = e
        prefs(ctx).edit().putString(CHAVE_ESCOLHA, e.name).apply()
        aplicar(ctx)
    }

    /** O site disse o tema dele (a cada consulta de língua). Só grava/aplica se mudou. */
    fun doSite(ctx: Context, tema: String?) {
        if (tema != "claro" && tema != "escuro") return
        carregar(ctx)
        val p = prefs(ctx)
        if (p.getString(CHAVE_SITE, null) == tema) return
        p.edit().putString(CHAVE_SITE, tema).apply()
        if (_escolha.value == EscolhaTema.SITE) aplicar(ctx)
    }

    private fun aplicar(ctx: Context) {
        val modo = modoPara(_escolha.value, prefs(ctx).getString(CHAVE_SITE, null))
        escopo.launch {
            val floris by FlorisPreferenceStore
            if (floris.theme.mode.get() != modo) floris.theme.mode.set(modo)
        }
    }
}
