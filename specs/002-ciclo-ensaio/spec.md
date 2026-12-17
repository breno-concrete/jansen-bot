# Feature Specification: Ciclo do Ensaio (decisão, motivo, lembrete, chegada, encerramento e conclusão)

**Feature Branch**: `[002-ciclo-ensaio]`

**Created**: 2026-12-17

**Status**: Draft

**Input**: User description: "Ciclo do ensaio (spec 002). Continua a spec-001 (votação de ensaio, já pronta e em uso). Fonte: seção '002 — Ciclo do ensaio' de specs/ROADMAP.md e pendências P-035, P-037 e P-029 da spec-001. Histórias: (1) a líder responde à pergunta de baixo quórum e a banda é avisada da decisão; (2) o integrante que responde 'não' informa o motivo, guardado junto do voto, e a líder pode ver os motivos; (3) lembrete antes do ensaio confirmado; (4) ao chegar, o integrante manda 'cheguei' e o bot registra o horário; (5) ao terminar, manda 'acabou' e o bot registra; (6) a líder cancela um ensaio e a banda é avisada sem reabrir votação; (7) ensaio concluído entra no contador de ensaios realizados. Regras decididas: só a líder cancela/conclui/decide; 'cheguei' fora da janela responde 'não há ensaio agora' e não registra; cancelar avisa e não reabre votação; 20s entre mensagens individuais."

## Clarifications

### Session 2026-12-17

- Q: O motivo do "não" é obrigatório? → A: O voto vale na hora; o bot pede o motivo **uma vez**. Sem resposta, fica "não informou".
- Q: Quem manda "acabou"? → A: **Só a líder.** O "acabou" dela encerra o ensaio para todos. Não existe horário de saída por integrante.
- Q: Quem disse "sim" e não mandou "cheguei"? → A: Conta como **falta**.
- Q: Com 50% ou mais de "sim", o ensaio confirma sozinho ou espera a líder? → A: Confirma sozinho e avisa a banda; a líder pode cancelar depois.
- Q: Quanto tempo antes vai o lembrete? → A: Dois lembretes: 24h antes e 2h antes do ensaio.
- Q: Quem votou "não" (ou não votou) e manda "cheguei" tem a chegada registrada? → A: Não. Só quem votou "sim" registra chegada.
- Q: A líder registra chegada e entra na presença? → A: Não. A líder fica fora da presença, das faltas e da pontuação.
- Q: O que fazer com dois ensaios do mesmo tipo com votação aberta ao mesmo tempo (P-029)? → A: O bot impede: a líder não marca um segundo ensaio do mesmo tipo enquanto houver um com votação aberta, e recebe um aviso.

### Session 2026-12-17 (durante o /speckit-plan)

- Q: Até quando a próxima mensagem do integrante vira o motivo do "não"? → A: Só enquanto a votação daquele ensaio estiver aberta.
- Q: Quem recebe o anúncio de ensaio concluído com o total? → A: Só os convocados daquele ensaio (sem a líder).

## Contexto

**Esta spec não refaz a marcação.** Marcar, votar e remarcar ensaio continuam na spec-001. Esta spec reescreve, no formato atual e só para **ensaio**, a parte "dia do evento" do rascunho antigo `specsPAST/spec-marcacao-ensaio.md` (modo atento, `CHEGUEI`, `EVENTO_ENCERRADO`, cancelamento), e reaproveita as decisões que já estavam lá. Culto e show desse rascunho vão para a spec 003.

Partes do rascunho que a spec-001 já substituiu e **não** voltam aqui: confirmação com prazo até 30 min antes (hoje é 24h de votação) e "o evento só passa a existir no banco quando alguém diz sim".

A spec-001 cobre o ensaio até o relatório da votação chegar à líder. Esta spec cobre o que vem depois: a decisão final, o lembrete, o dia do ensaio (chegada e encerramento) e a conclusão. Os dados registrados aqui (motivo do "não", horário de chegada, faltas, horário de encerramento, ensaio realizado) serão usados depois pela pontuação (spec 008), pelos relatórios (spec 009) e pelo painel (spec 013). Esta spec **registra**; ela não calcula pontos.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Líder decide e a banda fica sabendo (Priority: P1)

Depois que a votação se encerra, a líder decide se o ensaio vai acontecer. Hoje, quando o quórum fica abaixo de 50%, o bot pergunta "vai ter ensaio?", mas a resposta não muda nada e a banda nunca é avisada (P-035). Com esta história, a líder responde (vai ter ou não vai ter) e todos os convocados recebem o aviso da decisão.

