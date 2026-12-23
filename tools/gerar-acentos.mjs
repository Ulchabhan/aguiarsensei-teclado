// Gera acentos-pt.txt: quando uma palavra sem acento também existe ("esta"/"está", "e"/"é",
// "nos"/"nós"), as palavras vizinhas dizem qual das duas o aluno quis escrever.
//
// Uso: node tools/gerar-acentos.mjs <por_sentences.tsv do Tatoeba> [pasta para as frases de teste]
//   (mesmas frases e licença de tools/gerar-pares.mjs: CC BY 2.0 FR; só contagens vão no aplicativo)
//
// Cada par tem uma nota (logaritmo da chance de ser a forma com acento):
//   nota = base + peso da palavra da esquerda [+ peso da palavra da direita]
// Só troca se a nota passar do limite do par: um para quando só se conhece a esquerda (no espaço),
// outro para quando já se conhece a direita (uma palavra depois). Os limites saem de frases que o
// modelo não viu (1 em 10), exigindo que a troca esteja certa em PRECISAO dos casos; outras
// (1 em 10) servem só para o relatório final.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [frasesArq, testes] = process.argv.slice(2)
if (!frasesArq) { console.error('uso: node tools/gerar-acentos.mjs <por_sentences.tsv>'); process.exit(1) }
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')

const PRECISAO = 0.985
/** De cada 1000 palavras certas sem acento, quantas podem ser trocadas por engano. */
const ESTRAGO = 0.004
// Pares em que a frase vizinha não basta, abreviações e nomes.
// 0.1.16: "a"/"à" e "as"/"às" entram (crase com a palavra seguinte: "vire à direita", "às vezes");
// "tem"/"têm" e "vem"/"vêm" dependem do sujeito, que pode estar longe (regra em Portugues.kt).
const FORA = new Set('tem vem que porque vos ne ta sai cai ramses luis tomas te se por de'.split(' '))

const sem = (w) => w.normalize('NFD').replace(/\p{Mn}/gu, '')
const vocab = new Set(fs.readFileSync(path.join(assets, 'palavras-pt.txt'), 'utf8').split('\n').filter((l) => l && !l.startsWith('#')).map((w) => w.toLowerCase()))
const textos = fs.readFileSync(frasesArq, 'utf8').split('\n').map((l) => l.split('\t')[2]).filter(Boolean)
const frases = textos.map((s) => s.toLowerCase().match(/\p{L}+(?:[-'’]\p{L}+)*|[.,;:!?…]/gu) ?? [])
const grupo = (i) => (i % 10 === 3 ? 'ajuste' : i % 10 === 7 ? 'teste' : 'treino')

const conta = new Map()
frases.forEach((f, i) => { if (grupo(i) === 'treino') for (const w of f) conta.set(w, (conta.get(w) ?? 0) + 1) })
const comAcento = new Map() // sem acento → com acento
for (const w of vocab) {
  const u = sem(w)
  if (u === w || !vocab.has(u) || FORA.has(u) || (conta.get(w) ?? 0) < 15) continue
  if (!comAcento.has(u) || conta.get(w) > conta.get(comAcento.get(u))) comAcento.set(u, w)
}
const semAcento = new Map([...comAcento].map(([u, a]) => [a, u]))

const FIM = '§' // pontuação ou fim
const esq = (f, i) => (i === 0 ? '<s>' : f[i - 1] === ',' ? ',' : /^\p{L}/u.test(f[i - 1]) ? f[i - 1] : '<s>')
const dir = (f, i) => (f[i + 1] && /^\p{L}/u.test(f[i + 1]) ? f[i + 1] : FIM)
/** Chama fn(u, ehAcentuada, frase, i) para cada ocorrência dos pares. */
function cada(g, fn) {
  frases.forEach((f, n) => {
    if (grupo(n) !== g) return
    f.forEach((w, i) => { if (semAcento.has(w)) fn(semAcento.get(w), 1, f, i); else if (comAcento.has(w)) fn(w, 0, f, i) })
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
      if (!erradas || (certas / (certas + erradas) >= PRECISAO && (tot0 < 250 || erradas / tot0 <= ESTRAGO))) return t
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
  [u, comAcento.get(u), num(m.base), num(m.t1), num(m.t2), lado(m.e), lado(m.d)].join('\t'))
const cab = `# Acento pelo contexto (pt) — contagens das frases do Tatoeba (CC BY 2.0 FR). Gerado por tools/gerar-acentos.mjs.
# sem acento, com acento, base, limite só com a esquerda, limite com a direita, pesos da esquerda, pesos da direita (tudo ×10)`
fs.writeFileSync(path.join(assets, 'acentos-pt.txt'), cab + '\n' + linhas.join('\n') + '\n')
// Frases curtas, do grupo de teste, para AcentosTest.
if (testes) {
  const fr = textos.filter((s, i) => grupo(i) === 'teste' && s.length < 60 && !/\d|["“”()]/.test(s) && !/\b(Tom|Mary|Maria)\b/.test(s)).filter((_, i) => i % 9 === 0).slice(0, 1500)
  fs.writeFileSync(path.join(testes, 'frases-pt.txt'), '# Frases do Tatoeba (https://tatoeba.org), CC BY 2.0 FR. Não usadas na geração de acentos-pt.txt.\n' + fr.join('\n') + '\n')
  console.log(`frases de teste: ${fr.length}`)
}
