# Aguiar Sensei — Teclado (Android) — instruções para o Claude

Teclado Android (IME) para os alunos do Prof. Luan Aguiar: português (BR), inglês, japonês e chinês num só teclado.
Projeto irmão do site, que está em `../Aguiarsensei` (Next.js + Firebase). Responda sempre em **português**.

## Checklist obrigatório em TODA tarefa que mude o teclado

Antes do relatório final, passar pelos três itens e **dizer no relatório o que foi feito em cada um**, inclusive "não se aplica, porque…".

### 1. Desempenho — ponderar se vale medir
Vale medir quando a mudança:
- roda **a cada tecla**: `Entrada.tecla`, sugestões, `emit()`;
- roda a cada traço da escrita: reconhecimento, `OrdemTracos`;
- carrega dicionário/modelo;
- faz chamada de rede: `/api/teclado` e download de modelo do ML Kit;
- anima algo;
- aumenta o APK.

Como medir:
- **Teste de tempo** no PC, no estilo do `rapido` de `PalavrasTest`. Metas: menos de 5 ms por tecla/sugestão e menos de 10 ms por traço.
- **Tamanho do APK** antes/depois. Assets novos: dizer quantos KB/MB.
- **No aparelho:** digitar rápido no emulador e/ou no celular e olhar travadas (`adb logcat` "Skipped frames"). Trabalho pesado sempre fora da linha da tela (`Dispatchers.Default`/`IO`). Dicionários carregados uma vez, em segundo plano.
- **Rede/Firestore:** contar as chamadas por ação do aluno e estimar o custo para N alunos. Throttle obrigatório (hoje: no máximo 2 consultas por abertura de campo — a primeira e uma confirmação 2,5 s depois —, com 2,5 s entre consultas). Nunca consultar a cada tecla.
- Respeitar a economia de bateria: nada de laço/timer rodando com o teclado fechado.

### 2. Segurança e privacidade
- **O que o aluno digita ou escreve nunca sai do celular.** Para a internet só vão: código de conexão, token do aparelho, pergunta "qual a língua agora?", UM kanji/hanzi cuja ordem dos traços saiu errada 2 em 3 vezes (para a página Revisar — exceção aprovada pelo professor em 2026-12-10, nunca o texto escrito) e downloads de modelos/dicionários. Nada de log de teclas, nem em `flog`/logcat de produção.
- Campos de **senha**, modo anônimo e `flagTextNoSuggestions`: sem aprendizado de palavras (Memoria, 0.1.3) e sem correção automática; senha/e-mail/URL também sem sugestões.
- **Tokens e segredos:**
  - token do aparelho só em SharedPreferences privadas, fora do backup (`backup_rules.xml`/`data_extraction_rules`);
  - nenhuma chave de servidor, keystore ou `google-services.json` com segredo no repositório;
  - endereço de servidor configurável e `http` só no build **debug**.
- **Rede:** só HTTPS em produção. Tratar erro e tempo esgotado com mensagem em palavras, sem travar o teclado.
- **Firestore e rotas do site:** qualquer campo ou coleção nova vale pelo **CLAUDE.md do site**. As regras vão **inteiras**, a partir de `../Aguiarsensei/docs/firestore-regras.rules`, com onde colar e como testar no Rules Playground. Rotas novas validam token e entrada e têm freio contra abuso.
- **Licenças:** conferir a licença de todo dicionário, modelo ou código adicionado. Registrar em `assets/aguiarsensei/licencas/` e na seção "Decisões".
- **Links/intents** (`aguiarteclado://…`): só preenchem; a ação exige toque do aluno.
- Se não houver implicação de segurança, dizer isso em uma linha.

### 3. Coesão — testar a relação com o resto
- **Onde mais é usado** (grep): `Entrada` e modos (PT/あ/かな/中/pīn), `BotaoModo`, `AtalhosModo`, `SugestoesPalavras`, Smartbar/`NlpManager`, `PainelEscrita`, `PainelKana`, `ImeController.emit`/`emitCompletion`, troca automática (`site/`).
- **Os modos continuam funcionando** depois da mudança: PT/EN, あ (romaji), かな (flick), 中 (pinyin), pīn (tons), escrita à mão ja/zh e a barra de espaço com o nome do modo.
- **O site:** se mexer no formato de `/api/teclado` ou em `tecladoLingua`, o lado do site tem de continuar compatível com versões antigas do teclado instaladas.
- **Acessibilidade e público mais velho:**
  - alvos de toque ≥ 44 dp (botões principais 48–64);
  - nunca informação só por cor;
  - estados e avisos escritos em palavras;
  - `contentDescription` nos botões só com símbolo;
  - funcionar com tema **claro e escuro** e com **fonte grande** do sistema.
- **Testes:**
  - `:app:testDebugUnitTest --tests "br.com.aguiarsensei.*"` (todos verdes; regra nova → teste novo, lógica pura fora do Android);
  - `:app:assembleDebug`;
  - teste no **emulador** tocando nas teclas (`adb input text` não passa pelo teclado) com captura de tela no scratchpad;
  - quando possível, também no **celular**.
- Relatar o que **não** pôde ser verificado (ex.: precisa do celular no cabo, de conta de aluno de teste ou do site publicado).
- **Testes com o site:**
  - a conta do professor é real; usar uid FALSO criado pelo Firebase Admin e apagar no fim;
  - desligar servidores, emulador e `adb reverse` que foram ligados.

## Roteiro (registrado em 2026-12-10)
O plano numerado original se perdeu num resumo da conversa. Este roteiro substitui o original; marcar ✅ ao concluir.

- ✅ **Fase 0 — testes:**
  - emulador e celular;
  - Chrome não repassa a língua do campo;
  - "teste do 么" com 110/112 depois do desempate.
- ✅ **Escrita à mão, parte 1:**
  - quadro com caneta e ML Kit;
  - verificador de ordem com dica discreta;
  - traço partido;
  - modo automático, tela cheia e espessura do traço.
- ✅ **Digitação:**
  - PT/EN com sugestões;
  - japonês romaji e kana flick;
  - chinês pinyin → hanzi;
  - pinyin com tons;
  - atalhos de iniciante.
- ✅ **Fase 3 — ligação com o site, parte 1:** conexão por código e troca automática de língua nos exercícios.
- ⬜ **1. Escrita à mão, parte pedagógica:**
  - ✅ histórico no celular: caractere com erro de ordem em 2 das últimas 3 vezes → aviso "Vale revisar" (0.0.25);
  - ✅ interruptor "💡 Dicas: sim/não" (0.0.25);
  - ✅ kanji/hanzi marcado vai para a página Revisar do site (Teclado 0.0.26 + site 1.5.32; decidido pelo professor em 2026-12-10: só o caractere e a língua);
  - medir falsos alarmes com mais amostras reais (meta < 2%);
  - segundo motor (cnn_chinese_hw, treinar no grupo "permissive").
- ✅ **2. Digitação, parte 2:**
  - ✅ conjugação de verbos e adjetivos -i japoneses (0.0.27);
  - ✅ prioridade do chinês pelo vocabulário HSK 1–3 do curso (0.0.28; a lista Jun Da NÃO foi usada — licença sem termos claros);
  - ✅ trocar de língua quando o exercício muda de etapa sem reabrir o campo (0.0.28: consulta + confirmação 2,5 s depois).
- ⬜ **3. Ligação com o site, parte 2:**
  - ✅ dicionários e listas gerados a partir de um JSON exportado **pelo site** (Teclado 0.0.29 + site 1.5.33);
  - estilos de traço como cosmético/artefato desbloqueável (o professor define).
- ⬜ **4. Acabamento:**
  - tela de boas-vindas com a marca (✅ link de privacidade próprio: PRIVACIDADE.md, 0.0.42);
  - ✅ nome "FlorisBoard" fora da interface em todas as línguas (0.0.42).
- ⬜ **5. Distribuição:**
  - um aluno de teste (build beta);
  - Play Store;
  - iOS por último.

## Decisões já tomadas
- Repositório separado do site; os dois são abertos juntos pelo `../aguiarsensei.code-workspace`.
- Base prevista: fork do **FlorisBoard** (Apache 2.0, Kotlin). Conferir a licença de todo motor ou dicionário que for adicionado (kanji, pinyin, escrita à mão).
- Escrita à mão (ja/zh): **motor próprio que combina os melhores motores**. Os candidatos rodam juntos, sempre no aparelho:
  - (a) motor nosso que compara a ordem dos traços com os dados do site (Hanzi Writer / Make Me a Hanzi);
  - (b) um motor que tolera ordem errada: ML Kit Digital Ink e/ou cnn_chinese_hw (LGPL 2.1, Keras → converter para TFLite; conferir a licença dos pesos);
  - (c) Zinnia/Tegaki, em avaliação.
  
  A escolha do vencedor vem do "teste do 么" da Fase 0.
- **Princípio pedagógico da escrita:**
  - o teclado aceita a **intenção** do aluno (o caractere mais provável), mesmo que a ordem esteja errada;
  - quando o motor (a) detecta ordem errada, mostra **sutilmente** a ordem correta: uma mini-animação ao lado do candidato, com os traços numerados (nunca só por cor);
  - não bloqueia, não exige clique e pode ser desligado num interruptor;
  - escrever na ordem certa sobe o caractere na lista de candidatos.
- **Justiça com o aluno: na dúvida, a favor do aluno.**
  - **Contam** como erro:
    - um traço feito claramente antes de outro que deveria vir primeiro;
    - um traço riscado no sentido inverso (início e fim trocados).
  - **Não contam** como erro (caligrafia apressada):
    - posição deslocada, inclinação, curvatura;
    - traço sobreposto;
    - traços emendados (escrita corrida);
    - tamanho.
  - A dica só aparece quando o emparelhamento traço a traço for inequívoco e a confiança for alta.
  - Respeitar ordens alternativas aceitas e as diferenças entre a ordem japonesa e a chinesa.
  - Só vira "Revisão" no site depois de o erro se **repetir** (ex.: 2 das últimas 3 vezes).
  - Antes de ligar a dica: medir os falsos alarmes com escrita real (rápida e caprichada) do professor. Meta: abaixo de ~2%.
- Licenças conferidas em 2026-12:
  - cnn_chinese_hw: código LGPL 2.1, sem modelo pronto, PyTorch → ONNX.
    - Treinar só o grupo "permissive" (Tomoe LGPL 2.1 + Make Me a Hanzi graphics.txt, Arphic PL). Não usar o grupo KanjiVG (CC BY-SA).
    - Rodar com ONNX Runtime.
    - Manter o arquivo do modelo substituível, com aviso de licença e créditos no app.
  - hanzi-writer-data / Make Me a Hanzi graphics.txt: Arphic PL (redistribuir com o aviso).
  - Make Me a Hanzi dictionary.txt: LGPL 3+.
- Pinyin: avaliar o Rime (librime, BSD).
- O site é a fonte da verdade: dicionários, ordem dos traços, artefatos e temas vêm de um script de exportação no site, não são copiados à mão.
- Por enquanto: só Android, só para uso do professor (APK instalado direto no celular). Depois um aluno; Play Store e iOS ficam para mais tarde.

## Regras permanentes
- **Privacidade**: o que for digitado nunca sai do celular. Nada de log de teclas. Sem aprendizado nem sugestões em campos de senha. A internet serve só para sincronizar perfil e temas.
- Público mais velho: teclas grandes, nunca informação só por cor, textos claros.
- Chaves e segredos nunca entram no repositório (`google-services.json` só se a configuração do Firebase permitir; nada de chave de servidor).
- Firestore: as regras ficam no Console do Firebase. Qualquer leitura ou escrita nova vem com as regras INTEIRAS reescritas a partir de `../Aguiarsensei/docs/firestore-regras.rules` (mesmo padrão do CLAUDE.md do site).
- **Dados do curso (fonte da verdade = site, Teclado 0.0.29 + site 1.5.33):** os geradores de `tools/` leem SÓ `tools/curso-do-site.json`, exportado pelo site com `node scripts/exportar-teclado.mjs` (no repositório do site; grava direto aqui). Nunca voltar a ler os `.ts` do site com expressão regular (perdia palavras sem avisar quando o formato mudava). Quando o vocabulário, os kanji ou os hanzi do site mudarem: exportar, rodar os geradores na ordem de `tools/curso.mjs` e commitar o JSON junto com os assets. Os geradores avisam se algum `src/data/*.ts` do site é mais novo que o JSON. O vocabulário de chinês do site mora em `src/data/zh-vocab.ts` (antes dentro de `VocabularyDashboard.tsx`).
- Ferramentas: priorizar as skills e conectores ligados ao Claude (ex.: `web-design-guidelines` para revisar UI), como no site; dizer no relatório qual foi usada ou por que nenhuma servia.
- **Antes do primeiro desbloqueio (Direct Boot, Teclado 0.1.5):** o Android abre o teclado logo depois de ligar o celular, quando preferências e arquivos do app ainda estão trancados — ler um deles derruba o teclado. Preferência nossa só por `br.com.aguiarsensei.Armazenamento.prefs(ctx, NOME)` (nunca `getSharedPreferences` direto); carregador com `lido`/arquivo começa com `if (!Armazenamento.liberado(ctx)) { Armazenamento.quandoLiberado(...) { carregar(app) }; return }` (o `FlorisApplication` chama `avisarDesbloqueio()` no ACTION_USER_UNLOCKED). Arquivo em `filesDir`/`noBackupFilesDir` idem: nunca marcar como lido antes do desbloqueio, senão a próxima gravação apaga o que o aluno tinha.

