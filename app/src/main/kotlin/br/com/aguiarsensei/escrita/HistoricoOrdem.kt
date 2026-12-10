package br.com.aguiarsensei.escrita

import android.content.Context

/**
 * Histórico da ordem dos traços, SÓ no celular: para cada caractere (por língua), as
 * últimas 3 escritas que o verificador conseguiu JULGAR ("E" = erro de ordem ou de
 * direção, "C" = certo). Escritas que ele não julga (contagem diferente, forma longe)
 * não entram — na dúvida, a favor do aluno.
 *
 * Regra do CLAUDE.md: só vira "para revisar" quando o erro se REPETE (2 das últimas 3).
 * Escrever certo depois tira da lista naturalmente.
 */
object HistoricoOrdem {
    const val JANELA = 3
    const val ERROS_PARA_REVISAR = 2
    private const val PREFS = "aguiarsensei_escrita_hist"

    fun chave(lingua: Lingua, c: String) = "${lingua.name}:$c"

    /** Junta o resultado novo ao histórico ("ECC" → mais antigo à esquerda), guardando só os últimos 3. */
    fun somar(historico: String, erro: Boolean): String = (historico + if (erro) "E" else "C").takeLast(JANELA)

    fun precisaRevisar(historico: String): Boolean = historico.count { it == 'E' } >= ERROS_PARA_REVISAR

    /** Registra e diz se o caractere ACABOU de entrar na lista de revisão (para avisar uma vez só). */
    fun registrar(context: Context, lingua: Lingua, c: String, erro: Boolean): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val k = chave(lingua, c)
        val antes = p.getString(k, "").orEmpty()
        val depois = somar(antes, erro)
        p.edit().putString(k, depois).apply()
        return !precisaRevisar(antes) && precisaRevisar(depois)
    }

    /** Caracteres que estão "para revisar" agora, por língua. */
    fun paraRevisar(context: Context): List<Pair<Lingua, String>> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.mapNotNull { (k, v) ->
            val h = v as? String ?: return@mapNotNull null
            if (!precisaRevisar(h)) return@mapNotNull null
            val lingua = Lingua.entries.firstOrNull { k.startsWith("${it.name}:") } ?: return@mapNotNull null
            lingua to k.substringAfter(':')
        }

    fun apagarTudo(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
