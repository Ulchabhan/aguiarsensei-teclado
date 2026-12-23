// Gera as listas de palavras (português do Brasil e inglês) para as sugestões do teclado.
//
// Uso: node tools/gerar-palavras.mjs <pasta com pt_br_full.txt e en_50k.txt> <pasta com as listas "pt" e "en" de palavrões> <por_sentences.tsv do Tatoeba> <eng_sentences.tsv do Tatoeba>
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

const [freqDir, ruinsDir, frasesArq, frasesEnArq] = process.argv.slice(2)
if (!freqDir || !ruinsDir) {
  console.error('uso: node tools/gerar-palavras.mjs <pasta FrequencyWords> <pasta LDNOOBW>')
  process.exit(1)
}
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const assets = path.join(raiz, 'app/src/main/assets/aguiarsensei')

const LIMITE = { pt: 40000, en: 30000 }
const MIN_CONTAGEM = 30 // abaixo disso é quase sempre nome próprio ou erro de legenda

/** Na lista de palavrões, mas comuns e inocentes no dia a dia. */
const INOCENTES = new Set('saco aborto amador aranha ariano bissexual borracha braulio burro camisinha cerveja cocaína coito comer consolo corno grelho heroína inferno lésbica mama pinto torneira vibrador heterosexual homosexual'.split(' '))
/** O mesmo que String.hashCode() do Kotlin. */
const codigo = (w) => { let h = 0; for (let i = 0; i < w.length; i++) h = (Math.imul(31, h) + w.charCodeAt(i)) | 0; return h }

function ruins(arq) {
  const s = new Set()
  for (const l of fs.readFileSync(arq, 'utf8').split('\n')) {
    const w = l.trim().toLowerCase()
    if (w && !w.includes(' ') && !INOCENTES.has(w)) s.add(w)
  }
  return s
}

function gerar(lingua, arqFreq, arqRuins, valida, ajustar, posProcessar = null) {
  const proibidas = ruins(arqRuins)
  let saida = []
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
  if (posProcessar) saida = posProcessar(saida, new Map(linhas.map(([w, n]) => [w.toLowerCase(), Number(n)])))
  const cab = `# Palavras (${lingua}) por frequência — FrequencyWords (Hermit Dave), CC BY-SA 4.0. Gerado por tools/gerar-palavras.mjs.\n`
  fs.writeFileSync(path.join(assets, `palavras-${lingua}.txt`), cab + saida.join('\n') + '\n')
  console.log(`${lingua}: ${saida.length} palavras (removidas ${proibidas.size} da lista de palavrões)`)
}

// ── Português ──────────────────────────────────────────────────────────────
// 0.1.13: a lista das legendas passa por uma revisão (ver tools/portugues/*.txt):
//  - grafia antiga ou de Portugal sai ("idéia", "freqüente", "vôo", "económico", "facto"), erro de legenda também ("lsso");
//  - entram formas regulares de verbos, plurais e advérbios em -mente que as 50 mil primeiras não têm
//    (só as que aparecem na lista completa, pt_br_full.txt: gramática E uso de verdade);
//  - entram palavras atuais e do curso (extras.txt) e palavras com hífen (compostos.txt);
//  - nomes próprios ganham maiúscula (nomes.txt).
const LETRAS_PT = /^[a-záàâãéêíóôõúüç]+$/
const semAcento = (w) => w.normalize('NFD').replace(/\p{Mn}/gu, '')
const pasta = path.join(raiz, 'tools/portugues')
const lista = (arq) => fs.readFileSync(path.join(pasta, arq), 'utf8').split('\n').map((l) => l.trim()).filter((l) => l && !l.startsWith('#'))
/** Nomes de personagem, inglês e restos das legendas que atrapalhariam as sugestões. */
const LIXO = new Set('paulostriker lsso lsto nao voce nen naum okay'.split(' '))
/** Quantas vezes cada palavra aparece nas frases do Tatoeba (bem escritas). */
const frases = frasesArq ? new Map() : null
if (frases) for (const w of fs.readFileSync(frasesArq, 'utf8').toLowerCase().match(/\p{L}+/gu)) frases.set(w, (frases.get(w) ?? 0) + 1)