## Resultados da Fase 0
- 2026-12-10: o Chrome (Android 17, emulador) **não** repassa o `lang` do campo ao teclado. `hintLocales` chega null em `input`/`textarea`/`contenteditable` com `lang`, e também com `div lang`. Só chegam o `inputType` (WEB_EDIT_TEXT, AUTO_CORRECT, CAP_SENTENCES, MULTI_LINE) e o pacote `com.android.chrome`. → A troca automática pelo exercício precisa vir pela conta (Firestore: o site grava a língua do exercício atual; o teclado escuta).
- Emulador: o AVD tem `hw.keyboard=yes`; para o teclado aparecer na tela, `adb shell settings put secure show_ime_with_hard_keyboard 1`. O FlorisBoard só aparece depois de concluir o assistente inicial (abrir o app uma vez).
- "Teste do 么" (lab de escrita, só na versão de teste: `app/src/debug/.../lab/`): 112 amostras do professor, guardadas FORA do git em `../teclado-dados/` (com LEIA-ME; 飲 tem ordem incerta). ML Kit pôs o alvo em 1º em 103/112; erros = 幺→ㄠ, 厶→ㄙ (bopomofo), 很→佷 (variante rara) e 么↔幺.

## Escrita à mão no teclado (Teclado 0.0.8)
- Painel novo `ImeUiMode.HANDWRITING`, aberto pelo botão de caneta (1º da barra; ação `ImeActions.ShowHandwritingPanel`). Código em `app/src/main/kotlin/br/com/aguiarsensei/escrita/` (`Reconhecedor.kt`, `PainelEscrita.kt`).
- Motor: ML Kit Digital Ink no aparelho (modelo ~20 MB por língua, baixado uma vez). Por isso o app agora tem a permissão INTERNET (o FlorisBoard original não tinha) — os traços e o texto **não** saem do celular.
- Desempate (`Reconhecedor.reordenar`, com teste em `app/src/test/.../ReordenarTest.kt`): tira bopomofo; se o 1º palpite é raro (fora do curso e não é radical) e um dos 3 primeiros é ideograma do curso, ele sobe. Medido nas 112 amostras: 103 → 110 em 1º. Os 2 restantes (么↔幺) ficam para o verificador de ordem dos traços.
- Listas em `app/src/main/assets/aguiarsensei/` geradas por `node tools/gerar-listas-caracteres.mjs` a partir de `tools/curso-do-site.json` (HSK + caracteres do site; kanji N5–N1; radicais). Rodar de novo quando o site ganhar caracteres (ver "Dados do curso" em Regras permanentes).
- Nada é escrito sozinho: o aluno toca no candidato (ou em "✓ Usar"). Regra de justiça do CLAUDE.md vale aqui.
- Verificador de ordem dos traços (Teclado 0.0.11): `escrita/OrdemTracos.kt`. Gabaritos em `assets/aguiarsensei/tracos-zh.txt` (Make Me a Hanzi via hanzi-writer-data, Arphic PL) e `tracos-ja.txt` (KanjiVG, CC BY-SA 3.0; kana incluídos), gerados por `tools/gerar-tracos.mjs` (curso + radicais; 12 pontos por traço); licenças em `assets/aguiarsensei/licencas/`. Método: normaliza pela caixa, reamostra em 8 pontos, atribuição ótima (húngaro) traço do aluno → traço do gabarito; dica de ORDEM só se a ordem certa (ou variante de `ordens-aceitas.txt`) custa > 0,06 a mais que a achada; dica de DIREÇÃO só em traço longo, não-laço, com o sentido contrário 0,12 melhor. Não julga quando a contagem difere (traço partido/emendado) nem quando a forma está longe (custo > 0,30). Calibrado nas 112 amostras: 72 aprovadas, 8 dicas — todas erros reais (这 com 辶 primeiro, ぬ/め com o laço primeiro, conferidos pelos horários; 書 com a vertical do 聿 em 5º — KanjiVG e animCJK põem em 6º; a variante foi retirada na 0.0.12). Variante só entra em `ordens-aceitas.txt` conferida em duas fontes. Sintéticos: ordem 72/72, direção 70/72. Teste: `OrdemTracosTest` (inclui regressão nas amostras se `../teclado-dados` existir). No painel (0.0.13): quadradinho de 92 dp no canto inferior direito do quadro (`DicaMini`), SEM toque (o aluno escreve por cima): aparece em 0,35 s, refaz o caractere na ordem certa (0,32 s por traço; o traço errado leva 2,5× e fica em laranja-avermelhado E mais grosso, com ponto de início — nunca só cor), espera 1,2 s e some em 0,7 s. A frase de `textoDica` vai só para o leitor de tela. "💡" na faixa "Trocar:" repete. (A 0.0.12 cobria o quadro inteiro com texto — o professor achou pouco intuitivo e interrompia o raciocínio.)
- A comparação geométrica NÃO separa 么 de 幺 (≈ metade de acerto nas 12 amostras) — não usar para reordenar candidatos.
- Traço partido (Teclado 0.0.14): com UM traço a mais, `OrdemTracos.verificar` testa unir cada par (i<j) na ordem escrita e fica com a união de menor custo (precisa ≤ 0,20); o unido conta na posição de i e a direção dele não é julgada. Partir não é erro; começar um traço fora de hora é. Nas amostras: ね/れ/わ (15) foram escritos com a horizontal curta ANTES da vertical — KanjiVG e animCJK (svgsJaKana) põem a vertical em 1º e a horizontal como começo do 2º traço → dica "traços 1 e 2 trocados"; 去, 我, ぬ e 話 partidos passam; 2 飲 com dica. Regressão: 25 dicas. Dois a mais ou traços emendados (a menos): não julga. A verificação roda fora da linha da tela (`conferirOrdem`, Dispatchers.Default); ~2,5 ms por caractere no PC.
- Pendente: lista de frequência geral (Jun Da: confirmar licença antes de usar).
- Espessura do traço (Teclado 0.0.19, para todos): botão "✎ Traço: fino/médio/grosso/bem grosso" (3/5/8/12 dp, `OPCOES_TRACO`) no canto do quadro, guardado em "aguiarsensei"/`escrita_traco_dp`; só muda o desenho, não o reconhecimento. Os botões do canto ficam num FlowRow (quebram linha em vez de cortar). Pendente: estilizações específicas como cosmético/artefato desbloqueável — o professor vai definir.
- Escrita rápida (Teclado 0.0.10), botões no canto do quadro, guardados em `SharedPreferences` "aguiarsensei_escrita": "⏱ Auto" (`escrita_auto_ms`: não / 0,6 / 1 / 1,5 s) escreve sozinho o 1º palpite e limpa o quadro; a faixa passa a mostrar "Trocar:" com os palpites do último caractere — tocar troca, mas só apaga se o texto antes do cursor ainda termina com ele. "⛶ Tela toda" (`escrita_tela_cheia`): ver "Tela toda e jeito por língua" abaixo (desde 0.0.30; antes era um quadro de 62% da tela que escondia o site).
- Layout (Teclado 0.0.9): o FlorisBoard 0.6 (reescrita "keyboard3") carrega UM layout fixo em `keyboard3/extension/Loader.kt`; trocamos o alemão por `assets/extensions/org.florisboard.k3.foundation/keyboard/qwerty-pt.xml` (QWERTY, Ç na linha do meio, acentos do português primeiro ao segurar). A troca de idioma por subtipo ainda não existe nessa versão; por isso a tecla de função (ao lado da vírgula) abre a escrita à mão e, segurando, troca o teclado do sistema.
- Emulador: depois de `adb install -r`, a tela de configurações do FlorisBoard às vezes fica branca; `am force-stop` faz o sistema trocar de teclado (voltar com `adb shell ime set br.com.aguiarsensei.teclado.debug/dev.patrickgold.florisboard.FlorisImeService`). Testar num campo do Chrome é mais estável.

## Sugestões de palavras no teclado normal (Teclado 0.0.15)
- O FlorisBoard 0.6 não tinha sugestões funcionando (`LatinLanguageProvider.suggest` vazio, `emitCompletion` desligado). Motor próprio em `app/src/main/kotlin/br/com/aguiarsensei/palavras/`: `Palavras.kt` (puro, testado em `PalavrasTest`) e `SugestoesPalavras.kt` (composable chamado em `SmartbarMainRow`, que escuta `imeController.activeState` e entrega até 3 palavras a `nlpManager.suggestDirectly`).
- Listas `assets/aguiarsensei/palavras-pt.txt` (40 mil) e `palavras-en.txt` (30 mil), em ordem de frequência, geradas por `node tools/gerar-palavras.mjs <FrequencyWords content/2018> <LDNOOBW>` (licenças em `assets/aguiarsensei/licencas/LEIA-ME.txt`).
- Regras: completa pelo prefixo sem exigir acento ("voce" → você, "lica" → lição; a palavra inteira só sem acento vem primeiro); a língua da frase (últimas 6 palavras desde o último ponto) pesa PT ou EN; sem pista, português primeiro. Copia a maiúscula. Se o digitado já é palavra comum, só sugere continuações também comuns (nada de "Tudor"/"bemol"). Nada é trocado sozinho (sem autocorreção) e nada é aprendido do que o aluno digita.
- Tocar: `ImeController.emitCompletion` apaga o pedaço digitado e escreve "palavra " — pontuação logo em seguida (.,!?;:) ocupa o lugar do espaço (`espacoDaSugestao`, tratado em `emit()`; atenção: `K3String.toString()` NÃO devolve o texto, compara-se com `asK3String()`).
- Não sugere em senha, e-mail, endereço web, campo "sem sugestões" (`flagTextNoSuggestions`), modo anônimo, nem fora do modo TEXT. `suggestion__enabled` agora vem ligado (AppPrefs).
- Menos de 5 ms por sugestão no PC (teste `rapido`); as listas ocupam ~0,6 MB no APK e são carregadas uma vez, em segundo plano (Dispatchers.IO), quando a barra aparece.

## Modo japonês: romaji → kana → kanji (Teclado 0.0.16)
- Botão "PT" / "あ" no começo da barra de sugestões (`entrada/BotaoModo.kt`) troca o modo; fica guardado em SharedPreferences "aguiarsensei_entrada" e mostra um aviso escrito ("Digitação: Japonês (romaji vira kana)"). Código em `app/src/main/kotlin/br/com/aguiarsensei/entrada/` (`Entrada.kt`, `Romaji.kt`, `KanaKanji.kt`), testes em `EntradaTest`.
- Cada tecla passa por `ImeController.emit()` → `Entrada.tecla` (modo japonês): junta com o romaji pendente (só um começo de sílaba válido, até 3 letras — palavras latinas já escritas não entram) e converte (Hepburn e Kunrei; consoante dobrada → っ; "nn"/"n'" → ん, e "nn"+vogal vira ん+n…: konnichiha → こんにちは; "-" → ー). Maiúscula do auto-shift vira kana também. Pontuação vira 。、？！ e fecha o "n" pendente. ATENÇÃO: `adb shell input text` NÃO passa pelo teclado — no emulador, testar tocando nas teclas.
- Sugestões: o MAIOR final do trecho em hiragana que existe no dicionário (partícula grudada: "はねこ" → 猫), katakana do final e do trecho inteiro (テレビ), previsão por começo ("がっこ" → 学校); o "n" pendente conta como ん ("にほn" → 日本). Final de 1 sílaba só vale se for o trecho todo. Tocar troca só aquele final (`Entrada.trechoJapones` refaz a mesma conta) e não põe espaço.
- Dicionário `assets/aguiarsensei/kana-kanji.txt` (~15 mil leituras, ~345 KB) por `node tools/gerar-kana-kanji.mjs <jmdict-eng-common-*.json>`: vocabulário do site (N5, N4, N3 e compostos extras, do `curso-do-site.json`) primeiro, depois JMdict comum (CC BY-SA 4.0) ordenado pelo nível JLPT dos kanji. Rodar de novo quando o site ganhar vocabulário. Sem conversão de frase inteira (a conjugação está logo abaixo).
- Conjugação (Teclado 0.0.27; `entrada/Conjugacao.kt`, teste `ConjugacaoTest`): "たべました" → 食べました, "のんで" → 飲んで, "べんきょうしています" → 勉強しています, "こない" → 来ない, "たかかった" → 高かった, "たべ" → 食べ (o aluno continua em kana). Des-conjuga: regras "final conjugado → final de dicionário" por classe (ichidan, godan por linha, 行く, する/substantivo+する, 来る, adjetivo -i), procura a forma de dicionário em `assets/aguiarsensei/verbos-ja.txt` com a classe certa e troca só o começo pelo kanji. Lista (~4,9 mil linhas, 124 KB) por `node tools/gerar-verbos.mjs <jmdict-eng-common-*.json>` DEPOIS de `gerar-kana-kanji.mjs` (a ordem vem de kana-kanji.txt; o JMdict dá a classe). Fica de fora o que se escreve em kana: verbos "uk" do JMdict (a não ser que o curso use o kanji: 分かる, 出来る, 頂く), a leitura inteira quando o verbo comum dela é kana (いる, なる, おる, ある, する, くれる, しまう, もらう…: senão "います" viraria 射ます) e godan cujo potencial colide com elas (繰る/くれる). Na barra (`Entrada.sugerirJapones`): a conjugação vem na frente quando cobre um final pelo menos tão longo; logo depois de て/で é auxiliar e fica em kana (しております, たべてみます); terminações gramaticais no fim do trecho (ます, ました, です, でした, ない, たい…) não viram kanji (antes: 増す, 増した, 下). 頑張る não está nem no curso nem no JMdict comum sem ateji: がんばります fica em kana.