**Why this priority**: Sem decisão final, ninguém sabe se o ensaio vai acontecer. Lembrete, chegada e conclusão só fazem sentido para ensaio confirmado.

**Independent Test**: Encerrar uma votação com menos de 50% de "sim", responder como líder "vai ter" e conferir que o ensaio fica confirmado e cada convocado recebe o aviso; repetir respondendo "não vai ter" e conferir que o ensaio fica cancelado e todos são avisados.

**Acceptance Scenarios**:

1. **Given** uma votação encerrada com menos de 50% de "sim" e a líder recebeu a pergunta de baixo quórum, **When** a líder responde que o ensaio vai acontecer, **Then** o ensaio fica confirmado e todos os convocados recebem um aviso de que o ensaio está mantido, com data e hora.
2. **Given** a mesma situação, **When** a líder responde que o ensaio não vai acontecer, **Then** o ensaio fica cancelado e todos os convocados recebem um aviso de cancelamento.
3. **Given** uma votação que se encerra com 50% ou mais de "sim", **When** a votação se encerra, **Then** o ensaio fica confirmado sem esperar a líder, e todos os convocados recebem o aviso de ensaio confirmado.
4. **Given** um usuário que não é a líder, **When** ele tenta confirmar ou cancelar um ensaio, **Then** o bot rejeita e o ensaio não muda.

---

### User Story 2 - Integrante diz o motivo do "não" (Priority: P1)

Quando o integrante responde "não" à convocação, o bot pede o motivo. O motivo fica guardado junto do voto, e a líder consegue ver quem desmarcou e por quê.

**Why this priority**: É um dado que só existe se for coletado na hora. O painel (013) e o relatório semanal (009) dependem dele; se não for guardado agora, perde-se o histórico.

**Independent Test**: Votar "não" num ensaio aberto, mandar o motivo e conferir que o motivo fica ligado ao voto e aparece para a líder no relatório da votação.

**Acceptance Scenarios**:

1. **Given** um integrante convocado para um ensaio aberto, **When** ele responde "não", **Then** o voto é registrado e o bot pede o motivo.
2. **Given** o bot pediu o motivo, **When** o integrante manda um texto, **Then** esse texto é guardado como motivo daquele voto e o bot confirma o registro.
3. **Given** um integrante que respondeu "não, vou trabalhar" numa mensagem só, **When** o bot processa a mensagem, **Then** o voto e o motivo são registrados juntos, sem pedir o motivo de novo.
4. **Given** uma votação encerrada, **When** a líder recebe o relatório, **Then** cada "não" aparece com o motivo informado (ou indicando que não houve motivo).
5. **Given** o integrante não manda motivo, **When** o bot já pediu o motivo, **Then** o comportamento segue o FR-009.

---

### User Story 3 - Lembrete antes do ensaio confirmado (Priority: P2)

Antes de um ensaio confirmado, cada integrante que disse "sim" recebe dois lembretes com data e hora: um 24h antes e outro 2h antes.

**Why this priority**: Reduz esquecimento, mas o ensaio funciona sem ele.

**Independent Test**: Confirmar um ensaio, avançar o relógio até o momento do lembrete e conferir que cada "sim" recebe a mensagem e ninguém recebe duas vezes.

**Acceptance Scenarios**:

1. **Given** um ensaio confirmado, **When** faltam 24h para o ensaio, **Then** cada integrante que votou "sim" recebe um lembrete com data e hora do ensaio.
2. **Given** um ensaio confirmado, **When** faltam 2h para o ensaio, **Then** cada integrante que votou "sim" recebe o segundo lembrete.
3. **Given** um lembrete já enviado, **When** o bot verifica de novo, **Then** ele não envia o mesmo lembrete outra vez.
4. **Given** um ensaio confirmado a menos de 24h do horário, **When** o ensaio é confirmado, **Then** o lembrete de 24h não é enviado (já passou) e o de 2h segue normal.
5. **Given** um ensaio cancelado ou remarcado, **When** chegaria o momento do lembrete antigo, **Then** o lembrete antigo não é enviado.

---

### User Story 4 - "cheguei": registro de chegada (Priority: P1)

No dia do ensaio, o integrante manda "cheguei" ao bot quando chega. O bot registra o horário e confirma. Esse horário é a base da pontualidade.

**Why this priority**: É o dado central para a pontuação e o funcionário do mês. Sem ele, as specs 008, 009 e 010 não têm o que calcular.

**Independent Test**: Com um ensaio confirmado, mandar "cheguei" dentro da janela e conferir o horário registrado; mandar "cheguei" fora da janela e conferir a resposta "não há ensaio agora" sem registro.

**Acceptance Scenarios**:

