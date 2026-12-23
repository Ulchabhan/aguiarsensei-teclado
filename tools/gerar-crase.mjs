// Gera crase-pt.txt (Aguiarsensei_teclado 0.1.16): palavras femininas que costumam vir depois de
// "à" ("praia", "escola", "farmácia"). O teclado põe a crase em "vou a praia" → "vou à praia" quando
// a palavra de antes é um verbo de ir/chegar/voltar (lista em Portugues.kt, Crase) e a de depois está aqui.
//
// Uso: node tools/gerar-crase.mjs <por_sentences.tsv do Tatoeba> (CC BY 2.0 FR; só a lista vai no aplicativo)
//
// Medida em 1 de cada 10 frases que não serviram para montar a lista: 102 crases postas, 2 "erradas"
// ("ir a Espanha", "chegando a conclusão"), que no fundo são erros do próprio Tatoeba.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const [frasesArq] = process.argv.slice(2)
if (!frasesArq) { console.error('uso: node tools/gerar-crase.mjs <por_sentences.tsv>'); process.exit(1) }
const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')

const frases = fs.readFileSync(frasesArq, 'utf8').split('\n').map((l) => l.split('\t')[2]).filter(Boolean)
  .map((s) => s.toLowerCase().match(/\p{L}+(?:[-'’]\p{L}+)*|[.,;:!?…]|\d+/gu) ?? [])
const treino = (i) => i % 10 !== 7
const conta = (m, k) => m.set(k, (m.get(k) ?? 0) + 1)
const comCrase = new Map(), semCrase = new Map()
frases.forEach((f, n) => {
  if (!treino(n)) return
  for (let i = 0; i < f.length - 1; i++) if (f[i] === 'à') conta(comCrase, f[i + 1]); else if (f[i] === 'a') conta(semCrase, f[i + 1])
})
// Fora: possessivos e numerais (crase opcional ou "a primeira vez"), pronomes, "casa"/"terra"/"distância"
// (sem crase quando não têm complemento), "hora" ("chegou a hora") e o que não é substantivo.
const FORA = new Set(('primeira última mesma única melhor maior pior sua minha tua nossa vossa uma essa esta aquela ela outra ' +
  'toda cada qual casa terra distância partir respeito tempo pé gente quem si mim ti nós vocês eles elas cavalo hora da de do dos ' +
  'custa famosa alta antiga nova forte livre final eira fava ligação').split(' '))
const lista = [...comCrase].filter(([w, c]) => c >= 3 && /^\p{L}+$/u.test(w) && !FORA.has(w) && c / (c + (semCrase.get(w) ?? 0)) >= 0.1)
  .map(([w]) => w).sort()

// Mesmos verbos de Portugues.kt (Crase.VERBOS), para a medida.
const VERBOS = new Set(('vou vamos vão ia íamos iam ir indo irei irá iremos irão iria iríamos vá vás fui fomos ' +
  'chego chegamos cheguei chegando chegaremos chegarei voltei volto voltamos voltar voltando voltarei voltaremos retornei regressei ' +
  'compareci comparecer').split(' '))
const X = new Set(lista)
let certas = 0, erradas = 0
frases.forEach((f, n) => {
  if (treino(n)) return
  for (let i = 1; i < f.length - 1; i++) if ((f[i] === 'a' || f[i] === 'à') && VERBOS.has(f[i - 1]) && X.has(f[i + 1])) f[i] === 'à' ? certas++ : erradas++
})
console.log(`crase: ${lista.length} palavras; nas frases de teste ${certas} crases certas, ${erradas} postas onde o Tatoeba não tem`)
const cab = '# Palavras que levam crase depois de verbo de ir/chegar/voltar ("vou à praia"). Contagens das frases do Tatoeba (CC BY 2.0 FR). Gerado por tools/gerar-crase.mjs.'
fs.writeFileSync(path.join(raiz, 'app/src/main/assets/aguiarsensei/crase-pt.txt'), cab + '\n' + lista.join('\n') + '\n')
