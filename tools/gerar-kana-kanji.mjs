// Gera o dicionário de conversão kana → kanji do teclado (modo japonês).
//
// Uso: node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>
//   1) Vocabulário do curso (N5, N4, N3 e compostos extras, de tools/curso-do-site.json — exportado pelo site) vem PRIMEIRO.
//   2) JMdict "common" (EDRDG, CC BY-SA 4.0, via jmdict-simplified https://github.com/scriptin/jmdict-simplified)
//      completa. Sem frequência no arquivo: entre homófonos ganha o que usa kanji de nível JLPT mais básico
//      (kanji dos dados de cada nível, no curso-do-site.json); palavras marcadas "normalmente em kana" (uk) ficam por último.
//
// Saída: app/src/main/assets/aguiarsensei/kana-kanji.txt — "leitura<TAB>palavra1 palavra2 …" (melhor primeiro).
import fs from 'node:fs'
import path from 'node:path'
import { lerCurso, raiz, variantes } from './curso.mjs'

const arqJm = process.argv[2]
if (!arqJm) {
  console.error('uso: node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>')
  process.exit(1)
}
const curso = lerCurso()
const saida = path.join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei', 'kana-kanji.txt')

const HAN = /\p{Script=Han}/u
const SO_HIRAGANA = /^[ぁ-ゖー]+$/u
const MAX_POR_LEITURA = 10

// Nível JLPT de cada kanji (1 = N5 … 5 = N1; fora das listas = 6).
const nivel = new Map()
;['n5', 'n4', 'n3', 'n2', 'n1'].forEach((n, i) => {
  for (const c of curso.ja.kanjiNosDados[n]) if (!nivel.has(c)) nivel.set(c, i + 1)
})
const dificuldade = (w) => Math.max(0, ...[...w].filter((c) => HAN.test(c)).map((c) => nivel.get(c) ?? 6))

/** leitura → Map(palavra → nota; menor = melhor) */
const dic = new Map()
function por(leitura, palavra, nota) {
  if (!SO_HIRAGANA.test(leitura) || !HAN.test(palavra)) return
  if (!dic.has(leitura)) dic.set(leitura, new Map())
  const m = dic.get(leitura)
  if (!m.has(palavra) || m.get(palavra) > nota) m.set(palavra, nota)
}

// 1) Curso: N5 (0–), N4 (1000–), N3 (2000–), compostos extras (3000–), na ordem do arquivo.
let doCurso = 0
;[['n5', 0], ['n4', 1000], ['n3', 2000], ['extra', 3000]].forEach(([nv, base]) => {
  let i = 0
  for (const [palavra, leitura, n] of curso.ja.vocab) {
    if (n !== nv) continue
    // Algumas entradas trazem variantes "a / b" ou "a・b": cada uma vale.
    for (const [w, r] of variantes(palavra, leitura)) por(r, w, base + i / 10)
    i++
    doCurso++
  }
})

// 2) JMdict comum.
const jm = JSON.parse(fs.readFileSync(arqJm, 'utf8'))
const RUINS = new Set(['iK', 'oK', 'rK', 'ateji', 'io', 'sK'])
for (const w of jm.words) {
  const uk = w.sense.some((s) => s.misc.includes('uk'))
  for (const k of w.kanji) {
    if (!k.common || k.tags.some((t) => RUINS.has(t))) continue
    for (const r of w.kana) {
      if (!r.common || r.tags.some((t) => RUINS.has(t))) continue
      if (!(r.appliesToKanji.includes('*') || r.appliesToKanji.includes(k.text))) continue
      por(r.text, k.text, 10000 + dificuldade(k.text) * 100 + (uk ? 1000 : 0) + k.text.length)
    }
  }
}

const linhas = [...dic.entries()]
  .sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
  .map(([r, m]) => r + '\t' + [...m.entries()].sort((a, b) => a[1] - b[1]).slice(0, MAX_POR_LEITURA).map((e) => e[0]).join(' '))
const cab = `# Leitura (hiragana) → palavras com kanji, melhor primeiro. Vocabulário do curso Aguiar Sensei + JMdict comum (EDRDG, CC BY-SA 4.0, ${jm.dictDate}). Gerado por tools/gerar-kana-kanji.mjs.\n`
fs.writeFileSync(saida, cab + linhas.join('\n') + '\n')
console.log(`${linhas.length} leituras; ${doCurso} entradas do curso; ${(fs.statSync(saida).size / 1024).toFixed(0)} KB`)
