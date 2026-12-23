// Gera trocas-en.txt (Aguiarsensei_teclado 0.1.17): palavras do inglês que existem com e sem apóstrofo,
// ou que se confundem pelo som ("its"/"it's", "your"/"you're", "then"/"than", "there"/"their"), decididas
// pelas palavras vizinhas. Mesmo modelo e mesma exigência de precisão de tools/gerar-acentos.mjs, no
// mesmo formato (lido pela classe Acentos).
//
// Uso: node tools/gerar-trocas-en.mjs <eng_sentences.tsv do Tatoeba> (CC BY 2.0 FR; só contagens vão no aplicativo)
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [frasesArq] = process.argv.slice(2)
if (!frasesArq) { console.error('uso: node tools/gerar-trocas-en.mjs <eng_sentences.tsv>'); process.exit(1) }
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')

const PRECISAO = 0.985
const ESTRAGO = 0.002 // metade do português: no teste, palavra certa estragada passava do que o ajuste mostrava
/** Digitada → a outra forma (como deve sair escrita). */
// Fora de propósito: "ill", "lets", "wed", "shell", "hell" (poucos exemplos no Tatoeba; "I feel ill" virava "I'll").
const PARES = [['its', "it's"], ['were', "we're"], ['well', "we'll"], ['your', "you're"], ['then', 'than'],
  ['than', 'then'], ['there', 'their'], ['their', 'there'], ['whose', "who's"], ['id', "I'd"], ['loose', 'lose']]
