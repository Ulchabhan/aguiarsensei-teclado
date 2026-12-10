// Aguiar Sensei — gera as listas de caracteres "do curso" que o teclado usa para
// desempatar o reconhecimento de escrita (ex.: 很 na frente da variante rara 佷).
// Lê os dados do site (repositório irmão ../Aguiarsensei) e grava em
// app/src/main/assets/aguiarsensei/. Rodar de novo quando o site ganhar caracteres:
//   node tools/gerar-listas-caracteres.mjs
import { readFileSync, writeFileSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = join(dirname(fileURLToPath(import.meta.url)), '..');
const dados = join(raiz, '..', 'Aguiarsensei', 'src', 'data');
const saida = join(raiz, 'app', 'src', 'main', 'assets', 'aguiarsensei');

const han = (arquivos) => {
  const s = new Set();
  for (const f of arquivos) for (const m of readFileSync(join(dados, f), 'utf8').matchAll(/\p{Script=Han}/gu)) s.add(m[0]);
  return [...s].sort();
};

const zh = han(['hsk.ts', 'hsk-dict.ts', 'hanzi-stroke-counts.ts']);
const ja = han(['kanji-stroke-counts.ts', 'n5-kanji.ts', 'n4-kanji.ts', 'n3-kanji.ts', 'n2-kanji.ts', 'n1-kanji.ts']);
// Radicais Kangxi e formas combinantes (chaves de RADICAL_MEANINGS): o aluno escreve
// essas peças de propósito (幺, 厶…), então nunca são tratadas como "raras".
const radicais = [...new Set([...readFileSync(join(dados, 'radicals.ts'), 'utf8').matchAll(/^\s*'(\p{Script=Han})'\s*:/gmu)].map((m) => m[1]))].sort();
writeFileSync(join(saida, 'radicais.txt'), radicais.join('') + '\n');
writeFileSync(join(saida, 'caracteres-zh.txt'), zh.join('') + '\n');
writeFileSync(join(saida, 'caracteres-ja.txt'), ja.join('') + '\n');
console.log(`zh: ${zh.length} caracteres, ja: ${ja.length} kanji, radicais: ${radicais.length} (a kana é aceita pelo próprio teclado).`);
