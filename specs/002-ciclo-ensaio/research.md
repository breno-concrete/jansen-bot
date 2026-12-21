# Research: Ciclo do Ensaio

Continua a numeração da spec-001 (D1–D6 em `specs/001-votacao-ensaio/research.md`, que seguem
valendo: hexagonal, Strangler Fig, líder = `adminPhones`, Postgres atrás de porta, scheduler por
polling, quórum em aritmética inteira).

## D7 — Horário do ensaio como instante de verdade (`inicioEm`)

- **Decision**: o `Ensaio` ganha `inicioEm` (`Instant`, `@Nullable`), calculado de `dataHora`
  ao criar e ao remarcar. `dataHora` (texto) continua existindo para exibição. Um value object
  `DataHoraDoEnsaio` lê o formato `dd/MM/yyyy HH:mm` (o que o `system-prompt.txt` manda a IA
  preencher em `opcoes_datas`) e também `yyyy-MM-dd HH:mm` (usado nos testes de domínio da
  spec-001 e no `DateUtils` legado), no fuso `America/Sao_Paulo`. Data fora desse formato:
  `criarEnsaio`/`remarcar` recusam e o bot pede de novo (FR-002 da spec-001, fecha a parte
  "data preenchida mas inválida" da P-025). A V5 preenche `inicio_em` dos ensaios que já existem
  quando o texto casa com um dos dois formatos; os que não casam ficam nulos e ficam fora de lembrete,
  janela e encerramento automático (log de aviso).
- **Rationale**: lembrete 24h/2h, janela de 30 min e encerramento +3h são contas de tempo.
  Fazer parse do texto em cada scheduler (como o legado `RehearsalCloserScheduler` faz, com
  `catch (Exception)`) espalha a regra e esconde erro. Um campo calculado uma vez, validado na
  entrada, deixa o domínio testável com `ClockPort`.
- **Alternatives considered**: trocar a coluna `data_hora` de texto para `TIMESTAMPTZ`
  (exige editar o significado de V1 e migrar dados num passo arriscado); parse a cada uso
  (rejeitado acima).

## D8 — Estado do ensaio depois da votação

- **Decision**: manter `status` (`VOTACAO_ABERTA`/`ENCERRADA`, da votação) e estender
  `DecisaoFinal` para `PENDENTE`, `CONFIRMADO`, `CANCELADO`, `REALIZADO`. `encerradoEm`
  (`@Nullable Instant`) guarda quando virou `REALIZADO` (pelo `acabou` ou automático).
- **Rationale**: a votação e o destino do ensaio são eixos diferentes; a spec-001 já separou
  assim. `REALIZADO` no mesmo enum impede estados impossíveis (ex.: cancelado e realizado).
- **Alternatives considered**: um enum único de ciclo de vida juntando os dois (mais
  transições para testar, e quebraria o que a spec-001 já persiste).

## D9 — Como capturar o motivo do "não"

- **Decision**:
  1. Se o "não" já vem com texto (`não, vou trabalhar`), o `InterpretadorDeVoto` separa o
     motivo e o voto é gravado com ele (spec US2, cenário 3).
  2. Se vem sem texto, o voto vale na hora (FR-009) e o bot pergunta o motivo **uma vez**.
     O `Voto` fica marcado como "aguardando motivo".
  3. A **próxima mensagem** desse integrante que não seja voto nem `cheguei` vira o motivo,
     **só enquanto a votação daquele ensaio estiver aberta** (decisão do Breno, 2026-12-17). Encerrada a votação, o pedido de motivo expira e a mensagem segue o fluxo normal.
     O atalho roda no `WebhookService` antes da IA, como o voto sem IA da T024.
  4. Sem resposta, o motivo fica nulo e o relatório mostra "não informou" (não se grava texto
     fixo no banco).
  5. Detalhes de implementação (Fase 4, 2026-12-17):
     - o motivo na mesma mensagem só é reconhecido depois de um separador (`, ; : . -`):
       `não, vou trabalhar` sim; `não vou trabalhar` continua indo para a IA (estrito, como a T024).
       Só para "não": `sim, vou chegar atrasado` não é voto;
     - se o integrante tem dois ensaios abertos aguardando motivo, a mesma mensagem vira o motivo
       dos dois (é a "próxima mensagem" de cada pedido) e o bot confirma uma vez;
     - pedido e confirmação do voto saem numa mensagem só.
- **Rationale**: é o único jeito de "pedir uma vez" sem um estado de conversa no Sheets (que o
  fluxo novo não usa). O estado mora no próprio `Voto`, no Postgres.
- **Risco aceito**: se a próxima mensagem for outra coisa ("qual o tom da música?"), ela vira
  motivo. A janela do item 3 limita esse risco.
- **Alternatives considered**: estado na aba `ConversationState` do Sheets (fluxo legado,
  quota da API); pedir para a IA classificar se é motivo (custo e erro a cada mensagem).

## D10 — Presença separada do voto

- **Decision**: novo value object `Presenca(integranteId, chegouEm)` dentro do `Ensaio`, tabela
  `presenca` (PK `ensaio_id, integrante_id`). **Falta não é gravada**: é calculada (votou SIM,
  ensaio `REALIZADO`, sem presença). O `motivo` fica no `Voto` (coluna `voto.motivo`).
- **Rationale**: presença é um fato diferente do voto e vai ser lida pela pontuação (008) e
  pelo painel (013). Calcular a falta evita dois dados que podem discordar.
- **Alternatives considered**: coluna `chegou_em` na tabela `voto` (mistura conceitos); gravar
  `FALTOU` explicitamente (duplica informação derivável).

