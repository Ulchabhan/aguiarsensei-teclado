package br.com.aguiarsensei.entrada

import android.content.Context
import br.com.aguiarsensei.escrita.Lingua
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * O "jeito" de escrever que o aluno usou por último em CADA língua (Teclado 0.0.30).
 *
 * - Japonês e chinês lembram se o aluno estava no quadro de escrita à mão ✍ ou no teclado
 *   (e qual teclado: あ/かな, 中/pīn — isso já fica em [Entrada]).
 * - Ao abrir um campo novo (a questão seguinte do site), o teclado volta para esse jeito,
 *   em vez de sempre voltar às letras como o FlorisBoard fazia.
 * - Português e inglês nunca abrem no quadro (não há escrita à mão para eles).
 * - Só a escolha do ALUNO muda a memória; as voltas automáticas (campo novo, teclado escondido) não.
 */
object Jeito {
    private const val PREFS = "aguiarsensei_entrada"
    private const val PREFS_ESCRITA = "aguiarsensei"

    /** Língua do quadro de escrita (JA/ZH), observada pelo painel: a troca automática muda na hora. */
    private val _linguaEscrita = MutableStateFlow<Lingua?>(null)
    val linguaEscrita: StateFlow<Lingua?> = _linguaEscrita

    fun linguaEscrita(ctx: Context): Lingua {
        _linguaEscrita.value?.let { return it }
        val s = ctx.getSharedPreferences(PREFS_ESCRITA, Context.MODE_PRIVATE).getString("escrita_lingua", "ZH")
        return (Lingua.entries.firstOrNull { it.name == s } ?: Lingua.ZH).also { _linguaEscrita.value = it }
    }

    fun mudarLinguaEscrita(ctx: Context, l: Lingua) {
        _linguaEscrita.value = l
        ctx.getSharedPreferences(PREFS_ESCRITA, Context.MODE_PRIVATE).edit().putString("escrita_lingua", l.name).apply()
    }

    /** "ja", "zh" ou "pt" (inglês usa o mesmo teclado do português). */
    fun linguaDoModo(m: Modo): String = when (m) {
        Modo.JA, Modo.KANA -> "ja"
        Modo.ZH, Modo.PY -> "zh"
        Modo.PT -> "pt"
    }

    fun linguaDoQuadro(l: Lingua): String = if (l == Lingua.JA) "ja" else "zh"

    /** Regra pura (testada em JeitoTest): o campo novo abre no quadro de escrita? */
    fun abrirNaEscrita(lingua: String?, escritaJa: Boolean, escritaZh: Boolean): Boolean = when (lingua) {
        "ja" -> escritaJa
        "zh" -> escritaZh
        else -> false
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun escritaEm(ctx: Context, lingua: String): Boolean = prefs(ctx).getBoolean("escrita_$lingua", false)

    /** Para o campo que está abrindo: volta ao quadro se foi assim que o aluno escreveu essa língua por último. */
    fun abrirNaEscrita(ctx: Context): Boolean {
        val l = linguaDoModo(Entrada.modo.value)
        return abrirNaEscrita(l, escritaEm(ctx, "ja"), escritaEm(ctx, "zh"))
    }

    /**
     * O ALUNO abriu (true) ou fechou (false) o quadro. Ao abrir, o teclado passa para a língua do quadro
     * (escrevendo chinês à mão, o teclado de letras que volta depois é o 中), para as duas memórias andarem juntas.
     */
    fun alunoEscolheuEscrita(ctx: Context, usando: Boolean) {
        if (usando) {
            val l = linguaDoQuadro(linguaEscrita(ctx))
            if (linguaDoModo(Entrada.modo.value) != l) {
                Entrada.trocar(ctx, if (l == "ja") (Entrada.ultimoJapones(ctx) ?: Modo.JA) else Modo.ZH)
            }
            prefs(ctx).edit().putBoolean("escrita_$l", true).apply()
        } else {
            val l = linguaDoModo(Entrada.modo.value)
            if (l == "ja" || l == "zh") prefs(ctx).edit().putBoolean("escrita_$l", false).apply()
        }
    }

    /** O aluno trocou a língua DENTRO do quadro: ela passa a ser "escrita à mão" e o teclado acompanha. */
    fun alunoTrocouLinguaDoQuadro(ctx: Context, l: Lingua) {
        mudarLinguaEscrita(ctx, l)
        alunoEscolheuEscrita(ctx, true)
    }
}
