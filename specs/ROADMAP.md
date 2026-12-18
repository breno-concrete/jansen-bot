# Roadmap de specs — Bot da banda

Visão básica de cada spec: o que faz, quais histórias de usuário responde e quais regras tem.
Não é a spec em si: cada uma vira `specs/<nnn>-<nome>/spec.md` pelo `/speckit-specify`.

- **Regra:** o que já foi decidido pelo Breno.
- **[PENDENTE]:** decisão que falta. Não se implementa sem resposta (ver AGENTS.md).
- Atores: **líder** (o admin do `.env`), **integrante** (membro da banda), **bot**.

Última revisão: 2026-12-17.

---

## Visão geral

| Fase | Spec | Resumo | Depende de |
|---|---|---|---|
| ✅ | 001 Votação de ensaio | Marcar ensaio, votar sim/não, quórum, remarcar | — |
| A | 002 Ciclo do ensaio | Decisão da líder, motivo do "não", lembrete, `cheguei`/`acabou`, conclusão | 001 |
| A | 003 Eventos | Cultos, shows e convites; ensaio ligado a evento | 002 |
| B | 004 Indisponibilidade | "Vou viajar de 10 a 20/01" | 002 |
| B | 005 Escala e buraco na escala | Quem toca o quê; alerta quando falta um instrumento | 002, 003 |
| B | 006 Avisos | Recados da líder com confirmação de leitura | — |
| B | 007 Repertório | Cancionário e seleção de músicas por culto/evento | 003 |
| C | 008 Pontuação | Pontos por presença, pontualidade e resposta | 002, 003, 004 |
| C | 009 Relatório semanal e alertas | Resumo da semana e aviso de integrante pouco ativo | 008 |
| C | 010 Funcionário do mês | Ranking mensal com aprovação da líder | 008 |
| D | 011 Enquete de datas | Escolher a melhor data antes de marcar | 001 |
| D | 012 Consultas e perguntas | "Meus pontos", "minha agenda", perguntas sobre a banda | 008, 007 |
| D | 013 Painel de controle | Tela web com ensaios, presenças e motivos | 002, 008 |

**Pré-requisito da fase C:** bot no ar 24h (deploy Hetzner). Relatório e funcionário do mês
dependem de agendamento; com o PC desligado eles não saem.

**Regra transversal:** todo dado que o painel (013) vai mostrar precisa ser **guardado** desde
as specs anteriores (motivo do "não", horário de chegada, faltas, pontos). O painel só lê.

---

## 001 — Votação de ensaio ✅

Concluída e em uso. Ver `specs/001-votacao-ensaio/spec.md`.
Deixou pendências para as próximas: P-029, P-035, P-036, P-037 (ver `pendencias.md`).

---

## 002 — Ciclo do ensaio

**Objetivo:** levar o ensaio da votação até o fim, registrando quem foi, a que horas chegou e
saiu. É a fonte dos dados de presença e pontualidade.

**Não refaz a marcação** (essa é a 001). Reescreve a parte "dia do evento" do rascunho
`specsPAST/spec-marcacao-ensaio.md` e reaproveita as decisões dele.
Spec em andamento: `specs/002-ciclo-ensaio/spec.md`.

**Histórias de usuário**
- Como **líder**, quero responder à pergunta de baixo quórum ("vai ter ensaio?") e que a banda
  seja avisada da decisão. *(fecha a P-035)*
- Como **integrante**, quando respondo "não", quero dizer o motivo, para a líder saber.
- Como **líder**, quero ver o motivo de quem desmarcou.
- Como **integrante**, quero receber um lembrete antes do ensaio confirmado.
- Como **integrante**, ao chegar, mando `cheguei` e o bot registra o horário.
- Como **líder**, ao terminar, mando `acabou` e o ensaio é encerrado para todos.
- Como **líder**, quero cancelar um ensaio e a banda ser avisada.
- Como **banda**, quero saber quantos ensaios já fizemos. *(fecha a P-037)*

