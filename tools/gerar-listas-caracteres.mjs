// Aguiar Sensei — gera as listas de caracteres "do curso" que o teclado usa para
// desempatar o reconhecimento de escrita (ex.: 很 na frente da variante rara 佷).
// Lê tools/curso-do-site.json (exportado pelo site: node scripts/exportar-teclado.mjs) e grava em
// app/src/main/assets/aguiarsensei/. Rodar de novo quando o site ganhar caracteres:
//   node tools/gerar-listas-caracteres.mjs
import { writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { assets as saida, lerCurso } from './curso.mjs';

const curso = lerCurso();
const zh = [...curso.zh.caracteres];
const ja = [...curso.ja.caracteres];
// Radicais Kangxi e formas combinantes (chaves de RADICAL_MEANINGS): o aluno escreve
// essas peças de propósito (幺, 厶…), então nunca são tratadas como "raras".
const radicais = [...curso.radicais];
writeFileSync(join(saida, 'radicais.txt'), radicais.join('') + '\n');
writeFileSync(join(saida, 'caracteres-zh.txt'), zh.join('') + '\n');
writeFileSync(join(saida, 'caracteres-ja.txt'), ja.join('') + '\n');
console.log(`zh: ${zh.length} caracteres, ja: ${ja.length} kanji, radicais: ${radicais.length} (a kana é aceita pelo próprio teclado).`);
