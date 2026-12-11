// Gera os temas do teclado aguiar_washi.json (dia) e aguiar_sumi.json (noite) a partir de floris_day.json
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
    '--func': '#e9e1d2', '--func-pressed': '#e2dacb', '--border': '#e2dacb', '--key-pressed': '#e9e1d2',
  },
  aguiar_sumi: {
    '--primary': '#e24a3e', '--primary-variant': '#c23a2f', '--secondary': '#e8b64a', '--secondary-variant': '#c68c14',
    '--background': '#0e1116', '--background-variant': '#151a22', '--surface': '#1c212b', '--surface-variant': '#232937',
    '--popup-surface': '#232937', '--focused-popup-surface': '#2d3341', '--drag-marker': '#e24a3e',
    '--spacer-color': 'rgba(238, 235, 228, 0.2)', '--one-hand-background': '#151a22', '--one-hand-foreground': '#eeebe4',
    '--incognito-icon-color': '#ffffff11', '--on-primary': '#13161d', '--on-background': '#eeebe4',
    '--on-background-disabled': '#eeebe448', '--on-surface': '#eeebe4', '--on-surface-variant': '#a6aab3',
    '--func': '#151a22', '--func-pressed': '#2d3341', '--border': '#2d3341', '--key-pressed': '#151a22',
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
  [`key[targetlayer=${FUNC_CAMADAS}]`]: { background: 'var(--func)', foreground: 'var(--on-surface)', 'font-size': '18sp' },
  [`key[targetlayer=${FUNC_CAMADAS}]:pressed`]: { background: 'var(--func-pressed)', foreground: 'var(--on-surface)' },
  [`key[output=${FUNC_APAGAR}]`]: { background: 'var(--func)', foreground: 'var(--on-surface)' },
  [`key[output=${FUNC_APAGAR}]:pressed`]: { background: 'var(--func-pressed)', foreground: 'var(--on-surface)' },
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
  saida['smartbar-candidate-word'] = { ...saida['smartbar-candidate-word'], 'font-size': '16sp' };
  saida['glide-trail'] = { foreground: 'var(--primary)' };
  // Linha de baixo do quadro de escrita e dos emojis: botões com cara de tecla e pouca margem interna
  // (a do FlorisBoard, 16 dp dos lados, espremia "ABC" e a língua em botões estreitos).
  saida['media-bottom-row-button'] = { background: 'var(--func)', foreground: 'var(--on-surface)', 'font-size': '18sp',
    padding: '2dp 0dp', margin: '3dp 5dp', shape: 'var(--shape)', 'border-color': 'var(--border)', 'border-width': '1dp' };
  saida['media-bottom-row-button:pressed'] = { background: 'var(--func-pressed)', foreground: 'var(--on-surface)' };
  saida['media-bottom-row-button:disabled'] = { foreground: 'var(--on-background-disabled)' };
  saida['key-popup-box'] = { ...saida['key-popup-box'], 'border-color': 'var(--border)', 'border-width': '1dp' };
  fs.writeFileSync(path.join(dir, id + '.json'), JSON.stringify(saida, null, 2) + '\n');
  console.log(id, Object.keys(saida).length, 'regras');
}
