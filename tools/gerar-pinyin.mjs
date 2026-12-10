// Gera o dicionário pinyin → hanzi do teclado (modo chinês).
//
// Uso: node tools/gerar-pinyin.mjs <pinyin_simp.dict.yaml>
//   Fonte: rime-pinyin-simp (https://github.com/rime/rime-pinyin-simp), licença Apache 2.0,
//   derivado do PinyinIME do Android (AOSP). Traz palavra, pinyin sem tom e um peso de frequência.
//   Caracteres do curso (HSK do site irmão ../Aguiarsensei) com peso 0 recebem um peso mínimo,
//   para nunca sumirem.
//
// Saída: app/src/main/assets/aguiarsensei/pinyin.txt — "pinyin-sem-espaço<TAB>peso-máximo<TAB>palavra palavra …"
// (palavras da mais para a menos frequente; "ü" escrito como "v", como nos teclados chineses).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const arq = process.argv[2]
if (!arq) {
  console.error('uso: node tools/gerar-pinyin.mjs <pinyin_simp.dict.yaml>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const dados = path.join(raiz, '..', 'Aguiarsensei', 'src', 'data')
const saida = path.join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei', 'pinyin.txt')
const MAX_POR_CHAVE = 12

const doCurso = new Set()
for (const f of ['hsk.ts', 'hsk-dict.ts']) {
  for (const m of fs.readFileSync(path.join(dados, f), 'utf8').matchAll(/\p{Script=Han}/gu)) doCurso.add(m[0])
}

const porChave = new Map()
let n = 0
for (const linha of fs.readFileSync(arq, 'utf8').split('\n')) {
  const partes = linha.split('\t')
  if (partes.length < 3 || linha.startsWith('#')) continue
  const [w, py, pesoTxt] = partes
  let peso = Number(pesoTxt) || 0
  if (!/^\p{Script=Han}+$/u.test(w)) continue
  if (peso === 0 && !(w.length === 1 && doCurso.has(w))) continue // raríssimas e fora do curso
  if (peso === 0) peso = 1
  const chave = py.replace(/ /g, '').replace(/ü/g, 'v')
  if (!/^[a-z]+$/.test(chave)) continue
  if (!porChave.has(chave)) porChave.set(chave, new Map())
  const m = porChave.get(chave)
  m.set(w, Math.max(m.get(w) ?? 0, peso))
  n++
}

const linhas = [...porChave.entries()]
  .sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
  .map(([k, m]) => {
    const ws = [...m.entries()].sort((a, b) => b[1] - a[1]).slice(0, MAX_POR_CHAVE)
    return `${k}\t${ws[0][1]}\t${ws.map((e) => e[0]).join(' ')}`
  })
const cab = '# pinyin (sem tom, sem espaço; ü = v) → peso → palavras, mais frequente primeiro. rime-pinyin-simp (Apache 2.0). Gerado por tools/gerar-pinyin.mjs.\n'
fs.writeFileSync(saida, cab + linhas.join('\n') + '\n')
console.log(`${linhas.length} chaves, ${n} palavras; ${(fs.statSync(saida).size / 1024).toFixed(0)} KB`)
