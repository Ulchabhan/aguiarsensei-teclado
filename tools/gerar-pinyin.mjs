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

// Prioridade do curso: PALAVRAS do vocabulário oficial HSK 1–3 do site (VocabularyDashboard.tsx) vêm
// antes das outras da mesma chave, HSK 1 antes de 2 antes de 3, se a leitura bate ("liu": 六 antes de
// 刘; "si": 四 antes de 死; "lianxi": 练习 antes de 联系). Só palavras: caractere que no curso só aparece
// dentro de palavra (衬 de 衬衫, 诉 de 告诉) não sobe. O resto segue a frequência do rime; acima do HSK 3
// a ordem não muda (a frequência geral já serve).
const NIVEL_MAX = 3
const semTom = (py) => py.normalize('NFD').replace(/[\u0300\u0301\u0304\u030C]/g, '').replace(/u\u0308/g, 'v')
  .normalize('NFC').toLowerCase().replace(/[\s'’-]/g, '')
const nivelPar = new Map() // "chave\tpalavra" → nível HSK
{
  const vocab = fs.readFileSync(path.join(raiz, '..', 'Aguiarsensei', 'src', 'components', 'VocabularyDashboard.tsx'), 'utf8')
  for (const m of vocab.matchAll(/level:\s*(\d+),\s*word:\s*'([^']+)',\s*pinyin:\s*'([^']+)'/g)) {
    const nv = Number(m[1])
    if (nv > NIVEL_MAX) continue
    const ws = m[2].split(/\s*[/／]\s*/)
    const ps = m[3].split(/\s*[/／]\s*/)
    ws.forEach((w, i) => {
      const par = semTom(ps[i] ?? ps[0]) + '\t' + w
      nivelPar.set(par, Math.min(nivelPar.get(par) ?? 9, nv))
    })
  }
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

// Palavra do curso que o rime não tem: entra com peso mínimo (a prioridade do curso a põe na frente).
let faltavam = 0
for (const par of nivelPar.keys()) {
  const [k, w] = par.split('\t')
  if (!/^[a-z]+$/.test(k)) continue
  if (!porChave.has(k)) porChave.set(k, new Map())
  if (!porChave.get(k).has(w)) { porChave.get(k).set(w, 1); faltavam++ }
}

let mudou = 0
const linhas = [...porChave.entries()]
  .sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
  .map(([k, m]) => {
    const curso = (w) => nivelPar.get(k + '\t' + w) ?? 9
    const antes = [...m.entries()].sort((a, b) => b[1] - a[1])[0][0]
    const ws = [...m.entries()].sort((a, b) => curso(a[0]) - curso(b[0]) || b[1] - a[1]).slice(0, MAX_POR_CHAVE)
    if (ws[0][0] !== antes) mudou++
    return `${k}\t${ws[0][1]}\t${ws.map((e) => e[0]).join(' ')}`
  })
const cab = '# pinyin (sem tom, sem espaço; ü = v) → peso → palavras, mais frequente primeiro. rime-pinyin-simp (Apache 2.0); vocabulário HSK 1–3 do curso na frente. Gerado por tools/gerar-pinyin.mjs.\n'
fs.writeFileSync(saida, cab + linhas.join('\n') + '\n')
console.log(`${nivelPar.size} pares do curso (HSK 1–${NIVEL_MAX}), ${faltavam} acrescentados, ${mudou} chaves com outro 1º lugar; ${linhas.length} chaves, ${n} palavras; ${(fs.statSync(saida).size / 1024).toFixed(0)} KB`)
