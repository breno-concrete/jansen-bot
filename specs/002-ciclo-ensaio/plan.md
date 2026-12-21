# Implementation Plan: Ciclo do Ensaio

**Branch**: `002-ciclo-ensaio` | **Date**: 2026-12-17 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/002-ciclo-ensaio/spec.md`

## Summary

Levar o ensaio do Postgres do fim da votação até "realizado": decisão da líder (P-035), motivo do
"não", lembretes de 24h e 2h, `cheguei` com janela de 30 min, `acabou` só da líder, encerramento
automático em 3h, cancelamento, faltas e contador de ensaios (P-037). Bloqueia um segundo ensaio do
mesmo tipo com votação aberta (P-029).

Abordagem: continuar o hexágono `rehearsal/` da spec-001. Um **novo serviço de aplicação**
(`RehearsalLifecycleService`) cuida do que acontece depois da votação, para não inchar o
`RehearsalVotingService`. O `Ensaio` ganha um horário de início de verdade (`inicioEm`), porque
hoje a data é só texto e nada consegue calcular "24h antes" ou "30 min antes" (research D7).
Ao final, o legado de ensaio no Sheets sai (T056 da spec-001): `RehearsalService`,
`ReminderScheduler`, `RehearsalCloserScheduler` e o `registerArrival` do `ArrivalService`.

## Technical Context

**Language/Version**: Java 21, Spring Boot 3.4.1 (igual à spec-001)

**Primary Dependencies**: Spring Scheduling, Spring Data JPA + Flyway + Postgres, JSpecify +
NullAway, ArchUnit, JUnit 5 + Mockito + Testcontainers (todos já no `pom.xml`). Nenhuma
dependência nova.

**Storage**: Postgres (`postgres-bot`), migration nova `V5__ciclo_do_ensaio.sql`. O contador de
ensaios ainda lê os ensaios antigos do Google Sheets (só leitura, research D12).

**Testing**: unidade sem mocks no domínio (`Ensaio`, `Presenca`); service com fakes das portas
(mesmo padrão de `RehearsalVotingServiceTest`); adapter JPA com Testcontainers; `ArchitectureTest`
continua valendo. Fluxo de feature do CLAUDE.md: testes primeiro, revisão do Breno,
`.claude/.lock-tests`, depois implementação.

**Target Platform**: o mesmo serviço Spring Boot (webhook da Evolution API).

**Project Type**: single project (monólito modular).

**Performance Goals**: N/A (banda de ~8 pessoas). O único requisito de tempo é o scheduler pegar
os marcos (24h, 2h, +3h) com atraso de no máximo um ciclo (5 min).

**Constraints**:
- 20 s entre mensagens individuais (já garantido pelo `NotificationPort.notificarTodos`).
- Tudo que depende de hora usa `ClockPort` e o fuso `America/Sao_Paulo`.
- Pacote `rehearsal`: todo valor nulo por design leva `@Nullable` (NullAway).
- Migrations já existentes (V1–V4) não são editadas; só V5 nova (`protect-files.sh`).
- Lembretes, chegada e encerramento só funcionam com o bot ligado (deploy Hetzner, fora desta spec).

**Scale/Scope**: poucos ensaios por semana; N ensaios abertos de tipos diferentes em paralelo.

## Constitution Check

`.specify/memory/constitution.md` continua sendo o template vazio. Como na spec-001, os gates
reais são os do projeto:

| Gate | Situação |
|---|---|
| AGENTS.md: regra de negócio só com spec | ✅ Spec 002 sem pendências. As duas decisões de UX que surgiram no plano (research D9 e D13) foram respondidas e gravadas na spec |
| AGENTS.md: lógica no Service, não no Controller | ✅ Tudo em `rehearsal/application` |
| AGENTS.md: só o admin do `.env` faz ação administrativa | ✅ `LeaderPolicyPort` (research D3 da spec-001) |
| ArchUnit: domínio sem infra, aplicação sem adapters | ✅ Novas classes seguem as mesmas pastas |
| NullAway no `rehearsal` | ✅ Campos novos nulos (`inicioEm`, `motivo`, `encerradoEm`, lembretes) com `@Nullable` |
| Flyway: não editar migration existente | ✅ Só `V5` |
| Quality gates (Spotless, PMD, cobertura, PIT) | ✅ Serviço separado evita classe grande demais no PMD |

*Sem violações — Complexity Tracking vazio.*

## Project Structure

### Documentation (this feature)

```text
specs/002-ciclo-ensaio/
├── spec.md
├── plan.md               # este arquivo
├── research.md           # decisões D7–D16 (continua a numeração da spec-001)
├── data-model.md         # campos novos de Ensaio/Voto, Presenca, transições
├── quickstart.md         # como validar ponta a ponta
├── contracts/
│   └── rehearsal-lifecycle-ports.md
├── checklists/requirements.md
└── tasks.md              # /speckit-tasks (ainda não criado)
```

### Source Code (repository root)

```text
src/main/java/com/jansen/bot/rehearsal/
├── domain/
│   ├── Ensaio.java                 # + inicioEm, encerradoEm, lembretes 24h/2h, presenças,
│   │                               #   confirmar/cancelar/registrarChegada/encerrar
│   ├── Voto.java                   # + motivo (@Nullable)
│   ├── Presenca.java               # NOVO: integranteId + chegouEm
│   ├── DataHoraDoEnsaio.java       # NOVO: lê "dd/MM/yyyy HH:mm" (fuso de São Paulo)
│   └── ...                         # TipoEnsaio, RegraDeQuorum, RelatorioVotacao (relatório ganha motivos)
├── ports/
│   ├── RehearsalRepositoryPort.java    # + buscarConfirmados(), buscarEmAndamento(), contarRealizados()
│   └── EnsaiosAntigosPort.java         # NOVO: conta os ensaios realizados do Sheets (só leitura)
├── application/
│   ├── RehearsalVotingService.java     # + motivo do "não", bloqueio FR-027, confirmação automática ≥50%
│   └── RehearsalLifecycleService.java  # NOVO: decidir, cancelar, cheguei, acabou, lembretes, encerramento, contador
└── adapters/
    ├── in/InterpretadorDeComando.java  # NOVO: "cheguei" / "acabou" sem IA
    ├── in/InterpretadorDeVoto.java     # + motivo no texto ("não, vou trabalhar")
    └── out/
        ├── persistence/                # entidade JPA + PresencaJpaEntity
        └── SheetsEnsaiosAntigosAdapter.java  # NOVO

