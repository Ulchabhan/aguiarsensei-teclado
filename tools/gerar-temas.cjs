// Gera os temas do teclado aguiar_washi.json (dia), aguiar_sumi.json (noite) e os do cosmético Orochi
// (aguiar_orochi_noite / aguiar_orochi_dia, Teclado 0.0.51: laca, teclas translúcidas sobre o fundo vivo e
// letras em ouro) a partir de floris_day.json
// (só cores, teclas e a linha de baixo dos painéis mudam). Uso: node tools/gerar-temas.cjs
// Cores da prancha 01 (arte-teclado/prancha-01-direcao-visual), que vêm dos tokens do site.
const fs = require('fs'), path = require('path');
const dir = path.join(__dirname, "..", "app/src/main/assets/extensions/org.florisboard.themes/stylesheets");
const base = JSON.parse(fs.readFileSync(path.join(dir, 'floris_day.json'), 'utf8'));
const paletas = {
  aguiar_washi: {
    '--primary': '#c0281e', '--primary-variant': '#9e2018', '--secondary': '#c68c14', '--secondary-variant': '#8c6410',
    '--background': '#f2ece0', '--background-variant': '#e9e1d2', '--surface': '#ffffff', '--surface-variant': '#f2ece0',
    '--popup-surface': '#fbf7ef', '--focused-popup-surface': '#e2dacb', '--drag-marker': '#c0281e',
    '--spacer-color': 'rgba(23, 25, 31, 0.2)', '--one-hand-background': '#fbf7ef', '--one-hand-foreground': '#5a5e68',
    '--incognito-icon-color': '#17191f11', '--on-primary': '#ffffff', '--on-background': '#17191f',
    '--on-background-disabled': 'rgb(160, 156, 148)', '--on-surface': '#17191f', '--on-surface-variant': '#5a5e68',
    '--func': '#e9e1d2', '--on-func': '#17191f', '--func-pressed': '#e2dacb', '--border': '#e2dacb', '--key-pressed': '#e9e1d2',
  },
  aguiar_sumi: {
    '--primary': '#e24a3e', '--primary-variant': '#c23a2f', '--secondary': '#e8b64a', '--secondary-variant': '#c68c14',
    '--background': '#0e1116', '--background-variant': '#151a22', '--surface': '#1c212b', '--surface-variant': '#232937',
    '--popup-surface': '#232937', '--focused-popup-surface': '#2d3341', '--drag-marker': '#e24a3e',
    '--spacer-color': 'rgba(238, 235, 228, 0.2)', '--one-hand-background': '#151a22', '--one-hand-foreground': '#eeebe4',
    '--incognito-icon-color': '#ffffff11', '--on-primary': '#13161d', '--on-background': '#eeebe4',
    '--on-background-disabled': '#eeebe448', '--on-surface': '#eeebe4', '--on-surface-variant': '#a6aab3',
    '--func': '#151a22', '--on-func': '#eeebe4', '--func-pressed': '#2d3341', '--border': '#2d3341', '--key-pressed': '#151a22',
  },
  // Orochi 八岐大蛇: laca negra e ouro. As teclas são translúcidas: o fundo vivo (FundoOrochi) passa por baixo.
  aguiar_orochi_noite: {
    '--primary': '#c23326', '--primary-variant': '#8f1f17', '--secondary': '#ecc977', '--secondary-variant': '#d2a84e',
    '--background': '#0f0b0a', '--background-variant': '#1a1210', '--surface': 'rgba(33, 24, 22, 0.72)', '--surface-variant': '#1e1513',
    '--popup-surface': '#1e1513', '--focused-popup-surface': '#3b120d', '--drag-marker': '#c23326',
    '--spacer-color': 'rgba(236, 201, 119, 0.2)', '--one-hand-background': '#1a1210', '--one-hand-foreground': '#ecc977',
    '--incognito-icon-color': '#ffffff11', '--on-primary': '#fff3d6', '--on-background': '#f1e6cf',
    '--on-background-disabled': '#f1e6cf55', '--on-surface': '#ecc977', '--on-surface-variant': '#cfae6a',
    '--func': 'rgba(59, 18, 13, 0.80)', '--on-func': '#ecc977', '--func-pressed': 'rgba(96, 30, 20, 0.90)',
    '--border': 'rgba(210, 168, 78, 0.30)', '--key-pressed': 'rgba(74, 30, 20, 0.88)',
  },
  aguiar_orochi_dia: {
    '--primary': '#c23326', '--primary-variant': '#8f1f17', '--secondary': '#a8743a', '--secondary-variant': '#8a5c2a',
    '--background': '#e3d6c0', '--background-variant': '#d5c6ac', '--surface': 'rgba(251, 246, 236, 0.86)', '--surface-variant': '#efe5d3',
    '--popup-surface': '#fbf6ec', '--focused-popup-surface': '#e8dcc6', '--drag-marker': '#c23326',
    '--spacer-color': 'rgba(26, 18, 16, 0.2)', '--one-hand-background': '#efe5d3', '--one-hand-foreground': '#1a1210',
    '--incognito-icon-color': '#1a121011', '--on-primary': '#fff3d6', '--on-background': '#1a1210',
    '--on-background-disabled': 'rgb(150, 138, 120)', '--on-surface': '#1a1210', '--on-surface-variant': '#5a4a3c',
    '--func': 'rgba(26, 18, 16, 0.88)', '--on-func': '#ecc977', '--func-pressed': 'rgba(59, 18, 13, 0.92)',
    '--border': 'rgba(140, 100, 40, 0.35)', '--key-pressed': 'rgba(232, 220, 198, 0.94)',
  },
  // Portão do Dragão 龙门 (0.1.11): as teclas são transparentes, a moldura ornada (MoldurasDragao) fica por baixo.
  aguiar_dragao_noite: {
    '--primary': '#b3261c', '--primary-variant': '#861a12', '--secondary': '#f0d08a', '--secondary-variant': '#d2a84e',
    '--background': '#0b0705', '--background-variant': '#160e0a', '--surface': '#1a120e', '--surface-variant': '#1c130f',
    '--popup-surface': '#1c130f', '--focused-popup-surface': '#12403c', '--drag-marker': '#b3261c',
    '--spacer-color': 'rgba(240, 208, 138, 0.2)', '--one-hand-background': '#160e0a', '--one-hand-foreground': '#f0d08a',
    '--incognito-icon-color': '#ffffff11', '--on-primary': '#fff3d6', '--on-background': '#f3e8d0',
    '--on-background-disabled': '#f3e8d055', '--on-surface': '#f0d08a', '--on-surface-variant': '#dcbc78',
    '--func': '#0f3531', '--on-func': '#f3dca6', '--func-pressed': '#17504a',
    '--border': 'rgba(210, 168, 78, 0.40)', '--key-pressed': 'rgba(240, 208, 138, 0.22)',
  },
  aguiar_dragao_dia: {
    '--primary': '#b3261c', '--primary-variant': '#861a12', '--secondary': '#a8743a', '--secondary-variant': '#8a5c2a',
    '--background': '#e9dcc2', '--background-variant': '#dccba9', '--surface': '#f6ecd6', '--surface-variant': '#efe2c6',
    '--popup-surface': '#fbf4e4', '--focused-popup-surface': '#e2d0aa', '--drag-marker': '#b3261c',
    '--spacer-color': 'rgba(34, 18, 10, 0.2)', '--one-hand-background': '#efe2c6', '--one-hand-foreground': '#22120a',
    '--incognito-icon-color': '#22120a11', '--on-primary': '#fff3d6', '--on-background': '#22120a',
    '--on-background-disabled': 'rgb(146, 130, 106)', '--on-surface': '#22120a', '--on-surface-variant': '#4e3a28',
    '--func': '#0f3531', '--on-func': '#f3dca6', '--func-pressed': '#17504a',
    '--border': 'rgba(140, 100, 40, 0.45)', '--key-pressed': 'rgba(120, 76, 20, 0.25)',
  },
};
const formas = {
  '--shape': 'rounded-corner(10dp, 10dp, 10dp, 10dp)',
  '--shape-variant': 'rounded-corner(12dp, 12dp, 12dp, 12dp)',
  '--shape-chip': 'rounded-corner(50%, 50%, 50%, 50%)',
};
const FUNC_CAMADAS = '`shift`,`base`,`symbol-1`,`symbol-2`,`numeric`';
const FUNC_APAGAR = '`@k3:action/backspace`,`@k3:action/delete`';
const teclas = {
  'key': { background: 'var(--surface)', foreground: 'var(--on-surface)', 'font-size': '22sp', shape: 'var(--shape)',
    'border-color': 'var(--border)', 'border-width': '1dp', 'shadow-elevation': '1dp', 'text-max-lines': '1' },
  'key:pressed': { background: 'var(--key-pressed)', foreground: 'var(--on-surface)' },
  [`key[targetlayer=${FUNC_CAMADAS}]`]: { background: 'var(--func)', foreground: 'var(--on-func)', 'font-size': '18sp' },
  [`key[targetlayer=${FUNC_CAMADAS}]:pressed`]: { background: 'var(--func-pressed)', foreground: 'var(--on-func)' },
  [`key[output=${FUNC_APAGAR}]`]: { background: 'var(--func)', foreground: 'var(--on-func)' },
  [`key[output=${FUNC_APAGAR}]:pressed`]: { background: 'var(--func-pressed)', foreground: 'var(--on-func)' },
  'key[output=`@k3:action/enter`]': { background: 'var(--primary)', foreground: 'var(--on-primary)', 'border-color': 'var(--primary)', 'font-size': '15sp' },
  'key[output=`@k3:action/enter`]:pressed': { background: 'var(--primary-variant)', foreground: 'var(--on-primary)', 'border-color': 'var(--primary-variant)' },
  'key[output=` `]': { background: 'var(--surface)', foreground: 'var(--on-surface-variant)', 'font-size': '14sp', 'text-overflow': 'ellipsis' },
  'key[output=` `]:pressed': { background: 'var(--key-pressed)', foreground: 'var(--on-surface-variant)' },
  'key[targetlayer=`base`][shiftstate=`caps_lock`]': { foreground: 'var(--primary)' },
};
for (const [id, cores] of Object.entries(paletas)) {
  const saida = { $schema: base.$schema, '@defines': { ...cores, ...formas } };
  let teclasPostas = false;
  for (const [k, v] of Object.entries(base)) {
    if (k === '$schema' || k === '@defines') continue;
    if (k === 'key' || k.startsWith('key:') || k.startsWith('key[')) {
      if (!teclasPostas) { Object.assign(saida, teclas); teclasPostas = true; }
      continue;
    }
    saida[k] = v;
  }
  if (id.startsWith('aguiar_orochi')) {
    // Enter de laca vermelha com borda de ouro; sem sombra nas teclas (a sombra suja o vidro translúcido).
    saida['key'] = { ...saida['key'], 'shadow-elevation': '0dp' };
    saida['key[output=`@k3:action/enter`]'] = { ...saida['key[output=`@k3:action/enter`]'], 'border-color': 'var(--secondary)' };
  }
  if (id.startsWith('aguiar_dragao')) {
    const nada = 'rgba(0, 0, 0, 0)', toque = 'rgba(255, 226, 160, 0.22)';
    for (const k of Object.keys(saida)) {
      if (k !== 'key' && !k.startsWith('key:') && !k.startsWith('key[')) continue;
      if (saida[k].background) saida[k] = { ...saida[k], background: k.endsWith(':pressed') ? (saida[k].background === 'var(--key-pressed)' ? 'var(--key-pressed)' : toque) : nada };
      if (saida[k]['border-color']) { const { 'border-color': _c, 'border-width': _w, ...resto } = saida[k]; saida[k] = resto; }
    }
    saida['key'] = { ...saida['key'], 'shadow-elevation': '0dp', 'font-size': '24sp' };
    // A letra pequena do canto desce e entra: em cima do caracol de ouro ela não se lia.
    saida['key-hint'] = { ...saida['key-hint'], padding: '0dp 5dp 7dp 0dp', foreground: id.endsWith('noite') ? '#fff3d6' : 'var(--on-surface-variant)' };
    // O verde-jade pede texto claro também no tema do dia.
    saida['key[targetlayer=`base`][shiftstate=`caps_lock`]'] = { foreground: '#ff9a86' };
  }
  saida['smartbar-candidate-word'] = { ...saida['smartbar-candidate-word'], 'font-size': '16sp' };
  saida['glide-trail'] = { foreground: 'var(--primary)' };
  // Linha de baixo do quadro de escrita e dos emojis: botões com cara de tecla e pouca margem interna
  // (a do FlorisBoard, 16 dp dos lados, espremia "ABC" e a língua em botões estreitos).
  saida['media-bottom-row-button'] = { background: 'var(--func)', foreground: 'var(--on-surface)', 'font-size': '18sp',
    padding: '2dp 0dp', margin: '3dp 5dp', shape: 'var(--shape)', 'border-color': 'var(--border)', 'border-width': '1dp' };
  saida['media-bottom-row-button:pressed'] = { background: 'var(--func-pressed)', foreground: 'var(--on-surface)' };
  saida['media-bottom-row-button:disabled'] = { foreground: 'var(--on-background-disabled)' };
  if (id.startsWith('aguiar_dragao')) for (const k of ['media-bottom-row-button', 'media-bottom-row-button:pressed']) saida[k] = { ...saida[k], foreground: 'var(--on-func)' };
  saida['key-popup-box'] = { ...saida['key-popup-box'], 'border-color': 'var(--border)', 'border-width': '1dp' };
  fs.writeFileSync(path.join(dir, id + '.json'), JSON.stringify(saida, null, 2) + '\n');
  console.log(id, Object.keys(saida).length, 'regras');
}
