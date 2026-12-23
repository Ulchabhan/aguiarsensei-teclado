package br.com.aguiarsensei.palavras

/*
 * Aguiar Sensei — regras próprias do português do Brasil (Aguiarsensei_teclado 0.1.13).
 * Três coisas que a distância de edição do [Corretor] não resolve:
 *  - [Acentos]: "esta"/"está", "e"/"é", "nos"/"nós": as duas existem; as palavras vizinhas decidem;
 *  - [Trocas]: erros clássicos ("concerteza", "geito") e nomes de mais de uma palavra ("São Paulo");
 *  - [Enclise]: verbo com pronome ("ajuda-lo" → "ajudá-lo"), que nenhuma lista tem por inteiro.
 * Tudo puro (PortuguesTest), no celular, sem guardar nada.
 */

/** Acento pelo contexto (assets/aguiarsensei/acentos-pt.txt, gerado por tools/gerar-acentos.mjs). */
class Acentos(linhas: Sequence<String>) {
    private class Par(
        val comAcento: String, val base: Int, val limiteEsquerda: Int, val limiteDois: Int,
        val esquerda: Map<String, Int>, val direita: Map<String, Int>,
    )
    private val pares = HashMap<String, Par>()

    init {
        for (l in linhas) {
            if (l.isBlank() || l.startsWith("#")) continue
            val c = l.split('\t')
            if (c.size < 7) continue
            pares[c[0]] = Par(
                c[1], c[2].toIntOrNull() ?: continue, c[3].toIntOrNull() ?: continue, c[4].toIntOrNull() ?: continue,
                pesos(c[5]), pesos(c[6]),
            )
        }
    }

    private fun pesos(s: String): Map<String, Int> {
        if (s.isEmpty()) return emptyMap()
        val m = HashMap<String, Int>()
        for (item in s.split(' ')) {
            val dp = item.lastIndexOf(':')
            if (dp > 0) item.substring(dp + 1).toIntOrNull()?.let { m[item.substring(0, dp)] = it }
        }
        return m
    }

    /** [w] (minúscula, sem acento) tem uma forma com acento que depende da frase? */
    fun duvidosa(w: String): Boolean = w in pares

    /**
     * A forma com acento de [w] se o contexto deixar claro que é ela, ou null.
     * [direita] null = o aluno ainda não escreveu a próxima palavra (o limite é mais alto);
     * [FIM] = veio pontuação.
     */
    fun decidir(w: String, esquerda: String?, direita: String?): String? {
        val p = pares[w] ?: return null
        val nota = p.base + (p.esquerda[esquerda ?: ","] ?: 0)
        val sim = if (direita == null) nota > p.limiteEsquerda else nota + (p.direita[direita] ?: 0) > p.limiteDois
        return if (sim) p.comAcento else null
    }

    companion object {
        /** Depois da palavra vem pontuação. */
        const val FIM = "§"
    }
}

/** Erros clássicos → forma certa (assets/aguiarsensei/trocas-pt.txt); até [MAX] palavras do lado errado. */
class Trocas(linhas: Sequence<String>) {
    private val mapa = HashMap<String, String>()

    init {
        for (l in linhas) {
            val tab = l.indexOf('\t')
            if (tab > 0 && !l.startsWith("#")) mapa[l.substring(0, tab)] = l.substring(tab + 1).trim()
        }
    }

    /** [errado] pode ter acento e maiúscula ("Concerteza"). */
    fun de(errado: String): String? = mapa[Dicionario.chave(errado)]

    companion object { const val MAX = 3 }
}

object Enclise {
    private val LO = setOf("lo", "la", "los", "las")
    private val OUTROS = setOf("me", "te", "se", "nos", "lhe", "lhes", "vos", "o", "a", "os", "as", "no", "na", "nas")
    /** Formas de uma sílaba que, com pronome, são o verbo acentuado ("da-me" → "dá-me"). */
    private val CURTAS = mapOf("da" to "dá", "de" to "dê", "ve" to "vê", "le" to "lê", "esta" to "está")

    /** Verbo + pronome? ("ajudá-lo", "diga-me") — não é erro nem palavra desconhecida. */
    fun ehVerboComPronome(w: String): Boolean {
        val i = w.indexOf('-')
        return i > 0 && w.substring(i + 1).lowercase().split('-').all { it in LO || it in OUTROS }
    }

