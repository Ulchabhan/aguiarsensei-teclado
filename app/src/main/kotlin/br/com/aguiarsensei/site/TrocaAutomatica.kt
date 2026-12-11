package br.com.aguiarsensei.site

import br.com.aguiarsensei.entrada.Modo

/**
 * Regra pura (sem Android) da troca automática de língua: dado o que o site respondeu,
 * decide se o teclado muda de modo. Testada em TrocaAutomaticaTest.
 *
 * - Só troca quando o site avisou algo NOVO ((lingua, ate) diferente do último aplicado).
 *   Assim, se o aluno trocar o modo à mão, o teclado não "briga" com ele.
 * - Aviso com mais de 2 h é velho (o aluno saiu do exercício): ignorado.
 * - pt/en → PT; ja → o último modo japonês usado (あ romaji ou かな); zh → 中 (pinyin → hanzi).
 */
object TrocaAutomatica {
    const val VALIDADE_MS = 2 * 60 * 60 * 1000L

    data class Decisao(val modo: Modo, val chave: String, val lingua: String)

    fun chave(lingua: String, ate: Long) = "$lingua@$ate"

    fun decidir(
        lingua: String?,
        ate: Long?,
        agora: Long,
        ultimoAplicado: String?,
        ultimoJapones: Modo?,
    ): Decisao? {
        if (lingua == null || ate == null) return null
        if (agora - ate > VALIDADE_MS) return null
        val k = chave(lingua, ate)
        if (k == ultimoAplicado) return null
        val modo = when (lingua) {
            "pt", "en" -> Modo.PT
            "ja" -> if (ultimoJapones == Modo.KANA) Modo.KANA else Modo.JA
            "zh" -> Modo.ZH
            else -> return null
        }
        return Decisao(modo, k, lingua)
    }

    /** Quanto esperar antes de perguntar de novo ao site: nada, ou o que falta para o intervalo mínimo. */
    /** O campo tinha texto e ficou vazio (o site apagou a resposta ao passar de exercício). Regra pura. */
    fun campoEsvaziou(tinhaTexto: Boolean, vazioAgora: Boolean) = tinhaTexto && vazioAgora

    fun espera(agora: Long, ultima: Long, intervalo: Long): Long =
        (ultima + intervalo - agora).coerceIn(0L, intervalo)

    /** Navegadores onde o site roda: Chrome (e canais), app instalado do site (WebAPK). */
    fun ehNavegador(pacote: String?): Boolean {
        if (pacote == null) return false
        return pacote == "com.android.chrome" ||
            pacote.startsWith("com.chrome.") ||
            pacote.startsWith("org.chromium.webapk") ||
            pacote == "com.google.android.apps.chrome" ||
            pacote == "com.sec.android.app.sbrowser" ||
            pacote == "org.mozilla.firefox" ||
            pacote == "com.microsoft.emmx" ||
            pacote == "com.brave.browser"
    }

    /** Aviso escrito (nunca só por cor/ícone). */
    fun aviso(lingua: String, modo: Modo, escrita: Boolean = false): String {
        val nome = when (lingua) {
            "ja" -> "japonês"
            "zh" -> "chinês"
            "en" -> "inglês"
            else -> "português"
        }
        return if (escrita) "Exercício em $nome: escrita à mão ✍" else "Exercício em $nome: teclado ${modo.rotulo}"
    }
}
