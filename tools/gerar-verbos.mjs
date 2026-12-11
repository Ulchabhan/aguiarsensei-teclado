// Gera a lista de verbos e adjetivos -i do teclado (conjugação no modo japonês).
//
// Uso: node tools/gerar-verbos.mjs <jmdict-eng-common-*.json>
//   Rodar DEPOIS de tools/gerar-kana-kanji.mjs: a ordem das palavras de cada leitura vem de
//   kana-kanji.txt (vocabulário do curso primeiro); o JMdict (EDRDG, CC BY-SA 4.0) dá a CLASSE.
//
// Saída: app/src/main/assets/aguiarsensei/verbos-ja.txt — "leitura<TAB>classe<TAB>palavra1 palavra2 …"
// Classes: v1 (ichidan), v5k v5g v5s v5t v5n v5b v5m v5r v5u (godan pela última sílaba),
//   v5k-s (行く: いって), v5r-i (ある), v5aru (いらっしゃる…), vk (来る), vss (verbo em -する),
//   vs (substantivo que vira verbo com する: 勉強 → 勉強します), adj-i (高い).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const arqJm = process.argv[2]
if (!arqJm) {
  console.error('uso: node tools/gerar-verbos.mjs <jmdict-eng-common-*.json>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei')
const saida = path.join(assets, 'verbos-ja.txt')

const HAN = /\p{Script=Han}/u
const SO_HIRAGANA = /^[ぁ-ゖー]+$/u
const RUINS = new Set(['iK', 'oK', 'rK', 'ateji', 'io', 'sK'])

// Ordem de cada palavra na sua leitura em kana-kanji.txt (menor = melhor).
const ordem = new Map()
for (const l of fs.readFileSync(path.join(assets, 'kana-kanji.txt'), 'utf8').split('\n')) {
  if (!l || l.startsWith('#')) continue
  const [r, ws] = l.split('\t')
  ws.split(' ').forEach((w, i) => ordem.set(r + '\t' + w, i))
}

const CLASSE = {
  v1: 'v1', 'v1-s': 'v1', v5k: 'v5k', 'v5k-s': 'v5k-s', v5g: 'v5g', v5s: 'v5s', v5t: 'v5t', v5n: 'v5n',
  v5b: 'v5b', v5m: 'v5m', v5r: 'v5r', 'v5r-i': 'v5r-i', v5u: 'v5u', 'v5u-s': 'v5u', v5aru: 'v5aru',
  vk: 'vk', 'vs-i': 'vss', 'vs-s': 'vss', vs: 'vs', 'adj-i': 'adj-i',
}

// Palavras do curso (site irmão): um verbo "normalmente em kana" só entra se o curso o escreve com kanji
// (分かる, 出来る, 頂く entram; 有る, 成る, 下さる, 貰う não — ninguém escreve 有ります).
const dados = path.join(raiz, '..', 'Aguiarsensei', 'src', 'data')
const doCurso = new Set() // palavras
const parCurso = new Set() // "leitura\tpalavra" (入る conta para はいる, não para いる)
for (const arq of ['n5-vocab.ts', 'n4-vocab.ts', 'n3-vocab.ts', 'ja-extra-compounds.ts']) {
  for (const m of fs.readFileSync(path.join(dados, arq), 'utf8').matchAll(/word:\s*'([^']+)',\s*furigana:\s*'([^']+)'/g)) {
    const ws = m[1].split(/\s*[/・、]\s*/)
    const rs = m[2].split(/\s*[/・、]\s*/)
    ws.forEach((w, i) => { doCurso.add(w); parCurso.add((rs[i] ?? rs[0]) + '\t' + w) })
  }
}
// Leituras que quase sempre são kana como verbo/auxiliar (〜ています, 〜になります, 〜ております…):
// ficam de fora mesmo que o curso tenha um homófono com kanji.
const LINHA_E = { く: 'け', ぐ: 'げ', す: 'せ', つ: 'て', ぬ: 'ね', ぶ: 'べ', む: 'め', る: 'れ', う: 'え' }
const SEMPRE_KANA = new Set(['なる', 'いる', 'おる', 'ある', 'する', 'くれる', 'しまう', 'もらう', 'くださる', 'ござる', 'いらっしゃる'])

/** "leitura\tclasse" → Map(palavra → nota) */
const lista = new Map()
const jm = JSON.parse(fs.readFileSync(arqJm, 'utf8'))
const ehVerbo = (w) => w.sense.some((s) => s.partOfSpeech.some((p) => CLASSE[p] && p !== 'vs'))
// Leituras em que o verbo/adjetivo mais comum se escreve em kana (いる, なる, ある, する, くれる…):
// a leitura INTEIRA fica de fora, senão "います" viraria 射ます e "なります" 鳴ります.
const soKana = new Set()
for (const w of jm.words) {
  if (!ehVerbo(w) || !w.sense[0]?.misc.includes('uk') || w.kanji.some((k) => doCurso.has(k.text))) continue
  for (const r of w.kana) if (r.common) soKana.add(r.text)
}
for (const w of jm.words) {
  if (w.sense[0]?.misc.includes('uk') && !w.kanji.some((k) => doCurso.has(k.text))) continue
  const classes = new Set()
  for (const s of w.sense) for (const p of s.partOfSpeech) if (CLASSE[p]) classes.add(CLASSE[p])
  if (!classes.size) continue
  for (const k of w.kanji) {
    if (!k.common || k.tags.some((t) => RUINS.has(t))) continue
    for (const r of w.kana) {
      if (!r.common || r.tags.some((t) => RUINS.has(t))) continue
      if (!(r.appliesToKanji.includes('*') || r.appliesToKanji.includes(k.text))) continue
      if (!SO_HIRAGANA.test(r.text) || !HAN.test(k.text)) continue
      if (SEMPRE_KANA.has(r.text)) continue
      if (soKana.has(r.text) && !parCurso.has(r.text + '\t' + k.text)) continue
      for (const c of classes) {
        // Godan cujo potencial colide com uma leitura sempre em kana (繰る → くれる: "くれます" viraria 繰れます).
        if (c.startsWith('v5') && SEMPRE_KANA.has(r.text.slice(0, -1) + (LINHA_E[r.text.slice(-1)] ?? '') + 'る')) continue
        // Verbo em -する é guardado com する; substantivo "vs" sem ele.
        if (c === 'vs' && (k.text.endsWith('する') || r.text.endsWith('する'))) continue
        if (c === 'vss' && !(k.text.endsWith('する') && r.text.endsWith('する'))) continue
        const chave = r.text + '\t' + c
        if (!lista.has(chave)) lista.set(chave, new Map())
        const nota = ordem.get(r.text + '\t' + k.text) ?? 100 + k.text.length
        const m = lista.get(chave)
        if (!m.has(k.text) || m.get(k.text) > nota) m.set(k.text, nota)
      }
    }
  }
}

const linhas = [...lista.entries()]
  .sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
  .map(([ch, m]) => ch + '\t' + [...m.entries()].sort((a, b) => a[1] - b[1]).slice(0, 6).map((e) => e[0]).join(' '))
const cab = `# Verbos e adjetivos -i: leitura<TAB>classe<TAB>palavras (melhor primeiro). Classe do JMdict comum (EDRDG, CC BY-SA 4.0, ${jm.dictDate}); ordem de kana-kanji.txt. Gerado por tools/gerar-verbos.mjs.\n`
fs.writeFileSync(saida, cab + linhas.join('\n') + '\n')
const porClasse = {}
for (const k of lista.keys()) { const c = k.split('\t')[1]; porClasse[c] = (porClasse[c] ?? 0) + 1 }
console.log(`${soKana.size} leituras só em kana; ${linhas.length} linhas; ${(fs.statSync(saida).size / 1024).toFixed(0)} KB`, porClasse)
