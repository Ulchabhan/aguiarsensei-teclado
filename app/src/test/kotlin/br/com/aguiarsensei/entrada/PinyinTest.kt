package br.com.aguiarsensei.entrada

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PinyinTest {
    companion object {
        init {
            Pinyin.usar(File("src/main/assets/aguiarsensei/pinyin.txt").readLines().asSequence())
        }
    }

    /** Aplica a troca ao texto, como o teclado faz. */
    private fun aplicar(antes: String, t: Troca?) =
        if (t == null) antes else antes.dropLast(t.apagar) + t.escrever

    @Test fun palavraInteira() {
        assertEquals("是", Pinyin.sugerir("shi").first())
        assertEquals("你好", Pinyin.sugerir("nihao").first())
        assertEquals("老师", Pinyin.sugerir("我的laoshi").first())
        assertEquals("女", Pinyin.sugerir("nv").first())
    }

    @Test fun vocabularioDoCursoNaFrente() {
        // Palavras HSK 1–3 do site antes das mais frequentes em jornal (刘, 死, 联系, 教师).
        assertEquals("六", Pinyin.sugerir("liu").first())
        assertEquals("四", Pinyin.sugerir("si").first())
        assertEquals("练习", Pinyin.sugerir("lianxi").first())
        assertEquals("教室", Pinyin.sugerir("jiaoshi").first())
        assertEquals("一点儿", Pinyin.sugerir("yidianr").first()) // não existia no rime
        // Caractere que no curso só aparece dentro de palavra não sobe (衬 de 衬衫).
        assertTrue(Pinyin.sugerir("chen").first() != "衬")
    }

    @Test fun previsao() {
        val s = Pinyin.sugerir("xuesh")
        assertTrue("学生" in s, s.toString())
    }

    @Test fun fraseLongaEscolhePorPartes() {
        // "woxihuanchifan": sem palavra inteira → oferece o maior começo; o resto fica em letras.
        val antes = "woxihuanchifan"
        val s = Pinyin.sugerir(antes)
        assertTrue(s.isNotEmpty(), s.toString())
        assertEquals("我喜欢吃饭", s.first(), s.toString())
        // Escolher só o começo (我) deixa o resto em letras para a próxima escolha.
        assertEquals("我xihuanchifan", aplicar(antes, Pinyin.escolher(antes, "我")))
    }

    @Test fun fraseInteira() {
        assertEquals("我喜欢学习", Pinyin.sugerir("woxihuanxuexi").first())
        assertEquals("我喜欢学习", aplicar("woxihuanxuexi", Pinyin.tecla("woxihuanxuexi", " ")))
        assertEquals("我是学生", Pinyin.sugerir("woshixuesheng").first())
    }

    @Test fun espacoEscolheOPrimeiro() {
        assertEquals("你好", aplicar("nihao", Pinyin.tecla("nihao", " ")))
        assertEquals("我们好", aplicar("我们hao", Pinyin.tecla("我们hao", " ")))
        // Sem pinyin pendente o espaço é normal.
        assertNull(Pinyin.tecla("你好", " "))
    }

    @Test fun pontuacaoEMaiuscula() {
        assertEquals("你好。", aplicar("你好", Pinyin.tecla("你好", ".")))
        assertEquals("你好，", aplicar("你好", Pinyin.tecla("你好", ",")))
        assertEquals("n", aplicar("", Pinyin.tecla("", "N")))
    }

    @Test fun rapido() {
        val t0 = System.nanoTime()
        repeat(500) { Pinyin.sugerir("woxihuanxuexizhongwen") }
        val ms = (System.nanoTime() - t0) / 1e6 / 500
        assertTrue(ms < 10.0, "$ms ms por sugestão")
    }
}
