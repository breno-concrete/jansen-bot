---

description: "Task list for spec-002 (ciclo do ensaio)"
---

# Tasks: Ciclo do Ensaio

**Input**: `specs/002-ciclo-ensaio/` (spec.md, plan.md, research.md, data-model.md,
contracts/rehearsal-lifecycle-ports.md, quickstart.md)

**Tests**: incluídos. Fluxo do `CLAUDE.md`, aplicado **por fase**, com o ajuste decidido pelo
Breno em 2026-12-17 (**ele revisa só os PRs**, não cada fase):

1. Agente (Sonnet) escreve os testes da fase a partir dos cenários de aceite.
2. **Gate**: o Claude (Opus) revisa os testes contra a spec, commita `test(002): ...` (vermelho
   de propósito: TDD) e cria `.claude/.lock-tests` (a partir daí `src/test` fica travado).
   Commitar antes de implementar também evita o bloqueio do hook `verify-on-stop.sh`.
3. Agente implementa até os testes passarem; o Claude revisa.
4. Remover `.claude/.lock-tests`, `./mvnw spotless:apply`, `./mvnw test` verde, commit (Checkpoint).

O Breno revisa no PR: um PR para Foundational + US1 (MVP) e os seguintes por entrega
(ver "Entrega incremental").

**Textos de mensagem**: toda mensagem nova segue o tom da spec-001 (sem emojis) e aparece na
descrição do PR para o Breno aprovar ali.

**Organização**: por User Story. Ordem: as P1 (US1, US2, US4), depois US5 (depende da US4),
US3, US6 e US7.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: arquivo diferente, sem depender de task não concluída.
- **[Story]**: US1–US7 da `spec.md`. Setup, Foundational e Polish não levam rótulo.

Caminhos abreviados: `main/` = `src/main/java/com/jansen/bot/`,
`test/` = `src/test/java/com/jansen/bot/`.

---

## Phase 1: Setup

- [x] T001 Rodar `./mvnw test` e `./mvnw verify` no `develop` e anotar o resultado nesta task (baseline). Se algo já estiver vermelho, parar e avisar o Breno.
      _2026-12-17: `test` e `verify` BUILD SUCCESS, 174 testes, 0 falhas, 10 pulados (Testcontainers: Docker estava desligado)._
- [x] T002 Criar a branch `feat/002-ciclo-ensaio` a partir do `develop` (só com o ok do Breno). _Criada em 2026-12-17 com o commit dos docs._

**Checkpoint**: baseline verde registrada.

---

## Phase 2: Foundational (bloqueia todas as User Stories)

**Objetivo**: o `Ensaio` passa a saber o instante real do ensaio (research D7) e o banco ganha
os campos da spec (V5). Sem isso nenhuma conta de "24h antes", "30 min antes" ou "+3h" funciona.

### Tests

- [x] T003 [P] Criar `test/rehearsal/domain/DataHoraDoEnsaioTest.java`: `"20/12/2026 19:00"` vira o `Instant` de 19:00 em `America/Sao_Paulo`; `"20/12 19h"`, `"amanhã"`, `""` e `null` são recusados.
- [x] T004 [P] Em `test/rehearsal/domain/EnsaioTest.java`: `criar` preenche `inicioEm`; `remarcar` recalcula `inicioEm` e zera `lembrete24hEnviadoEm`/`lembrete2hEnviadoEm`; `reconstituir` aceita `inicioEm` nulo (ensaio antigo).
- [x] T005 [P] Em `test/rehearsal/adapters/out/persistence/PostgresRehearsalAdapterTest.java` (Testcontainers): salvar e ler de volta um `Ensaio` com `inicioEm`, `encerradoEm`, os dois lembretes, `decisaoFinal = REALIZADO`, voto com `motivo`/`aguardandoMotivo` e uma `Presenca`.
- [x] T006 [P] Em `test/rehearsal/application/RehearsalVotingServiceTest.java`: `criarEnsaio` e `remarcar` com data fora de `dd/MM/yyyy HH:mm` lançam `DataHoraInvalidaException` sem salvar nem notificar. Em `test/service/ActionDispatcherAgendarEnsaioTest.java`: essa exceção vira a resposta do FR-002 da spec-001 ("Não consegui entender a data e o horário do ensaio...").
- [x] T007 **Gate**: Breno revisa T003–T006, commit `test(002): fundação do ciclo do ensaio`, criar `.claude/.lock-tests`.

