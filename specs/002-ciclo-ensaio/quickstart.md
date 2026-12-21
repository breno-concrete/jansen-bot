# Quickstart: validar o ciclo do ensaio

## Pré-requisitos

- Docker rodando (Testcontainers e `docker compose`).
- `.env` com `BANDA_ADMIN_PHONES` (a líder) e as credenciais do `postgres-bot` (ver `docs/CONFIGURACAO.md`).

## 1. Testes automáticos

```powershell
.\mvnw.cmd test
```

Esperado: verde, incluindo `EnsaioTest` (transições da data-model), `RehearsalLifecycleServiceTest`,
o teste do adapter JPA com a V5 e o `ArchitectureTest`.

```powershell
.\mvnw.cmd verify
```

Esperado: cobertura, PMD, SpotBugs, Spotless e NullAway sem falha.

## 2. Validação manual no WhatsApp (bot rodando)

Use um ensaio com horário perto de agora para não esperar 24h.

| # | Quem | Mensagem | Esperado | Spec |
|---|---|---|---|---|
| 1 | líder | marca ensaio vocal hoje, daqui a 40 min | pedido de confirmação aos convocados | spec-001 |
| 2 | líder | marca outro vocal | recusa: já existe vocal em votação | FR-027 |
| 3 | integrante A | `não` | voto registrado + pedido de motivo | FR-006 |
| 4 | integrante A | `vou trabalhar` | motivo registrado | FR-007 |
| 5 | integrante B | `não, tô doente` | voto e motivo de uma vez | US2 c.3 |
| 6 | demais | `sim` até todos votarem | relatório à líder com os motivos; se ≥ 50%, aviso de confirmado | FR-004, FR-008 |
| 7 | — | esperar até 2h antes (ou ajustar o horário) | lembrete de 2h a quem votou sim | FR-010 |
| 8 | integrante que votou sim | `cheguei` antes da janela | "não há ensaio agora" | FR-014 |
| 9 | integrante que votou sim | `cheguei` dentro da janela | chegada com horário | FR-012 |
| 10 | integrante A (votou não) | `cheguei` | recusa | FR-012 |
| 11 | integrante | `acabou` | rejeitado | FR-017 |
| 12 | líder | `acabou` | ensaio realizado + anúncio com o total | FR-021, FR-023 |
| 13 | — | conferir no banco | `presenca` só de quem chegou; quem votou sim sem chegada aparece como falta | FR-016 |
| 14 | qualquer | `quantos ensaios?` | total antigo (Sheets) + novos | FR-022 |

Conferência no banco (opcional):

```powershell
docker compose exec postgres-bot psql -U $env:BOT_DB_USER -d jansenbot -c "select id, decisao_final, inicio_em, encerrado_em from ensaio order by criado_em desc limit 3;"
```

Decisões, cancelamento e baixo quórum seguem a mesma ideia: ver os cenários da `spec.md`
(US1 e US6) e os contratos em `contracts/rehearsal-lifecycle-ports.md`.
