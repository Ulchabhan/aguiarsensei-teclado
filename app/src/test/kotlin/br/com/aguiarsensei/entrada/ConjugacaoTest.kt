package br.com.aguiarsensei.entrada

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConjugacaoTest {
    companion object {
        init {
            KanaKanji.usar(File("src/main/assets/aguiarsensei/kana-kanji.txt").readLines().asSequence())
            Conjugacao.usar(File("src/main/assets/aguiarsensei/verbos-ja.txt").readLines().asSequence())
        }
    }

    private fun primeira(kana: String) = Conjugacao.formas(kana).firstOrNull()

    @Test fun ichidan() {
        assertEquals("食べました", primeira("たべました"))
        assertEquals("食べない", primeira("たべない"))
        assertEquals("食べて", primeira("たべて"))
        assertEquals("食べ", primeira("たべ"))
        assertEquals("見ています", primeira("みています"))
    }

    @Test fun godan() {
        assertEquals("飲みます", primeira("のみます"))
        assertEquals("飲んで", primeira("のんで"))
        assertEquals("飲ん", primeira("のん"))
        assertEquals("書いた", primeira("かいた"))
        assertEquals("泳いで", primeira("およいで"))
        assertEquals("話して", primeira("はなして"))
        assertEquals("待って", primeira("まって"))
        assertEquals("帰りました", primeira("かえりました"))
        assertEquals("買わない", primeira("かわない"))
        assertEquals("遊ぼう", primeira("あそぼう"))
        assertEquals("行って", primeira("いって"))
        assertEquals("行った", primeira("いった"))
    }

    @Test fun suruKuruEAdjetivo() {
        assertEquals("勉強します", primeira("べんきょうします"))
        assertEquals("勉強して", primeira("べんきょうして"))
        assertEquals("来ます", primeira("きます"))
        assertEquals("来ない", primeira("こない"))
        assertEquals("来て", primeira("きて"))
        assertEquals("持ってこない", primeira("もってこない"))
        assertEquals("愛しています", primeira("あいしています"))
        assertEquals("高かった", primeira("たかかった"))
        assertEquals("高くない", primeira("たかくない"))
    }

    @Test fun naoInventa() {
        assertTrue(Conjugacao.formas("ねこ").isEmpty()) // substantivo comum, não conjuga
        assertTrue(Conjugacao.formas("た").isEmpty()) // curto demais
        assertTrue(Conjugacao.formas("たべる").none { it == "食べる" }) // dicionário vem do kana-kanji
        // Verbos/auxiliares quase sempre em kana não viram kanji estranho (射ます, 鳴ります, 折ります, 有ります).
        for (k in listOf("います", "なります", "あります", "しまいました", "くれました", "もらいます", "しています")) {
            assertTrue(Conjugacao.formas(k).isEmpty(), "$k → ${Conjugacao.formas(k)}")
        }
        assertEquals("分かりました", primeira("わかりました")) // o curso escreve 分かる
    }

    @Test fun naBarraDeSugestoes() {
        // Partícula grudada antes: "わたしはたべました" → 食べました na frente.
        assertEquals("食べました", Entrada.sugerirJapones("わたしはたべました").first())
        assertEquals("たべました", Entrada.trechoJapones("わたしはたべました", "食べました"))
        assertEquals("飲んで", Entrada.sugerirJapones("みずをのんで").first())
        // Auxiliar depois de て/で fica em kana: しております ≠ 降ります, たべてみます ≠ 見ます.
        assertTrue(Entrada.sugerirJapones("しております").none { it.startsWith("降") || it.startsWith("下") })
        assertTrue(Entrada.sugerirJapones("たべてみます").none { it == "見ます" })
        // O que já funcionava continua: 猫, 日本.
        assertEquals("猫", Entrada.sugerirJapones("はねこ").first())
    }

    @Test fun rapido() {
        val t0 = System.nanoTime()
        repeat(500) { Entrada.sugerirJapones("きのうともだちとえいがをみました") }
        val ms = (System.nanoTime() - t0) / 1e6 / 500
        assertTrue(ms < 5.0, "$ms ms por sugestão")
    }
}
