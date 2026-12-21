# Contratos: ciclo do ensaio

Complementa `specs/001-votacao-ensaio/contracts/rehearsal-ports.md`. Nomes de método são a
proposta do plano; a assinatura final se define nas tasks (como na spec-001).

## In-port: `RehearsalLifecycleService` (application)

| Caso de uso | Entrada | Efeito | Requisitos |
|---|---|---|---|
| `decidir(telefone, vaiTer, tipo?)` | líder | `CONFIRMADO` ou `CANCELADO` + aviso aos convocados | FR-001–FR-003, FR-005 |
| `cancelar(telefone, tipo?)` | líder | `CANCELADO` + aviso; votação não reabre | FR-019, FR-020 |
| `registrarChegada(telefone, tipo?)` | integrante | grava `Presenca` e responde com o horário, ou responde por que não registrou | FR-012–FR-015, FR-026 |
| `encerrar(telefone)` (`acabou`) | líder | `REALIZADO` + anúncio com o total | FR-017, FR-021, FR-023 |
| `processarCiclo()` | scheduler | lembretes 24h/2h e encerramento automático +3h | FR-010, FR-011, FR-018 |
| `contarRealizados()` | qualquer | total antigo + novo | FR-022 |

Não líder em `decidir`/`cancelar`/`encerrar`: `NaoAutorizadoException`, ensaio inalterado.

## In-port: `RehearsalVotingService` (mudanças)

| Mudança | Requisitos |
|---|---|
| `criarEnsaio` recusa se já há ensaio do mesmo tipo com votação aberta (exceção nova `EnsaioDoMesmoTipoAbertoException`, com data/hora do aberto) | FR-027 |
| `criarEnsaio`/`remarcar` recusam data fora de `dd/MM/yyyy HH:mm` | research D7 |
| `registrarVoto(..., NAO, motivo?)`: guarda o motivo ou pede uma vez | FR-006, FR-009 |
| `registrarMotivo(telefone, texto)`: completa o voto que aguarda motivo; devolve se consumiu a mensagem | FR-007 |
| ao encerrar a votação com ≥ 50%: confirma e avisa os convocados | FR-004 |
| relatório mostra o motivo de cada "não" | FR-008 |

## Out-ports

| Porta | Mudança |
|---|---|
| `RehearsalRepositoryPort` | + `buscarConfirmados()`, + `buscarMaisRecenteComDecisaoPendente(tipo?)`, + `contarRealizados()`, + `buscarAguardandoMotivo(integranteId)` |
| `EnsaiosAntigosPort` (nova) | `long contarRealizados()` sobre o Sheets |
| `NotificationPort`, `ClockPort`, `LeaderPolicyPort`, `IntegranteRepositoryPort` | sem mudança |

## Entrada do WhatsApp (ordem no `WebhookService`, antes da IA)

1. Voto sem IA (spec-001, T024), agora com motivo opcional no texto.
2. `cheguei` / `acabou` (`InterpretadorDeComando`).
3. Motivo pendente: se o integrante tem um voto `aguardandoMotivo`, a mensagem vira o motivo.
4. Resto vai para a IA. Ações novas no `system-prompt.txt`: `CONFIRMAR_ENSAIO` ("vai ter"),
   `CANCELAR_ENSAIO` ("não vai ter", "cancela o ensaio"); "acabou" → `CONCLUIR_ENSAIO`.
