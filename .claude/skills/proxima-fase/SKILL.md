---
name: "proxima-fase"
description: "Claude (Opus) orquestra a próxima fase do tasks.md da spec ativa: agente Sonnet escreve os testes, Opus revisa e commita, lock, agente implementa, verify, commit, PR quando fecha uma entrega, e abre a sessão da fase seguinte. O Breno só revisa PRs. Use quando o Breno disser /proxima-fase, 'próxima fase', 'continua a spec' ou 'segue as tasks'."
argument-hint: "Opcional: fase ou IDs (ex.: 'US2' ou 'T026-T036'). Sem argumento, pega a primeira fase com task aberta."
user-invocable: true
disable-model-invocation: false
---

## User Input

```text
$ARGUMENTS
```

Você é o **orquestrador** (Opus, sessão principal). Decidido pelo Breno em 2026-12-17:
o trabalho rotineiro vai para agentes **Sonnet com esforço médio**; você decide, revisa e faz
as partes difíceis; o Breno **só revisa PRs**. Economia de tokens com qualidade:
**uma fase por sessão**, um agente por etapa, briefs curtos com caminhos de arquivo, e você não
lê arquivos inteiros quando um `git diff` ou um `grep` responde.

Antes de começar, crie a lista de passos (update_plan) com as etapas abaixo.

## 0. Onde paramos

1. `.specify/feature.json` → pasta da spec ativa (ex.: `specs/002-ciclo-ensaio`).
2. No `tasks.md` dessa pasta, a fase alvo é a do argumento ou a **primeira fase com `- [ ]`**.
   Leia só essa fase, o cabeçalho do `tasks.md` e os FRs/cenários da `spec.md` que ela cita.
   Para nomes de API, leia `data-model.md`, `contracts/` e só as classes de `src/main` que a
   fase toca.
3. `git status` e `git branch --show-current`: precisa ser a branch da feature (ex.:
   `feat/002-ciclo-ensaio`) e a árvore sem mudanças em `src/`. Se houver mudança solta, pare e
   conte ao Breno.
4. Se `.claude/.lock-tests` existe, os testes da fase já estão commitados: pule para a etapa 3.
5. `docker info`. Se o Docker estiver parado, abra o Docker Desktop
   (`cmd.exe //c start "" "C:\Program Files\Docker\Docker\Docker Desktop.exe"`) e espere com
   um `until docker info ...; do sleep 5; done` em segundo plano. Sem Docker os testes de
   Testcontainers são pulados e a fase não vale.
6. Regra de negócio que não está na spec: **pare**, marque `[PENDENTE]` na spec e pergunte ao
   Breno (AGENTS.md). Decisão técnica você toma e registra no `research.md`.

## 1. Testes (agente Sonnet)

Antes de chamar o agente, **decida a API** (nomes de classe, método, exceção, texto das
mensagens) olhando o código atual: o agente escreve contra ela e a implementação segue igual.

Chame `Agent` com `model: "sonnet"`, `effort: "medium"`, `subagent_type: "general-purpose"`.
O brief leva: caminho do projeto, branch, IDs das tasks de teste, a API decidida, os cenários
da spec a cobrir, e estas regras:

- só `src/test`; não tocar `src/main`, `.claude/`, migrations nem `pom.xml`;
- não apagar nem alterar métodos de teste existentes; só adicionar;
- não criar `.claude/.lock-tests` e não commitar;
- seguir o estilo do arquivo vizinho (nomes em português, `@DisplayName` com o ID da task/FR);
- textos de mensagem sem emoji;
- terminar com `./mvnw -q spotless:apply`;
- relatório curto: arquivos, métodos novos, suposições de API.

Enquanto houver teste vermelho sem commit, o hook `verify-on-stop.sh` não deixa encerrar o
turno. Não encerre no meio da fase: espere a notificação do agente.

## 2. Gate (você)

1. `git diff -w --stat -- src/test` (o `-w` separa a reformatação do Spotless da mudança real)
   e leia os métodos novos.
2. Confira contra a spec: cada cenário de aceite da fase tem teste? Algum teste exige
   comportamento que a spec não pede? Algum teste antigo mudou de sentido?
3. Ajuste pequeno: faça você mesmo. Ajuste grande: `SendMessage` para o agente.
4. Commit `test(<nnn>): <fase> (<IDs>, vermelhos de propósito)` com o rodapé de atribuição.
5. `touch .claude/.lock-tests` (é ignorado pelo git).

## 3. Implementação

- **Você faz**: migration com backfill de dados, máquina de estados do aggregate, ordem dos
  atalhos no `WebhookService`, remoção de código legado, e o que o agente errar duas vezes.
- **Agente Sonnet médio faz** o resto, com brief: tasks de implementação, API, arquivos, e as
  regras: `src/test` travado (teste parece errado → reportar, não contornar); pacote `rehearsal`
  com `@Nullable` (JSpecify) em tudo que é nulo por design; domínio sem Spring/JPA e aplicação
  sem adapters (ArchUnit); não editar migrations existentes, `.claude/`, `pom.xml`; nunca
  enfraquecer gate (`@SuppressWarnings("NullAway")`, `@Disabled`, excludes); terminar com
  `./mvnw -q spotless:apply`, `./mvnw -B test` e `./mvnw -B verify` verdes (timeout 600000 ms).
- Crash do Error Prone `StringConcatToTextBlock`: é bug do plugin; reescreva a concatenação de
  várias linhas, não desligue a checagem.

## 4. Revisão e checkpoint (você)

1. `git diff --stat` e leitura das partes críticas de `src/main` contra o contrato e a spec.
2. `rm .claude/.lock-tests`, `./mvnw -q spotless:apply`, `./mvnw -B verify` verde.
3. Marque as tasks da fase com `[x]` no `tasks.md` (uma linha de nota quando útil).
4. Commit `feat(<nnn>): <fase> (<IDs>)` com o rodapé de atribuição.

## 5. PR (quando a fase fecha uma entrega)

As entregas estão em "Entrega incremental" no `tasks.md`. Se a fase fechou uma:

1. `git push -u origin <branch>` (o Breno aprova o prompt de permissão).
2. `gh pr create --base develop` com: o que entrou (FRs e tasks), **textos de mensagem novos**
   para o Breno aprovar, resultado do `verify`, o que não foi validado (ex.: WhatsApp real), e o
   rodapé do PR.
3. Siga as instruções do app para PRs (bind e status do CI).

Se a fase não fecha entrega, não abra PR: siga para a próxima.

## 6. Próxima fase

Termine com `wrap_up`. Se ainda há fase aberta, proponha a próxima numa **sessão nova**:
`start_session` com `initiation: "own_initiative"`, `context: "fresh"`, título
`spec <nnn>: <próxima fase>` e prompt `/proxima-fase`. O Breno clica para começar.
Se o Breno mudar o fluxo, atualize a memória `breno-revisa-so-prs`.