## Modo chinês: pinyin → hanzi (Teclado 0.0.18)
- Terceiro modo do botão ("中" — "Chinês (pinyin)"). Código em `entrada/Pinyin.kt`, testes em `PinyinTest`. `Entrada.sugerir/escolher/tecla` servem os três modos (PT, あ, 中); `ImeController.emitCompletion` apaga `Troca.apagar` letras e escreve `Troca.escrever`.
- O pinyin fica como letras latinas no campo (sem tons; ü = v). Sugestões: frase inteira montada por programação dinâmica (woxihuanxuexizhongwen → 我喜欢学习中文), palavras exatas, palavras que começam o trecho (escolher 我 deixa "我xihuan…" para continuar) e previsões (xuesh → 学生). ESPAÇO com pinyin pendente escolhe o primeiro candidato; . , ? ! : ; viram 。，？！：；. Letra com acento (é) quebra o trecho.
- Dicionário `assets/aguiarsensei/pinyin.txt` (~39 mil pinyins, ~905 KB) por `node tools/gerar-pinyin.mjs <pinyin_simp.dict.yaml>` (rime-pinyin-simp, Apache-2.0, derivado do AOSP PinyinIME). Só chinês simplificado. Desde a 0.0.28, em cada pinyin as palavras do vocabulário oficial do curso (`src/components/VocabularyDashboard.tsx` do site, HSK 1–3) vêm primeiro (nível 1 antes do 2 e do 3), depois o resto pelo peso do Rime; palavras do curso que faltavam no Rime entram com peso 1. Só palavras do vocabulário — não os caracteres soltos de `hsk.ts` (puxavam 衬/诉 para a frente sem motivo). A lista Jun Da não foi usada (licença sem termos claros).

## Teclado de kana "flick", atalhos de iniciante e barra de espaço (Teclado 0.0.20)
- Ordem do botão de modo: PT → あ (romaji) → かな (flick) → 中 (pinyin). A barra de espaço mostra o MODO ("Português", "日本語 · romaji", "中文 · pinyin"; `Modo.espaco`, em `ImeKeyboardBox`), não mais o layout "Pt-br".
- Modo かな (`entrada/PainelKana.kt`, regras puras em `Flick.kt`, teste `FlickTest`): em `ImeWindow`, `ImeUiMode.TEXT` mostra o painel de kana no lugar das letras. Grade 4×5: ◀ ▶ ー | あかさ たなは まやら | ⌫ 空白 ⏎; linha de baixo ABC, ゛゜小, わ(を ん ー), 、(。？！…), "Dicas: sim/não". Tocar = kana do centro; deslizar (≥ 22 dp) = esquerda/cima/direita/baixo (あ: い う え お); tocar de novo a mesma tecla em até 1 s passa para o próximo (só se o texto antes do cursor ainda termina com o que escrevemos). Com dicas (padrão, `aguiarsensei_entrada`/`kana_dicas`) cada tecla mostra os 4 kana das direções em letra menor; enquanto o dedo está na tecla, o centro mostra o kana que vai sair (em negrito se deslizou). A faixa de cima tem o botão de modo e as sugestões do modo あ (`Entrada.sugerirJapones`/`trechoJapones`). ⌫ segurado repete.
- ゛゜小 (`Flick.variante`): roda do último kana — つ→っ→づ, は→ば→ぱ, か→が, や→ゃ, あ→ぁ, う→ぅ→ゔ (katakana também).
- Atalhos de iniciante (`entrada/AtalhosModo.kt`) na barra de sugestões: modo あ sem sugestão → "? Como digitar", ー, ゛゜小, 「, 」; com sugestão, ー e ゛゜小 ficam à esquerda delas. Modo 中 sem sugestão → "? Como digitar", "ü = v", 、, 《, 》. Nos modos あ e 中 a fileira de sugestões não é trocada pelos botões de ação (`NlpManager.autoExpandCollapseSmartbarActions`, `modoFixo`); a seta ainda abre as ações.
- Modo pīn — pinyin COM TONS, sem virar hanzi (Teclado 0.0.21; `entrada/PinyinTons.kt`, teste `PinyinTonsTest`): número 1–4 depois da sílaba põe o tom (ni3hao3 → nǐhǎo; 5 ou 0 = neutro); a sílaba é o maior final válido do trecho de letras (lista de ~410 sílabas em `SILABAS`); marca na a/e, senão no o de "ou", senão na última vogal; "v" vira ü na hora; maiúscula mantida; sílaba sem vogal (m, n, ng, hm) deixa o número passar. Atalhos na barra: 1 ā, 2 á, 3 ǎ, 4 à, 5 neutro, ü, "? Como digitar". Ordem do botão de modo: PT → あ → かな → 中 → pīn. `Modo.temAtalhos` (JA, ZH, PY) decide a fileira fixa de atalhos.
- Layout `qwerty-pt.xml` (0.0.21): segurar a/e/i/o/u agora também dá ā/ǎ (as teclas "-charon" existiam mas não estavam na lista do segurar); segurar v dá ü ǖ ǘ ǚ ǜ (maiúsculas também).
- Respostas ao professor (para não esquecer): っ = repetir a consoante (kitte → きって), ou "xtu"/"ltu", ou ゛゜小 depois do つ; ー = tecla "-" (em ?123) ou o atalho ー.

## Conectar ao site e troca automática de língua (Teclado 0.0.22, site 1.5.29–1.5.30)
- O teclado NÃO faz login no Firebase. No site (Perfil → Teclado no celular, `/perfil/teclado`) o aluno gera um código de 8 números (10 min, uso único); no app, "Conectar ao site Aguiar Sensei" (1º item da tela inicial das configurações → `site/ConectarSiteActivity`) troca o código por um token do aparelho (`POST /api/teclado {op:'parear'}`) em `https://www.aguiarsensei.com.br` (COM www: sem www há redirecionamento 307 e o Android perde o token/POST). O token fica em `aguiarsensei_site` (preferências privadas, fora do backup). O site guarda só o sha256 (`teclado_aparelhos`).
- Link `aguiarteclado://conectar?codigo=…` (botão "Está neste celular? Abrir no teclado" no site) abre a tela com o código preenchido; só conecta quando o aluno toca em "Conectar".
- Troca automática (`site/Site.kt`, regra pura `site/TrocaAutomatica.kt`, teste `TrocaAutomaticaTest`): em `FlorisImeService.onStartInputView`, se conectado e o app é navegador (Chrome, WebAPK, Samsung, Firefox, Edge, Brave), faz `GET /api/teclado` (se a última consulta foi há menos de 2,5 s, ESPERA o resto em vez de pular — `TrocaAutomatica.espera`) e repete 2,5 s depois (`CONFIRMAR_MS`), porque o site reaproveita o mesmo campo entre etapas e pode gravar a língua nova logo depois de o campo reabrir; abrir outro campo cancela as consultas pendentes. Cada consulta (`Authorization: Teclado <token>`) → `{lingua, ate, agora}`. Só aplica aviso NOVO ((lingua, ate) ≠ `ultimo_aplicado`) e com menos de 2 h (relógio do servidor) — então troca manual do aluno é respeitada até o próximo exercício. pt/en → PT; ja → último modo japonês usado (`Entrada.ultimoJapones`: あ ou かな); zh → 中. Também grava `escrita_lingua` (JA/ZH) do quadro de escrita. Aviso escrito (faixa `Aviso`, ver "Avisos e histórico de ordem"): "Exercício em japonês: teclado あ". 401 = desconectado pelo site → apaga o token.
- O site avisa a língua em `users/{uid}.tecladoLingua` (ExerciseEngine, só para quem tem `tecladoAparelhos > 0`, só quando muda): passo 2 (tradução) = pt, senão a língua do módulo.
- "Desconectar este celular" apaga o token e chama `{op:'sair'}` (o site tira o aparelho da lista).
- Teste no emulador: `next dev` no PC + `adb reverse tcp:3000 tcp:3000` + endereço `http://localhost:3000` no campo "Versão de teste" (10.0.2.2 não alcançou o next dev; só o debug aceita http e mudar o endereço). Usar uid FALSO criado pelo Firebase Admin e apagar no fim.
- Ainda não troca se o exercício muda de passo SEM o campo de texto ser reaberto (o teclado só pergunta ao abrir um campo).

## Marca (Teclado 0.0.17)
- Nome "Teclado Aguiar Sensei" (`floris_app_name` em values/strings_dont_translate.xml; "(teste)" no debug e "(beta)" no beta). `app_name` trocado só em inglês, pt-BR e pt (as outras línguas do FlorisBoard ainda dizem FlorisBoard). Textos que dão CRÉDITO ao FlorisBoard (licença, "sobre", loja de extensões, link de código-fonte) ficam — a licença Apache 2.0 pede os avisos.
- Ícone: logo do site (public/icons/logo.svg, o "A"-torii) em vetor (`drawable/ic_app_icon_foreground.xml` e `_monochrome`, em main, debug e beta), fundo `ic_app_icon_background` = #C0281E (vermelho do carimbo).
- applicationId `br.com.aguiarsensei.teclado` (debug: `.debug`). As classes continuam em `dev.patrickgold.florisboard.*` (só o identificador do app mudou). Teclado no adb: `ime set br.com.aguiarsensei.teclado.debug/dev.patrickgold.florisboard.FlorisImeService`. Por ser app NOVO, o celular pede confirmação na tela ao instalar pelo USB.
- Pendente: tela de boas-vindas ainda tem o desenho e as cores do FlorisBoard e o link "Privacy policy" aponta para o FlorisBoard — trocar antes de publicar.