### Implementation

- [x] T008 Criar `src/main/resources/db/migration/V5__ciclo_do_ensaio.sql` conforme `data-model.md` § Persistência: colunas novas em `ensaio` e `voto`, tabela `presenca`, e preenchimento de `inicio_em` só onde `data_hora ~ '^\d{2}/\d{2}/\d{4} \d{2}:\d{2}$'` (`to_timestamp(...) AT TIME ZONE 'America/Sao_Paulo'`). Não editar V1–V4. _Feita pelo Opus; backfill só das linhas nos dois formatos._
- [x] T009 [P] Criar `main/rehearsal/domain/DataHoraDoEnsaio.java` (value object: texto original + `Instant`; fábrica que lança `DataHoraInvalidaException`) e `main/exception/DataHoraInvalidaException.java`.
- [x] T010 [P] Criar `main/rehearsal/domain/Presenca.java` (`record Presenca(String integranteId, Instant chegouEm)`) e adicionar `@Nullable String motivo` e `boolean aguardandoMotivo` em `main/rehearsal/domain/Voto.java` (ajustar quem constrói `Voto`).
- [x] T011 Em `main/rehearsal/domain/Ensaio.java`: `DecisaoFinal.REALIZADO`; campos `@Nullable inicioEm`, `encerradoEm`, `lembrete24hEnviadoEm`, `lembrete2hEnviadoEm`; mapa de `presencas`; `criar`/`remarcar` usam `DataHoraDoEnsaio`; nova sobrecarga de `reconstituir` com os campos novos.
- [x] T012 Em `main/rehearsal/adapters/out/persistence/`: campos novos em `EnsaioJpaEntity`, nova `PresencaJpaEntity` (coleção do ensaio, `ON DELETE CASCADE`) e mapeamento em `PostgresRehearsalAdapter`.
- [x] T013 Em `main/rehearsal/application/RehearsalVotingService.java` (`criarEnsaio`, `remarcar`) e `main/service/ActionDispatcher.java` (`handleScheduleRehearsal`, `handleRemarcarEnsaio`): validar a data e responder o texto do FR-002.
- [x] T014 Remover `.claude/.lock-tests`, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: ensaios novos têm `inicioEm`; banco na V5; nada muda para a banda ainda.

---

## Phase 3: User Story 1 - Líder decide e a banda fica sabendo (P1) 🎯 MVP

**Objetivo**: fecha a P-035. ≥ 50% confirma sozinho (FR-004); abaixo, a líder responde
"vai ter"/"não vai ter". Inclui o bloqueio do FR-027.

**Independent Test**: encerrar votação < 50%, responder como líder e conferir estado e avisos;
encerrar com ≥ 50% e conferir confirmação automática.

### Tests