/** Palavras que aparecem em minúscula no meio da frase (não são nome próprio). */
const minusculas = new Set()
if (frases) for (const l of fs.readFileSync(frasesArq, 'utf8').split('\n')) for (const m of (l.split('\t')[2] ?? '').matchAll(/(?<=\s)\p{Ll}+/gu)) minusculas.add(m[0])

function portugues() {
  const proibidas = ruins(path.join(ruinsDir, 'pt'))
  const palavrao = (w) => [w, w.replace(/s$/, ''), w.replace(/a$/, 'o'), w.replace(/as$/, 'o')].some((r) => proibidas.has(r))
  const erradas = new Set(fs.readFileSync(path.join(assets, 'trocas-pt.txt'), 'utf8').split('\n').map((l) => l.split('\t')[0]).filter((w) => w && !w.startsWith('#') && !w.includes(' ')))
  const cheia = new Map(fs.readFileSync(path.join(freqDir, 'pt_br_full.txt'), 'utf8').split('\n').map((l) => l.trim().split(' ')).filter(([w]) => w && LETRAS_PT.test(w)).map(([w, n]) => [w, Number(n)]))
  const n = (w) => cheia.get(w) ?? 0
  /** A grafia de hoje no Brasil, ou a própria palavra. */
  const atual = (w) => {
    let v = w.replace(/([gq])ü(?=[eéêií])/g, '$1u').replace(/ôo(s?)$/, 'oo$1').replace(/êem$/, 'eem')
    v = v.replace(/éi(?=(a|as|o|os|ca|cas|co|cos|de|des)$)/, 'ei').replace(/ói(?=(a|as|o|os|am|ca|cas|co|cos|de|des)$)/, 'oi')
    if (v !== w) return v
    // Portugal: é/ó antes de m/n onde o Brasil usa ê/ô ("económico", "género"), e "bebé".
    const br = w.replace(/é(?=[mn][aeiouí])/, 'ê').replace(/ó(?=[mn][aeiouí])/, 'ô').replace(/^bebé(s?)$/, 'bebê$1')
    return br !== w && n(br) > n(w) ? br : w
  }
  const conta = new Map() // palavra → contagem
  const poe = (w, c) => conta.set(w, (conta.get(w) ?? 0) + c)
  const maior = new Map()
  for (const [w, c] of cheia) { const k = semAcento(w); maior.set(k, Math.max(maior.get(k) ?? 0, c)) }
  const serve = (w, min) => n(w) >= min && (w.length >= 2 || 'aoeéà'.includes(w)) && !erradas.has(semAcento(w)) && !palavrao(w) &&
    n(w) * 40 >= maior.get(semAcento(w)) && !/[aeiouc](acute|circ|tilde|cedil|grave|uml)$/.test(w) &&
    !(/^l[a-z]/.test(w) && n('i' + w.slice(1)) > n(w) * 20) && !LIXO.has(w)
  // Erro de ortografia das legendas ("asim", "pasou"): a forma certa é 100× mais comum e a errada nunca aparece no Tatoeba.
  const TROCA_SOM = [[/(?<=[aeiouáéíóúâêôãõ])s(?=[aeiouáéíóúâêôãõ])/, 'ss'], [/ss/, 's'], [/ss/, 'ç'], [/ç/, 'ss'], [/ç/, 'c'], [/(?<=[aeiou])r(?=[aeiou])/, 'rr'], [/rr/, 'r'], [/z/, 's'], [/(?<=[aeiou])s(?=[aeiou])/, 'z'], [/x/, 'ch'], [/ch/, 'x'], [/g(?=[ei])/, 'j'], [/j(?=[ei])/, 'g'], [/n(?=[pb])/, 'm']]
  const erroDeSom = (w) => frases && !frases.has(w) && TROCA_SOM.some(([a, b]) => { const v = w.replace(a, b); return v !== w && n(v) >= 100 * n(w) })
  const base = [...cheia.keys()].filter((w) => serve(w, MIN_CONTAGEM) && !erroDeSom(w)).slice(0, LIMITE.pt)
  for (const w of base) poe(atual(w), n(w))
  // Formas regulares. Verbo conhecido = infinitivo entre as palavras da base.
  const novas = new Set() // verbos
  const outras = new Set() // plurais e advérbios (exigem mais uso: 'mattes' e 'guccis' ficam de fora)
  const FIM = {
    ar: 'o as a amos am ava avas ávamos avam ei ou aram ara aras áramos arei ará arás aremos arão aria arias aríamos ariam e es emos em asse asses ássemos assem armos arem ando ado ada ados adas'.split(' '),
    er: 'o es e emos em ia ias íamos iam i eu eram era eras êramos erei erá erás eremos erão eria erias eríamos eriam a as amos am esse esses êssemos essem ermos erem endo ido ida idos idas'.split(' '),
    ir: 'o es e imos em ia ias íamos iam i iu iram ira iras íramos irei irá irás iremos irão iria irias iríamos iriam a as amos am isse isses íssemos issem irmos irem indo ido ida idos idas'.split(' '),
  }
  for (const v of base) {
    const t = v.slice(-2)
    if (!FIM[t] || v.length < 4) continue
    const r = v.slice(0, -2)
    for (const f of FIM[t]) {
      novas.add(r + f)
      // começar → comecei, ficar → fiquei, chegar → cheguei
      if (t === 'ar' && /^e/.test(f)) novas.add(r.replace(/ç$/, 'c').replace(/c$/, (c) => (r.endsWith('ç') ? c : 'qu')).replace(/g$/, 'gu') + f)
    }
  }
  for (const w of base) {
    if (w.length < 3) continue
    if (/[aeiouáéêãõ]$/.test(w)) outras.add(w + 's')
    if (/ção$/.test(w)) outras.add(w.replace(/ão$/, 'ões'))
    if (/[aeio]l$/.test(w)) outras.add(w.slice(0, -2) + { a: 'ais', e: 'éis', i: 'is', o: 'óis' }[w.at(-2)])
    if (/m$/.test(w)) outras.add(w.slice(0, -1) + 'ns')
    if (/[rz]$/.test(w)) outras.add(w + 'es')
    if (/[ael]$/.test(w)) outras.add(semAcento(w).replace(/cao/, 'ção') + 'mente')
  }
  const acentos = []
  let formas = 0
  for (const [grupo, min] of [[novas, 6], [outras, 20]]) for (const w of grupo) if (!conta.has(w) && atual(w) === w && serve(w, min) && !erroDeSom(w)) { conta.set(w, n(w)); formas++ }
  // Forma sem acento que é só erro de legenda ("policia", "estavamos"): sai, e o corretor põe o acento.
  if (frases) {
    const porChave = new Map()
    for (const w of conta.keys()) { const k = semAcento(w); if (w !== k && (!porChave.has(k) || n(w) > n(porChave.get(k)))) porChave.set(k, w) }
    for (const [k, a] of porChave) {
      if (!conta.has(k)) continue
      const u = frases.get(k) ?? 0, c = frases.get(a) ?? 0
      if (/(av|[eir]i|ss|í)[ae]mos$/.test(k) && /[áéêí][a-z]+mos$/.test(a) || (n(a) >= 4 * n(k) && c >= 5 && u * 40 <= c)) { conta.delete(k); acentos.push(k) }
    }
  }
  // Palavras bem escritas do Tatoeba que as legendas perderam ("esperanto", "couber") ou que o filtro
  // de acento tirou ("dê", "pôr", "más": existem, só são bem mais raras que "de", "por", "mas").
  let doTatoeba = 0
  for (const [w, c] of frases ?? []) {
    if (c < 5 || conta.has(w) || !LETRAS_PT.test(w) || w.length < 2 || erradas.has(semAcento(w)) || palavrao(w) || atual(w) !== w || LIXO.has(w) || acentos.includes(w)) continue
    if (!minusculas.has(w)) continue // nome próprio
    if (w === semAcento(w) && maior.get(w) > n(w) * 40) continue // sem acento por erro
    conta.set(w, Math.max(n(w), c * 3)); doTatoeba++
  }
  let ordem = [...conta.entries()].sort((a, b) => b[1] - a[1]).map(([w]) => w)
  // Palavras de fora das legendas, na posição pedida.
  const extras = lista('extras.txt').map((l) => l.split(' ')).map(([w, p]) => [w, Number(p)])
  lista('compostos.txt').join(' ').split(/\s+/).filter((w) => !w.endsWith(':x')).forEach((w, i) => extras.push([w, 3000 + i * 90]))
  const deExtra = new Set(extras.map(([w]) => w.toLowerCase()))
  ordem = ordem.filter((w) => !deExtra.has(w))
  for (const [w, p] of extras.sort((a, b) => a[1] - b[1])) ordem.splice(p, 0, w)
  // Nomes próprios: maiúscula.
  const nomes = new Set(lista('nomes.txt').join(' ').split(/\s+/).filter((w) => !w.endsWith(':x')))
  ordem = ordem.map((w) => (w === 'youtube' ? 'YouTube' : nomes.has(w) ? w[0].toUpperCase() + w.slice(1) : w))
  // 0.1.16: nomes que as legendas não trazem ("Curitiba", "Letícia") entram mais para o fim da lista, com maiúscula.
  const naLista = new Set(ordem.map((w) => w.toLowerCase()))
  ;[...nomes].filter((w) => !naLista.has(w)).forEach((w, i) => ordem.splice(Math.min(ordem.length, 20000 + i * 40), 0, w[0].toUpperCase() + w.slice(1)))
  const cab = '# Palavras (pt) por frequência — FrequencyWords (Hermit Dave), CC BY-SA 4.0, revisadas. Gerado por tools/gerar-palavras.mjs.\n'
  fs.writeFileSync(path.join(assets, 'palavras-pt.txt'), cab + ordem.join('\n') + '\n')
  console.log(`pt: ${ordem.length} palavras (${formas} formas regulares, ${extras.length} extras, ${acentos.length} sem acento removidas, ${doTatoeba} do Tatoeba)`)
  // Palavras grosseiras: o teclado não sugere, mas também não "corrige" para outra coisa. Vão só como código.
  const cods = [...cheia.keys()].filter((w) => palavrao(w) && n(w) >= MIN_CONTAGEM).map((w) => codigo(w))
  fs.writeFileSync(path.join(assets, 'nao-corrigir-pt.txt'), '# Códigos (hash) de palavras que o teclado não sugere nem corrige. Gerado por tools/gerar-palavras.mjs.\n' + [...new Set(cods)].sort((a, b) => a - b).join('\n') + '\n')
}
portugues()

