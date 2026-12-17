# Data Model: Ciclo do Ensaio

Estende o `data-model.md` da spec-001. Domínio sem anotações de JPA/Spring; o adapter mapeia.

## Ensaio (aggregate root) — campos novos

| Campo | Tipo | Regra |
|---|---|---|
| `inicioEm` | `@Nullable Instant` | de `dataHora` (`dd/MM/yyyy HH:mm`, São Paulo) ao criar/remarcar (research D7). Nulo só em ensaio antigo com texto fora do formato |
| `decisaoFinal` | enum `PENDENTE`, `CONFIRMADO`, `CANCELADO`, **`REALIZADO`** | ver transições |
| `encerradoEm` | `@Nullable Instant` | quando virou `REALIZADO` (FR-017/FR-018) |
| `lembrete24hEnviadoEm` | `@Nullable Instant` | FR-010/FR-011; zerado ao remarcar |
| `lembrete2hEnviadoEm` | `@Nullable Instant` | idem |
| `presencas` | `Map<integranteId, Presenca>` | FR-012, FR-015 |

O `lembreteEnviadoEm` da spec-001 continua sendo o lembrete **da votação** (1h antes do prazo).

### Transições de `decisaoFinal`

```text
PENDENTE ──(votação encerra com ≥50% de SIM)────────────► CONFIRMADO   FR-004
PENDENTE ──(líder: "vai ter")───────────────────────────► CONFIRMADO   FR-002
PENDENTE ──(líder: "não vai ter" / cancelar)────────────► CANCELADO    FR-003, FR-019
CONFIRMADO ──(líder cancela)────────────────────────────► CANCELADO    FR-019
CONFIRMADO ──(líder: "acabou" ou inicioEm + 3h)─────────► REALIZADO    FR-017, FR-018, FR-021
qualquer, exceto CANCELADO/REALIZADO ──(remarcar)───────► PENDENTE     spec-001 FR-014
```

- `CANCELADO` e `REALIZADO` são finais: decidir, cancelar, `cheguei` e `acabou` sobre eles não
  mudam nada (edge case da spec).
- Votação abaixo de 50% fica `PENDENTE` até a líder decidir.

### Regras novas no aggregate

- `confirmarSeAtingiuQuorum(relatorio)`: no encerramento da votação.
- `decidir(vaiTer, agora)`, `cancelar(agora)`.
- `registrarChegada(integranteId, agora)`: só `CONFIRMADO`, só quem votou SIM, só na janela
  `[inicioEm − 30 min, encerramento)`; segunda chegada mantém a primeira (FR-015).
- `encerrar(agora)` e `encerrarSeVenceu(agora)` (`inicioEm + 3h`).
- `lembretesDevidos(agora)`: devolve quais lembretes (24h, 2h) estão na hora e os marca.
- `faltas()`: votou SIM, `REALIZADO`, sem `Presenca` (calculado, não gravado; research D10).

## Voto — campos novos

| Campo | Tipo | Regra |
|---|---|---|
| `motivo` | `@Nullable String` | só para `NAO`; nulo = "não informou" no relatório (FR-007–FR-009) |
| `aguardandoMotivo` | `boolean` | `true` depois que o bot pediu o motivo e ainda não veio (research D9) |

## Presenca (value object, novo)

| Campo | Tipo |
|---|---|
| `integranteId` | `String` (telefone normalizado) |
| `chegouEm` | `Instant` |

## RelatorioVotacao — mudança

Passa a carregar, para cada "não", o nome/telefone e o motivo (ou "não informou") (FR-008).

## Persistência — `V5__ciclo_do_ensaio.sql`

| Tabela | Mudança |
|---|---|
| `ensaio` | + `inicio_em TIMESTAMPTZ NULL`, `encerrado_em TIMESTAMPTZ NULL`, `lembrete_24h_enviado_em TIMESTAMPTZ NULL`, `lembrete_2h_enviado_em TIMESTAMPTZ NULL`; preenche `inicio_em` dos existentes quando `data_hora` casa com `dd/MM/yyyy HH:mm` |
| `voto` | + `motivo TEXT NULL`, `aguardando_motivo BOOLEAN NOT NULL DEFAULT FALSE` |
| `presenca` (nova) | `ensaio_id` (FK → `ensaio`, `ON DELETE CASCADE`), `integrante_id VARCHAR(32)`, `chegou_em TIMESTAMPTZ NOT NULL`, PK `(ensaio_id, integrante_id)` |

`decisao_final` já é `VARCHAR(32)`: `REALIZADO` não precisa de mudança de tipo.