- [x] T015 [P] [US1] Em `test/rehearsal/domain/EnsaioTest.java`: `confirmarSeAtingiuQuorum` (≥ 50% → `CONFIRMADO`; < 50% → continua `PENDENTE`); `decidir(true)` → `CONFIRMADO`; `decidir(false)` → `CANCELADO`; decidir sobre `CANCELADO`/`REALIZADO` não muda nada e devolve `false`.
- [x] T016 [P] [US1] Criar `test/rehearsal/application/RehearsalLifecycleServiceTest.java` (fakes das portas, como o `RehearsalVotingServiceTest`): "vai ter" confirma e avisa os convocados sem a líder, com data e hora; "não vai ter" cancela e avisa; não líder → `NaoAutorizadoException` e ensaio inalterado; escolhe o mais recente com decisão pendente (ou do tipo informado); ensaio já final → resposta "já está encerrado".
- [x] T017 [P] [US1] Em `test/rehearsal/application/RehearsalVotingServiceTest.java`: votação que encerra (todos votaram e por prazo) com ≥ 50% → `CONFIRMADO` + aviso de confirmado aos convocados; < 50% → `PENDENTE`, só relatório com a pergunta. FR-027: `criarEnsaio` com outro do mesmo tipo em votação → `EnsaioDoMesmoTipoAbertoException` (com data/hora do aberto), nada salvo nem enviado; tipo diferente → cria normalmente.
- [x] T018 [P] [US1] Criar `test/service/ActionDispatcherDecisaoEnsaioTest.java`: `CONFIRMAR_ENSAIO` e `CANCELAR_ENSAIO` vão para o `RehearsalLifecycleService`; não líder recebe recusa; `AGENDAR_ENSAIO` bloqueado pelo FR-027 responde com o aviso.
- [x] T019 [US1] **Gate**: o Claude revisa T015–T018 e o Breno revisa os textos (ensaio mantido, confirmado, cancelado, bloqueio FR-027) no PR; commit; `.claude/.lock-tests`.

### Implementation

- [x] T020 [US1] Em `main/rehearsal/domain/Ensaio.java`: `confirmarSeAtingiuQuorum(RelatorioVotacao)`, `decidir(boolean)`, `cancelar(Instant)` (cancelar também fecha a votação: `status = ENCERRADA`). Nota: `cancelar()` ficou sem `Instant` (não há campo `canceladoEm`); "não vai ter" age só no pendente, cancelar um confirmado fica para a US6.
- [x] T021 [US1] Em `main/rehearsal/ports/RehearsalRepositoryPort.java`: `buscarMaisRecenteComDecisaoPendente(@Nullable TipoEnsaio)`; implementar em `PostgresRehearsalAdapter` e `EnsaioJpaRepository`.
- [x] T022 [US1] Criar `main/rehearsal/application/RehearsalLifecycleService.java` (sem anotação Spring) com `decidir(...)` e registrar o bean em `main/config/RehearsalVotingConfig.java`.
- [x] T023 [US1] Em `main/rehearsal/application/RehearsalVotingService.java`: confirmação automática ao encerrar (`confirmarEEncerrarSeTodosVotaram` e `processarPrazo`) e FR-027 em `criarEnsaio`; criar `main/exception/EnsaioDoMesmoTipoAbertoException.java`.
- [x] T024 [US1] `main/model/BotAction.java` (+ `CONFIRMAR_ENSAIO`, `CANCELAR_ENSAIO`), `src/main/resources/system-prompt.txt` (quando usar cada uma; `tipo_ensaio` só se a líder disser) e handlers em `main/service/ActionDispatcher.java`.
- [x] T025 [US1] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: a banda sempre fica sabendo se o ensaio vai acontecer.

---

## Phase 4: User Story 2 - Integrante diz o motivo do "não" (P1)

**Objetivo**: motivo junto com o voto ou pedido uma vez; vale enquanto a votação está aberta
(FR-006–FR-009, research D9).

**Independent Test**: votar "não", mandar o motivo, conferir no relatório.

### Tests

- [x] T026 [P] [US2] Em `test/rehearsal/adapters/in/InterpretadorDeVotoTest.java`: `"não, vou trabalhar"` → NÃO + motivo `"vou trabalhar"`; `"não vocal, vou viajar"` → NÃO + tipo + motivo; `"sim, vocal"` continua igual; frase com `?` continua sem voto; motivo preserva o texto original (com acento).
- [x] T027 [P] [US2] Em `test/rehearsal/domain/EnsaioTest.java`: NÃO com motivo grava o motivo; NÃO sem motivo fica `aguardandoMotivo`; `registrarMotivo` grava e limpa a marca; com a votação encerrada `registrarMotivo` devolve `false`; SIM nunca fica aguardando.
- [x] T028 [P] [US2] Em `test/rehearsal/application/RehearsalVotingServiceTest.java`: NÃO sem motivo → confirmação do voto + pedido de motivo; NÃO com motivo → sem pedido; `registrarMotivo` com voto aguardando → grava, confirma e devolve `true`; sem voto aguardando → `false`; relatório lista cada "não" com o motivo ou "não informou".
- [x] T029 [P] [US2] Em `test/service/WebhookServiceTest.java`: com voto aguardando motivo, a próxima mensagem (que não seja voto nem `cheguei`) vai para `registrarMotivo` e não chega à IA; um voto continua tendo prioridade.
- [x] T030 [US2] **Gate**: Breno revisa T026–T029 e os textos (pedido de motivo, confirmação do motivo, linha do relatório); commit; lock. Nota: o Claude revisou; os textos vão no PR.

