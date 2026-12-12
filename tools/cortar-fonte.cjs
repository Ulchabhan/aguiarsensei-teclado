// Corta uma fonte TrueType (glyf) para só os caracteres das teclas, sem dependências.
// Uso: node tools/cortar-fonte.cjs <fonte.ttf> <saida.ttf> [caracteres extras]
// Mantém os glifos pedidos (e os componentes deles) com os MESMOS números; os outros ficam vazios
// e saem do cmap, então o Android usa a fonte do sistema para eles. Tira GSUB/GPOS/vertical.
// Usado no tema Orochi (Teclado 0.0.51) com a Shippori Mincho B1 ExtraBold (SIL OFL 1.1).
const fs = require('fs');
const [, , entrada, saida, extras = ''] = process.argv;
const buf = fs.readFileSync(entrada);
const u16 = o => buf.readUInt16BE(o), i16 = o => buf.readInt16BE(o), u32 = o => buf.readUInt32BE(o);
const nTab = u16(4), tab = {};
for (let i = 0; i < nTab; i++) { const o = 12 + i * 16; tab[buf.toString('latin1', o, o + 4)] = { off: u32(o + 8), len: u32(o + 12) }; }
if (!tab.glyf) throw new Error('a fonte precisa ter glyf (TrueType)');
const head = tab.head.off, numGlyphs = u16(tab.maxp.off + 4), locLongo = i16(head + 50) === 1;
const loca = g => locLongo ? u32(tab.loca.off + g * 4) : u16(tab.loca.off + g * 2) * 2;

// cmap original: código → glifo (subtabela Windows Unicode, formato 12 ou 4)
function lerCmap() {
  const c = tab.cmap.off, n = u16(c + 2), mapa = new Map();
  let melhor = null;
  for (let i = 0; i < n; i++) { const p = u16(c + 4 + i * 8), e = u16(c + 6 + i * 8), o = c + u32(c + 8 + i * 8), f = u16(o);
    if (p === 3 && (e === 10 && f === 12)) melhor = { o, f }; else if (p === 3 && e === 1 && f === 4 && !melhor) melhor = { o, f }; }
  const { o, f } = melhor;
  if (f === 12) { const ng = u32(o + 12); for (let i = 0; i < ng; i++) { const s = u32(o + 16 + i * 12), e = u32(o + 20 + i * 12), g = u32(o + 24 + i * 12); for (let cp = s; cp <= e; cp++) mapa.set(cp, g + cp - s); } }
  else { const sx2 = u16(o + 6), seg = sx2 / 2, ends = o + 14, starts = ends + sx2 + 2, deltas = starts + sx2, ranges = deltas + sx2;
    for (let i = 0; i < seg; i++) { const e = u16(ends + i * 2), s = u16(starts + i * 2), d = i16(deltas + i * 2), r = u16(ranges + i * 2);
      for (let cp = s; cp <= e && cp !== 0xffff; cp++) { let g; if (r === 0) g = (cp + d) & 0xffff; else { const go = ranges + i * 2 + r + (cp - s) * 2; g = u16(go); if (g) g = (g + d) & 0xffff; } if (g) mapa.set(cp, g); } } }
  return mapa;
}
const cmap = lerCmap();
const quero = new Set();
for (let cp = 0x20; cp <= 0x7e; cp++) quero.add(cp);
for (let cp = 0xa0; cp <= 0xff; cp++) quero.add(cp);
for (const ch of '–—‘’‚“”„…•€™°×÷←→↑↓·' + extras) quero.add(ch.codePointAt(0));
const cps = [...quero].filter(cp => cmap.has(cp)).sort((a, b) => a - b);
const glifos = new Set([0, ...cps.map(cp => cmap.get(cp))]);
// componentes de glifos compostos
for (const g of [...glifos]) (function comp(g) {
  const o = tab.glyf.off + loca(g); if (loca(g + 1) === loca(g) || i16(o) >= 0) return;
  let p = o + 10, flags;
  do { flags = u16(p); const gi = u16(p + 2); if (!glifos.has(gi)) { glifos.add(gi); comp(gi); }
    p += 4 + (flags & 1 ? 4 : 2) + (flags & 8 ? 2 : flags & 0x40 ? 4 : flags & 0x80 ? 8 : 0); } while (flags & 0x20);
})(g);
// glyf + loca novos (loca longo)
const partes = [], novaLoca = Buffer.alloc((numGlyphs + 1) * 4); let pos = 0;
for (let g = 0; g < numGlyphs; g++) { novaLoca.writeUInt32BE(pos, g * 4);
  if (glifos.has(g)) { const a = loca(g), b = loca(g + 1); let d = buf.subarray(tab.glyf.off + a, tab.glyf.off + b); if (d.length % 4) d = Buffer.concat([d, Buffer.alloc(4 - d.length % 4)]); partes.push(d); pos += d.length; } }
