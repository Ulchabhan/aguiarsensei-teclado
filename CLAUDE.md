# Aguiar Sensei — Teclado (Android) — instruções para o Claude

Teclado Android (IME) para os alunos do Prof. Luan Aguiar: português (BR), inglês, japonês e chinês num só teclado.
Projeto irmão do site, que está em `../Aguiarsensei` (Next.js + Firebase). Responda sempre em **português**.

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
- Firestore: as regras ficam no Console do Firebase. Qualquer leitura ou escrita nova vem com o trecho de regra pronto para colar (mesmo padrão do CLAUDE.md do site).

## Resultados da Fase 0
- 2026-12-10: o Chrome (Android 17, emulador) **não** repassa o `lang` do campo ao teclado. `hintLocales` chega null em `input`/`textarea`/`contenteditable` com `lang`, e também com `div lang`. Só chegam o `inputType` (WEB_EDIT_TEXT, AUTO_CORRECT, CAP_SENTENCES, MULTI_LINE) e o pacote `com.android.chrome`. → A troca automática pelo exercício precisa vir pela conta (Firestore: o site grava a língua do exercício atual; o teclado escuta).
- Emulador: o AVD tem `hw.keyboard=yes`; para o teclado aparecer na tela, `adb shell settings put secure show_ime_with_hard_keyboard 1`. O FlorisBoard só aparece depois de concluir o assistente inicial (abrir o app uma vez).
- Pendente: "teste do 么" (escrita à mão) no celular real e a escolha dos motores (ML Kit, cnn_chinese_hw, motor próprio; Rime para pinyin).

## Como compilar (PC do professor)
- Ferramentas instrumentais (podem ser baixadas de novo) em `F:\AndroidData`: `sdk\` (ANDROID_HOME, com NDK 29.0.14206865 e CMake 4.1.2), `gradle\` (GRADLE_USER_HOME), `avd\` (ANDROID_AVD_HOME), `rust\` (RUSTUP_HOME/CARGO_HOME, toolchain 1.93.0 com host gnu). JDK: `E:\Android Studio\jbr` (JAVA_HOME).
- `./gradlew :app:assembleDebug` gera `app/build/outputs/apk/debug/app-debug.apk`.
- Se o Rust falhar com "Acesso negado (os error 5)": provavelmente o antivírus travou um arquivo. Rodar o `cargo rustc` de `lib/native/src/main/rust` uma vez por alvo (o comando aparece no log) e compilar de novo.
- Sempre `./gradlew --stop` ao final.

## Git
- Commit automático ao terminar cada tarefa, com mensagem `Teclado X.Y.Z - descrição`. Push só quando o professor pedir.
- Nunca commitar `local.properties`, keystores (`*.jks`, `*.keystore`), APKs ou pastas `build/`.