### Implementation

- [x] T031 [US2] `main/rehearsal/adapters/in/VotoInterpretado.java` (+ `@Nullable String motivo`) e `InterpretadorDeVoto.java`.
- [x] T032 [US2] `main/rehearsal/domain/Ensaio.java`: `registrarVoto` com motivo opcional, `registrarMotivo(integranteId, texto)`.
- [x] T033 [US2] `RehearsalRepositoryPort.buscarAguardandoMotivo(integranteId)` (só votação aberta) + adapter/JPA. Nota: devolve lista; com dois ensaios aguardando, o motivo vale nos dois (research D9.5).
- [x] T034 [US2] `main/rehearsal/domain/RelatorioVotacao.java` com os motivos (nome via `IntegranteRepositoryPort.buscarNomesElegiveis`) e `RehearsalVotingService` (`registrarVoto` com motivo, `registrarMotivo`, mensagem do relatório).
- [x] T035 [US2] `main/service/WebhookService.java` (atalho do motivo antes da IA), `main/model/ClaudeAction.java` (+ `motivo` em `ActionData`), `system-prompt.txt` (preencher `motivo` no `NEGAR_PRESENCA`) e `ActionDispatcher.handleVotoDePresenca`.
- [x] T036 [US2] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: todo "não" novo tem motivo ou "não informou".

---

## Phase 5: User Story 4 - `cheguei` (P1)

**Objetivo**: registrar a chegada de quem votou SIM, de 30 min antes até o encerramento
(FR-012–FR-015, FR-026, research D14/D15).

**Independent Test**: `cheguei` dentro e fora da janela, de quem votou sim e não.

### Tests

- [ ] T037 [P] [US4] Em `test/rehearsal/domain/EnsaioTest.java`: `registrarChegada` devolve `REGISTRADA` dentro de `[inicioEm − 30 min, encerramento)`; `FORA_DA_JANELA` antes/depois; `NAO_CONFIRMOU` para quem não votou SIM; `JA_REGISTRADA` mantém o primeiro horário; ensaio `CANCELADO` ou `inicioEm` nulo → `FORA_DA_JANELA`.
- [ ] T038 [P] [US4] Criar `test/rehearsal/adapters/in/InterpretadorDeComandoTest.java`: `"cheguei"`, `"Cheguei!"`, `"cheguei, tô estacionando"`, `"cheguei vocal"` → CHEGUEI (com tipo opcional); `"acabou"`, `"ACABOU."` → ACABOU; `"cheguei?"`, `"quem chegou?"`, `"acabou o ensaio?"` → vazio.
- [ ] T039 [P] [US4] Em `test/rehearsal/application/RehearsalLifecycleServiceTest.java`: resposta de cada resultado (com o horário quando registra); sem ensaio confirmado na janela → "não há ensaio acontecendo agora"; líder → não registra (FR-026); duas janelas ao mesmo tempo sem tipo → pergunta qual.
- [ ] T040 [P] [US4] Em `test/service/WebhookServiceTest.java`: `cheguei` vai para o serviço novo antes da IA. Criar `test/service/ActionDispatcherChegadaTest.java`: `REGISTRAR_CHEGADA` vai para o `RehearsalLifecycleService` (não mais para o `ArrivalService`).
- [ ] T041 [US4] **Gate**: Breno revisa T037–T040 e os textos (chegada registrada, já registrada, fora da janela, não confirmou, qual ensaio); commit; lock.