1. **Given** um ensaio confirmado e o horário atual dentro da janela de chegada, **When** um integrante convocado manda "cheguei", **Then** o bot registra o horário de chegada dele naquele ensaio e responde confirmando, com o horário.
2. **Given** nenhum ensaio dentro da janela, **When** alguém manda "cheguei", **Then** o bot responde que não há ensaio acontecendo agora e não registra nada.
3. **Given** um integrante que já registrou chegada, **When** ele manda "cheguei" de novo, **Then** o bot mantém o primeiro horário e avisa que a chegada já estava registrada.
4. **Given** um integrante que votou "não" (ou não respondeu), **When** ele manda "cheguei" dentro da janela, **Then** o bot não registra a chegada e responde que só quem confirmou presença registra chegada.

---

### User Story 5 - "acabou": a líder encerra o ensaio (Priority: P2)

Quando o ensaio termina, a líder manda "acabou". O bot registra o horário de encerramento, fecha a janela de chegada e marca as faltas. Só a líder pode mandar "acabou".

**Why this priority**: Fecha o ensaio e consolida a presença, mas o encerramento automático de 3h (FR-018) garante que ele fecha mesmo sem o "acabou".

**Independent Test**: Com chegadas registradas, mandar "acabou" como líder e conferir o horário de encerramento, as faltas e o ensaio como realizado; mandar "acabou" como integrante e conferir que nada muda.

**Acceptance Scenarios**:

1. **Given** um ensaio em andamento, **When** a líder manda "acabou", **Then** o ensaio é encerrado naquele horário, a janela de chegada fecha e o ensaio passa a "realizado".
2. **Given** um ensaio encerrado, **When** um integrante que votou "sim" não tinha registrado chegada, **Then** ele fica com falta naquele ensaio.
3. **Given** um ensaio em andamento, **When** um integrante (que não é a líder) manda "acabou", **Then** o bot rejeita e o ensaio continua.
4. **Given** um "acabou" fora de um ensaio em andamento, **When** o bot recebe a mensagem, **Then** responde que não há ensaio acontecendo agora e não registra nada.

---

### User Story 6 - Líder cancela um ensaio (Priority: P2)

A qualquer momento antes do ensaio, a líder pode cancelá-lo. Todos os convocados são avisados. A votação não é reaberta.

**Why this priority**: Acontece na prática, mas é menos frequente que confirmar.

**Independent Test**: Cancelar um ensaio aberto e outro já confirmado; conferir que todos os convocados recebem o aviso, que votos posteriores são ignorados e que nenhum lembrete sai.

**Acceptance Scenarios**:

1. **Given** um ensaio com votação aberta ou confirmado, **When** a líder pede para cancelar, **Then** o ensaio fica cancelado e todos os convocados recebem o aviso de cancelamento com a data e a hora que tinham sido marcadas.
2. **Given** um ensaio cancelado, **When** um integrante vota "sim" ou "não", **Then** o voto não é registrado.
3. **Given** um usuário que não é a líder, **When** ele pede para cancelar, **Then** o bot rejeita e o ensaio não muda.

---

### User Story 7 - Ensaio concluído entra na contagem (Priority: P3)

Quando um ensaio termina, ele passa a "realizado" e entra no contador de ensaios da banda ("A banda já fez 47 ensaios"). Isso substitui a contagem antiga, que só olhava os ensaios da planilha (P-037).

**Why this priority**: É motivacional e serve de base para as estatísticas, mas não bloqueia nada.

**Independent Test**: Concluir um ensaio e conferir que o contador aumenta em um; perguntar "quantos ensaios" e conferir o número.

**Acceptance Scenarios**:

1. **Given** um ensaio confirmado em andamento, **When** ele é concluído, **Then** passa a "realizado" e os convocados daquele ensaio recebem a mensagem com o número total de ensaios realizados.
2. **Given** um ensaio cancelado, **When** o contador é calculado, **Then** ele não entra na conta.
3. **Given** qualquer integrante, **When** pergunta quantos ensaios a banda já fez, **Then** recebe o total de ensaios realizados (antigos da planilha + novos).

---

### Edge Cases

- A líder tenta marcar um ensaio vocal enquanto outro vocal ainda está em votação: o bot recusa e avisa (FR-027). Depois que a votação do primeiro encerra, o segundo pode ser marcado.
- Dois ensaios no mesmo dia (ex.: vocal às 18h e geral às 20h): o "cheguei" vale para o ensaio cuja janela contém o horário atual; se as janelas se sobrepõem, o bot pergunta a qual ensaio se refere.
- "cheguei" de alguém que não é integrante da banda: ignorado em silêncio (mesma regra da spec-001, FR-020).
- Ensaio remarcado depois de confirmado: volta para votação (spec-001, FR-014); lembretes e janela de chegada passam a valer para a nova data.
- A líder decide sobre um ensaio que já foi cancelado ou concluído: o bot avisa que o ensaio já está encerrado e não muda nada.
- Mensagem de "cheguei" com texto a mais ("cheguei, tô estacionando"): reconhecida como chegada.
- A líder manda "cheguei": não é registrado (ela não vota e fica fora da presença, FR-026).

