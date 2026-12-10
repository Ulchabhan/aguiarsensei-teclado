// Gera as linhas centrais dos traços (ordem e direção) dos caracteres do curso,
// para o verificador de ordem dos traços do teclado.
//
// Uso: node tools/gerar-tracos.mjs <pasta do pacote hanzi-writer-data> <kanjivg.xml>
//   hanzi-writer-data: `npm pack hanzi-writer-data` e descompactar (pasta "package").
//   KanjiVG: kanjivg-AAAAMMDD.xml.gz de https://github.com/KanjiVG/kanjivg/releases (descompactado).
//
// Saída em app/src/main/assets/aguiarsensei/:
//   tracos-zh.txt  (Make Me a Hanzi via hanzi-writer-data — Arphic Public License)
//   tracos-ja.txt  (KanjiVG — CC BY-SA 3.0; kana incluídos)
// Formato: uma linha por caractere: `字<TAB>traço|traço|…`; cada traço são 12 pontos
// reamostrados por comprimento, "xxyy" com x e y de 00 a 99 (caixa 0..1, y para baixo).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [hwdDir, kvgXml] = process.argv.slice(2)
if (!hwdDir || !kvgXml) {
  console.error('uso: node tools/gerar-tracos.mjs <hanzi-writer-data/package> <kanjivg.xml>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')
const N = 12

const lerLista = (f) => [...fs.readFileSync(path.join(assets, f), 'utf8').replace(/\s/g, '')]

function reamostrar(pts, n = N) {
  if (pts.length === 1) return Array(n).fill(pts[0])
  const acum = [0]
  for (let i = 1; i < pts.length; i++) acum.push(acum[i - 1] + Math.hypot(pts[i][0] - pts[i - 1][0], pts[i][1] - pts[i - 1][1]))
  const total = acum[acum.length - 1] || 1
  const out = []
  let j = 0
  for (let k = 0; k < n; k++) {
    const alvo = (total * k) / (n - 1)
    while (j < pts.length - 2 && acum[j + 1] < alvo) j++
    const seg = acum[j + 1] - acum[j] || 1
    const t = Math.min(1, Math.max(0, (alvo - acum[j]) / seg))
    out.push([pts[j][0] + (pts[j + 1][0] - pts[j][0]) * t, pts[j][1] + (pts[j + 1][1] - pts[j][1]) * t])
  }
  return out
}

const q = (v) => String(Math.max(0, Math.min(99, Math.round(v * 99)))).padStart(2, '0')
const codificar = (tracos) => tracos.map((t) => reamostrar(t).map(([x, y]) => q(x) + q(y)).join('')).join('|')

// Pontos de um "d" de SVG (só os comandos que o KanjiVG usa: M L H V C S Z, absolutos e relativos).
function amostrarPath(d) {
  const toks = d.match(/[a-zA-Z]|-?\d*\.?\d+(?:e-?\d+)?/g)
  const pts = []
  let i = 0, cmd = '', x = 0, y = 0, cx2 = 0, cy2 = 0, ultimoC = false
  const num = () => parseFloat(toks[i++])
  const bez = (x0, y0, x1, y1, x2, y2, x3, y3) => {
    for (let s = 1; s <= 8; s++) {
      const t = s / 8, u = 1 - t
      pts.push([u * u * u * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * x3, u * u * u * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * y3])
    }
  }
  while (i < toks.length) {
    if (/[a-zA-Z]/.test(toks[i])) cmd = toks[i++]
    const rel = cmd === cmd.toLowerCase()
    const ox = rel ? x : 0, oy = rel ? y : 0
    switch (cmd.toUpperCase()) {
      case 'M': x = ox + num(); y = oy + num(); pts.push([x, y]); cmd = rel ? 'l' : 'L'; ultimoC = false; break
      case 'L': x = ox + num(); y = oy + num(); pts.push([x, y]); ultimoC = false; break
      case 'H': x = (rel ? x : 0) + num(); pts.push([x, y]); ultimoC = false; break
      case 'V': y = (rel ? y : 0) + num(); pts.push([x, y]); ultimoC = false; break
      case 'C': {
        const x1 = ox + num(), y1 = oy + num(), x2 = ox + num(), y2 = oy + num(), x3 = ox + num(), y3 = oy + num()
        bez(x, y, x1, y1, x2, y2, x3, y3); cx2 = x2; cy2 = y2; x = x3; y = y3; ultimoC = true; break
      }
      case 'S': {
        const x1 = ultimoC ? 2 * x - cx2 : x, y1 = ultimoC ? 2 * y - cy2 : y
        const x2 = ox + num(), y2 = oy + num(), x3 = ox + num(), y3 = oy + num()
        bez(x, y, x1, y1, x2, y2, x3, y3); cx2 = x2; cy2 = y2; x = x3; y = y3; ultimoC = true; break
      }
      case 'Z': cmd = ''; break
      default: throw new Error(`comando SVG não tratado: ${cmd} em ${d}`)
    }
    if (cmd === '') break
  }
  return pts
}

// ── Chinês: medianas do Make Me a Hanzi (caixa 1024, y para cima com base em 900).
// Radicais entram também (幺, 厶…): o aluno pode escrevê-los e o reconhecimento os aceita.
const radicais = lerLista('radicais.txt')
const zh = [...new Set([...lerLista('caracteres-zh.txt'), ...radicais])]
const linhasZh = []
const faltaZh = []
for (const c of zh) {
  const f = path.join(hwdDir, `${c}.json`)
  if (!fs.existsSync(f)) { faltaZh.push(c); continue }
  const { medians } = JSON.parse(fs.readFileSync(f, 'utf8'))
  linhasZh.push(`${c}\t${codificar(medians.map((m) => m.map(([x, y]) => [x / 1024, (900 - y) / 1024])))}`)
}

// ── Japonês: KanjiVG (caixa 109, y para baixo). Só o grupo principal (sem variantes "-Kaisho" etc.).
const xml = fs.readFileSync(kvgXml, 'utf8')
const kvg = new Map()
for (const m of xml.matchAll(/<kanji id="kvg:kanji_([0-9a-f]+)">([\s\S]*?)<\/kanji>/g)) {
  const cp = parseInt(m[1], 16)
  const paths = [...m[2].matchAll(/<path id="kvg:[0-9a-f]+-s(\d+)"[^>]*? d="([^"]+)"/g)].map((p) => [Number(p[1]), p[2]])
  paths.sort((a, b) => a[0] - b[0])
  kvg.set(String.fromCodePoint(cp), paths.map(([, d]) => amostrarPath(d).map(([x, y]) => [x / 109, y / 109])))
}
const kana = []
for (let cp = 0x3041; cp <= 0x3096; cp++) kana.push(String.fromCodePoint(cp))
for (let cp = 0x30a1; cp <= 0x30fa; cp++) kana.push(String.fromCodePoint(cp))
const ja = [...new Set([...kana, ...lerLista('caracteres-ja.txt'), ...radicais])]
const linhasJa = []
const faltaJa = []
for (const c of ja) {
  const t = kvg.get(c)
  if (!t || !t.length) { faltaJa.push(c); continue }
  linhasJa.push(`${c}\t${codificar(t)}`)
}

const cabZh = '# Traços (linha central, em ordem) — Make Me a Hanzi / hanzi-writer-data, Arphic Public License. Gerado por tools/gerar-tracos.mjs.\n'
const cabJa = '# Traços (linha central, em ordem) — KanjiVG (Ulrich Apel e colaboradores), CC BY-SA 3.0. Gerado por tools/gerar-tracos.mjs.\n'
fs.writeFileSync(path.join(assets, 'tracos-zh.txt'), cabZh + linhasZh.join('\n') + '\n')
fs.writeFileSync(path.join(assets, 'tracos-ja.txt'), cabJa + linhasJa.join('\n') + '\n')
console.log(`zh: ${linhasZh.length} (sem dados: ${faltaZh.length})`)
console.log(`ja: ${linhasJa.length} (sem dados: ${faltaJa.length})`)