### Implementation

- [ ] T042 [US4] `main/rehearsal/domain/Ensaio.java`: `registrarChegada` e o enum `ResultadoChegada`.
- [ ] T043 [US4] `RehearsalRepositoryPort.buscarConfirmados()` + adapter/JPA.
- [ ] T044 [P] [US4] Criar `main/rehearsal/adapters/in/InterpretadorDeComando.java` (`@Component`, mesma normalização do `InterpretadorDeVoto`).
- [ ] T045 [US4] `RehearsalLifecycleService.registrarChegada(telefone, @Nullable TipoEnsaio)`.
- [ ] T046 [US4] `WebhookService` (atalho `cheguei`) e `ActionDispatcher` (`REGISTRAR_CHEGADA`).
- [ ] T047 [US4] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: chegada registrada no Postgres; base da pontualidade (spec 008).

---

## Phase 6: User Story 5 - `acabou` e encerramento automático (P2)

**Depende de**: US4 (presença e `InterpretadorDeComando`).

**Objetivo**: só a líder encerra; sem `acabou`, encerra em `inicioEm + 3h`; quem votou SIM e
não chegou fica com falta (FR-016–FR-018, FR-021).

### Tests

- [ ] T048 [P] [US5] Em `test/rehearsal/domain/EnsaioTest.java`: `encerrar` só em `CONFIRMADO` depois de `inicioEm − 30 min` → `REALIZADO` com `encerradoEm`; `encerrarSeVenceu` em `inicioEm + 3h`; `faltas()` = SIM sem presença; depois de encerrado, `registrarChegada` → `FORA_DA_JANELA`.
- [ ] T049 [P] [US5] Em `test/rehearsal/application/RehearsalLifecycleServiceTest.java`: líder `acabou` → `REALIZADO` + resposta à líder (presentes e faltas); integrante `acabou` → recusado, ensaio inalterado; nenhum em andamento → "não há ensaio acontecendo agora"; `processarCiclo` encerra o vencido; dois em andamento → encerra o que começou primeiro.
- [ ] T050 [P] [US5] Em `test/scheduler/RehearsalVotingSchedulerTest.java`: o scheduler também chama `RehearsalLifecycleService.processarCiclo()`. Em `test/service/WebhookServiceTest.java`: `acabou` vai para o serviço novo; criar `test/service/ActionDispatcherConcluirEnsaioTest.java`: `CONCLUIR_ENSAIO` vai para o serviço novo.
- [ ] T051 [US5] **Gate**: Breno revisa T048–T050 e os textos (ensaio encerrado, só a líder encerra); commit; lock.

### Implementation

- [ ] T052 [US5] `Ensaio`: `encerrar`, `encerrarSeVenceu`, `faltas()`.
- [ ] T053 [US5] `RehearsalLifecycleService.encerrar(telefone)` e `processarCiclo()` (parte do encerramento).
- [ ] T054 [US5] `main/scheduler/RehearsalVotingScheduler.java`, `WebhookService` (atalho `acabou`), `ActionDispatcher` (`CONCLUIR_ENSAIO`) e `system-prompt.txt` ("acabou" → `CONCLUIR_ENSAIO`).
- [ ] T055 [US5] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: todo ensaio confirmado termina `REALIZADO`, com presença e faltas.

---

## Phase 7: User Story 3 - Lembretes 24h e 2h (P2)

**Objetivo**: FR-010, FR-011, research D11.

### Tests

- [ ] T056 [P] [US3] Em `test/rehearsal/domain/EnsaioTest.java`: `lembretesDevidos(agora)` devolve o de 24h a partir de `inicioEm − 24h` e o de 2h a partir de `inicioEm − 2h`, cada um uma vez só; ao confirmar com o marco já passado, o lembrete é pulado; ensaio `CANCELADO`, `PENDENTE` ou com `inicioEm` nulo → nenhum; `remarcar` zera.
- [ ] T057 [P] [US3] Em `test/rehearsal/application/RehearsalLifecycleServiceTest.java`: `processarCiclo` manda o lembrete só a quem votou SIM (sem a líder), grava antes de enviar e não repete na rodada seguinte.
- [ ] T058 [US3] **Gate**: Breno revisa T056–T057 e os textos dos dois lembretes; commit; lock.