novaLoca.writeUInt32BE(pos, numGlyphs * 4);
const glyf = Buffer.concat(partes);
// cmap formato 4 (um segmento por caractere)
function novoCmap() { const seg = cps.length + 1, b = Buffer.alloc(12 + 16 + seg * 8);
  b.writeUInt16BE(0, 0); b.writeUInt16BE(1, 2); b.writeUInt16BE(3, 4); b.writeUInt16BE(1, 6); b.writeUInt32BE(12, 8);
  const o = 12; b.writeUInt16BE(4, o); b.writeUInt16BE(b.length - 12, o + 2); b.writeUInt16BE(0, o + 4); b.writeUInt16BE(seg * 2, o + 6);
  let es = 1, ex = 0; while (es * 2 <= seg) { es *= 2; ex++; } b.writeUInt16BE(es * 2, o + 8); b.writeUInt16BE(ex, o + 10); b.writeUInt16BE((seg - es) * 2, o + 12);
  const ends = o + 14, starts = ends + seg * 2 + 2, deltas = starts + seg * 2, ranges = deltas + seg * 2;
  const todos = [...cps, 0xffff];
  todos.forEach((cp, i) => { b.writeUInt16BE(cp, ends + i * 2); b.writeUInt16BE(cp, starts + i * 2); b.writeUInt16BE(cp === 0xffff ? 1 : ((cmap.get(cp) - cp) & 0xffff), deltas + i * 2); b.writeUInt16BE(0, ranges + i * 2); });
  return b; }
const novoHead = Buffer.from(buf.subarray(head, head + tab.head.len)); novoHead.writeInt16BE(1, 50); novoHead.writeUInt32BE(0, 8);
const post = Buffer.from(buf.subarray(tab.post.off, tab.post.off + 32)); post.writeUInt32BE(0x00030000, 0);
const copiar = t => tab[t] && Buffer.from(buf.subarray(tab[t].off, tab[t].off + tab[t].len));
const tabelas = { 'OS/2': copiar('OS/2'), cmap: novoCmap(), 'cvt ': copiar('cvt '), fpgm: copiar('fpgm'), gasp: copiar('gasp'), glyf, head: novoHead,
  hhea: copiar('hhea'), hmtx: copiar('hmtx'), loca: novaLoca, maxp: copiar('maxp'), name: copiar('name'), post, prep: copiar('prep') };
const nomes = Object.keys(tabelas).filter(k => tabelas[k]).sort();
const soma = b => { let s = 0; const p = Buffer.concat([b, Buffer.alloc((4 - b.length % 4) % 4)]); for (let i = 0; i < p.length; i += 4) s = (s + p.readUInt32BE(i)) >>> 0; return s; };
let es = 1, ex = 0; while (es * 2 <= nomes.length) { es *= 2; ex++; }
const dir = Buffer.alloc(12 + nomes.length * 16); dir.writeUInt32BE(0x00010000, 0); dir.writeUInt16BE(nomes.length, 4); dir.writeUInt16BE(es * 16, 6); dir.writeUInt16BE(ex, 8); dir.writeUInt16BE(nomes.length * 16 - es * 16, 10);
let off = dir.length; const corpo = [];
nomes.forEach((n, i) => { const t = tabelas[n], o = 12 + i * 16; dir.write(n, o, 4, 'latin1'); dir.writeUInt32BE(soma(t), o + 4); dir.writeUInt32BE(off, o + 8); dir.writeUInt32BE(t.length, o + 12);
  const p = Buffer.concat([t, Buffer.alloc((4 - t.length % 4) % 4)]); corpo.push(p); off += p.length; });
const fonte = Buffer.concat([dir, ...corpo]);
const iHead = 12 + nomes.indexOf('head') * 16, offHead = fonte.readUInt32BE(iHead + 8);
fonte.writeUInt32BE((0xB1B0AFBA - soma(fonte)) >>> 0, offHead + 8);
fs.writeFileSync(saida, fonte);
console.log(`${cps.length} caracteres, ${glifos.size} glifos, ${(fonte.length / 1024).toFixed(1)} KB`);