## Como compilar (PC do professor)
- Ferramentas instrumentais (podem ser baixadas de novo) em `F:\AndroidData`: `sdk\` (ANDROID_HOME, com NDK 29.0.14206865 e CMake 4.1.2), `gradle\` (GRADLE_USER_HOME), `avd\` (ANDROID_AVD_HOME), `rust\` (RUSTUP_HOME/CARGO_HOME, toolchain 1.93.0 com host gnu). JDK: `E:\Android Studio\jbr` (JAVA_HOME).
- `./gradlew :app:assembleDebug` gera `app/build/outputs/apk/debug/app-debug.apk`.
- Se o Rust falhar com "Acesso negado (os error 5)": provavelmente o antivírus travou um arquivo. Rodar o `cargo rustc` de `lib/native/src/main/rust` uma vez por alvo (o comando aparece no log) e compilar de novo.
- Sempre `./gradlew --stop` ao final.

## Avisos e histórico de ordem (Teclado 0.0.25)
- Toast NÃO aparece quando o sistema bloqueia as notificações do app (logcat: "Suppressing toast ... by user request"). Por isso todo aviso usa `aviso/Aviso.kt`: `Aviso.mostrar(texto, longo)` → faixa escura no alto do teclado (`FaixaAviso`, em `ImeWindow`), 17 sp, liveRegion, some em 2,5 s (4,5 s se longo), sem toque. Não voltar a usar Toast.
- `OrdemTracos.julgar` devolve `null` quando NÃO julga (sem gabarito, contagem diferente, forma longe) e lista vazia quando a ordem está certa — não confundir os dois.
- `escrita/HistoricoOrdem.kt` (teste `HistoricoOrdemTest`): por caractere (`"ZH:人"`), as últimas 3 avaliações ("C"/"E") nas prefs `aguiarsensei_escrita_hist`, só no celular. O julgamento fica PENDENTE e só é gravado quando o aluno escreve o próximo caractere ou fecha o painel (`assentar`); trocar o candidato refaz o julgamento para o escolhido. Ao entrar em revisão (2 "E" em 3) e com dicas ligadas: aviso "Ordem dos traços de X: diferente em 2 das últimas 3 vezes. Vale revisar."
- Interruptor "💡 Dicas: sim/não" (`escrita_dicas`, padrão sim): fica na faixa de candidatos quando o quadro está vazio (no canto do quadro ocupava espaço demais). Desligado: sem mini-animação e sem aviso, mas o histórico continua.
- Problemas conhecidos: os botões do canto do quadro (FlowRow) engolem traços que começam perto deles em quadros pequenos; 十 sintético (adb) é lido como "+"/"t" pelo ML Kit — testar com 人.
- Envio para a página Revisar (Teclado 0.0.26): ao ENTRAR em revisão, se conectado e for kanji/hanzi (`site/FilaOrdem.kt`, teste `FilaOrdemTest`; kana fica só no celular), o item "ja:書"/"zh:人" vai para a fila `fila_ordem` (prefs do site, máx. 50) e `Site.enviarOrdem` manda `POST /api/teclado {op:"ordem", lingua, caractere}`. Sem rede/429/500: fica na fila e tenta de novo ao abrir um campo; 200/400: sai da fila; 401: apaga token e fila. No site: `users/{uid}/kanji_progress|hanzi_progress/{c}` ganha `ordemTracos {vezes, ate}` e fica vencido agora; o cartão da revisão avisa "Veio do teclado" e mostra a ordem certa na resposta (some depois de revisado). Limite no servidor: 30/h por aparelho; o mesmo caractere ainda pendente só é regravado após 6 h. Mesmo com "Dicas: não" o envio acontece (só o aviso some). Esta é a ÚNICA exceção a "nada do que é digitado sai do celular".

## Tela toda, jeito por língua e deslizar (Teclado 0.0.30)

- **Tela toda** (`escrita/CamadaTelaToda.kt`): o painel publica a camada em `CamadaTelaToda.conteudo` e encolhe para a faixa de palpites + linha de baixo; `ImeRootWindow` (`ime/window/ImeWindow.kt`) a desenha TRANSPARENTE do topo da tela até o topo do teclado (o exercício do site continua à vista) e `ImeWindowController.onComputeInsets` passa a receber toques na tela toda enquanto ela existe. Traço em tinta #17191F com contorno branco (legível sobre página clara ou escura), moldura tracejada no vermelho do carimbo, pílulas "⏱ Auto" e "✕ Sair" (48 dp). **Sair = um toque rápido com o quadro vazio** (< 200 ms e < 6 dp, `ehToqueDeSair`) — com traços no quadro um toque é um ponto do caractere. Não existe mais a prévia "Texto: …".
- **"↵ Enviar"** na linha de baixo: escreve o melhor palpite pendente e manda Enter (o site corrige ao receber Enter e passa sozinho para a próxima questão).
- **Jeito por língua** (`entrada/Jeito.kt`, `SharedPreferences` "aguiarsensei_entrada" `escrita_ja`/`escrita_zh`): o último jeito que o aluno escolheu (escrita à mão ou teclado) vale como inicial para aquela língua. `ImeController.handleStartInputView` não volta mais ao TEXT a cada campo novo: abre na escrita se `Jeito.abrirNaEscrita`. Só o ALUNO muda o jeito (ShowHandwritingPanel/ShowTextPanel); a troca automática do site (`Site.aplicar`) só aplica: resposta em português sempre abre no teclado, sem apagar a preferência. A língua do quadro (`Jeito.linguaEscrita`, chave antiga `escrita_lingua`) é observada pelo painel.
- **Deslizar para digitar — motor NOSSO (Teclado 0.0.32; liga/desliga próprio na 0.0.33: "aguiarsensei"/`deslizar_ligado`, padrão sim, em Ajustes → Escrita à mão e aparência — a opção `glide__enabled` do FlorisBoard é de depuração e fica escondida, não usar).** A reescrita "k3" do FlorisBoard não tem glide (`TextKeyboardLayout.kt` e `StatisticalGlideTypingClassifier.kt` estão inteiros comentados; não mexer neles). `deslizar/Deslizar.kt` (puro, `DeslizarTest`): caminho ideal = centros das teclas das letras (acento → letra base), candidatas indexadas por (1ª, última letra) entre as 3 teclas mais perto do início/fim, nota = distância média em larguras de tecla (N = 32 pontos, σ 0,45) + 1,2·ln(frequência); ideal guardado em FloatArray. Nos testes: 17/20 palavras comuns em 1º (erros ambíguos: comer/colher, beber/bebê, hello/gelo), 4 ms por gesto no PC, 30,5 mil palavras (`Palavras.paraDeslizar()`). `deslizar/DeslizarNoTeclado.kt`: só modo PT e `glide__enabled` (padrão sim); monta o motor fora da tela quando as teclas mudam (`ImeKeyboardBox`); em `trackPointerInput` (PointerTracker.kt) o gesto que começa numa LETRA e anda > 0,7 tecla em < 300 ms (antes do toque longo dos acentos), com um dedo só, vira deslizar: `cancelAll()` no rastreador (a tecla só sairia ao soltar, então nada é digitado) e os eventos não vão mais para ele. Rastro em vermelho do carimbo (55%) desenhado em `ImeKeyboardBox`. Ao soltar: escreve a melhor (com espaço antes se o texto termina em letra/pontuação; maiúscula conforme o shift) e as outras aparecem na faixa (`Entrada.sugerir` → `DeslizarNoTeclado.alternativas`) enquanto a palavra está antes do cursor — tocar troca (`emitCompletion`).

## Ajustes da escrita, estilos de traço e tema (Teclado 0.0.31, site 1.5.36)

- **Tela "Escrita à mão e aparência"** (`ajustes/AjustesActivity.kt`): na tela inicial dos Ajustes do app (logo abaixo de "Conectar ao site") e no botão "⚙ Ajustes" do quadro (que substituiu o "✎ Traço"). Tema, estilo e espessura do traço (com amostra de 人 desenhada em cada opção), escrever sozinho, tela toda sempre, dicas. Estado sempre em palavras ("— escolhido", "Sim/Não").
- **`escrita/PrefsEscrita.kt`**: StateFlows dessas preferências (mesmas chaves de antes em "aguiarsensei" + `escrita_estilo`); painel, camada e ajustes observam os mesmos valores. `desenharTracos` desenha os 4 estilos: SIMPLES, CONTORNO (miolo apagado com BlendMode.Clear — exige `graphicsLayer(CompositingStrategy.Offscreen)`; na tela toda o site aparece por dentro), BORDA (tinta com borda clara) e PINCEL (largura pela velocidade, `larguraPincel`). Os estilos são para todos; cosméticos desbloqueáveis continuam a definir pelo professor.
- **Tela toda lembrada**: a preferência fica ligada; o toque rápido / "✕ Sair" só pausa NESTE campo (`CamadaTelaToda.pausada`), e `ImeController.handleStartInputView` despausa no campo seguinte — a próxima questão volta na tela toda. Desligar de vez: Ajustes. Na tela toda a tinta segue o tema (escura com halo claro de dia, clara com halo escuro à noite; `ThemeController.effectiveThemeMode` ficou público).
- **Linha de baixo do quadro** (igual nos dois modos): ABC · língua · ↶ · Espaço/✓ Usar (largo) · ⌫ · "↵ Enviar" em vermelho de carimbo. Na tela toda ela fica 15% mais alta.
- **Tema** (`ajustes/TemaTeclado.kt`, chaves `tema_escolha`/`tema_site`): Igual ao site (padrão) / Diurno / Noturno / Igual ao celular → grava `theme__mode` do FlorisBoard. O site manda `tecladoLingua.tema` ("claro"|"escuro") junto com a língua; `Site.consultar` aplica a cada consulta (independe da troca de língua). Antes de o site dizer, segue o celular.

## Temas Washi/Sumi e micro-animações (Teclado 0.0.34)

- Identidade aprovada na prancha 01 (`arte-teclado/prancha-01-direcao-visual`, feita no VectorCraft). Temas `aguiar_washi` (dia, papel do site) e `aguiar_sumi` (noite) em `assets/extensions/org.florisboard.themes/stylesheets/`, gerados a partir de `floris_day.json` (só cores e regras de tecla mudam). São o padrão de dia/noite (`AppPrefs.theme`); `TemaTeclado.carregar` passa quem ainda estava em floris_day/floris_night (tema escolhido à mão fica).
- Teclas de função (camadas e apagar) em tom de papel mais escuro (`--func`); Enter no vermelho do carimbo com a ação em palavra (`visual/TeclaEnviar.kt`: Enviar/OK/Ir/Seguir/Buscar; quebra de linha mantém o ícone). Em "Enviar" vai o selo 送.
- Animações (`visual/Movimento.kt`, preferência "Animações do teclado" nos Ajustes, como `data-motion` do site): tecla afunda 1,5 dp em 90 ms / volta em 140 ms (graphicsLayer, só a camada da tecla), carimbo do 送 em 260 ms ao soltar, rastro do deslizar some em 180 ms. "Menos": só a cor muda; "Paradas" (ou Android com animações desligadas): nada se mexe.
- Os temas são gerados por `tools/gerar-temas.cjs` (0.0.36): mude lá e rode, não edite o JSON à mão. A linha de baixo dos painéis (`media-bottom-row-button`) tem cara de tecla e margem interna de 2 dp — a do FlorisBoard (16 dp dos lados) espremia os botões estreitos do quadro de escrita.
- `VisualTest` valida as duas folhas no Snygg em modo estrito — mudar a folha à mão sem rodar o teste pode quebrar o tema no celular.

## Quadro na tela toda: faixa de cima e Enter (Teclado 0.0.36)

- Na tela toda, aviso e botões (⏱ Auto, ✕ Sair) ficam numa só `Row` no topo: o aviso tem `weight(1f)` e quebra em 2 linhas; antes o aviso reservava 120 dp e os botões usavam ~260 dp (ficavam sobrepostos).
- O Enter do quadro usa `visual.ConteudoEnter` (mesmo rótulo e selo 送 da tecla do teclado) e as mesmas margens dos outros botões da linha; pesos ABC 1 · língua 1 · ↶ 1 · espaço 2 · ⌫ 1,2 · Enter 1,8 (≈ 43 dp nos estreitos em 390 dp).

## Correção automática, contexto e som (Teclado 0.0.35)

- `palavras/Corretor.kt`: distância de edição com pesos de celular (tecla vizinha 0,6, letras trocadas 0,7, letra dobrada/faltando dupla 0,5, acento e cedilha 0) + chance da palavra (posição na lista, misturada com os pares do Tatoeba em `pares-pt.txt`, gerado por `tools/gerar-pares.mjs`). Só corrige se a melhor for bem mais provável que o digitado (régua mais frouxa para palavras longas) e ≥ 1 ponto melhor que a segunda; nunca troca palavra que existe, abreviação ("vc"), nome com maiúscula no meio da frase, começo de palavra comum ("obri") nem por inglês numa frase em português.
- Onde age: `ImeController.emit` ao digitar espaço ou `.,!?;:` (`podeCorrigir`: modo PT, opção ligada, sem senha/e-mail/URL/"sem sugestões", e **não** em campo de navegador/WebAPK sem a flag de autocorreção — as respostas do site usam `autoCorrect="off"`). ⌫ logo depois desfaz e a palavra fica "mantida" na sessão (`Corretor.manter`, só na memória). Na faixa: correção primeiro e a digitada entre aspas “assim” (tocar mantém). Depois do espaço, a faixa prevê a próxima palavra pelos pares.
- `CorretorTest.avaliacaoComErrosAleatorios` mede 364 erros sintéticos: ~64% corrigidos certo, ~30% deixados, ~5% trocados errado (casos ambíguos). Mexeu nos pesos? Rode e compare.
- Som das teclas e vibração: interruptores em "Escrita à mão e aparência", ligados às preferências do FlorisBoard (`inputFeedback.audioEnabled/hapticEnabled`). Os sons próprios do passo 4 devem respeitar o mesmo `audioEnabled`.

## Sons de papel e carimbo (Teclado 0.0.37)

- Feitos no SoundCraft (`arte-teclado/sons/sons-teclado.session` + os WAV): ruído filtrado com queda rápida — papel (letras, 27 ms, ~3,8 kHz), apagar (32 ms, ~1,7 kHz), espaço (41 ms, ~1 kHz) — e carimbo no Enter (seno de 118 Hz saturado + estalo, 139 ms). Em `res/raw/tecla_*.wav` (mono, 16 bits, 23 KB no total).
- `visual/SonsTeclado.kt`: SoundPool (4 vozes, tom ±4% a cada toque), carregado em `PrefsEscrita.carregar`. `AndroidInteractionController.performAudioFeedback` usa nossos sons quando "Tipo de som" = Papel e carimbo, **só ao apertar** (o FlorisBoard pedia som também ao soltar: dois cliques por tecla); se ainda não carregou, cai no clique do Android. O Enter do quadro de escrita chama `SonsTeclado.tocarSeLigado`.
- Tudo respeita "Som das teclas" (`inputFeedback.audioEnabled`) e o volume do FlorisBoard.

## Troca de língua sem fechar o teclado (Teclado 0.0.38)

- O site mantém o MESMO campo aberto entre exercícios e só apaga a resposta (`setAnswer("")`), então `onStartInputView` não roda de novo. `ImeController.handleUpdateSelection` chama `Site.aoMudarTexto`: com o cursor no início, confere no campo se está vazio; campo que tinha texto e esvaziou = exercício novo → pergunta a língua depois de 1 s e confirma 2,5 s depois (`TrocaAutomatica.campoEsvaziou`).
- Log `AguiarSite` (logcat): só eventos e o código da língua, nunca texto.

## Rasgo no espaço (Teclado 0.0.39)

- Estilo de traço `EstiloTraco.RASGO` (passo 5 da identidade). Referência no EffectCraft: `arte-teclado/rasgo/rasgo.ecproj` e `rasgo-referencia.png` (fora do git, como os sons).
- `visual/Rasgo.kt`: céu de 320 px gerado uma vez em código (fundo #12062A, nebulosas #4C1D95/#7C3AED, 90 estrelas), repetível sem emenda, como `BitmapShader`; `rasgar()` refaz o traço com pontos a cada 3,5 dp empurrados até 1,6 dp por um ruído fixo (o começo não treme enquanto se escreve). Desenho em `desenharTracos`: dois brilhos lilás (servem de halo sobre o site), borda clara rasgada e o céu por dentro.
- Canvas comum em todas as versões (sem AGSL: o resultado é o mesmo e fica um caminho só). O céu desliza (24 s por volta) só com animações "normais" e enquanto há traço; `derivaRasgo` é lido dentro do Canvas, então só o desenho se refaz.
- **Substituído pelo Tanabata na 0.0.44** (o professor achou simples demais). Ficaram só `rasgar()` e `ruido()`, usados pela nebulosa e pelas estrelas do Tanabata; quem tinha o Rasgo escolhido volta para o Simples.

## Escolher o estilo dentro do teclado (Teclado 0.0.40)

- Botão "✎ Estilo" no quadro de escrita (ao lado de "⚙ Ajustes") e na tela toda (embaixo de Auto/Sair). Abre `escrita/EscolhaEstilo.kt`: os 5 estilos com o 人 desenhado (`amostraTracos`, agora em PrefsEscrita.kt e usado também nos ajustes), o nome e "✓ em uso" + borda grossa na escolhida. Tocar já vale (`PrefsEscrita.mudarEstilo`) e fecha; "✕ Fechar" sai sem mudar. Enquanto aberta, toques no fundo não viram traço.

## Traço que esmaece em vez de sumir (Teclado 0.0.41)

- No automático, o traço esmaece nos últimos 60% da espera (até 0,7 s) até 35% de opacidade (`Tempos.esmaecer`); voltar a escrever devolve o traço inteiro na hora (`opTracos.snapTo(1f)` no início do LaunchedEffect). A letra sai no mesmo tempo de antes.
- Ao virar letra (automático, "Usar" ou palpite), `soltarTracos()` passa o traço para a camada "saindo", que termina de sumir em `Tempos.sumir` (320 ms normal, 160 ms menos, 0 paradas) enquanto o quadro já está livre.
- Gancho para o futuro: `visual/Sumir.kt` (`JeitoDeSumir`, hoje só ESMAECER). Cada tema poderá ter o seu jeito (ex.: pétalas de rosa), desenhado na camada "saindo".

## Nome próprio, licença e otimização (Teclado 0.0.42)

- **Licença (Apache 2.0):** pode tirar a marca FlorisBoard da interface (a licença nem dá direito de usar a marca). Obrigatório e mantido: o arquivo LICENSE, os cabeçalhos de copyright nos arquivos-fonte, o aviso de que o código foi modificado (`NOTICE`, README) e a cópia da licença dentro do app (Sobre → Licença do projeto, "Baseado no FlorisBoard, licenciado sob Apache 2.0"). Os dados de terceiros (CC BY-SA, Arphic etc.) seguem com os créditos em `assets/aguiarsensei/licencas/LEIA-ME.txt`. Pacotes internos (`dev.patrickgold.florisboard`, ids `org.florisboard.*`) ficam: o aluno não vê, e renomear quebraria temas/preferências salvos.
- **Trocado:** "FlorisBoard" → "Teclado Aguiar Sensei" nos textos de todas as línguas (menos o crédito da licença); temas "Floris Day/Night…" → "Clássico claro/escuro", "Preto puro", "Cores do celular…"; links de código, mudanças, erros e privacidade → este repositório (`PRIVACIDADE.md`); sem o atalho para a loja de temas do FlorisBoard nem o link de feedback deles. Removidos do repositório: ROADMAP, CONTRIBUTING, CODE_OF_CONDUCT, AI_POLICY, crowdin, fastlane e modelos/financiamento do `.github` deles.
- **Otimização:** `han.sqlite3` (pacote chinês por formato, 7,4 MB) estava desligado no próprio FlorisBoard — removido. Bibliotecas nativas só ARM no beta/release (+ x86_64 no debug, para emulador). APK debug 76 → 60 MB; release (R8) 23 MB, lint sem erros. Corretor: filtro de letras (`Dicionario.mascara`, `Corretor.letrasDiferentesMax`) + pares buscados uma vez (`Pares.chancesDepois`): correção 2,1 → 0,6 ms por palavra, sugestões 1,7 → 1,2 ms por tecla (PC, JIT aquecido), mesma avaliação (234/111/19).
- Ainda não testado: o APK release no celular (precisa de assinatura; fica para o beta do aluno de teste — conferir se o R8 não quebrou nada).

## Emojis, kaomoji e sugestões em todo app (Teclado 0.0.43)

- Tecla 😊 (`emoji`, `@fl:action/show_media_panel`) na linha de baixo do português, entre a vírgula e a tecla de função. O painel tem abas "😀 Emoji" (o do FlorisBoard) e "(＾▽＾) Kaomoji" (`emoji/PainelKaomoji.kt`, dados em `emoji/Kaomoji.kt`: 13 grupos com nome em português + japonês, incluindo os emoticons clássicos; teste `KaomojiTest`). A aba escolhida fica lembrada enquanto o teclado está aberto (`AbaEmoji`).
- **Instagram e outros apps marcam o campo como "sem sugestões"** e a barra sumia. Regra nova em `palavras/RegraCampo.kt` (teste `RegraCampoTest`), usada pela barra e pelo corretor: app comum mostra a barra mesmo assim (correção como 1ª opção) e só corrige sozinho se o campo aceitar autocorreção; navegador (respostas do site) obedece como antes.
- Diagnóstico no logcat, etiqueta `AguiarPalavras` (só motivos e contagens, nunca texto): carga das listas (tamanho e ms), "sugestoes bloqueado:<motivo>" / "sugestoes PT:3", "correcao: nao tenta (<motivo>)" / "corrigiu". Foi assim que se achou o caso do Instagram (o MIUI não deixa o adb digitar: o teste precisa do professor).

## Cosméticos desbloqueáveis (Teclado 0.0.44, site 1.5.37)

- Aprovado pelo professor (2026-12-11): como as molduras do site, só ALGUNS artefatos dão cosmético, liberado quando o artefato fica completo; o acabamento (bronze/prata/ouro) enriquece o efeito. Três degraus: 🖋 **Traço** (comum: traço + jeito de sumir), 🔮 **Feitiço** (raro: + som ao escrever + selo ao virar letra), 👑 **Teclado inteiro** (lendário: + tema, sons de tecla e Enter).
- Catálogo (9: 4 de japonês, 4 de chinês e 1 de inglês) em `cosmeticos/Cosmeticos.kt` e, no site, `src/lib/artifacts/tecladoCosmeticos.ts` — **os dois precisam bater** (o teste `CosmeticosTest.catalogoBateComOSite` confere quando o site está na pasta vizinha). JA: Kitsune-bi, Tanabata, Senbazuru (feitiço), Orochi (teclado). ZH: Taiji, Bússola 司南, Lanternas (feitiço), Portão do Dragão (teclado). EN: só Alice — o professor parou o inglês nela em 2026-12-18 (quem estuda inglês quase não escreve à mão); Sherlock, Stonehenge e Excalibur saíram do catálogo. Um por rodada, cada um prototipado nos programas do ArtCraft e aprovado pelo professor. Prontos: **Tanabata**, **Kitsune-bi**, **Senbazuru**, **Orochi**, **Taiji** (0.1.8), **Bússola** (0.1.9), **Lanternas** (0.1.10), **Portão do Dragão** (0.1.11), **Alice** (0.1.12). Catálogo completo; em aberto: talvez um teclado inteiro do Gato de Cheshire.
- Desbloqueio: `POST /api/teclado {op:'cosmeticos'}` com o token do aparelho → `{artefatos:{id: 0|1|2}}` (o site calcula `artifactPath` com os módulos gerais + personalizados do aluno; professor/admin recebem todos em ouro). `Desbloqueios` guarda no celular (vale sem internet); consulta ao abrir campo (no máximo a cada 6 h) e ao abrir o ✎ Estilo (1 por minuto); desconectar apaga. Um estilo bloqueado nunca é desenhado: `Desbloqueios.emUso` cai para o Simples.
- ✎ Estilo do teclado: embaixo, "✨ Coleção mágica" com prévia, degrau e acabamento; bloqueado aparece apagado com "🔒 Complete no site: <artefato>". Os ajustes do app só listam os desbloqueados.
- **Tanabata 天の川** (`cosmeticos/Tanabata.kt`, referência no EffectCraft `arte-teclado/rasgo/tanabata.ecproj`): halo de noite #160F3A (3 camadas em vez de desfoque), nebulosa #6D4BEF de borda irregular que respira, rio #8FD3FF, miolo branco que afina nas pontas, estrelas de 4 pontas fixas ao longo do traço que cintilam, poeira estelar na ponta do dedo (`PoeiraEstelar`, 160 grãos em arrays fixos). Ao virar letra (`JeitoDeSumir.SUBIR_ESTRELAS`, 1,1 s): o rio apaga antes, as estrelas sobem e a poeira sai de todo o traço. Prata: mais estrelas e rio prateado; ouro: estrelas douradas e miolo morno. "Menos"/"paradas": tudo parado, sem poeira. Relógio (`relogioMagico`) só corre com traço na tela e é lido dentro do Canvas; geometria dos traços terminados fica em cache por identidade.

## Tanabata em luz (Teclado 0.0.45)

- O professor achou o Tanabata da 0.0.44 fraco. Estudamos os efeitos do React Bits (reactbits.dev: Splash/Glow/Ghost Cursor, Galaxy, Lightning): o segredo é tratar o traço como LUZ (soma + 1-exp(-x)), bloom por desfoque, ponta que esfria (calor), ruído fbm deformado e estrelas com queda suave + reflexo em cruz. Licença do React Bits: MIT + Commons Clause, proíbe portar os componentes — **nada do código deles foi copiado**, só as técnicas.
- Ajustado numa página de teste (artefato "Tanabata: teste do traço", WebGL) e aprovado pelo professor com: espessura 6, brilho do rio 5%, nebulosa 40%, céu noturno 105%, estrelas 15%, ponta incandescente 0,25 s, poeira 5% (constantes em `TanabataLuz`).
- `cosmeticos/TanabataLuz.kt` (Android 13+): máscara (R luz, G calor, B céu) → desfoque médio 4,6 dp ×0,3 + largo 17 dp ×0,7 (RenderEffect, somados com PLUS) → shader AGSL (bolsão de noite com borda de nuvem, nebulosa, estrelas) → miolo nítido em Canvas. Ao virar letra a luz apaga em fade³ e o céu em fade^0,35 (as estrelas sobem com o céu ainda lá). No fundo claro as estrelas que sobem são violeta com halo de noite. O shader é compilado uma vez; se falhar, logcat `AguiarTanabata` e volta para o desenho simples (`Tanabata.kt`, que também foi suavizado). Na tela toda o bolsão usa a noite inteira (o fundo é o site).

## Kitsune-bi 狐火 (Teclado 0.0.46)

- Cosmético 🖋 Traço do artefato Kitsune-men (`ja-kitsune-men`, `EstiloTraco.KITSUNE`). O traço acende como fogo-fátuo: chamas azuis e frias sobem tremulando de um fio de luz; ao virar letra, o fogo se recolhe em 4 bolinhas (onibi) que sobem em ziguezague e se apagam (`JeitoDeSumir.ONIBI`, 1600 ms).
- Regra do professor para todos os cosméticos: **o miolo não precisa ser sólido** (aqui ele cintila, mas nunca abaixo de 70%), desde que a letra fique legível e tudo acompanhe a espessura do aluno (`KitsuneBi.escala`).
- Aprovado na página de teste (artefato "Kitsune-bi 狐火: teste do traço") com os ajustes padrão: chamas, tremor, brilho e névoa 100%, faíscas 40%, 4 bolinhas.
- `cosmeticos/KitsuneBi.kt`: mesmo caminho do TanabataLuz, mas o desfoque médio vai só em R/G (luz, calor) e o largo só em B (névoa), por ColorMatrix. No shader, cada ponto procura o traço logo abaixo dele (8 amostras por um caminho torto de ruído): são as chamas. `GANHO` (1,8) compensa o desfoque do Android; se as chamas ficarem fracas ou grossas demais no aparelho, é ele que se ajusta. Faíscas e bolinhas em `Onibi` (arrays fixos). O shader é testado uma vez (logcat `AguiarKitsune`); sem ele (Android 12 ou menos, amostras do ✎ Estilo), `desenharSimples` faz um halo azul em camadas.
- No PainelEscrita: `luzMagica = luzTanabata || luzKitsune` esconde as camadas antigas. Na tela toda as bolinhas levam a névoa escura, porque o fundo é o site.

## Senbazuru 千羽鶴 e ajustes por efeito (Teclado 0.0.47)

- **Regra do professor**: cada efeito mágico tem os ajustes dele em "Escrita à mão e aparência" (aparece quando o estilo em uso é mágico), e o **padrão é sempre discreto** (o aluno aumenta se quiser). Lista em `cosmeticos/AjustesEfeito.kt` (`Parametro`: nome, explicação, faixa, passo, padrão, formato %/×/número/opção); valores só no celular (prefs `aguiarsensei_efeitos`); os efeitos leem `AjustesEfeito.valor` ao desenhar. Efeito novo = acrescentar a lista dele em `parametros`. Os testes conferem que todo estilo mágico tem ajustes e que o padrão não passa do meio da faixa.
- Tela: cada ajuste com nome, valor em palavras ("(padrão)" quando é o de fábrica), explicação, controle deslizante com − e + de 56 dp; opções como escolha (Sim/Não, cores). Botão "Voltar ao padrão discreto".
- **Senbazuru** (🔮 Feitiço, `ja-senbazuru`, `EstiloTraco.SENBAZURU`): o corpo do traço é uma tira de washi em sanfona (faces claras/escuras nos vincos, luz que desliza nas dobras, ponta que se desdobra sob o dedo, borda fina e sombra curta para leitura, fibras do washi, mica na prata e folha de ouro no ouro). Cada traço numa cor de chiyogami. Ao virar letra o papel some (fade^2,5) e nascem tsurus de origami que batem asas e voam (`Tsurus`), e o selo 千 carimba ao lado da letra; `JeitoDeSumir.TSURUS` 2100 ms. Canvas comum (sem shader): funciona em qualquer Android.
- Arte: textura `res/drawable-nodpi/washi_senbazuru.png` feita no PhotoCraft (Render › Fibers cruzado + Clouds; o MaterialCraft instalado não tem nós de ruído). Som: `res/raw/senbazuru_papel.wav` (ruído rosa filtrado em laço, SoundCraft: `arte-teclado/sons/sons-senbazuru.session`; no gerador de sinal, `waveform` 5 = rosa, 4 = branco). O laço segue a velocidade do dedo (`SomSenbazuru`); dobras e carimbo reusam os sons das teclas. Só toca com "Som das teclas" ligado e o ajuste "Som de papel" em Ligado.
- Padrões discretos de todos (antes fixos): Tanabata nebulosa 30%, estrelas 12%, poeira 4%; Kitsune chamas 80%, tremor 80%, brilho 90%, névoa 90%, faíscas 25%, 3 bolinhas; Senbazuru papel ×1,5, dobra ×1,6, luz 60%, fibras 20%, 3 tsurus.

## Tela toda acompanha as trocas (Teclado 0.0.48)

- O conteúdo da `CamadaTelaToda` era instalado uma vez (`DisposableEffect(Unit)`) e guardava o estilo, o tema, o acabamento e o "é mágico" do momento em que a tela toda abriu: o ✎ Estilo mudava a preferência mas o desenho e a marca "em uso" ficavam no estilo antigo. Agora o PainelEscrita monta o conteúdo a cada recomposição e a camada lê por `rememberUpdatedState` — **qualquer valor novo usado dentro da tela toda vale na hora; não instalar de novo um lambda que guarde valores**.

## Associação no chinês escrito à mão (Teclado 0.0.49)

- `entrada/Associacao.kt` (联想): índice "primeiro caractere → até 24 palavras (2–4 ideogramas)" montado uma vez, em segundo plano, do `pinyin.txt` (via `Pinyin.paraCada`). Palavras feitas só de caracteres do curso (`caracteres-zh.txt`) vêm primeiro; depois peso/(1+posição). ~3,3 mil chaves, ~0,1 s para montar; `sugerir` é uma consulta (< 5 ms, AssociacaoTest).
- No `PainelEscrita` (só em ZH, quadro vazio): a faixa mostra "Trocar:" (até 4 quando há associação) e "Continuar:" com as palavras que seguem os últimos caracteres antes do cursor (os 2 últimos primeiro: 学生 → 学生们). Tocar escreve só o que falta (`Associacao.resto`) e esquece o "Trocar:" — a cadeia continua sozinha. Vale na tela toda (a faixa é a mesma). O japonês escrito à mão ainda não tem isso.

## ⌫ apaga a palavra deslizada (Teclado 0.0.50)

- Logo depois de deslizar, um ⌫ apaga a palavra inteira e o espaço que o deslize pôs antes (`DeslizarNoTeclado.recemDeslizada` / `apagarDeUmaVez`, chamado em `ImeController.emitDescriptor`). Vale uma vez só: qualquer tecla de texto, outra ação, seleção ou cursor fora do lugar (o texto antes do cursor não termina na palavra) volta ao ⌫ letra por letra. Palavra digitada tecla a tecla nunca é apagada inteira.

## Orochi 八岐大蛇, o primeiro teclado inteiro (Teclado 0.0.51)

- Cosmético 👑 Teclado inteiro do artefato Yamata no Orochi (`ja-orochi`, `EstiloTraco.OROCHI`). Aprovado na página de teste (artefato "Orochi 八岐大蛇: teste"), fundo na **variante C "O gongo acorda"**. Vale enquanto o estilo Orochi está em uso (desbloqueado); cada parte desliga nos ajustes do efeito (`AjustesEfeito.OROCHI`: escamas, brasa, respira, faíscas, serpentes 0–8 (padrão 2), selo 八, sons, tema, fundo vivo, letras Mincho).
- **Traço** (`cosmeticos/Orochi.kt`): brasa por baixo (um caminho só por camada: pedaços translúcidos se somariam em discos), corpo de laca com fio quente que pulsa da cauda para a cabeça, escamas da arte `res/drawable-nodpi/escama_orochi.png` (VectorCraft, `../arte-teclado/escama-orochi.vectorcraft`) em duas fileiras, tingidas por ColorMatrix (bronze/prata/ouro). Ao virar letra: onda de calor (`JeitoDeSumir.CALOR`, 2300 ms; a frente leva ~1,5 s), serpentes de brasa e selo 八 (`BrasasOrochi`, arrays fixos). Canvas comum.
- **Tema** (`TemaOrochi` em `OrochiTeclado.kt`, iniciado no `FlorisImeService`): `aguiar_orochi_noite` / `aguiar_orochi_dia` gerados por `tools/gerar-temas.cjs` (laca e ouro; teclas translúcidas `rgba` para o fundo passar; variável nova `--on-func` para as teclas de função). Só troca Washi/Sumi ⇄ Orochi: tema escolhido à mão fica (`temaPara`).
- **Letras Mincho**: Shippori Mincho B1 ExtraBold (SIL OFL 1.1, `assets/aguiarsensei/licencas/OFL-ShipporiMincho.txt`) cortada por `tools/cortar-fonte.cjs` (cortador TrueType próprio, sem dependência) para 209 caracteres: 15 MB → 169 KB, em `res/font/mincho_teclas.ttf`. Não dá para usar `@font` do Snygg nos temas que vêm no app (o `FlorisAssetResolver` só aceita extensões em cache/internas), então a tecla recebe a fonte por `ProvideTextStyle` (`ImeKeyboardKeyBox`): o `SnyggText` sem `font-family` herda o estilo de texto. Caracteres fora do corte caem na fonte do celular.
- **Fundo vivo** (`FundoOrochi`): shader AGSL de uma passada (Android 13+), meia resolução (camada com metade do tamanho esticada ×2), 30 qps por `delay(33)`, pausa quando `view.isShown` é falso. Brasa sob a tecla tocada (600 ms; 250 ms em "menos", com o quadro parado) e onda de ouro do gongo no Enter (900 ms, só em "normais"); "paradas" = quadro parado. Android 12 ou menos (ou shader recusado, logcat `Orochi`): degradê de laca parado. No AGSL, nada de `pow` com base negativa (indefinido na GPU): usar `x*x`.
- **Sons** (`SonsTeclado.prepararOrochi` / `tocarOrochi`; SoundCraft, convertidos para mono 24 kHz): escama na letra, tum grave no espaço (e no selo), estalo no apagar, gongo no Enter; brasas em laço que seguem a velocidade do dedo (`SomOrochi`). Só substituem o conjunto "Papel e carimbo" e só com "Som das teclas" ligado.
- Tamanho: fonte 169 KB + sons 262 KB + escama 6 KB.
- Ainda não visto no celular (estava fora do cabo): compilação do shader, cara das teclas translúcidas, sons e a troca de tema.

## Tema ☀/🌙 com um toque (Aguiarsensei_teclado 0.1.1)

- Pedido do professor: o modo diurno/noturno precisa estar à mão dentro do teclado. Botão `BotaoTema` (☀ = diurno em uso, 🌙 = noturno em uso, 48 dp) na faixa de cima, logo depois do PT/あ (Smartbar e PainelKana), e "☀ Dia" / "🌙 Noite" entre os botões do quadro de escrita. Um toque troca para o oposto (`TemaTeclado.alternar` / `trocarRapido`) e fixa a escolha em Diurno ou Noturno; o aviso escrito diz o tema novo e que para voltar a seguir o site é em Ajustes do teclado › Tema. Funciona junto com o Orochi (troca laca noite ⇄ kinari dia).

## Sugestões no site e desempate pela palavra (Aguiarsensei_teclado 0.1.2)

- **Barra de sugestões no site**: o campo de resposta do site pede "sem corretor" (`autoComplete/autoCorrect/spellCheck` off, site 1.5.35), e a 0.0.43 escondia a barra nesses campos do navegador. Agora a barra aparece (`RegraCampo.sugere`), mas a correção AUTOMÁTICA continua desligada no navegador (`motivoSemCorrecao`): o aluno escolhe, o teclado não troca sozinho. Exceção: resposta em **inglês** (o site avisa a língua; `Site.linguaResposta`, só na memória) fica sem barra, para a ortografia ser do aluno.
- **Escrita à mão, desempate pela palavra** (`escrita/ContextoPalavra.kt`): o ML Kit agora recebe os 20 caracteres antes do cursor (`setPreContext`), e o painel compara o caractere anterior (com os palpites dele, o "Trocar:") e os palpites do atual com o dicionário (ja: kana-kanji.txt; zh: pinyin.txt, 4 primeiras palavras por leitura). O par que forma palavra ganha: 小 + ル → 少し (o anterior é trocado e um aviso escrito diz a troca). A nota mudou na 0.1.7 (ver "Posição, contato e espaçamento").
- **Emenda e freio da forma** (Aguiarsensei_teclado 0.1.6, `escrita/Emenda.kt`, teste `EmendaTest`): queixa do professor: difícil escrever mais de um caractere e separar 哥 de 可. O ML Kit lê 2–4 letras juntas muito bem (1066 de 1080 em traços simulados); o erro era nosso, em volta dele:
  - o automático (0,6 s) escrevia o pedaço quando o aluno parava NO MEIO da letra (哥 → 可可, 好 → 女子). Agora, se ele continua em até 2,5 s, o painel reconhece os traços de antes + os novos e `Emenda` decide pela FORMA (nuvem de pontos × gabarito, custo ≤ 0,10, não depende da contagem de traços): SIM = substitui o já escrito; TALVEZ (pedaços sobrepostos e cada um é letra bem formada, ex.: 一人 × 大) = fica separado e a junta vira o 2º palpite. Em emenda os candidatos incluem o último escrito e o SUBSTITUEM (`emendando`).
  - pedaço solto (亻, 讠, 彳: radical fora do curso): o automático espera mais 0,7 s.
  - Medido no emulador (ML Kit real): letras lado a lado 0 junções erradas em 420; sobrepostas 0 em 280; amostras do professor partidas no meio: 142 juntam sozinhas + 60 oferecidas em 224; duas amostras dele sobrepostas: ~3% juntam errado (o "Trocar:" desfaz). **Faltou medir letras EMPILHADAS com espaço**: juntava errado quase metade (日生 → 星); corrigido na 0.1.7.
- **Posição, contato e espaçamento** (Aguiarsensei_teclado 0.1.7, `escrita/Forma.kt` + `Emenda.kt`, testes `FormaTest`/`EmendaTest`): queixa do professor: 们×行, 司×同, 去×走; ideia dele: olhar a posição dos traços, se se tocam, se se sobrepõem, e o espaço entre as letras de uma frase.
  - Causa das trocas: o nosso desempate pela palavra (0.1.2), não o ML Kit. `Forma.escolher` dá nota aos 5 palpites: sair do 1º custa 1,0; nuvem de pontos ×14,4; traço a traço (húngaro) ×9,6; contatos diferentes do gabarito ×0,6; contagem de traços ×0,2; palavra −0,5. **A palavra sozinha nunca troca o 1º palpite** (0,5 < 1,0); manter assim.
  - Emenda com pedaços sobrepostos: `encaixe` (traços + contatos + deslocamento − 0,4·distância dos centros) ≤ 0,15 para juntar sozinho. Com pedaços separados: `espaco` (traços + 0,5·vão a mais que no gabarito + 0,3·diferença de proporção) ≤ 0,36. Passou do limite = TALVEZ (só oferece).
  - Medido no emulador com ML Kit real e escrita simulada nova: 1º palpite certo 1885 → 1928 de 2000 (corrigiu 45, estragou 2); nas amostras do professor, as 880 leituras certas (de 896) continuaram certas. Frases com vão de 5–30%: empilhadas juntadas errado 11 de 342 (era 157 de 342 com vãos de 8–40%), lado a lado 2 de 342 (era 11). Pausa no meio: 417 de 432 juntam. Um por cima do outro: 0 de 228. Amostras do professor partidas: 165 de 224 juntam, 37 oferecidas.
  - Limite: 立+早 (ou 十+二) empilhados quase sem vão continuam iguais a 章 (き); o "Trocar:" desfaz. Ao mexer nos pesos, medir SEMPRE os quatro casos: pausa, mesmo lugar, lado a lado e empilhado.

## Palavras do aluno (Aguiarsensei_teclado 0.1.3)

- Pedido do professor (2026-12-12): entender o contexto e as palavras que o aluno mais usa. `palavras/Memoria.kt` guarda, **só no celular** (`noBackupFilesDir/aguiar_memoria.txt`, fora do backup), palavras soltas e pares "anterior → palavra" com contagem — nunca frases. Até 3000 palavras e 5000 pares; passou, tudo cai pela metade (o pouco usado some). Grava em segundo plano a cada 10 palavras.
- Aprende ao dar espaço/pontuação (a palavra corrigida, se houve correção), ao tocar numa sugestão (peso 2) e ao deslizar. Só no modo PT, com "Aprender minhas palavras" ligado (Ajustes; botão "Apagar o que o teclado aprendeu"), fora de senha/e-mail/URL, anônimo e `flagTextNoSuggestions` (`ImeController.podeAprender`).
- Usa: `Palavras.bonusDoAluno` nas sugestões (1,2·ln(1+vezes) + 1,5·ln(1+vezes do par)); palavras do aluno fora do dicionário aparecem depois de 2 usos; previsão da próxima palavra mostra primeiro o jeito do aluno; não corrige palavra que ele já escreveu 2 vezes exatamente assim (`usouAssim`, acento conta: "nao" continua virando "não"); deslizar pega 8 pelo gesto e reordena com `notaContexto` (par comum do português + jeito do aluno), e as palavras do aluno entram no deslizar na próxima vez que o teclado abrir. PRIVACIDADE.md atualizada.

## ⌫ e letras por edição relativa (Aguiarsensei_teclado 0.1.4)

- Queixa do professor: ⌫ "pulando linha" e palavras embaralhadas em alguns apps. Causa (base FlorisBoard k3/k3lp 0.1.0, conferida no bytecode): a cada letra e a cada ⌫ o motor reescreve TODO o trecho antes do cursor (até ~50 caracteres, quebras de linha incluídas) com `setComposingRegion` + `commitText` em posições absolutas da cópia guardada do campo. Cópia atrasada ou app que conta posições do seu jeito = texto embaralhado/linha comida.
- Correção: o `ImeController` marca o trecho antigo (`ImeEditor.regiaoAntiga`) antes de `emitText`/`emitBackspace`, e o `ImeEditor.replaceText` faz `finishComposingText` + `deleteSurroundingText(só o fim que mudou)` + `commitText(só o novo)`, relativo ao cursor de verdade (`EdicaoRelativa`, com teste; não corta emoji). Seleção não vazia ou tamanho que não confere caem no caminho antigo.

## Taiji 太极 (Aguiarsensei_teclado 0.1.8)

- Cosmético 🖋 Traço do artefato "O símbolo do yin e yang" (`zh-taiji`, `EstiloTraco.TAIJI`). Aprovado na página de teste (artefato "Taiji 太极: teste do traço", 2026-12-17) com os ajustes padrão — "o melhor e mais criativo até o momento".
- O traço é nanquim de verdade: a tinta se espalha nas fibras do papel em ~0,4 s (borda irregular, contorno um pouco mais escuro, franja clara de água) e dois fios de qi (jade claro e escuro, yang e yin) giram devagar em hélice em volta. Ao virar letra (`JeitoDeSumir.RECOLHER`, 1700 ms): a tinta afina das bordas para o centro, gotas correm em espiral até o meio da letra e nasce um pequeno taiji que gira meia volta e some. Fundo claro: sumi; escuro: gofun. Prata/ouro: pontinhos metálicos na tinta e aro do taiji em prata/ouro (bronze no comum).
- `cosmeticos/Taiji.kt`: máscara (R = traço, G = quanto já se recolheu, B = quanto a tinta já se espalhou) → um desfoque (`SIGMA_DP` 3,5 × escala) → shader AGSL (limiar com ruído fbm e as fibras do `washi_senbazuru.png`, que entra como `BitmapShader`) → miolo nítido e fios de qi em Canvas por cima. A franja de água sai do mesmo desfoque com limiar mais baixo (a página usava dois). `GANHO` 1,9. Shader testado uma vez (logcat `AguiarTaiji`); sem ele (Android 12 ou menos, amostras do ✎ Estilo) `desenharSimples` faz franja + tinta com largura de pincel.
- Arte do taiji: VectorCraft (`../arte-teclado/taiji.vectorcraft`) → `res/drawable-nodpi/taiji_yinyang.png` (preto = yin, branco = yang, vermelho = aro), repintado por código conforme fundo e acabamento (`Taiji.pintado`, guardado em cache). Gotas e taiji em `RecolherTaiji` (arrays fixos, relógio mágico).
- Ajustes (`AjustesEfeito.TAIJI`): borda da tinta 50%, água 35%, fibras 40%, qi 50%, gotas 10 (0–24), tamanho do taiji ×1 (0,5–1,6). Com animações "menos"/"paradas" a tinta não se espalha aos poucos, os fios ficam parados e a letra só esmaece (sem gotas nem taiji) — na página de teste o "menos" mostrava o taiji parado.
- Testado no emulador (API 37): shader compila, claro e escuro, escrita e saída completas.

## Bússola 司南 (Aguiarsensei_teclado 0.1.9)

- Cosmético 🖋 Traço do artefato "A bússola chinesa" (`zh-compass`, `EstiloTraco.BUSSOLA`). Aprovado na página de teste (artefato "Bússola 司南: teste do traço", 2026-12-17) com os ajustes padrão.
- O traço vira uma faixa de bronze em relevo (luz de cima, sombra no papel, pátina verde nas bordas) com um sulco de metal incrustado no meio — cobre (comum), prata ou ouro com pontinhos — e um reflexo que corre devagar pelo sulco. Ao lado nascem os oito trigramas na ordem do céu posterior (a cada ~46 dp, alternando os lados), que acendem 0,7 s quando o dedo passa. Ao virar letra (`JeitoDeSumir.APONTAR`, 1900 ms): o bronze se fecha das bordas para o centro, faíscas correm em espiral e aparece um luopan; a colher magnética gira, balança e para apontando o sul (a marca vermelha).
- `cosmeticos/Bussola.kt`: máscara nítida (R = corpo, G = sulco, B = posição ao longo do traço) → soma do R desfocado (`SIGMA_DP` 3,3 × escala; é a altura do relevo) com G e B nítidos (ColorMatrix + `BlendMode.PLUS`, como no Kitsune) → AGSL (normal pelo gradiente da altura, luz, sulco com lado claro e escuro, reflexo pela posição B). Logcat `AguiarBussola`. Sem shader: `desenharSimples` (faixa de bronze com o sulco). Trigramas, faíscas, luopan e colher em Canvas (`ApontarBussola`, arrays fixos).
- Arte VectorCraft: `../arte-teclado/luopan.vectorcraft` → `res/drawable-nodpi/bussola_luopan.png` (preto = linhas, branco = prato, vermelho = cinábrio; repintado pelo acabamento) e `colher.vectorcraft` → `bussola_colher.png`.
- Ajustes (`AjustesEfeito.BUSSOLA`): relevo 50%, reflexo 50%, pátina 30%, trigramas 50%, 8 faíscas (0–24), luopan ×1 (0,5–1,6).
- Não testado no emulador (disco F: cheio, o AVD não liga); testes de unidade verdes; instalado no celular do professor para teste.

## Lanternas 灯笼 (Aguiarsensei_teclado 0.1.10)

- Cosmético 🔮 Feitiço do artefato "As lanternas do Festival das Lanternas" (`zh-lanterns`, `EstiloTraco.LANTERNAS`). Aprovado na página de teste (artefato "Lanternas 灯笼: teste do traço", 2026-12-17) com os ajustes padrão.
- O traço é papel vermelho de lanterna aceso por dentro: borda vermelho-fundo, miolo laranja que tremula como vela, fibras do papel, varetas de bambu vistas por dentro (a cada 7 dp × escala), um filete do metal do acabamento (bronze/prata/ouro) na borda e, no fundo escuro, um halo quente que soma luz ao fundo (alfa 0 no shader). Na ponta do dedo vai uma chama de vela. Ao virar letra (`JeitoDeSumir.SUBIR_LANTERNAS`, 2200 ms): a luz recolhe nos primeiros 40%, nascem lanternas ao longo da letra (passa e volta) que sobem balançando e somem lá em cima, e o selo 福 carimba ao lado da letra (canto de baixo à direita) aos 42%.
- `cosmeticos/Lanternas.kt`: máscara nítida (R = corpo, G = varetas, B = posição) → soma do R desfocado (`SIGMA_DP` 4,3 × escala: o miolo grosso acende) com G e B nítidos → AGSL. Logcat `AguiarLanternas`. Sem shader: `desenharSimples` (camadas de papel, miolo e varetas). Chama, lanternas e selo em Canvas (`SoltarLanternas`, arrays fixos; `LanternasNoQuadro`).
- Arte VectorCraft: `arte-teclado/lanterna.vectorcraft` → `res/drawable-nodpi/lanternas_lanterna.png`.
- Sons (SoundCraft, `../arte-teclado/sons/sons-lanternas.session`, convertidos para mono 24 kHz): `res/raw/lanternas_vela.wav` (ruído rosa grave com estalinhos, em laço; o volume segue o dedo) e `lanternas_subir.wav` (sopro com sino, aos 18% da saída); o selo reusa o carimbo das teclas. `SomLanternas`: só com "Som das teclas" ligado e o ajuste "Som de vela e sino" em Ligado.
- Ajustes (`AjustesEfeito.LANTERNAS`): luz de dentro 50%, chama 50%, varetas 50%, 5 lanternas (0–12), selo ×1 (0,5–1,6), som Ligado.
- Não testado no emulador (disco F: cheio); testes de unidade verdes.

## Portão do Dragão 龙门, o segundo teclado inteiro (Aguiarsensei_teclado 0.1.11)

- Cosmético 👑 Teclado inteiro do artefato "A carpa que salta o Portão do Dragão" (`zh-dragon-gate`, `EstiloTraco.DRAGAO`). Aprovado na página de teste (versão épica, 2026-12-18; fundo **B · Carpas**). Pedido do professor: imagens épicas, com textura e sombra, letra própria, cara de MMO; nada de figura geométrica simples. Arte só vetorial/código (sem gerador pago de imagens).
- **Traço** (`cosmeticos/Dragao.kt`): água de jade (correnteza, cáusticas, espuma, brilhos) num filete do metal do acabamento (tinta no tema claro). Máscara R = corpo, B = posição em ciclos → R desfocado (`SIGMA_DP` 5) + B nítido → AGSL. Sem shader: `desenharSimples`. Logcat `AguiarDragao`.
- **Saída** (`JeitoDeSumir.SALTAR_PORTAO`, 3200 ms, `SoltarDragao`): água escoa, onda sobe, portão aparece, carpa salta da crista ao vão (duas metades que dobram), clarão de ouro, dragão (cabeça + faixa de escamas fatiada ao longo de uma curva + cristas, patas e cauda) serpenteia e sai, selo 龍. `Dragao.geometria` é pura e testada. Bitmaps `Config.HARDWARE` (memória de vídeo): só funcionam em Canvas acelerado.
- **Tema** (`TemaDragao` em `DragaoTeclado.kt`): `aguiar_dragao_noite` / `_dia` por `tools/gerar-temas.cjs`, com as teclas TRANSPARENTES; quem desenha a tecla é `MoldurasDragao` (9 partes, canto de 16 dp = 1/3 da imagem) num `drawBehind` do `ImeKeyboardKeyBox`: laca (letras, noite), marfim (letras, dia), jade (funções), vermelho (Enviar). A letra do canto (`key-hint`) tem margem própria para não cair no caracol. `TemaOrochi` e `TemaDragao` aceitam vir um do outro (os observadores rodam em qualquer ordem): um terceiro teclado inteiro precisa entrar nas duas regras `temaPara`.
- **Letra do Portão** (`res/font/letra_portao.ttf`, 85 glifos, desenho nosso): `fonte.mjs` → `glifos.json` → `ttf.mjs` (escreve o TTF sem dependências; contornos todos horários, senão os cruzamentos viram buraco). O que falta cai na fonte do celular.
- **Fundo vivo** (`FundoDragao`): mesmas regras do Orochi (meia resolução, 30 qps, para escondido); reusa `ToquesOrochi` para o anel de água na tecla.
- **Sons** (`../arte-teclado/sons/sons-dragao.session`): teclas, água em laço que segue o dedo, salto, sino (também no Enviar) e carimbo.
- Fontes da arte: `../arte-teclado/dragao/`.
- Medido no emulador com placa de vídeo (`-gpu host`), mediana por quadro: teclas 22 ms (Orochi 30), escrita e saída 32 ms (Orochi 48, Lanternas 32). APK debug +0,8 MB. **Emulador:** sem `-gpu host` fica a 1 qps; logo depois de instalar, rodar `adb shell cmd package compile -m speed -f <pacote>` ou o Android mata o teclado por demora na partida.

## Alice (Aguiarsensei_teclado 0.1.12)

- Cosmético 🖋 Traço do artefato "Alice no País das Maravilhas" (`en-alice`, `EstiloTraco.ALICE`). Aprovado na página de teste ("Alice: teste do traço", 2026-12-18) com os ajustes padrão: "Ficou maravilhoso esse gato!".
- O traço é a cauda listrada do Gato de Cheshire em gravura vitoriana (pelo na borda, fios de buril, filete do metal do acabamento); as listras somem e voltam. Ao virar letra (`JeitoDeSumir.SORRISO`, até 3800 ms): a escrita some a partir da ponta da cauda em 0,9 s, o gato aparece e some na ordem do livro — cauda, corpo, olhos e o sorriso por último. Se o aluno já começou a próxima letra, o gato vira um fantasma (20%).
- `cosmeticos/Alice.kt`: máscara R = corpo, G = buril, B = listras → R desfocado (`SIGMA_DP` 4,6) + G e B nítidos → AGSL; pelos soltos em Canvas, por baixo. O gato é outro AGSL com três camadas (corpo, olhos tingidos pelo metal, sorriso) e uma ordem de sumiço por ponto (0 = boca, 1 = ponta da cauda). Logcat `AguiarAlice`. Sem shader: `desenharSimples` e as três camadas só esmaecem.
- Arte por código (escultura por distâncias 3D → linhas de buril): `../arte-teclado/alice/gato.html` + `gerar.mjs` → `res/drawable-nodpi/alice_*.webp` (756 × 720). Só a arte do tema em uso fica na memória (~6,5 MB).

## Português melhorado (Aguiarsensei_teclado 0.1.13)

- **Acento pela frase** (`Acentos` em `palavras/Portugues.kt`, `acentos-pt.txt`): 110 pares ("esta/está", "e/é"); decide com a palavra de antes e, se preciso, volta e corrige quando chega a de depois (`Palavras.corrigir` pode devolver DUAS palavras). Prefere não mexer a estragar. Ficam de fora a/à, tem/têm, por/pôr e outros (`FORA` em `tools/gerar-acentos.mjs`).
- **Trocas** (`trocas-pt.txt`, escrito à mão, "errado<TAB>certo"): erros clássicos e expressões de até 3 palavras. **Enclise**: "ajuda-lo" → "ajudá-lo".
- **Lista** (`palavras-pt.txt`, 73 mil): grafia brasileira atual, formas verbais, plurais, nomes com maiúscula, compostos; extras à mão em `tools/portugues/*.txt`. `nao-corrigir-pt.txt` guarda só códigos (hashCode) de palavrões: não são sugeridos nem trocados. Palavras inocentes que a lista de palavrões bloqueava: `INOCENTES` no gerador.
- **Corretor**: letras de mesmo som custam 0,6; gênero e plural de palavra conhecida não são erro (`soFlexao`); candidatas sem chance são puladas (`piso`).
- **Regerar** (nesta ordem, dados fora do repositório): `gerar-palavras.mjs <freq> <ruins> <por_sentences.tsv>` → `gerar-pares.mjs <tsv>` → `gerar-acentos.mjs <tsv> app/src/test/dados-aguiar`.
- **Medida** (1.500 frases do Tatoeba fora do treino, `frases-pt.txt`; `PortuguesTest` trava os limites): palavras certas estragadas 2 em 9.054 (era 21); acentos que ficam errados 246 de 1.679 (era 599). Erro de dedo ficou igual (72%).
- **Layout**: segurar q…p dá 1…0 (nas vogais o acento continua primeiro), segurar . e , abre ? ! : ; … –; tecla R$; º ª × ÷ • “ ” → §. Espaço duas vezes = ponto final (`correction.doubleSpacePeriod`). Saiu o deslize do "a" que escrevia "b".
- O exercício do site continua sem correção automática (`RegraCampo`).

## Sugestões nos navegadores (Aguiarsensei_teclado 0.1.14)

- A **barra de endereço** (variação URI, onde se pesquisa no Google) mostra sugestões, sem corrigir sozinha nem aprender; some enquanto o pedaço digitado parece endereço (`RegraCampo.pareceEndereco`). O Chrome corta ali o espaço final de "palavra " inserida de uma vez: `emitCompletion` manda o espaço separado.
- A barra só se cala por causa do **inglês** no campo de resposta do site, reconhecido por `enterKeyHint="send"` (ExerciseEngine.tsx). Se o site mudar esse atributo, ou criar outro campo de resposta em inglês, rever `RegraCampo.sugere`.

## Maiúscula, cursor na barra de espaço e ⌫ por palavra (Aguiarsensei_teclado 0.1.15)

- **Maiúscula automática** com regra própria (`palavras/Maiuscula.kt`, teste `MaiusculaTest`), chamada em `ImeController.maiusculaAgora` (no lugar de `TextUtils.getCapsMode`). O pedido do campo continua mandando (frase/palavras/tudo). No **português**, campo de MENSAGEM sem pedido (várias linhas, `LONG_MESSAGE`/`SHORT_MESSAGE`/`EMAIL_SUBJECT`) ganha maiúscula de frase; campo de UMA linha sem pedido fica sem, de propósito: pode ser código, usuário ou convite (o código de convite do site diferencia maiúsculas). Começo de frase = começo do campo, linha nova, depois de . ! ? com espaço (aspas/parênteses/travessão de diálogo antes do cursor também contam). Não conta depois de reticências, dois-pontos nem de abreviação que costuma seguir em minúscula ("ex.", "p.ex.", "pág.", "cf.", "vs.", "aprox."…); títulos ("Sr.", "Dra.") ficam fora da lista porque depois vem um nome.
- O campo de resposta do site pedia `autoCapitalize="none"`: desde o site 1.5.73 pede `sentences` quando a resposta é em português ou inglês (o corretor ignora maiúsculas) e continua `none` em japonês/chinês.
- **Deslizar na barra de espaço move o cursor** (o FlorisBoard tinha o ajuste `gestures__space_bar_swipe_left`, mas a reescrita k3 não fazia nada): em `trackPointerInput`, um dedo que desce no espaço e anda > 0,6 tecla na horizontal vira "mover cursor" (`cancelAll()`: o espaço não sai); cada 0,4 tecla = uma letra (`PointerTracker.moverCursor` → setas). Vale enquanto o ajuste de gestos estiver em "mover cursor" (padrão; `DeslizarNoTeclado.cursorNaBarra`).
- **⌫ segurado**: depois de `Apagar.LETRAS_ANTES_DE_PALAVRAS` (20) repetições letra a letra, apaga a palavra inteira a cada 260 ms (`ImeController.apagarPalavraAntes`, regra pura `palavras/Apagar.kt`, teste `ApagarTest`: espaços do fim + palavra; "guarda-chuva" e "d'água" inteiras; pontuação/emoji um por vez).
- Conferido no emulador (Mensagens; o Chrome trava ao abrir neste emulador): "Oi. Tudo bem. Veja a pag. dois", cursor andando pela barra sem escrever espaço, ⌫ segurado levando 31 letras em 2,6 s.

## Erro de dedo pelo ponto do toque, crase, "têm" e mais nomes (Aguiarsensei_teclado 0.1.16)

- **Ponto do toque** (`palavras/Toques.kt`, teste `ToquesTest`): ao soltar uma tecla de letra, `PointerTracker.handleUp` guarda onde o dedo tocou, em teclas a partir do centro (`Toques.registrar`); o ⌫ tira o último, qualquer coisa que não é letra (espaço, pontuação, número) ou texto de mais de uma letra (sugestão, deslize, correção) limpa. No espaço/pontuação, `Toques.daPalavra` só devolve os pontos se os últimos toques são exatamente as letras da palavra (senão o corretor age como antes). **Só na memória, só a palavra atual, nunca em log nem disco.**
- No `Corretor.custo`, a troca de letra com toque conhecido custa pela distância do dedo ao centro da tecla certa: 0,35 na beirada (meia tecla), ~0,65 no meio da tecla vizinha (como antes, 0,6), até 0,9 do lado oposto (`Corretor.troca`, `MIN_TOQUE`). Os filtros baratos de `candidatos` deixam UM erro barato (`pisoDeTroca`, o toque mais na beirada); afrouxar para todos dobrava o tempo.
- Medida (`ToquesTest.avaliacaoComDedoImpreciso`: o aluno mira o centro e o dedo desvia 0,3 tecla; 400 palavras que saíram erradas): sem o toque corrige certo 237 e troca errado 10; com o toque, 306 e 6. Tempo nessas palavras 4,3 ms (2,2 sem toque) no PC; palavra certa não muda (a lista manda antes).
- **Crase** (`Portugues.kt`, `Crase`; lista `assets/aguiarsensei/crase-pt.txt` de `tools/gerar-crase.mjs`): "vou a praia" → "vou à praia" quando a palavra de antes é verbo de ir/chegar/voltar da lista `Crase.VERBOS` (sem "foi", "vai", "chegou": "foi a primeira", "como vai a escola", "chegou a carta") e a de depois é feminina que costuma vir depois de "à" no Tatoeba (fora possessivos, "casa", "terra", "hora", "uma"…). Medido em frases de teste: 102 certas e 2 "erradas" que eram erro do próprio Tatoeba. Decide quando a palavra seguinte é escrita (mesmo lugar do acento da palavra anterior em `Palavras.corrigir`). "as vezes" → "às vezes" (não depois de "todas", "das"…). A tabela de acentos (`tools/gerar-acentos.mjs`) agora também tem a/à e as/às ("vire à direita", "volto às cinco"), com a mesma exigência de precisão.
- **"eles tem" → "eles têm"** (`Concordancia`): ter, vir e derivados (manter, obter, deter, reter, convir, intervir, provir) com eles/elas/vocês logo antes ou com até duas palavrinhas no meio ("elas não tem", "o que eles tem"); não quando há preposição antes ("para eles tem bolo").
- **Nomes próprios**: a maiúscula sozinha já existia (0.1.13), mas nomes de `tools/portugues/nomes.txt` que as legendas não trazem ficavam fora da lista (Curitiba, Manaus, os estados, Letícia, Vinícius…); `tools/gerar-palavras.mjs` agora põe os que faltam perto da posição 20 mil, já com maiúscula (50 nomes). Entraram também Luan, Aguiar, Kyoto, Osasco, Londrina, Teresina, Aracaju, Cuiabá, Amazonas e Pará.
- Conferido no emulador (Mensagens): "roxha" com o "x" tocado no meio fica; tocado na beirada perto do "c" vira "rocha"; "vou a praia com eles. eles tem um carro. moro em curitiba" → "vou à praia com eles. Eles têm um carro. Moro em Curitiba".

## Inglês do teclado bilíngue (Aguiarsensei_teclado 0.1.17)

- **Lista do inglês** (`tools/gerar-palavras.mjs`, agora com o 4º argumento `eng_sentences.tsv` do Tatoeba): as legendas separam "don't" em "don" + "'t", então a lista tinha "don" (29ª), grafias sem apóstrofo ("dont", "im", "youre") e nenhuma contração. Saem os pedaços e as grafias erradas; entram 52 contrações com a contagem do Tatoeba na escala das legendas ("don't" 41ª, "I'm" 46ª); nomes próprios ganham maiúscula quando no Tatoeba aparecem ≥ 90% das vezes com maiúscula no meio da frase (logo depois de "palavra " ou ", ": "Monday", "London", "English"; ~1.240). Sigla de 2 letras só OK, TV, UK, AI, DJ, CD, PC ("er" não vira "ER", "eu" não vira "EU").
- **Pares do inglês** (`pares-en.txt`, `tools/gerar-pares.mjs <eng_sentences.tsv> en`, pares vistos ≥ 3 vezes; Sami e Layla fora, como Tom e Mary): previsão da próxima palavra e desempate da correção também numa frase em inglês (`Corretor.candidatos(paresEn=…)`, `Palavras.proximas`, `sugerir`).
- **Contrações sem apóstrofo** (`palavras/Ingles.kt`): "dont" → "don't", "im" → "I'm" em qualquer frase (não são palavra comum do português; "im"/"ive" da lista do português estão lá pela posição 24 mil e não contam). As que também são palavra ("its", "were", "well", "ill", "lets", "id") ficam para a tabela pela frase.
- **Trocas pela frase** (`trocas-en.txt`, `tools/gerar-trocas-en.mjs`, mesmo modelo e formato da tabela de acentos, lida por `Acentos`): its/it's, were/we're, well/we'll, your/you're, then/than (e than/then), there/their (e their/there), whose/who's, id/I'd, loose/lose. Exigências: 98,5% de trocas certas, no máximo 0,2% das palavras certas estragadas (2% nos pares raros). Medida nas frases de teste: 99,8% das trocas certas, 0,17% de palavras certas estragadas. Fora de propósito: ill, lets, wed, shell, hell (poucos exemplos; "I feel ill" virava "I'll"). A palavra de antes também é decidida quando a seguinte chega ("its a" → "it's a").
- "i" → "I" (e "i'm" → "I'm") numa frase em inglês ou sem pista da língua (começo da frase); nunca numa frase em português. Nome próprio da lista do inglês com maiúscula numa frase em inglês ("london" → "London").
- Teste `InglesTest`. Conferido no emulador: "i dont know. i think its a good idea. i live in london" → "I don't know. I think it's a good idea. I live in London". As listas carregam em 5,8 s no emulador, em segundo plano, com os pares do inglês (+1,1 MB).

## Git
- Commit automático ao terminar cada tarefa (checklist feito, testes verdes, `assembleDebug` ok), com mensagem `Aguiarsensei_teclado X.Y.Z - descrição` (subir o Z a cada entrega). Até a 0.0.51 os commits se chamavam `Teclado X.Y.Z`; a partir de 2026-12-11 o número é o da versão do app.
- **Versão do app** (`gradle.properties`): `projectVersionName` = mesma versão do commit (começou em 0.1.0, no lugar do 0.6.0 herdado do FlorisBoard) e `projectVersionCode` sobe 1 a cada versão entregue a alunos (nunca desce: o Android recusa instalar por cima de um número maior; ficou 120 porque o app de teste já tinha 119). Adicionar os arquivos pelo nome. Push só quando o professor pedir, e **só para `origin`** — nunca para `upstream` (FlorisBoard).
- Nunca commitar `local.properties`, keystores (`*.jks`, `*.keystore`), APKs, pastas `build/`, as amostras de escrita (`../teclado-dados/`) ou capturas de teste.