## D11 — Lembretes 24h e 2h

- **Decision**: dois campos no `Ensaio`: `lembrete24hEnviadoEm` e `lembrete2hEnviadoEm`
  (`@Nullable`). Mesmo padrão do lembrete da votação (FR-008 da spec-001): o domínio decide se
  está na janela, marca e devolve os destinatários (quem votou SIM, sem a líder); o service
  grava **antes** de enviar. Se o momento já passou quando o ensaio é confirmado, o lembrete é
  marcado como "pulado" (não enviado) para nunca sair atrasado. `remarcar` zera os dois.
- **Rationale**: um registro por ensaio basta, porque o envio é em lote. A spec fala em
  "lembrete enviado por integrante"; o efeito exigido (FR-011: nunca duas vezes) é o mesmo.
- **Alternatives considered**: tabela `lembrete_enviado` por integrante (mais linhas, sem ganho
  na escala atual).

## D12 — Contador de ensaios com os antigos do Sheets

- **Decision**: porta nova `EnsaiosAntigosPort.contarRealizados()`, implementada sobre
  `GoogleSheetsRepository.countRehearsalsByStatus("REALIZADO")`. Total = antigos + Postgres
  `REALIZADO`. Os ensaios novos nunca vão para o Sheets, então não há contagem dupla (FR-022).
- **Rationale**: o domínio não conhece o Sheets (ArchUnit); a porta isola a leitura e some
  quando os antigos forem migrados.

## D13 — Para quem vão os avisos de decisão, cancelamento e conclusão

- **Decision**: avisos de confirmação e cancelamento vão para os **convocados do tipo** do
  ensaio, sem a líder (mesma lista do pedido de confirmação). O anúncio de conclusão com o
  número total (FR-023) também vai **só para os convocados daquele ensaio** (decisão do Breno,
  2026-12-17), diferente do legado, que mandava a todos os ativos.
- **Rationale**: avisar sobre um ensaio vocal quem não foi convocado gera ruído.

## D14 — `cheguei` e `acabou` sem IA

- **Decision**: `InterpretadorDeComando` (adapter de entrada, como o `InterpretadorDeVoto`)
  reconhece `cheguei` e `acabou` (sem acento, sem maiúscula, com texto depois:
  "cheguei, tô estacionando"). Roda no `WebhookService` antes da IA. Se a IA receber a
  mensagem mesmo assim, `REGISTRAR_CHEGADA` e `CONCLUIR_ENSAIO` também vão para o serviço novo.
- **Rationale**: são palavras fixas da spec; não vale pagar IA nem correr risco de erro de
  classificação no dia do ensaio.

## D15 — Qual ensaio recebe a decisão, o `cheguei` e o `acabou`

- **Decision**:
  - Decisão da líder ("vai ter" / "não vai ter") e cancelamento: o ensaio mais recente
    **com decisão pendente** (ou do tipo informado), mesma regra de "mais recente" da remarcação.
  - `cheguei`: o ensaio `CONFIRMADO` cuja janela (`inicioEm − 30 min` até o encerramento)
    contém agora e para o qual a pessoa votou SIM. Duas janelas ao mesmo tempo: pergunta qual
    (edge case da spec).
  - `acabou`: o ensaio `CONFIRMADO` em andamento (já passou de `inicioEm − 30 min`). Dois em
    andamento: encerra o que começou primeiro.
- **Rationale**: reaproveita a regra que a banda já conhece da remarcação.

## D16 — Fim do legado de ensaio no Sheets (T056)

- **Decision**: depois que US3, US4, US5 e US7 estiverem no ar, remover `RehearsalService`,
  `ReminderScheduler`, `RehearsalCloserScheduler` e `ArrivalService.registerArrival`, e trocar
  `RehearsalCounterService` pelo serviço novo. `ArrivalService.buildPunctualityRanking` e o
  `AbsenceCheckScheduler` ficam (usados pelo relatório mensal) até as specs 008/009.
  Antes de remover: conferir no Sheets que não há ensaio `AGENDADO` pendente.
- **Rationale**: Strangler Fig (D2): o legado sai quando o último caso de uso dele migrou.

## D17 — Detalhes da chegada (US4)

- **Decision**:
  - Fim da janela: `inicioEm + 3h` (FR-018) mesmo que o scheduler ainda não tenha encerrado o
    ensaio. Remarcar limpa as presenças: a janela passa a valer para a nova data.
  - Uma chegada por vez (`ReentrantLock` no `RehearsalLifecycleService`): `salvar` regrava o
    ensaio inteiro, então dois `cheguei` simultâneos se sobrescreveriam (mesmo risco da P-036) e
    quem recebeu "registrada" ficaria com falta. Vale porque o bot roda numa instância só.
  - Dois ensaios do **mesmo** tipo na janela: vale o que começou primeiro (perguntar o tipo não
    desempataria). Tipo informado sem ensaio daquele tipo na janela: não registra em outro.
  - `?` na mensagem nunca é comando. O tipo só conta logo depois de `cheguei`
    ("cheguei no ensaio geral" sim; "cheguei com o vocal" não).
- **Rationale**: a presença alimenta a pontuação (spec 008); na dúvida, não grava dado errado.
- **Efeito conhecido**: a chegada nova vai só para o Postgres. O ranking de pontualidade do
  relatório mensal ainda lê as chegadas do Sheets e fica sem dados novos até as specs 008/009.

## Resumo

Nenhuma dúvida aberta. As duas decisões de comportamento que surgiram no plano (D9 e D13)
foram respondidas pelo Breno em 2026-12-17 e registradas também na `spec.md` (Clarifications).