## Requirements *(mandatory)*

### Functional Requirements

**Decisão da líder (US1)**

- **FR-001**: O sistema MUST permitir que a líder responda à pergunta de baixo quórum da spec-001 (FR-011) com "vai ter" ou "não vai ter".
- **FR-002**: Ao receber "vai ter", o sistema MUST marcar o ensaio como confirmado e avisar todos os convocados, com data e hora.
- **FR-003**: Ao receber "não vai ter", o sistema MUST marcar o ensaio como cancelado e avisar todos os convocados.
- **FR-004**: Com 50% ou mais de "sim", o ensaio MUST ficar confirmado automaticamente no encerramento da votação, sem esperar a líder, e os convocados MUST ser avisados da confirmação. A líder continua podendo cancelar (FR-019).
- **FR-005**: Apenas a líder MUST poder confirmar, cancelar ou concluir um ensaio; pedidos de outros usuários MUST ser rejeitados sem alterar o ensaio.

**Motivo do "não" (US2)**

- **FR-006**: Ao registrar um "não", o sistema MUST pedir o motivo ao integrante, a menos que o motivo já tenha vindo na mesma mensagem.
- **FR-007**: O motivo MUST ser guardado junto do voto daquele integrante naquele ensaio, e MUST continuar guardado depois do encerramento da votação.
- **FR-008**: O relatório da votação enviado à líder MUST mostrar o motivo de cada "não".
- **FR-009**: O voto "não" MUST valer no momento em que é recebido. O sistema MUST pedir o motivo uma única vez; a próxima mensagem do integrante (que não seja voto nem "cheguei") MUST ser guardada como motivo, só enquanto a votação daquele ensaio estiver aberta. Sem resposta nesse período, o voto fica com "não informou" e o bot não insiste.

**Lembrete (US3)**

- **FR-010**: O sistema MUST enviar dois lembretes a cada integrante que votou "sim" num ensaio confirmado: um 24 horas antes e outro 2 horas antes do horário do ensaio. Um lembrete cujo momento já passou quando o ensaio é confirmado MUST NOT ser enviado.
- **FR-011**: O sistema MUST enviar cada lembrete (24h e 2h) no máximo uma vez por ensaio e por integrante, e MUST NOT enviar lembrete de ensaio cancelado ou de data antiga de ensaio remarcado.

**Chegada (US4)**

- **FR-012**: O sistema MUST registrar o horário de chegada quando um integrante que votou "sim" manda "cheguei" dentro da janela de chegada de um ensaio confirmado. "cheguei" de quem votou "não" ou não respondeu MUST NOT ser registrado, e o bot MUST responder que só quem confirmou presença registra chegada.
- **FR-013**: A janela de chegada MUST ir de 30 minutos antes do horário marcado até o encerramento do ensaio (decisão do rascunho `spec-marcacao-ensaio.md`, "modo atento").
- **FR-014**: Fora da janela, o sistema MUST responder que não há ensaio acontecendo agora e MUST NOT registrar nada.
- **FR-015**: Se o integrante já tem chegada registrada no ensaio, o sistema MUST manter o primeiro horário e avisar que a chegada já estava registrada.
- **FR-016**: O sistema MUST guardar, para cada integrante convocado de cada ensaio realizado, se ele chegou e a que horas; quem votou "sim" e não registrou chegada até o encerramento MUST ficar com **falta** naquele ensaio.

**Fim do ensaio (US5)**

- **FR-017**: Só a líder MUST poder mandar "acabou". Ao receber, o sistema MUST encerrar o ensaio em andamento naquele horário para todos; "acabou" de qualquer outro usuário MUST ser rejeitado sem alterar o ensaio. Não existe registro de saída por integrante.
- **FR-018**: Se ninguém encerrar o ensaio, ele MUST ser encerrado automaticamente 3 horas depois do horário marcado (decisão do rascunho `spec-marcacao-ensaio.md`).

**Cancelamento (US6)**

- **FR-019**: A líder MUST poder cancelar um ensaio com votação aberta ou confirmado; o sistema MUST avisar todos os convocados e MUST NOT reabrir a votação.
- **FR-020**: Votos, "cheguei" e "acabou" referentes a um ensaio cancelado MUST NOT ser registrados.

