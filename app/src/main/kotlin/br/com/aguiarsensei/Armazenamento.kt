package br.com.aguiarsensei

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.core.os.UserManagerCompat

/**
 * Teclado 0.1.5: o Android abre o teclado logo depois de ligar o celular, ANTES do primeiro
 * desbloqueio (Direct Boot). Nessa hora as preferências e os arquivos do app ainda estão
 * cifrados, e ler qualquer um deles derruba o teclado ("teclado não quer abrir").
 *
 * Toda preferência nossa passa por [prefs]: antes do desbloqueio ela devolve uma cópia só na
 * memória (valores de fábrica; nada é gravado). Os carregadores esperam [liberado] e se
 * cadastram em [quandoLiberado] para ler os valores de verdade assim que o aluno desbloqueia.
 */
object Armazenamento {
    private val esperando = mutableListOf<() -> Unit>()
    private val naMemoria = HashMap<String, PrefsNaMemoria>()
    private val principal by lazy { Handler(Looper.getMainLooper()) }

    fun liberado(ctx: Context): Boolean = UserManagerCompat.isUserUnlocked(ctx)

    fun prefs(ctx: Context, nome: String): SharedPreferences =
        if (liberado(ctx)) {
            ctx.applicationContext.getSharedPreferences(nome, Context.MODE_PRIVATE)
        } else {
            synchronized(naMemoria) { naMemoria.getOrPut(nome) { PrefsNaMemoria() } }
        }

    /** Roda [acao] já, se o celular está desbloqueado; senão, logo depois do desbloqueio. */
    fun quandoLiberado(ctx: Context, acao: () -> Unit) {
        if (liberado(ctx)) { acao(); return }
        synchronized(esperando) { esperando.add(acao) }
    }

    /** Chamado pelo FlorisApplication ao receber ACTION_USER_UNLOCKED. */
    fun avisarDesbloqueio() {
        val fila = synchronized(esperando) { esperando.toList().also { esperando.clear() } }
        synchronized(naMemoria) { naMemoria.clear() }
        principal.post { fila.forEach { runCatching(it) } }
    }
}

/** SharedPreferences só na memória, para o tempo antes do primeiro desbloqueio. */
private class PrefsNaMemoria : SharedPreferences {
    private val mapa = HashMap<String, Any?>()
    private val ouvintes = mutableSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> ler(k: String?, padrao: T): T = synchronized(mapa) { (mapa[k] as? T) ?: padrao }

    override fun getAll(): Map<String, *> = synchronized(mapa) { HashMap(mapa) }
    override fun getString(k: String?, d: String?): String? = ler(k, d)
    override fun getStringSet(k: String?, d: MutableSet<String>?): MutableSet<String>? = ler(k, d)
    override fun getInt(k: String?, d: Int): Int = ler(k, d)
    override fun getLong(k: String?, d: Long): Long = ler(k, d)
    override fun getFloat(k: String?, d: Float): Float = ler(k, d)
    override fun getBoolean(k: String?, d: Boolean): Boolean = ler(k, d)
    override fun contains(k: String?): Boolean = synchronized(mapa) { mapa.containsKey(k) }
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { ouvintes.add(l) }
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { ouvintes.remove(l) }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val novos = HashMap<String, Any?>()
        private var limpar = false
        override fun putString(k: String, v: String?): SharedPreferences.Editor { novos[k] = v; return this }
        override fun putStringSet(k: String, v: MutableSet<String>?): SharedPreferences.Editor { novos[k] = v?.toMutableSet(); return this }
        override fun putInt(k: String, v: Int): SharedPreferences.Editor { novos[k] = v; return this }
        override fun putLong(k: String, v: Long): SharedPreferences.Editor { novos[k] = v; return this }
        override fun putFloat(k: String, v: Float): SharedPreferences.Editor { novos[k] = v; return this }
        override fun putBoolean(k: String, v: Boolean): SharedPreferences.Editor { novos[k] = v; return this }
        override fun remove(k: String): SharedPreferences.Editor { novos[k] = null; return this }
        override fun clear(): SharedPreferences.Editor { limpar = true; return this }
        override fun commit(): Boolean { aplicar(); return true }
        override fun apply() = aplicar()
        private fun aplicar() {
            synchronized(mapa) {
                if (limpar) mapa.clear()
                for ((k, v) in novos) if (v == null) mapa.remove(k) else mapa[k] = v
            }
            for (k in novos.keys) ouvintes.toList().forEach { it.onSharedPreferenceChanged(this@PrefsNaMemoria, k) }
        }
    }
}
