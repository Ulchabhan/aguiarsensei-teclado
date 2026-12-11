// Dados do curso exportados pelo SITE (fonte da verdade): tools/curso-do-site.json.
// Para atualizar, no repositório do site: node scripts/exportar-teclado.mjs
// (grava direto aqui). Depois rodar os geradores que dependem do curso:
//   node tools/gerar-listas-caracteres.mjs
//   node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>
//   node tools/gerar-verbos.mjs <jmdict-eng-common-*.json>      (depois do kana-kanji)
//   node tools/gerar-pinyin.mjs <pinyin_simp.dict.yaml>
// Os geradores nunca leem os .ts do site.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

export const raiz = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
export const assets = path.join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei')

/** Lê tools/curso-do-site.json e confere o formato. */
export function lerCurso() {
  const arq = path.join(raiz, 'tools', 'curso-do-site.json')
  if (!fs.existsSync(arq)) {
    console.error('Falta tools/curso-do-site.json — rode no site: node scripts/exportar-teclado.mjs')
    process.exit(1)
  }
  const c = JSON.parse(fs.readFileSync(arq, 'utf8'))
  if (c.formato !== 1) {
    console.error(`curso-do-site.json no formato ${c.formato}; estes geradores entendem o formato 1.`)
    process.exit(1)
  }
  avisarSeVelho(arq)
  return c
}

/** Se o site irmão está ao lado e algum dado dele é mais novo que o JSON, avisa (não para). */
function avisarSeVelho(arq) {
  const dados = path.join(raiz, '..', 'Aguiarsensei', 'src', 'data')
  if (!fs.existsSync(dados)) return
  const t = fs.statSync(arq).mtimeMs
  const novos = fs.readdirSync(dados).filter((f) => f.endsWith('.ts') && fs.statSync(path.join(dados, f)).mtimeMs > t)
  if (novos.length) {
    console.warn(`AVISO: ${novos.join(', ')} mudou depois do curso-do-site.json — rode no site: node scripts/exportar-teclado.mjs`)
  }
}

/** Variantes "a / b" ou "a・b" de uma entrada: cada palavra com a sua leitura (ou a primeira). */
export function variantes(palavra, leitura, separador = /\s*[/・、／]\s*/) {
  const ws = palavra.split(separador)
  const rs = leitura.split(separador)
  return ws.map((w, i) => [w, rs[i] ?? rs[0]])
}
