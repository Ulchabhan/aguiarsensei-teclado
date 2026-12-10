// Gera o dicionário de conversão kana → kanji do teclado (modo japonês).
//
// Uso: node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>
//   1) Vocabulário do curso (site irmão ../Aguiarsensei: n5/n4/n3-vocab.ts e ja-extra-compounds.ts) vem PRIMEIRO.
//   2) JMdict "common" (EDRDG, CC BY-SA 4.0, via jmdict-simplified https://github.com/scriptin/jmdict-simplified)
//      completa. Sem frequência no arquivo: entre homófonos ganha o que usa kanji de nível JLPT mais básico
//      (listas n5…n1-kanji.ts do site); palavras marcadas "normalmente em kana" (uk) ficam por último.
//
// Saída: app/src/main/assets/aguiarsensei/kana-kanji.txt — "leitura<TAB>palavra1 palavra2 …" (melhor primeiro).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const arqJm = process.argv[2]
if (!arqJm) {
  console.error('uso: node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const dados = path.join(raiz, '..', 'Aguiarsensei', 'src', 'data')
const saida = path.join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei', 'kana-kanji.txt')

const HAN = /\p{Script=Han}/u
const SO_HIRAGANA = /^[ぁ-ゖー]+$/u
const MAX_POR_LEITURA = 10

// Nível JLPT de cada kanji (1 = N5 … 5 = N1; fora das listas = 6).
const nivel = new Map()
;['n5', 'n4', 'n3', 'n2', 'n1'].forEach((n, i) => {
  for (const m of fs.readFileSync(path.join(dados, `${n}-kanji.ts`), 'utf8').matchAll(/\p{Script=Han}/gu)) {
    if (!nivel.has(m[0])) nivel.set(m[0], i + 1)
  }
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
;[['n5-vocab.ts', 0], ['n4-vocab.ts', 1000], ['n3-vocab.ts', 2000], ['ja-extra-compounds.ts', 3000]].forEach(([arq, base]) => {
  const txt = fs.readFileSync(path.join(dados, arq), 'utf8')
  let i = 0
  for (const m of txt.matchAll(/word:\s*'([^']+)',\s*furigana:\s*'([^']+)'/g)) {
    // Algumas entradas trazem variantes "a / b" ou "a・b": cada uma vale.
    const ws = m[1].split(/\s*[/・、]\s*/)
    const fs_ = m[2].split(/\s*[/・、]\s*/)
    ws.forEach((w, k) => por(fs_[k] ?? fs_[0], w, base + i / 10))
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