**Regras**
- O "não" vale na hora; o bot pede o motivo uma vez (sem resposta: "não informou").
- Só a líder manda `acabou`; não há registro de saída por integrante.
- Disse "sim" e não mandou `cheguei` até o encerramento = falta.
- Com 50% ou mais de "sim", o ensaio confirma sozinho; abaixo disso, a líder decide.
- Lembretes 24h e 2h antes, para quem votou "sim".
- `cheguei` vale de 30 min antes até o encerramento, e só para quem votou "sim"; fora disso o bot
  responde e não registra.
- Encerra sozinho 3h depois do horário, se a líder não mandar `acabou`.
- A líder fica fora da presença, das faltas e da pontuação.
- Não pode haver dois ensaios do mesmo tipo com votação aberta ao mesmo tempo (resolve a P-029).
- O horário de chegada alimenta a pontualidade (spec 008).
- Só a líder cancela ou conclui.
- Cancelar avisa a banda e não reabre votação.
- Ensaio concluído entra no contador de ensaios realizados.
- Substitui o `RehearsalService` legado (T056 da spec-001).

**[PENDENTE]:** nenhuma. Spec fechada no `/speckit-clarify` de 2026-12-17.

---

## 003 — Eventos

**Objetivo:** cadastrar cultos, shows e convites externos, convocar a banda, e manter todos
atualizados. Permite marcar ensaio **para** um evento.

**Histórias de usuário**
- Como **líder**, quero cadastrar um evento (culto, show, convite) com data, hora e local.
- Como **integrante**, quero ser convocado e responder se vou.
- Como **líder**, quero marcar um ensaio ligado a um evento ("ensaio para o casamento do dia 20").
- Como **líder**, quero remarcar ou cancelar o evento e todos serem avisados.
- Como **integrante**, quero lembrete antes do evento.
- Como **líder**, quero um checklist do evento (passagem de som, equipamento, transporte,
  contato de quem contratou).
- Como **integrante**, no dia, mando `cheguei` e o bot registra (igual ao ensaio).

**Regras**
- Tipos de evento: **culto** e **evento** (show, convite externo). Os pesos de pontos ficam na 008.
- Evento tem local (diferente do ensaio, que tem local fixo).
- O ensaio ligado a um evento usa o fluxo da 001/002 e mostra a qual evento se refere.
- Remarcar evento reabre a confirmação; cancelar só avisa.
- `cheguei` em evento usa a mesma regra da 002.

**[PENDENTE]**
- Culto semanal: o bot cria sozinho toda semana (dia e hora fixos) ou a líder cadastra cada um?
- Culto pede confirmação de presença como o ensaio, ou todos estão escalados por padrão?
- Lembretes de evento: 3 dias e 1 dia antes (como no legado)?
- Checklist: itens fixos ou a líder escreve por evento?

---

## 004 — Indisponibilidade

**Objetivo:** o integrante avisa antes que vai estar fora, e o bot respeita isso.

**Histórias de usuário**
- Como **integrante**, quero dizer "vou viajar de 10 a 20/01".
- Como **líder**, quero ver quem está indisponível na semana.

**Regras**
- No período informado, o integrante não é convocado para ensaio nem evento.
- Indisponibilidade avisada antes não conta contra a pessoa na pontuação.
- A líder é avisada quando alguém registra indisponibilidade.

**[PENDENTE]**
- Precisa avisar com antecedência mínima para não perder ponto?
- Existe limite de dias indisponíveis por mês?
- A líder precisa aprovar?

---

## 005 — Escala e buraco na escala

**Objetivo:** saber quem toca o quê e avisar a líder quando faltar alguém essencial.

**Histórias de usuário**
- Como **líder**, quero que o bot saiba o instrumento de cada integrante.
- Como **líder**, quando o único baixista diz "não", quero ser avisada na hora que falta baixo.