### Implementation

- [ ] T059 [US3] `Ensaio.lembretesDevidos` e marcação de "pulado" em `confirmarSeAtingiuQuorum`/`decidir`.
- [ ] T060 [US3] `RehearsalLifecycleService.processarCiclo()` (parte dos lembretes).
- [ ] T061 [US3] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

**Checkpoint**: lembretes do Postgres no ar (o `ReminderScheduler` legado sai no Polish).

---

## Phase 8: User Story 6 - Líder cancela (P2)

**Objetivo**: cancelar ensaio confirmado ou em votação (FR-019, FR-020). A US1 já cancela o
ensaio com decisão pendente; esta fase cobre os demais estados.

### Tests

- [ ] T062 [P] [US6] Em `test/rehearsal/domain/EnsaioTest.java`: `cancelar` a partir de `VOTACAO_ABERTA` e de `CONFIRMADO`; depois de cancelado, voto, motivo e chegada não são registrados; cancelar `REALIZADO` não muda nada.
- [ ] T063 [P] [US6] Em `test/rehearsal/application/RehearsalLifecycleServiceTest.java`: líder cancela → aviso aos convocados com a data e hora que tinham sido marcadas; não líder → recusado; nenhum lembrete sai depois.
- [ ] T064 [US6] **Gate**: Breno revisa T062–T063 e o texto de cancelamento; commit; lock.

### Implementation

- [ ] T065 [US6] `Ensaio.cancelar` para todos os estados não finais; `RehearsalLifecycleService.cancelar(telefone, @Nullable TipoEnsaio)`; `CANCELAR_ENSAIO` no `ActionDispatcher` usa o mais recente não final (ou do tipo).
- [ ] T066 [US6] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

---

## Phase 9: User Story 7 - Contador de ensaios (P3)

**Objetivo**: fecha a P-037. Total = Sheets `REALIZADO` + Postgres `REALIZADO` (FR-021–FR-023,
research D12/D13).

### Tests

- [ ] T067 [P] [US7] Criar `test/rehearsal/adapters/out/SheetsEnsaiosAntigosAdapterTest.java`: conta só os `REALIZADO` do Sheets (mock do `GoogleSheetsRepository`).
- [ ] T068 [P] [US7] Em `PostgresRehearsalAdapterTest.java`: `contarRealizados()` ignora `CANCELADO` e os demais.
- [ ] T069 [P] [US7] Em `RehearsalLifecycleServiceTest.java`: `contarRealizados` soma os dois; ao encerrar, os convocados do ensaio (sem a líder) recebem o anúncio com o número. Em `test/service/ActionDispatcherContarEnsaiosTest.java` (criar): `CONTAR_ENSAIOS` usa o serviço novo.
- [ ] T070 [US7] **Gate**: Breno revisa T067–T069 e os textos (anúncio de conclusão, resposta de "quantos ensaios"); commit; lock.

### Implementation

- [ ] T071 [P] [US7] Criar `main/rehearsal/ports/EnsaiosAntigosPort.java` e `main/rehearsal/adapters/out/SheetsEnsaiosAntigosAdapter.java`.
- [ ] T072 [US7] `RehearsalRepositoryPort.contarRealizados()` + adapter/JPA.
- [ ] T073 [US7] `RehearsalLifecycleService`: `contarRealizados()` e anúncio no `encerrar`/`processarCiclo`; `ActionDispatcher` (`CONTAR_ENSAIOS`).
- [ ] T074 [US7] Remover lock, `./mvnw spotless:apply`, `./mvnw test` verde.

---

## Phase 10: Polish & fim do legado (T056 da spec-001)

