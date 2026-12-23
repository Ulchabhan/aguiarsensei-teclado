package br.com.aguiarsensei.palavras

/*
 * Aguiar Sensei — regras do inglês (Aguiarsensei_teclado 0.1.17). O teclado português é bilíngue:
 *  - contrações escritas sem apóstrofo ("dont" → "don't", "im" → "I'm"), que nunca são outra palavra;
 *  - "i" sozinho numa frase em inglês → "I";
 *  - palavras que dependem da frase ("its"/"it's", "your"/"you're", "then"/"than") ficam em
 *    assets/aguiarsensei/trocas-en.txt (tools/gerar-trocas-en.mjs), lidas pela mesma classe [Acentos].
 * Tudo puro (InglesTest), no celular.
 */
object Ingles {
    /** Sem apóstrofo → com. Fora as que também são palavra ("ill", "well", "were", "its", "lets", "wed", "id", "hell", "shell"). */
    private val CONTRACOES = mapOf(
        "dont" to "don't", "doesnt" to "doesn't", "didnt" to "didn't", "isnt" to "isn't", "wasnt" to "wasn't",
        "arent" to "aren't", "werent" to "weren't", "cant" to "can't", "wont" to "won't", "couldnt" to "couldn't",
        "wouldnt" to "wouldn't", "shouldnt" to "shouldn't", "havent" to "haven't", "hasnt" to "hasn't", "hadnt" to "hadn't",
        "mustnt" to "mustn't", "aint" to "ain't", "im" to "I'm", "ive" to "I've", "youre" to "you're", "youll" to "you'll",
        "youve" to "you've", "youd" to "you'd", "hes" to "he's", "shes" to "she's", "itll" to "it'll", "weve" to "we've",
        "theyre" to "they're", "theyll" to "they'll", "theyve" to "they've", "theyd" to "they'd", "thats" to "that's",
        "thatll" to "that'll", "whats" to "what's", "theres" to "there's", "heres" to "here's", "whos" to "who's",
        "wheres" to "where's", "hows" to "how's",
    )

    /** "dont" → "don't", "Dont" → "Don't", "im" → "I'm"; null se não é contração sem apóstrofo. */
    fun contracao(w: String): String? {
        val certa = CONTRACOES[w.lowercase()] ?: return null
        val r = Palavras.combinarMaiusculas(w, certa)
        return if (r.startsWith("i'")) "I" + r.substring(1) else r
    }
}