// Inglês: letras e apóstrofo interno (don't, I'm). "i" e "i'm"… com I maiúsculo.
const LETRAS_EN = /^[a-z]+('[a-z]+)?$/
// 0.1.17: as legendas separam "don't" em "don" + "'t": a lista tinha "don" (29ª!) e grafias sem apóstrofo
// ("dont", "im", "youre") e nenhuma contração certa. Aqui saem os pedaços e as grafias erradas, entram as
// contrações (contagem do Tatoeba na escala das legendas) e nomes próprios ganham maiúscula (no Tatoeba,
// ≥ 90% das vezes com maiúscula no meio da frase: "Monday", "London", "English").
const PEDACOS = new Set('don doesn didn isn wasn aren couldn wouldn shouldn haven hasn hadn weren ain mustn needn ll ve re'.split(' '))
const SEM_APOSTROFO = new Set(('dont im thats youre didnt doesnt isnt wasnt arent couldnt wouldnt shouldnt havent hasnt hadnt werent ' +
  'ive theyre whats theres youve theyve weve youll theyll itll thatll wheres whos hows heres youd theyd aint mustnt hes shes cant wont').split(' '))
const CONTRACOES = ("don't doesn't didn't isn't wasn't aren't weren't can't won't couldn't wouldn't shouldn't haven't hasn't hadn't " +
  "mustn't needn't ain't i'm i'll i've i'd you're you'll you've you'd he's he'll he'd she's she'll she'd it's it'll we're we'll we've " +
  "we'd they're they'll they've they'd that's that'll what's there's here's who's where's how's let's y'all").split(' ')
const SIGLAS_2 = new Set(['OK', 'TV', 'UK', 'AI', 'DJ', 'CD', 'PC'])
function inglesFinal(saida, legendas) {
  if (!frasesEnArq) { console.warn('en: sem eng_sentences.tsv, lista sem contrações'); return saida }
  const conta = new Map(), cap = new Map(), low = new Map(), forma = new Map()
  for (const l of fs.readFileSync(frasesEnArq, 'utf8').split('\n')) {
    const t = l.split('\t')[2]
    if (!t) continue
    const tt = t.replace(/’/g, "'")
    for (const r of tt.matchAll(/[A-Za-z]+(?:'[A-Za-z]+)*/g)) {
      const w = r[0], i = r.index
      const m = w.toLowerCase()
      conta.set(m, (conta.get(m) ?? 0) + 1)
      // Meio de frase de verdade: logo depois de "palavra " ou ", " (não depois de aspas, ponto, travessão).
      if (i < 2 || tt[i - 1] !== ' ' || !/[a-z,]/.test(tt[i - 2])) continue
      if (w[0] !== w[0].toLowerCase()) { cap.set(m, (cap.get(m) ?? 0) + 1); const f = forma.get(m) ?? new Map(); f.set(w, (f.get(w) ?? 0) + 1); forma.set(m, f) } else low.set(m, (low.get(m) ?? 0) + 1)
    }
  }
  // Escala Tatoeba → legendas pelas palavras muito comuns (mediana das razões).
  const razoes = ['you', 'the', 'to', 'it', 'that', 'what', 'is', 'in', 'this', 'have'].map((w) => legendas.get(w) / conta.get(w)).sort((a, b) => a - b)
  const escala = razoes[5]
  const n = (w) => legendas.get(w) ?? 0
  const pares = saida.filter((w) => !PEDACOS.has(w.toLowerCase()) && !SEM_APOSTROFO.has(w.toLowerCase())).map((w) => [w, n(w.toLowerCase())])
  for (const c of CONTRACOES) { const k = conta.get(c) ?? 0; if (k >= 5) pares.push([c.startsWith("i'") ? 'I' + c.slice(1) : c, k * escala]) }
  pares.sort((a, b) => b[1] - a[1])
  let nomes = 0
  const final = pares.map(([w]) => {
    const m = w.toLowerCase(), c = cap.get(m) ?? 0, b = low.get(m) ?? 0
    if (m === 'i' || m.includes("'") || c + b < 10 || c < 0.9 * (c + b)) return w
    const f = [...forma.get(m)].sort((x, y) => y[1] - x[1])[0][0]
    // Sigla de 2 letras só as que ninguém escreve de outro jeito ("er" não vira "ER", "eu" não vira "EU", "id" fica para "I'd").
    if (f.length === 2 && f === f.toUpperCase() && !SIGLAS_2.has(f)) return w
    nomes++
    return f
  })
  console.log(`en: ${CONTRACOES.length} contrações, ${nomes} nomes com maiúscula, escala ${escala.toFixed(1)}`)
  return final
}
gerar('en', path.join(freqDir, 'en_50k.txt'), path.join(ruinsDir, 'en'),
  (w) => LETRAS_EN.test(w) && (w.length >= 2 || ['a', 'i'].includes(w)),
  (w) => (w === 'i' || w.startsWith("i'") ? 'I' + w.slice(1) : w), inglesFinal)