**Regras**
- Cada integrante tem um ou mais instrumentos/funções (já existe vocal, instrumental e projeção
  na 001).
- Quando um "não" ou uma indisponibilidade deixa uma função sem ninguém, o bot avisa a líder.

**[PENDENTE]**
- Quais funções são essenciais (bateria, baixo, voz principal…)?
- Vale para ensaio, culto e evento, ou só culto/evento?

---

## 006 — Avisos

**Objetivo:** a líder manda um recado para a banda pelo bot.

**Histórias de usuário**
- Como **líder**, quero mandar um aviso para todos ou para um grupo (vocal, instrumental).
- Como **líder**, quero marcar um aviso como importante e ver quem leu (respondeu "ok").
- Como **integrante**, quero receber o aviso no privado.

**Regras**
- Só a líder envia avisos.
- 20 s entre cada mensagem individual (regra da Evolution API, AGENTS.md).
- Aviso importante: o bot registra quem respondeu "ok" e manda à líder a lista de quem não leu.

**[PENDENTE]**
- Aviso importante lembra quem não leu? Depois de quanto tempo?
- Pode agendar aviso para depois?

---

## 007 — Repertório (cancionário)

**Objetivo:** ligar o bot às planilhas de músicas da banda, para mandar o repertório de cada
culto/evento e responder dúvidas sobre músicas.

**O que já existe no Drive** (encontrado em 2026-12-17)
- **Cancionário** ("Cancionário - … Ministério de Louvor - atualizado"): músicas agrupadas por
  categoria (ex.: "Louvor e celebração (agitadas)"), com colunas Música, Artista/Autor, Tom,
  Observações.
- **Seleção mensal** ("DEZEMBRO - SELEÇÃO DE MÚSICAS", uma por mês): Data, Momento/Ministro
  (Prelúdio, Pré-pregação, Ceia), #, Música, Tom, Link (Google Drive), Baixo.

**Histórias de usuário**
- Como **integrante**, quero receber, antes do ensaio, as músicas do próximo culto com tom e link.
- Como **integrante**, quero perguntar "qual o tom de Teu Amor Não Falha?".
- Como **integrante**, quero sugerir uma música e a líder aprovar ou rejeitar.
- Como **líder**, quero saber quais músicas tocamos pouco ou nunca.

**Regras**
- As planilhas continuam sendo a fonte da verdade; o bot **lê**, não edita.
- O ID das planilhas vai no `.env`/configuração, nunca no código.
- Tratar erro de quota do Google Sheets (AGENTS.md).

**[PENDENTE]**
- O bot manda a seleção da semana sozinho? Quando (junto com o lembrete do ensaio)?
- A seleção mensal sempre segue o mesmo formato de colunas? Muda de planilha todo mês — como o bot
  acha a do mês (pelo título, ou a líder informa)?
- Sugestão de música entra na planilha ou fica só no bot?

---

## 008 — Pontuação

**Objetivo:** transformar presença, pontualidade e compromisso em pontos. É a base da 009 e 010.

**Histórias de usuário**
- Como **líder**, quero que cada participação gere pontos automaticamente.
- Como **integrante**, quero saber quantos pontos tenho no mês.

**Regras** (do rascunho antigo, a confirmar)
- Ensaio no horário: 2 pontos.
- Ensaio com atraso maior que 20 min: 1 ponto.
- Culto: 3 pontos.
- Evento: 4 pontos.
- Atraso reduz ponto só no ensaio.
- Pontualidade vem do horário do `cheguei` (002) comparado com o horário marcado.
- Indisponibilidade avisada (004) não tira ponto.
- Cada ponto fica registrado por evento (data, tipo, chegada, pontos) e é somado no mês.

**[PENDENTE]**
- Os pesos acima continuam?
- Responder a votação no prazo vale ponto? Não responder tira ponto?
- Disse "sim" e faltou: tira ponto? (Sugestão: sim, é pior que dizer "não" logo.)
- Atraso em culto/evento continua sem penalidade?

