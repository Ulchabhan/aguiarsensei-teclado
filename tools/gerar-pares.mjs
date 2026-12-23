// Gera os pares de palavras do português (qual palavra costuma vir depois de qual) para o
// contexto da frase no teclado: previsão da próxima palavra e desempate da correção automática.
//
// Uso: node tools/gerar-pares.mjs <por_sentences.tsv> [pt]   ou   node tools/gerar-pares.mjs <eng_sentences.tsv> en
//   (0.1.17: o inglês também tem pares, das frases em inglês do Tatoeba, mesma licença)
//   Frases: Tatoeba (https://tatoeba.org/pt-br/downloads), arquivo por língua "por_sentences.tsv"
//   (https://downloads.tatoeba.org/exports/per_language/por/por_sentences.tsv.bz2, descompactado).
//   Licença das frases: CC BY 2.0 FR. Só as contagens de pares vão no aplicativo, não as frases.
//
// Saída: app/src/main/assets/aguiarsensei/pares-pt.txt
// Formato: uma linha por palavra anterior: "anterior<TAB>seguinte:contagem seguinte:contagem …",
// as seguintes da mais comum para a menos. Só entram palavras de palavras-pt.txt (sem palavrões),
// pares vistos pelo menos MIN vezes, e até POR_PALAVRA seguintes por palavra.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [frasesArq, lingua = 'pt'] = process.argv.slice(2)
if (!frasesArq) {
  console.error('uso: node tools/gerar-pares.mjs <por_sentences.tsv>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')

const MIN = lingua === "en" ? 3 : 2 // o inglês tem 4× mais frases: corta mais pares raros
// Nomes que o Tatoeba repete em milhares de frases ("Tom", "Mary") distorceriam a previsão.
const FORA = new Set(["tom", "mary", "john", "maria", "sami", "layla"])
const POR_PALAVRA = 40

const vocab = new Set(
  fs.readFileSync(path.join(assets, `palavras-${lingua}.txt`), 'utf8').split('\n')
    .map((l) => l.trim().toLowerCase()).filter((l) => l && !l.startsWith('#')),
)

// Início de frase vira "<s>" (previsão da primeira palavra e maiúscula no começo).
const INICIO = '<s>'
const contagem = new Map() // anterior -> Map(seguinte -> n)
let frases = 0
for (const linha of fs.readFileSync(frasesArq, 'utf8').split('\n')) {
  const texto = linha.split('\t')[2]?.replace(/’/g, "'")
  if (!texto) continue
  frases++
  // Cada trecho entre pontuações é uma sequência; a vírgula também corta o par.
  for (const trecho of texto.toLowerCase().split(/[.,;:!?…"“”()«»\-–—]+/)) {
    const ws = trecho.match(/[\p{L}]+(?:['’][\p{L}]+)*/gu)
    if (!ws) continue
    let ant = trecho === texto.toLowerCase().split(/[.,;:!?…"“”()«»\-–—]+/)[0] ? INICIO : null
    for (const w of ws) {
      if (!vocab.has(w) || FORA.has(w)) { ant = null; continue }
      if (ant) {
        let m = contagem.get(ant)
        if (!m) contagem.set(ant, (m = new Map()))
        m.set(w, (m.get(w) || 0) + 1)
      }
      ant = w
    }
  }
}

const linhas = []
let pares = 0
for (const [ant, m] of [...contagem.entries()].sort((a, b) => (a[0] < b[0] ? -1 : 1))) {
  const seg = [...m.entries()].filter(([, n]) => n >= MIN).sort((a, b) => b[1] - a[1]).slice(0, POR_PALAVRA)
  if (!seg.length) continue
  pares += seg.length
  linhas.push(`${ant}\t${seg.map(([w, n]) => `${w}:${n}`).join(' ')}`)
}
const cab = `# Pares de palavras (${lingua}) — contagens a partir das frases do Tatoeba (CC BY 2.0 FR). Gerado por tools/gerar-pares.mjs.`
fs.writeFileSync(path.join(assets, `pares-${lingua}.txt`), [cab, ...linhas].join('\n') + '\n')
console.log(`frases ${frases}, palavras anteriores ${linhas.length}, pares ${pares}`)