src/main/resources/db/migration/V5__ciclo_do_ensaio.sql   # NOVO
src/main/resources/system-prompt.txt                      # ações CONFIRMAR_ENSAIO, CANCELAR_ENSAIO; "acabou" → CONCLUIR_ENSAIO

src/main/java/com/jansen/bot/
├── service/WebhookService.java         # atalhos sem IA: motivo pendente, cheguei/acabou
├── service/ActionDispatcher.java       # REGISTRAR_CHEGADA, CONCLUIR_ENSAIO, CONTAR_ENSAIOS → serviço novo
├── scheduler/RehearsalVotingScheduler.java  # também chama processarCiclo()
└── (removidos) service/RehearsalService.java, scheduler/ReminderScheduler.java,
                scheduler/RehearsalCloserScheduler.java, ArrivalService.registerArrival
```

**Structure Decision**: single project; tudo novo dentro de `rehearsal/`. Os demais módulos
(shows, membro do mês, músicas) não mudam.

## Ordem sugerida (vira tasks.md)

1. Fundação: V5 + `DataHoraDoEnsaio` + `inicioEm` no `Ensaio` e no adapter (bloqueia o resto).
2. US1 decisão da líder + confirmação automática ≥ 50% + FR-027.
3. US2 motivo do "não".
4. US4 `cheguei` → US5 `acabou` + encerramento automático + faltas.
5. US3 lembretes 24h/2h.
6. US6 cancelamento.
7. US7 contador.
8. Remover o legado de ensaio do Sheets (T056) e atualizar `quickstart.md`.

## Complexity Tracking

*Vazio.*
