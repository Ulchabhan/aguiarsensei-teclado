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
- Pinyin: avaliar o Rime (librime, BSD).
- O site é a fonte da verdade: dicionários, ordem dos traços, artefatos e temas vêm de um script de exportação no site, não são copiados à mão.
- Por enquanto: só Android, só para uso do professor (APK instalado direto no celular). Depois um aluno; Play Store e iOS ficam para mais tarde.

## Regras permanentes
- **Privacidade**: o que for digitado nunca sai do celular. Nada de log de teclas. Sem aprendizado nem sugestões em campos de senha. A internet serve só para sincronizar perfil e temas.
- Público mais velho: teclas grandes, nunca informação só por cor, textos claros.
- Chaves e segredos nunca entram no repositório (`google-services.json` só se a configuração do Firebase permitir; nada de chave de servidor).
- Firestore: as regras ficam no Console do Firebase. Qualquer leitura ou escrita nova vem com o trecho de regra pronto para colar (mesmo padrão do CLAUDE.md do site).

## Git
- Commit automático ao terminar cada tarefa, com mensagem `Teclado X.Y.Z - descrição`. Push só quando o professor pedir.
- Nunca commitar `local.properties`, keystores (`*.jks`, `*.keystore`), APKs ou pastas `build/`.