---

## 009 — Relatório semanal e alertas de atividade

**Objetivo:** a líder recebe toda semana um resumo da banda e é chamada quando alguém está
pouco ativo.

**Histórias de usuário**
- Como **líder**, quero receber toda semana: ensaios e eventos, quem foi, quem faltou, quem
  desmarcou e o motivo, atrasos e pontos.
- Como **líder**, quero ser avisada quando um integrante está com poucos pontos ou pouco ativo,
  para conversar com ele.

**Regras**
- Relatório vai só para a líder, no privado.
- Alerta de baixa atividade vai só para a líder, nunca para a banda.
- Substitui o `AbsenceCheckScheduler` legado (faltas seguidas).

**[PENDENTE]**
- Dia e hora do relatório semanal.
- O que é "pouco ativo": X faltas seguidas? Pontos abaixo de Y no mês? Não respondeu Z votações?
- O alerta se repete toda semana enquanto a situação continuar?

---

## 010 — Funcionário do mês

**Objetivo:** eleger o integrante mais ativo do mês, com aprovação da líder antes de anunciar.

**Histórias de usuário**
- Como **líder**, no fim do mês quero receber o ranking e o candidato, e decidir se ele merece.
- Como **banda**, quero ver o anúncio do funcionário do mês.

**Regras**
- No dia 1, o bot calcula o ranking do mês anterior pela pontuação (008).
- Desempate (rascunho antigo): 1) mais pontos; 2) menos atrasos; 3) mais prêmios no histórico.
- O bot manda o candidato e o ranking à líder e **pergunta se aprova**.
- Só depois do "sim" da líder o resultado é anunciado à banda.
- Um ganhador por mês. Sem ranking parcial durante o mês.
- Substitui a votação entre membros do legado (`MemberOfMonthService`).

**[PENDENTE]**
- Se a líder recusar o 1º lugar: passa para o 2º, ou ninguém ganha no mês?
- A líder precisa dizer o motivo da recusa?
- Anúncio vai no grupo ou no privado de cada um?

---

## 011 — Enquete de datas

**Objetivo:** antes de marcar, descobrir a data em que mais gente pode.

**Histórias de usuário**
- Como **líder**, quero mandar 2 ou 3 opções de data e o bot me dizer qual tem mais gente.
- Como **líder**, quero transformar a opção vencedora em ensaio com um "ok".

**Regras**
- Integrante responde com o número das opções que pode.
- Ao virar ensaio, segue o fluxo da 001.

**[PENDENTE]**
- Prazo da enquete.
- Quem já disse que pode na enquete fica pré-confirmado no ensaio?

---

## 012 — Consultas e perguntas sobre a banda

**Objetivo:** o integrante pergunta e o bot responde. É acessório.

**Histórias de usuário**
- Como **integrante**, quero perguntar "meus pontos", "minha agenda", "próximo ensaio".
- Como **integrante**, quero fazer perguntas livres sobre a banda (repertório, regras, datas).

**Regras**
- Consultas pessoais mostram só os dados de quem perguntou.
- A IA responde só com dados do bot e das planilhas; se não souber, diz que não sabe.

**[PENDENTE]**
- Integrante pode ver o ranking de todos, ou só os próprios pontos?

---

## 013 — Painel de controle (futuro)

**Objetivo:** tela web para a líder acompanhar a banda.

**Histórias de usuário**
- Como **líder**, quero ver quem está no ensaio desta semana.
- Como **líder**, quero ver quem desmarcou e clicar para ver o motivo.
- Como **líder**, quero ver pontos, presenças e atrasos de cada integrante.

**Regras**
- Só a líder acessa (com login).
- O painel só lê; quem grava continua sendo o bot.

**[PENDENTE]**
- Onde roda (mesmo servidor da Hetzner?) e como é o login.
- Tecnologia da tela (fora do escopo até as fases A–C ficarem prontas).