**Conclusão e contagem (US7)**

- **FR-021**: Ao encerrar (por "acabou" ou automaticamente), o ensaio MUST passar a "realizado".
- **FR-022**: O contador de ensaios realizados MUST somar os ensaios realizados antigos (da planilha) e os novos, sem contar duas vezes o mesmo ensaio.
- **FR-023**: Ao concluir um ensaio, o sistema MUST avisar os convocados daquele ensaio (sem a líder) com o número total de ensaios realizados.

**Gerais**

- **FR-024**: Mensagens individuais enviadas em sequência MUST respeitar 20 segundos de intervalo.
- **FR-025**: Esta spec MUST substituir as funções do serviço de ensaio antigo (lembrete, conclusão e contagem) para os ensaios novos (T056 da spec-001).
- **FR-026**: A líder MUST ficar fora do registro de presença: "cheguei" dela não é registrado e ela não recebe falta.
- **FR-027**: O sistema MUST recusar a criação de um ensaio quando já existir outro ensaio **do mesmo tipo** com votação aberta, e MUST avisar a líder do motivo (com data e hora do ensaio aberto). Ensaios de tipos diferentes continuam podendo coexistir (spec-001, FR-021). Resolve a P-029 da spec-001.

### Key Entities

- **Ensaio** (da spec-001, estendido): ganha o estado da decisão final (pendente, confirmado, cancelado, realizado) e o horário de encerramento (do "acabou" da líder ou automático).
- **Voto** (da spec-001, estendido): ganha o **motivo** (texto, só para "não").
- **Presença**: um integrante num ensaio: horário de chegada e situação (chegou ou faltou).
- **Lembrete enviado**: qual ensaio, qual integrante, qual lembrete (24h ou 2h) e quando, para não repetir.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100% das decisões da líder (vai ter / não vai ter / cancelar) chegam a todos os convocados.
- **SC-002**: 100% dos "não" registrados depois desta spec têm motivo guardado ou "não informou".
- **SC-008**: Todo ensaio realizado tem, para cada integrante que votou "sim", chegada registrada ou falta.
- **SC-003**: Todo "cheguei" dentro da janela é registrado e confirmado ao integrante em menos de 1 minuto.
- **SC-004**: Nenhum "cheguei" fora da janela gera registro.
- **SC-005**: Nenhum integrante recebe o mesmo lembrete duas vezes.
- **SC-006**: Todo ensaio confirmado termina como "realizado" ou "cancelado"; nenhum fica aberto depois do prazo de encerramento automático.
- **SC-007**: O contador de ensaios bate com a soma de ensaios realizados antigos e novos.

## Pendências

Todas resolvidas em 2026-12-17 (ver Clarifications). A tabela fica como histórico.

| ID | Pendência |
|---|---|
| ~~P2-01~~ | RESOLVIDA em 2026-12-17: dois lembretes, 24h e 2h antes, só para quem votou "sim" (FR-010). |
| ~~P2-02~~ | RESOLVIDA pelo rascunho `spec-marcacao-ensaio.md`: janela começa 30 min antes (FR-013). |
| ~~P2-03~~ | RESOLVIDA pelo rascunho `spec-marcacao-ensaio.md`: encerra sozinho 3h depois do horário (FR-018). |
| ~~P2-04~~ | RESOLVIDA em 2026-12-17: o bot impede o segundo ensaio do mesmo tipo com votação aberta (FR-027). |
| ~~P2-05~~ | RESOLVIDA em 2026-12-17: não; a líder fica fora da presença, faltas e pontuação (FR-026). |
| ~~P2-06~~ | RESOLVIDA em 2026-12-17: com ≥ 50% confirma sozinho (FR-004). |
| ~~P2-07~~ | RESOLVIDA em 2026-12-17: recusa; só quem votou "sim" registra chegada (FR-012). |

## Assumptions

- Pontos, penalidades por atraso ou por sair antes ficam na spec 008; esta spec só registra horários e presença.
- "cheguei" (integrantes) e "acabou" (líder) são enviados no privado com o bot, como os votos da spec-001.
- O ensaio é sempre no mesmo local; esta spec não registra local.
- Os ensaios antigos da planilha não ganham motivo, presença nem faltas retroativas; só entram no contador.
- Existe uma única líder (o admin do `.env`), como na spec-001.
- Esta spec altera a spec-001: o FR-012 de lá ("a líder decide a confirmação") passa a valer só para o caso abaixo de 50%; com 50% ou mais o ensaio confirma sozinho (FR-004).
