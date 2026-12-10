// Gera as listas de palavras (português do Brasil e inglês) para as sugestões do teclado.
//
// Uso: node tools/gerar-palavras.mjs <pasta com pt_br_50k.txt e en_50k.txt> <pasta com as listas "pt" e "en" de palavrões>
//   Frequências: FrequencyWords (Hermit Dave, legendas do OpenSubtitles 2018) — CC BY-SA 4.0
//     https://github.com/hermitdave/FrequencyWords (content/2018/pt_br e content/2018/en)
//   Filtro: List-of-Dirty-Naughty-Obscene-and-Otherwise-Bad-Words (LDNOOBW) — CC BY 4.0.
//     Só usada para TIRAR palavras; não vai no aplicativo.
//
// Saída em app/src/main/assets/aguiarsensei/: palavras-pt.txt e palavras-en.txt
// Formato: uma palavra por linha, da mais frequente para a menos (a posição é a frequência).
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [freqDir, ruinsDir] = process.argv.slice(2)
if (!freqDir || !ruinsDir) {
  console.error('uso: node tools/gerar-palavras.mjs <pasta FrequencyWords> <pasta LDNOOBW>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')

const LIMITE = { pt: 40000, en: 30000 }
const MIN_CONTAGEM = 30 // abaixo disso é quase sempre nome próprio ou erro de legenda

function ruins(arq) {
  const s = new Set()
  for (const l of fs.readFileSync(arq, 'utf8').split('\n')) {
    const w = l.trim().toLowerCase()
    if (w && !w.includes(' ')) s.add(w)
  }
  return s
}

function gerar(lingua, arqFreq, arqRuins, valida, ajustar) {
  const proibidas = ruins(arqRuins)
  const saida = []
  const vistas = new Set()
  const linhas = fs.readFileSync(arqFreq, 'utf8').split('\n').map((l) => l.trim().split(' ')).filter(([w, n]) => w && Number(n) >= MIN_CONTAGEM)
  // Grafias que só diferem no acento ("você" e "voçê"): a muito mais rara (1/40) é erro de legenda.
  const semAcento = (w) => w.normalize('NFD').replace(/\p{Mn}/gu, '')
  const maior = new Map()
  for (const [w, n] of linhas) {
    const k = semAcento(w.toLowerCase())
    maior.set(k, Math.max(maior.get(k) ?? 0, Number(n)))
  }
  for (const [w0, n] of linhas) {
    const w = w0.toLowerCase()
    if (!valida(w)) continue
    if (Number(n) * 40 < maior.get(semAcento(w))) continue
    // Palavrão, também no plural/feminino simples.
    const raizes = [w, w.replace(/s$/, ''), w.replace(/a$/, 'o'), w.replace(/as$/, 'o')]
    if (raizes.some((r) => proibidas.has(r))) continue
    const final = ajustar(w)
    if (vistas.has(final)) continue
    vistas.add(final)
    saida.push(final)
    if (saida.length >= LIMITE[lingua]) break
  }
  const cab = `# Palavras (${lingua}) por frequência — FrequencyWords (Hermit Dave), CC BY-SA 4.0. Gerado por tools/gerar-palavras.mjs.\n`
  fs.writeFileSync(path.join(assets, `palavras-${lingua}.txt`), cab + saida.join('\n') + '\n')
  console.log(`${lingua}: ${saida.length} palavras (removidas ${proibidas.size} da lista de palavrões)`)
}

// Português: letras (com acento), hífen interno (guarda-chuva, disse-me). Pelo menos 2 letras, exceto "a", "o", "e", "é", "à".
const LETRAS_PT = /^[a-záàâãéêíóôõúüç]+(-[a-záàâãéêíóôõúüç]+)*$/
gerar('pt', path.join(freqDir, 'pt_br_50k.txt'), path.join(ruinsDir, 'pt'),
  // Restos de código HTML nas legendas ("vocecirc", "natilde", "eacute") ficam de fora; "Matilde" é nome próprio.
  (w) => LETRAS_PT.test(w) && (w.length >= 2 || ['a', 'o', 'e', 'é', 'à'].includes(w)) && !/[aeiouc](acute|circ|tilde|cedil|grave|uml)$/.test(w),
  (w) => w)

// Inglês: letras e apóstrofo interno (don't, I'm). "i" e "i'm"… com I maiúsculo.
const LETRAS_EN = /^[a-z]+('[a-z]+)?$/
gerar('en', path.join(freqDir, 'en_50k.txt'), path.join(ruinsDir, 'en'),
  (w) => LETRAS_EN.test(w) && (w.length >= 2 || ['a', 'i'].includes(w)),
  (w) => (w === 'i' || w.startsWith("i'") ? 'I' + w.slice(1) : w))