    /** "ajuda-lo" → "ajudá-lo", "faze-las" → "fazê-las", "da-me" → "dá-me"; null se já está certo ou não dá para saber. */
    fun acentuar(w: String, pt: Dicionario): String? {
        if (!ehVerboComPronome(w)) return null
        val i = w.indexOf('-')
        val verbo = w.substring(0, i)
        val v = verbo.lowercase()
        if (v != Dicionario.chave(v)) return null // já tem acento
        val pronome = w.substring(i + 1).lowercase().substringBefore('-')
        val certo = if (pronome in LO) {
            // Infinitivo sem o "r": a → á, e → ê, o → ô. "parti-lo" e "fi-lo" não levam acento.
            if (v.length < 2 || !pt.contem(v + "r")) return null
            when (v.last()) { 'a' -> v.dropLast(1) + "á"; 'e' -> v.dropLast(1) + "ê"; 'o' -> v.dropLast(1) + "ô"; else -> return null }
        } else {
            CURTAS[v] ?: if (pt.contem(v)) return null else pt.melhorComChave(v)?.first ?: return null
        }
        return Palavras.combinarMaiusculas(verbo, certo) + w.substring(i)
    }
}

/**
 * Crase depois de verbo de ir/chegar/voltar (Aguiarsensei_teclado 0.1.16): "vou a praia" → "vou à praia".
 * Decide quando a palavra seguinte já foi escrita. [femininas] = assets/aguiarsensei/crase-pt.txt
 * (tools/gerar-crase.mjs). "foi"/"foram" ficam de fora ("foi a primeira"), "vai" também ("como vai a escola?"),
 * e "chegou"/"voltou" ("chegou a carta": a carta é quem chegou).
 */
class Crase(linhas: Sequence<String>) {
    private val femininas = linhas.filter { it.isNotBlank() && !it.startsWith("#") }.map { it.trim() }.toHashSet()

    /** "à" se [palavra] ("a") está entre um verbo de destino [esquerda] e uma palavra feminina [direita]; senão null. */
    fun decidir(palavra: String, esquerda: String?, direita: String?): String? = when {
        direita == null -> null
        palavra == "a" && esquerda in VERBOS && direita.lowercase() in femininas -> "à"
        // "às vezes" (= de vez em quando), mas não "todas as vezes", "das vezes".
        palavra == "as" && direita.lowercase() == "vezes" && esquerda !in ANTES_DE_AS_VEZES -> "às"
        else -> null
    }

    companion object {
        private val ANTES_DE_AS_VEZES = setOf("todas", "das", "nas", "pelas", "quantas", "muitas", "poucas", "algumas", "várias", "duas", "três", "de", "em", "por", "entre")
        val VERBOS = (
            "vou vamos vão ia íamos iam ir indo irei irá iremos irão iria iríamos vá vás fui fomos " +
                "chego chegamos cheguei chegando chegaremos chegarei voltei volto voltamos voltar voltando voltarei voltaremos " +
                "retornei regressei compareci comparecer"
            ).split(' ').toHashSet()
    }
}

/**
 * "eles tem" → "eles têm" (0.1.16): plural de ter, vir e derivados quando o sujeito é eles/elas/vocês,
 * logo antes ou com até duas palavrinhas no meio ("eles não tem", "vocês também me tem").
 */
object Concordancia {
    private val PLURAL = mapOf(
        "tem" to "têm", "vem" to "vêm", "mantem" to "mantêm", "mantém" to "mantêm", "obtem" to "obtêm", "obtém" to "obtêm",
        "detem" to "detêm", "detém" to "detêm", "retem" to "retêm", "retém" to "retêm", "convem" to "convêm",
        "intervem" to "intervêm", "intervém" to "intervêm", "provém" to "provêm",
    )
    private val SUJEITOS = setOf("eles", "elas", "vocês", "voces")
    private val PREPOSICOES = setOf("para", "pra", "com", "de", "sem", "entre", "por", "sobre", "contra", "a", "até")
    private val MEIO = setOf(
        "não", "nao", "também", "tambem", "já", "ja", "ainda", "sempre", "nunca", "só", "so", "agora", "hoje", "realmente",
        "me", "te", "se", "lhe", "lhes", "nos", "o", "a", "os", "as",
    )

    /** [palavra] como digitada; [anteriores] = palavras antes dela na frase, a mais próxima no fim. */
    fun plural(palavra: String, anteriores: List<String>): String? {
        val certa = PLURAL[palavra.lowercase()] ?: return null
        for (i in anteriores.indices.reversed().take(3)) {
            val w = anteriores[i].lowercase()
            // "para eles tem": aí "eles" não é o sujeito.
            if (w in SUJEITOS) return if (anteriores.getOrNull(i - 1)?.lowercase() in PREPOSICOES) null else Palavras.combinarMaiusculas(palavra, certa)
            if (w !in MEIO) return null
        }
        return null
    }
}