const textos = fs.readFileSync(frasesArq, 'utf8').split('\n').map((l) => l.split('\t')[2]).filter(Boolean)
const frases = textos.map((s) => s.replace(/’/g, "'").toLowerCase().match(/\p{L}+(?:'\p{L}+)*|[.,;:!?…]/gu) ?? [])
const grupo = (i) => (i % 10 === 3 ? 'ajuste' : i % 10 === 7 ? 'teste' : 'treino')
const comAcento = new Map(PARES.map(([u, c]) => [u, c.toLowerCase()]))
const escrita = new Map(PARES.map(([u, c]) => [u, c]))
// Uma palavra pode ser exemplo positivo de mais de um par ("there" é a certa de "their" e a errada de "there").
const positivos = new Map()
for (const [u, c] of comAcento) { if (!positivos.has(c)) positivos.set(c, []); positivos.get(c).push(u) }
const FIM = '§' // pontuação ou fim
const esq = (f, i) => (i === 0 ? '<s>' : f[i - 1] === ',' ? ',' : /^\p{L}/u.test(f[i - 1]) ? f[i - 1] : '<s>')
const dir = (f, i) => (f[i + 1] && /^\p{L}/u.test(f[i + 1]) ? f[i + 1] : FIM)
/** Chama fn(u, ehAcentuada, frase, i) para cada ocorrência dos pares. */
function cada(g, fn) {
  frases.forEach((f, n) => {
    if (grupo(n) !== g) return
    f.forEach((w, i) => { for (const u of positivos.get(w) ?? []) fn(u, 1, f, i); if (comAcento.has(w)) fn(w, 0, f, i) })
  })
}
const M = new Map([...comAcento.keys()].map((u) => [u, { n: [0, 0], e: new Map(), d: new Map() }]))
const soma = (m, k, y) => { let c = m.get(k); if (!c) m.set(k, (c = [0, 0])); c[y]++ }
cada('treino', (u, y, f, i) => { const m = M.get(u); m.n[y]++; soma(m.e, esq(f, i), y); soma(m.d, dir(f, i), y) })

const K = 4 // suavização: contexto raro puxa pouco
const modelo = new Map()
for (const [u, m] of M) {
  const p = (m.n[1] + 0.5) / (m.n[0] + m.n[1] + 1)
  const logit = (x) => Math.log(x / (1 - x))
  const lado = (t) => new Map([...t].filter(([, [a, b]]) => a + b >= 2)
    .map(([k, [a, b]]) => [k, Math.round((logit((b + K * p) / (a + b + K)) - logit(p)) * 10) / 10, a + b])
    .filter(([, v]) => Math.abs(v) >= 0.3).sort((a, b) => b[2] - a[2]).slice(0, 500).map(([k, v]) => [k, v]))
  modelo.set(u, { base: Math.round(logit(p) * 10) / 10, e: lado(m.e), d: lado(m.d), t1: 3.5, t2: 2.5 })
}
// Limites de cada par.
const obs = new Map()
cada('ajuste', (u, y, f, i) => {
  const m = modelo.get(u), n1 = m.base + (m.e.get(esq(f, i)) ?? 0)
  if (!obs.has(u)) obs.set(u, [])
  obs.get(u).push([n1, n1 + (m.d.get(dir(f, i)) ?? 0), y])
})
for (const [u, m] of modelo) {
  const o = obs.get(u) ?? []
  const menor = (col, piso) => {
    for (let t = piso; t < 9; t += 0.25) {
      let certas = 0, erradas = 0, tot0 = 0
      for (const x of o) { if (!x[2]) tot0++; if (x[col] > t) x[2] ? certas++ : erradas++ }
      // 0.1.17: no inglês também nunca mais de 2% das palavras certas ("I feel ill" não vira "I feel I'll").
      if (!erradas || (certas / (certas + erradas) >= PRECISAO && erradas <= 0.02 * tot0 && (tot0 < 250 || erradas / tot0 <= ESTRAGO))) return t
    }
    return 99
  }
  m.t1 = menor(0, 2.5); m.t2 = menor(1, 2)
}
// Relatório em frases que não serviram para nada acima.
const R = new Map()
cada('teste', (u, y, f, i) => {
  const m = modelo.get(u), n1 = m.base + (m.e.get(esq(f, i)) ?? 0)
  const troca = n1 > m.t1 || n1 + (m.d.get(dir(f, i)) ?? 0) > m.t2
  if (!R.has(u)) R.set(u, [0, 0, 0, 0]); R.get(u)[y * 2 + (troca ? 1 : 0)]++
})
const t = [0, 0, 0, 0]; for (const r of R.values()) r.forEach((v, i) => (t[i] += v))
console.log(`pares ${modelo.size}; trocas certas ${(100 * t[3] / (t[3] + t[1])).toFixed(1)}%, acentos recuperados ${(100 * t[3] / (t[2] + t[3])).toFixed(1)}%, palavras certas trocadas por engano ${(100 * t[1] / (t[0] + t[1])).toFixed(2)}%`)
for (const [u, r] of [...R].sort((a, b) => b[1][2] + b[1][3] - a[1][2] - a[1][3]).slice(0, 16)) {
  const m = modelo.get(u); console.log(`  ${u}→${comAcento.get(u)}: recupera ${(100 * r[3] / (r[2] + r[3])).toFixed(0)}%, enganos ${r[1]} em ${r[0] + r[1]} (limites ${m.t1}/${m.t2})`)
}

const num = (v) => String(Math.round(v * 10))
const lado = (m) => [...m].map(([k, v]) => `${k}:${num(v)}`).join(' ')
const linhas = [...modelo].sort((a, b) => (a[0] < b[0] ? -1 : 1)).map(([u, m]) =>
  [u, escrita.get(u), num(m.base), num(m.t1), num(m.t2), lado(m.e), lado(m.d)].join('\t'))
const cab = `# Trocas do inglês pelo contexto — contagens das frases do Tatoeba (CC BY 2.0 FR). Gerado por tools/gerar-trocas-en.mjs.
# sem acento, com acento, base, limite só com a esquerda, limite com a direita, pesos da esquerda, pesos da direita (tudo ×10)`
fs.writeFileSync(path.join(assets, 'trocas-en.txt'), cab + '\n' + linhas.join('\n') + '\n')