- [ ] T075 Breno confere no Google Sheets que não há ensaio `AGENDADO` pendente (research D16).
- [ ] T076 Remover `main/service/RehearsalService.java`, `main/scheduler/ReminderScheduler.java`, `main/scheduler/RehearsalCloserScheduler.java`, `main/service/RehearsalCounterService.java` e `ArrivalService.registerArrival` (manter `buildPunctualityRanking`); limpar o `ActionDispatcher` das dependências antigas.
- [ ] T077 Remover os testes que só cobriam o legado removido (`test/rehearsal/application/RehearsalServiceCharacterizationTest.java` e o que mais quebrar) **só com aprovação explícita do Breno** (CLAUDE.md: não enfraquecer gates).
- [ ] T078 [P] Atualizar `specs/001-votacao-ensaio/pendencias.md` (P-035 e P-037 resolvidas pela spec-002; T056 concluída) e o `data-model.md` da spec-001 (aponta para o da 002).
- [ ] T079 [P] Atualizar `specs/ROADMAP.md` (002 concluída) e `docs/exemplos-features.md` (fluxo de chegada e conclusão novos).
- [ ] T080 `./mvnw verify` verde (cobertura, PMD, SpotBugs, Spotless, NullAway, ArchUnit).
- [ ] T081 Rodar o `quickstart.md` ponta a ponta no WhatsApp e registrar o resultado aqui.

---

## Dependencies & Execution Order

### Phase Dependencies

- Setup → Foundational → User Stories → Polish.
- **US1, US2, US4** dependem só da Foundational. Podem ir em qualquer ordem; a sugerida é US1 → US2 → US4.
- **US5** depende da US4 (`InterpretadorDeComando`, presença).
- **US3** depende da US1 (só ensaio `CONFIRMADO` recebe lembrete).
- **US6** depende da US1 (`cancelar` nasce lá).
- **US7** depende da US5 (o anúncio sai no encerramento).
- **Polish (T076)** depende de US3, US4, US5 e US7 estarem no ar.

### Dentro de cada fase

Testes → Gate (revisão, commit, lock) → domínio → portas/adapters → serviço → entrada (Webhook/Dispatcher/prompt) → unlock e checkpoint.

### Paralelismo

- Os testes marcados [P] de uma mesma fase estão em arquivos diferentes e podem ser escritos juntos.
- Na Foundational, T009 e T010 são paralelas; na US4, T044 é independente do domínio; na US7, T071.
- Como o Gate trava `src/test` inteiro, **duas fases não rodam ao mesmo tempo**.

## Implementation Strategy

### MVP primeiro

Foundational + **US1**: a banda passa a saber se o ensaio vai acontecer (P-035), e o bot já
impede dois ensaios do mesmo tipo abertos. Dá para colocar no ar sozinho.

### Entrega incremental

1. Foundational + US1 → deploy.
2. US2 (motivo) → deploy. A partir daqui os motivos já ficam guardados para o painel.
3. US4 + US5 (`cheguei`, `acabou`, faltas) → deploy. Base da pontuação (spec 008).
4. US3 (lembretes) + US6 (cancelar) → deploy.
5. US7 (contador) + Polish (remove o legado do Sheets).

Lembretes e encerramento automático só funcionam com o bot ligado o tempo todo: o deploy na
Hetzner deve vir antes do passo 3.

## Rastreabilidade FR → Task

| FR | Tasks |
|---|---|
| FR-001–FR-003, FR-005 | T015, T016, T020–T024 |
| FR-004 | T015, T017, T023 |
| FR-006–FR-009 | T026–T035 |
| FR-010, FR-011 | T056–T060 |
| FR-012–FR-015 | T037–T046 |
| FR-016 | T048, T052 |
| FR-017, FR-018 | T048–T054 |
| FR-019, FR-020 | T020, T062–T065 |
| FR-021–FR-023 | T048, T067–T073 |
| FR-024 | já garantido pelo `NotificationPort.notificarTodos` (spec-001) |
| FR-025 | T075–T077 |
| FR-026 | T039, T045 |
| FR-027 | T017, T018, T023 |
| research D7 (data inválida) | T003, T006, T009, T013 |
