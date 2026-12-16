# Gates que o agente não consegue pular

Para um projeto escrito 100% pelo Claude Code, a melhor prática que aparece em todas as fontes é tirar a qualidade do campo das *instruções* (CLAUDE.md, AGENTS.md, specs, constituição do spec-kit) e colocá-la em **controles determinísticos**: testes, hooks, regras de arquitetura, análise estática, CI obrigatório e um humano que aprova o merge. A documentação oficial da Anthropic diz isso com todas as letras: tudo que precisa acontecer *sempre* vai num hook, numa regra `deny` ou no CI, e não no CLAUDE.md, porque o modelo pode decidir que uma instrução não se aplica ([Claude Code best practices](https://code.claude.com/docs/en/best-practices)). Os estudos explicam a urgência para o jansen-bot em particular: **Java é a pior linguagem em segurança de código gerado por IA, com só 31% de aprovação** contra 64% de Python ([Veracode, out/2026](https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62)), código duplicado e "mascaramento de erro" cresceram com a adoção de IA ([GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)), e testes escritos pela IA tendem a cimentar os bugs em vez de pegá-los ([arXiv 2412.14137](https://arxiv.org/html/2412.14137v1)). O repositório hoje tem o lado "instrução" bem desenvolvido (spec-kit, AGENTS.md, skills), mas **nenhum sensor automático**: não há `.github/`, não há hooks, não há CLAUDE.md, e o comando `./mvnw` citado no AGENTS.md não existe porque o projeto não tem Maven Wrapper. A boa notícia é que o repositório é **público**, o que libera de graça CodeQL, push protection de segredos, dependency review e rulesets, recursos que num repositório privado do plano Free do GitHub estariam indisponíveis ou seriam pagos ([GitHub docs](https://docs.github.com/en/code-security/how-tos/scan-code-for-vulnerabilities/troubleshooting/troubleshooting-analysis-errors/cannot-enable-codeql-in-a-private-repository)). O roteiro abaixo vai do mais barato e mais urgente (limpar dados pessoais, ligar o AGENTS.md, um hook de parada que roda os testes) até o mais sofisticado (mutation testing, review por IA), na ordem em que cada passo dá mais retorno.

## Os números mostram onde o código de IA falha, com ressalvas

A evidência sobre qualidade de código gerado por IA é volumosa, mas boa parte vem de **empresas que vendem a ferramenta que resolve o problema**, e isso precisa ficar explícito. Mesmo assim, fontes com incentivos diferentes (fornecedores, academia, DORA do Google, METR) apontam na mesma direção, e é essa convergência que sustenta as recomendações.

Em **segurança**, a Veracode (que vende SAST, ou seja, análise estática de segurança) testa modelos desde 2025 em tarefas montadas em torno de vulnerabilidades clássicas. Na primeira edição, **45% das respostas introduziam uma vulnerabilidade e Java falhava em 72% dos casos** ([Veracode 2025](https://www.veracode.com/blog/genai-code-security-report/)). Na atualização de outubro de 2026, a média subiu para 62% de aprovação, mas **Java ficou em 31%**, de 26 a 33 pontos atrás das outras linguagens; **XSS passou em só 18% e log injection em 13%**, e os melhores modelos (incluindo o Claude Opus 5.5) empataram em 73% ([Veracode, out/2026](https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62)). Log injection importa diretamente para um bot que registra em log mensagens vindas do WhatsApp. A ressalva é forte: são tarefas de geração única, sem o agente iterar com testes e ferramentas, e o estudo conclui convenientemente que é preciso "comprar scanning". O estudo acadêmico mais antigo aponta o mesmo efeito humano: em Stanford, quem usava assistente escreveu código **menos seguro e acreditou mais que estava seguro** ([Perry et al., CCS 2023](https://arxiv.org/abs/2211.03622)).

Há riscos específicos de agentes. Modelos inventam nomes de pacote: **19,7% das referências a pacotes geradas eram alucinadas**, e muitas se repetiam de forma previsível, o que abre espaço para um atacante registrar o nome falso ("slopsquatting") ([Spracklen et al., USENIX Security 2025](https://www.usenix.org/conference/usenixsecurity25/presentation/spracklen)). A GitGuardian (que vende detecção de segredos) relata que **commits coescritos por IA vazaram segredos com o dobro da frequência** e encontrou 24.008 segredos em arquivos de configuração MCP ([GitGuardian 2026](https://www.gitguardian.com/state-of-secrets-sprawl-report-2026)). E arquivos de regras dentro do repositório viraram superfície de ataque: instruções maliciosas embutidas neles fizeram agentes executarem comandos em **até 84% das tentativas** (preprint, [arXiv 2509.22040](https://arxiv.org/html/2509.22040v2)).

Em **manutenibilidade**, a GitClear (que vende analytics de código) mede 623 milhões de alterações: em relação a 2023, **blocos duplicados subiram 81% e construções que mascaram erros (catch vazio, exceção engolida) subiram 47%**, enquanto código "movido", um indicador de refatoração, caiu para 3,8% das linhas alteradas contra 21% em 2022 ([GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)). É correlação ao longo do tempo, sem método público de atribuição à IA, então o número exato vale menos que a direção. A Sonar, analisando cerca de 4.400 tarefas em **Java** resolvidas por LLMs, concluiu que **passar no benchmark funcional não indica qualidade nem segurança**, e que análise estática é essencial ([arXiv 2508.14727](https://arxiv.org/pdf/2508.14727v1)).

Em **estabilidade**, o DORA (pesquisa do Google com milhares de times) viu em 2024 que mais adoção de IA vinha com **queda de 7,2% na estabilidade das entregas** ([Google Cloud, DORA 2024](https://cloud.google.com/blog/products/devops-sre/announcing-the-2024-dora-report)); em 2025 a vazão melhorou, mas a instabilidade continuou subindo, e o relatório descreve a IA como um **amplificador** que depende de fundações como lotes pequenos e rollback ([DORA 2025](https://services.google.com/fh/files/misc/2025_state_of_ai_assisted_software_development.pdf); [DORA AI Capabilities Model](https://dora.dev/research/2025/ai-capabilities-model)). O METR mostrou o risco da percepção: desenvolvedores experientes ficaram **19% mais lentos com IA enquanto achavam que estavam 20% mais rápidos** ([METR 2025](https://metr.org/blog/2025-07-10-early-2025-AI-experienced-os-dev-study)). Para o Breno, a lição prática é que "parece pronto" não é evidência; só um check objetivo é.

Sobre **testes**, que são o centro de qualquer gate: geradores de teste baseados em LLM tendem a manter só os testes que passam no código atual e, com isso, **transformam o bug em comportamento esperado** ([arXiv 2412.14137](https://arxiv.org/html/2412.14137v1)); em Java, oráculos gerados por LLM capturam o comportamento *real*, não o *esperado* ([arXiv 2410.21136](https://arxiv.org/html/2410.21136v1)). Uma suíte pode ter **100% de cobertura e só 4% de mutation score**, e realimentar o LLM com os mutantes sobreviventes leva o score a ~89% ([MutGen, arXiv 2506.02954](https://arxiv.org/html/2506.02954v6)). Mutation testing, explicado em detalhe na Fase 4, é a técnica que altera o código de propósito para ver se algum teste percebe.

Por fim, a evidência não diz que agente é sempre pior que humano. Num estudo com 37.623 PRs de agentes, a qualidade **variou muito por ferramenta**, e o código de agentes teve até menos "security smells" que o humano (OR 0,63); PRs do Claude Code foram os que mais esperaram pela primeira revisão humana (mediana de 12,6 h) ([Kraishan, arXiv 2609.17598](https://arxiv.org/abs/2609.17598)). Outro estudo mostra que **PR mergeado não significa PR bom** ([MSR '26, arXiv 2601.20109](https://arxiv.org/abs/2601.20109)). Nenhum estudo compara a eficácia relativa dos gates entre si; a ordem abaixo é uma inferência a partir de onde as taxas de falha são maiores.

| Risco medido | Número-chave | Gate que responde |
|---|---|---|
| Vulnerabilidades em Java | 31% de aprovação; log injection 13% | CodeQL / SAST bloqueante |
| Segredos vazados | 2x mais em commits com IA | Push protection + gitleaks + deny rules |
| Pacotes alucinados | 19,7% das referências | Dependency review + Dependabot |
| Duplicação e erro mascarado | +81% e +47% | Sonar (duplicação ≤ 3%), checklist de review |
| Testes que espelham o bug | 100% cobertura com 4% mutation score | Teste antes do código, trava de testes, PIT |
| Instabilidade | −7,2% estabilidade (DORA 2024) | CI obrigatório, PRs pequenos |

## Instruções orientam, sensores garantem

O princípio que organiza tudo vem de duas fontes que se completam. A Anthropic divide os controles em **não determinísticos** (prompt, CLAUDE.md, skills: o modelo lê e decide) e **determinísticos** (hooks, regras `deny`, testes, CI, proteção de branch: o *harness*, isto é, o programa Claude Code em volta do modelo, é obrigado a executar). Para a pergunta "quando está pronto?", a resposta determinística é testes, um hook `Stop` e CI; para "quem tem a última palavra?", é proteção de branch e uma pessoa que aprova o merge. A regra de bolso da documentação: se você reforça uma linha do CLAUDE.md e o Claude continua ignorando, essa linha pertence a um hook; e o inverso também vale, preferências não merecem hook ([Best practices](https://code.claude.com/docs/en/best-practices)).

Birgitta Böckeler, no site de Martin Fowler, chama isso de **harness engineering**: *Agente = Modelo + Harness*. O harness tem **guias** (feedforward: specs, AGENTS.md, constituição) e **sensores** (feedback: testes, ArchUnit, linters). Só feedback produz um agente que repete erros; só feedforward produz regras que nunca são verificadas. Ela também separa controles **computacionais** (testes, type checker, análise estrutural) de **inferenciais** (review por IA, LLM como juiz), e defende "keep quality left": rodar os checks rápidos o mais cedo possível (no loop do agente e no pre-commit) e deixar os caros (mutation testing) para depois da integração ([Harness engineering](https://martinfowler.com/articles/harness-engineering.html)). Uma observação dela vale como aviso: **nenhum sensor garante correção se o humano não especificou claramente o que queria**, e o spec-kit já cobre essa parte.

Aplicado ao jansen-bot, o diagnóstico é direto: o projeto é **pesado em guias e quase sem sensores**. A constituição do spec-kit exige TDD como "NON-NEGOTIABLE" e define "Phase -1 gates" no plano ([spec-kit](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)), mas quem confere essas regras é o próprio LLM. Böckeler, avaliando o spec-kit, viu agentes ignorando instruções e duplicando classes existentes ([SDD tools](https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html)). A estratégia, portanto, é transformar as regras que mais importam do AGENTS.md em checks que falham sozinhos: "lógica só no Service" vira teste ArchUnit, "testes primeiro" vira trava de edição em `src/test`, "rode os testes" vira hook `Stop`, e "nada de segredo no código" vira push protection. A Anthropic recomenda manter esse conjunto pequeno, porque cada hook às vezes dispara quando não devia, e se você chegar a quarenta, a maioria é preferência ([Best practices](https://code.claude.com/docs/en/best-practices)).

## Roteiro em cinco fases, do mais urgente ao mais sofisticado

A tabela resume a ordem. As estimativas de prazo são julgamento, não vêm das fontes; a ordem segue o raciocínio "primeiro o que é barato e protege contra dano real, depois o que mede qualidade".

| Fase | Quando | O que entra | Por que nessa ordem |
|---|---|---|---|
| 0 | Hoje | Dados pessoais fora do repo, CLAUDE.md com `@AGENTS.md`, Maven Wrapper | Dano real já exposto; o agente nem está lendo as regras |
| 1 | Semana 1 | `.claude/settings.json` com deny + hooks, fluxo teste-primeiro com trava, ArchUnit, gitleaks no pre-commit | Feedback no loop do agente, o mais à esquerda possível |
| 2 | Semana 2 | CI `verify` no GitHub Actions + ruleset em `main` + template de PR | Primeiro check neutro numa máquina limpa; merge só com CI verde |
| 3 | Semanas 2-3 | CodeQL, Dependabot, dependency review, push protection | Java é o ponto fraco de segurança; tudo grátis em repo público |
| 4 | Meses 1-2 | Spotless, JaCoCo, Error Prone, SpotBugs, SonarQube Cloud, PIT | Mede qualidade; cada ferramenta entra sozinha, com catraca |
| 5 | Depois | `claude-code-action` como revisor consultivo | Inferencial: complementa, nunca substitui os gates acima |

### Fase 0: três consertos no repositório antes de qualquer gate

**Dados pessoais no repositório público.** O `payload.json` versionado contém um número de WhatsApp de uma pessoa real, e `qrcode.png` e `qrcode_redis.png` também estão versionados. Num repositório público isso é exposição de dado pessoal (LGPD), e o GitGuardian mostra que commits com IA vazam esse tipo de material com mais frequência ([GitGuardian 2026](https://www.gitguardian.com/state-of-secrets-sprawl-report-2026)). O passo mínimo é `git rm --cached payload.json qrcode.png qrcode_redis.png`, adicionar os três ao `.gitignore` e, se o `payload.json` serve de exemplo para testes, substituí-lo por um fixture com número fictício. Remover do HEAD **não apaga o histórico**: o número continua acessível em commits antigos e em qualquer clone já feito. Apagar do histórico exige reescrevê-lo (por exemplo com `git filter-repo`) e dar force push, uma operação destrutiva que você deve decidir com calma; se o número for de outra pessoa, avisá-la é o gesto correto. O `.env` e a pasta `credentials/` já estão corretamente ignorados; vale também acrescentar `.claude/settings.local.json` ao `.gitignore` do projeto, porque hoje ele só é ignorado pela configuração global da sua máquina.

**Fazer o Claude Code ler o AGENTS.md.** A documentação diz que o Claude Code lê o AGENTS.md nativamente desde a v2.1.277, **mas só quando não existe nenhum `CLAUDE.md`, `.claude/CLAUDE.md` ou `CLAUDE.local.md` no diretório de trabalho ou acima dele**; se existir, ele lê só os CLAUDE.md. Um CLAUDE.md que apenas *diz* "leia o AGENTS.md" é pouco confiável, porque o Claude só abre o arquivo se decidir abrir ([Memory docs](https://code.claude.com/docs/en/memory)). Você usa a v2.1.349, e mesmo assim o AGENTS.md não carregou nesta sessão; a explicação mais provável (hipótese, não verificada) é o seu `C:\Users\breno\.claude\CLAUDE.md` global, que fica num diretório acima do projeto e satisfaz a condição de "existe um `.claude/CLAUDE.md` acima". A correção documentada é criar um `CLAUDE.md` curto na raiz que importe o arquivo com `@`, e depois conferir com `/context all`:

```markdown
# CLAUDE.md
@AGENTS.md

## Como verificar seu trabalho
- Check completo: `./mvnw -B verify` (precisa do Docker rodando: há teste com Testcontainers)
- Um teste só: `./mvnw test -Dtest=NomeDaClasseTest`
- Nunca diga "testes passam" sem colar o comando e a saída.
```

A Anthropic diz que a linha mais útil de um CLAUDE.md é **o comando que verifica o trabalho**, que o arquivo deve ficar abaixo de 200 linhas, e que encher de "IMPORTANTE" não resolve ([Best practices](https://code.claude.com/docs/en/best-practices); [Memory docs](https://code.claude.com/docs/en/memory)). Também vale rodar `/doctor prompt-audit`, que aponta instruções velhas ou contraditórias: o AGENTS.md ainda descreve o Google Sheets "como banco de dados", enquanto o código já usa PostgreSQL com Flyway, e cita `./mvnw clean install`.

**Gerar o Maven Wrapper.** O AGENTS.md manda rodar `./mvnw`, mas o arquivo não existe. Um agente que recebe um comando quebrado como check de pronto fica sem sensor. Rode `mvn wrapper:wrapper` uma vez, versione `mvnw`, `mvnw.cmd` e `.mvn/wrapper/` (o `.gitignore` já abre exceção para o jar do wrapper) e marque o script como executável com `git update-index --chmod=+x mvnw`, já que você está no Windows e o CI roda em Linux.

### Fase 1: gates locais que rodam dentro do loop do agente

Esta fase coloca os sensores onde eles são mais baratos: no próprio ciclo de edição do Claude Code. Tudo fica em `.claude/settings.json`, que é versionado e vale para o projeto, ao contrário do `settings.local.json`, que é pessoal ([Hooks guide](https://code.claude.com/docs/en/hooks-guide)). Um **hook** é um comando que o Claude Code executa automaticamente em certos eventos: `PreToolUse` antes de uma ferramenta (por exemplo, antes de editar um arquivo), `PostToolUse` depois dela, e `Stop` quando o agente quer encerrar o turno. O código de saída 2 bloqueia a ação, e o que o script escreve no stderr volta para o Claude como motivo. No Windows os hooks rodam pelo Git Bash, e os exemplos oficiais usam `jq` para ler o JSON de entrada; os dois precisam estar instalados, senão o hook bloqueia com erro ([Hooks guide](https://code.claude.com/docs/en/hooks-guide)).

**Configuração base.** As regras `deny` valem em qualquer modo de permissão, inclusive no auto mode e em `bypassPermissions` ([Best practices](https://code.claude.com/docs/en/best-practices)). A configuração abaixo adapta os exemplos oficiais ao projeto:

```json
{
  "permissions": {
    "deny": [
      "Read(./.env)", "Read(./.env.*)", "Read(./credentials/**)",
      "Bash(git commit --no-verify*)", "Bash(git push --force*)"
    ],
    "ask": ["Bash(git push *)"]
  },
  "hooks": {
    "PreToolUse": [{ "matcher": "Edit|Write", "hooks": [
      { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/.claude/hooks/protect-files.sh" } ] }],
    "Stop": [{ "hooks": [
      { "type": "command", "command": "\"$CLAUDE_PROJECT_DIR\"/.claude/hooks/verify-on-stop.sh" } ] }]
  }
}
```

A própria documentação lembra os limites: regras casam com chamadas de ferramenta, não com intenção. `Read(./.env)` cobre `cat .env`, mas não um script que abre o arquivo, e `Bash(git commit --no-verify*)` não pega `git commit -m x --no-verify` ([Best practices](https://code.claude.com/docs/en/best-practices)). Por isso o CI (Fase 2) repete tudo: ele é o único gate que o agente não alcança.

**Proteger arquivos que o agente não deve tocar.** O script abaixo adapta o `protect-files.sh` oficial, que lê o caminho do arquivo com `jq`, normaliza as barras do Windows e sai com 2 se o caminho for protegido ([Hooks guide](https://code.claude.com/docs/en/hooks-guide)). As três regras específicas do projeto são composições minhas, não receita oficial: migrations Flyway já existentes são imutáveis (criar uma `V5__...sql` nova continua permitido), o agente não edita os próprios gates, e os testes ficam travados durante a implementação.

```bash
#!/usr/bin/env bash
# .claude/hooks/protect-files.sh
INPUT=$(cat)
FILE_PATH=$(echo "$INPUT" | jq -er '.tool_input.file_path') || exit 2
FILE_PATH="${FILE_PATH//\\//}"

case "$FILE_PATH" in
  */.env|*/.env.*|*/credentials/*|*/.git/*|*/.claude/settings.json|*/.claude/hooks/*)
    echo "Bloqueado: $FILE_PATH é sensível ou é um gate. Peça ao Breno." >&2; exit 2 ;;
esac

# Migration já existente não se edita: crie uma nova V<n>__*.sql
if [[ "$FILE_PATH" == */src/main/resources/db/migration/* && -f "$FILE_PATH" ]]; then
  echo "Bloqueado: migration aplicada é imutável; crie uma nova versão." >&2; exit 2
fi

# Fase de implementação: testes travados enquanto existir .claude/.lock-tests
if [[ -f "$CLAUDE_PROJECT_DIR/.claude/.lock-tests" && "$FILE_PATH" == */src/test/* ]]; then
  echo "Bloqueado: testes travados durante a implementação. Ajuste o código, não o teste." >&2; exit 2
fi
exit 0
```

A documentação avisa que esse hook só cobre as ferramentas `Edit` e `Write`; o Claude ainda pode alterar arquivos via shell ([Hooks guide](https://code.claude.com/docs/en/hooks-guide)). É uma barreira contra o comportamento comum, não contra um agente determinado a burlar, e por isso a Fase 2 adiciona uma checagem no CI.

**Um hook `Stop` que exige testes verdes.** Este é o gate local de maior retorno. O exemplo oficial roda o type checker e, se ele falhar, sai com 2, o que impede o Claude de encerrar e devolve o erro para ele corrigir ([Best practices](https://code.claude.com/docs/en/best-practices)). Para o Maven, a adaptação natural é rodar os testes, mas como o hook dispara em *todo* fim de turno (inclusive quando o Claude só respondeu uma pergunta), vale rodar apenas quando houver mudança em `src/` ou no `pom.xml`:

```bash
#!/usr/bin/env bash
# .claude/hooks/verify-on-stop.sh
cd "$CLAUDE_PROJECT_DIR" || exit 0
if git status --porcelain -- src pom.xml | grep -q .; then
  ./mvnw -q test 1>&2 || exit 2
fi
exit 0
```

Dois detalhes práticos. O `PostgresRehearsalAdapterTest` usa Testcontainers, então o Docker Desktop precisa estar rodando, senão o hook bloqueia por um motivo que não é bug. E se o hook bloquear oito paradas seguidas sem nenhuma ferramenta entre elas, o Claude Code libera a próxima parada sozinho (o limite é ajustável com `CLAUDE_CODE_STOP_HOOK_BLOCK_CAP`), então ele protege contra esquecimento, não contra um loop infinito ([Best practices](https://code.claude.com/docs/en/best-practices)).

**Teste primeiro, e teste travado durante a implementação.** É aqui que o projeto mais ganha. O spec-kit já exige que os testes sejam escritos, **aprovados pelo usuário** e vistos falhando antes da implementação ([spec-kit, Artigo III](https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md)), e Anthropic usa o mesmo padrão nos próprios exemplos: escreva um teste que reproduz o bug, depois corrija ([Best practices](https://code.claude.com/docs/en/best-practices)). O problema conhecido é o agente apagar, desativar ou enfraquecer testes para ficar verde; Kent Beck relata isso em primeira mão e trata qualquer sinal desse tipo como motivo para parar o agente ([kentbeck.com](https://kentbeck.com/summaries/genie-wants-to-leap/)). Böckeler resume o risco: confiar na suíte gerada pela própria IA como sensor de comportamento ainda não é suficiente ([Harness engineering](https://martinfowler.com/articles/harness-engineering.html)). O fluxo que junta isso tudo, usando o hook acima, tem quatro passos: (1) o Claude escreve os testes a partir dos critérios de aceite da spec, não do código, porque oráculos derivados de requisitos se alinham mais ao comportamento esperado ([arXiv 2607.10277](https://arxiv.org/pdf/2607.10277)); (2) você lê esses testes e confirma que falham pelo motivo certo, que é exatamente o que suas skills `code-and-audit` e `revisa-meu-codigo` já fazem; (3) commit dos testes e criação do arquivo `.claude/.lock-tests`; (4) `/speckit-implement` com os testes travados, e ao final você remove a trava. Para revisar a entrega contra a spec, a Anthropic sugere um **subagente revisor só de leitura** (`tools: Read, Grep, Glob`), cuja restrição é imposta pelo Claude Code e não pedida no prompt, instruído a reportar só lacunas que afetam correção e a **ignorar estilo**, porque um revisor encarregado de achar problemas sempre acha algum, e corrigir tudo gera abstração e testes desnecessários ([Best practices](https://code.claude.com/docs/en/best-practices)).

**ArchUnit transforma as regras do AGENTS.md em testes.** ArchUnit é uma biblioteca que escreve regras de arquitetura como testes JUnit: se uma classe do pacote errado depender de outra, o build falha. Böckeler cita "testes ArchUnit de fronteira de módulo num pre-commit hook" como exemplo típico de sensor computacional, e observa que Java com framework opinativo é uma stack fácil de controlar ([Harness engineering](https://martinfowler.com/articles/harness-engineering.html)). O projeto tem duas arquiteturas convivendo: a camada legada (`controller`, `service`, `repository`) e o módulo hexagonal `rehearsal` (`domain`, `application`, `ports`, `adapters`). Com `com.tngtech.archunit:archunit-junit5:1.5.1` em escopo de teste ([ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)), um primeiro teste pode ser:

```java
@AnalyzeClasses(packages = "com.jansen.bot", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

  @ArchTest
  static final ArchRule controllerNaoAcessaRepository =
      noClasses().that().resideInAPackage("..controller..")
          .should().dependOnClassesThat().resideInAPackage("..repository..")
          .because("AGENTS.md: regra de negócio só no Service; Controller chama Service");

  @ArchTest
  static final ArchRule dominioDoRehearsalIsolado =
      noClasses().that().resideInAPackage("..rehearsal.domain..")
          .should().dependOnClassesThat()
          .resideInAnyPackage("..rehearsal.adapters..", "org.springframework..", "jakarta.persistence..")
          .because("o domínio não conhece framework nem adapter; quem conhece é o adapter");
}
```

A segunda regra assume que o `rehearsal` pretende ser hexagonal; ajuste ao que a spec decidiu. O `.because(...)` não é enfeite: Böckeler mostra que mensagens de sensor escritas para o LLM ler, dizendo o porquê e como corrigir, funcionam melhor. Se a regra já falhar no código existente, `FreezingArchRule.freeze(regra)` registra as violações atuais e só reprova as novas, o que permite adotar a regra sem refatorar tudo antes ([ArchUnit user guide §8.6.1](https://www.archunit.org/userguide/html/000_Index.html)). A separação DTO/entidade do AGENTS.md também pode virar regra (nenhuma classe `@Entity` em assinatura de controller), mas exige uma condição customizada; deixe para depois.

**Segredos barrados no commit.** O gitleaks, configurado pelo framework `pre-commit`, varre o commit antes de ele existir ([gitleaks README](https://github.com/gitleaks/gitleaks)):

```yaml
# .pre-commit-config.yaml   (v8.24.2 é a do README; confira a versão atual)
repos:
  - repo: https://github.com/gitleaks/gitleaks
    rev: v8.24.2
    hooks:
      - id: gitleaks
```

Como o Claude Code faz commits via `git commit` no Bash, os hooks do git também valem para ele, e a regra `deny` em `--no-verify` dificulta pular. A varredura precisa incluir os artefatos do próprio agente (CLAUDE.md, configurações MCP, memórias, transcrições), onde o GitGuardian e a Apiiro encontraram segredos vazados ([Cybernews](https://cybernews.com/security/ai-agents-leaking-secrets-on-github/)). Hooks locais são puláveis (`SKIP=gitleaks`), então a Fase 3 repete a proteção no servidor.

### Fase 2: CI mínimo no GitHub e merge só com check verde

CI (integração contínua) é rodar build e testes automaticamente numa máquina limpa a cada push ou PR. Para código de agente, ele é o **primeiro check neutro**: o agente pode dizer "testes passam" a partir do contexto local dele, e a documentação da Anthropic insiste em pedir evidência, porque "todos os testes passam" sozinho diz pouco ([Best practices](https://code.claude.com/docs/en/best-practices)). O workflow mínimo usa `actions/setup-java@v6` com cache de Maven ([setup-java](https://github.com/actions/setup-java)):

```yaml
# .github/workflows/ci.yml
name: CI
on:
  pull_request:
  push:
    branches: [main]
concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: true
permissions:
  contents: read
jobs:
  build:
    runs-on: ubuntu-latest
    timeout-minutes: 20
    steps:
      - uses: actions/checkout@v6   # o README do setup-java já mostra v7; confira a major atual
      - uses: actions/setup-java@v6
        with: { distribution: temurin, java-version: '21', cache: maven }
      - run: ./mvnw -B -ntp verify
```

O projeto já tem Testcontainers com PostgreSQL, então o `verify` roda as migrations Flyway num Postgres de verdade, o que pega erros de SQL e de migration que um banco em memória esconderia (as notas não confirmaram em fonte de 2026 que o `ubuntu-latest` tem Docker, embora seja o padrão conhecido). A documentação do Spring Boot recomenda declarar o container como `@Bean @ServiceConnection` numa `@TestConfiguration` em vez de campo estático com `@Container`, porque o contexto de teste em cache pode apontar para um container já parado quando há várias classes de teste ([Spring Boot: Testcontainers](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)). Atenção à versão: a página atual é do Boot 4.2 e usa Testcontainers 2.x, com pacotes diferentes; no Boot 3.4 valem os artefatos 1.x que o `pom.xml` já usa.

**Ruleset em `main`.** Ruleset é o conjunto de regras que o GitHub impõe numa branch. Em repositório público ele é gratuito ([About rulesets](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets)). Para quem trabalha sozinho, a receita é: exigir PR antes do merge **com 0 aprovações** (o autor de um PR não pode aprovar o próprio, e "aprovação do push mais recente" exige outra pessoa), exigir o status check `build` em modo estrito, histórico linear, bloquear force push e exclusão ([About protected branches](https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches)). Sem lista de bypass, ou com você como bypass só para PR em emergência. O efeito é que o agente sempre trabalha numa branch, o CI precisa estar verde e o merge é seu: é exatamente o que a Anthropic chama de controle determinístico de "quem tem a última palavra" ([Best practices](https://code.claude.com/docs/en/best-practices)). PRs pequenos, uma task do `tasks.md` por PR, materializam a capacidade "lotes pequenos" do DORA, cujo argumento é justamente que a IA gera blocos enormes de código difíceis de revisar e testar ([DORA AI Capabilities Model](https://dora.dev/research/2025/ai-capabilities-model)).

**Template de PR e um guarda contra testes desativados.** Um `.github/pull_request_template.md` com campos para a task (`specs/001-.../tasks.md#T0xx`), requisitos cobertos, "testes escritos antes?" e "migration nova?" força rastreabilidade com a spec; o `claude-code-action` lê o CLAUDE.md a cada execução, então vale registrar lá que o agente preenche esse template ([Claude Code GitHub Actions](https://code.claude.com/docs/en/github-actions)). Como backstop para a trava de testes da Fase 1, um job separado pode falhar se o PR adicionar `@Disabled` ou remover mais `@Test` do que adiciona. É uma sugestão minha, não uma receita oficial; mantenha-o fora dos checks obrigatórios no começo, como um X vermelho que você é obrigado a olhar:

```yaml
  test-guard:
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v6
      - run: |
          git fetch --depth=1 origin ${{ github.base_ref }}
          D=$(git diff origin/${{ github.base_ref }} -- src/test)
          if echo "$D" | grep -qE '^\+.*@Disabled'; then echo "::error::PR desativa testes"; exit 1; fi
          RM=$(echo "$D" | grep -cE '^-\s*@Test' || true); ADD=$(echo "$D" | grep -cE '^\+\s*@Test' || true)
          if [ "$RM" -gt "$ADD" ]; then echo "::error::PR remove mais testes do que adiciona"; exit 1; fi
```

### Fase 3: segurança gratuita para o ponto mais fraco do Java

Com o repositório público, quatro proteções do GitHub custam zero e atacam exatamente os riscos medidos na primeira seção ([GitHub security features](https://docs.github.com/en/code-security/getting-started/github-security-features)). **CodeQL** é o SAST do GitHub: analisa o código procurando fluxos perigosos, como dado de entrada chegando sem tratamento a uma query ou a um log. Ligue em Settings → Code security → CodeQL "Default setup". Ele responde ao dado mais preocupante para este projeto, Java com 31% de aprovação e log injection com 13% ([Veracode, out/2026](https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62)); a própria Veracode conclui que um modelo mediano com scanning supera um modelo de ponta sem ele. Depois de ver os primeiros resultados, adicione o check do CodeQL ao ruleset.

**Secret scanning com push protection** recusa o push que contém um segredo reconhecido e já vem ligado por padrão em repositórios públicos ([GitHub blog](https://github.blog/news-insights/product-news/push-protection-is-generally-available-and-free-for-all-public-repositories/)); confirme em Settings que está ativo. É a camada de servidor que o `SKIP=gitleaks` local não consegue pular. **Dependabot** abre PRs de atualização e alerta sobre dependências vulneráveis, e no projeto cobre três ecossistemas:

```yaml
# .github/dependabot.yml
version: 2
updates:
  - package-ecosystem: maven
    directory: "/"
    schedule: { interval: weekly }
  - package-ecosystem: docker
    directory: "/"
    schedule: { interval: weekly }
  - package-ecosystem: github-actions
    directory: "/"
    schedule: { interval: weekly }
```

Um efeito colateral útil: a documentação atual do Spring Boot já está na 4.2, o que sugere que a linha 3.4 está fora do suporte open source (não confirmado nas notas); o Dependabot vai tornar isso visível, mas uma migração de major é tarefa de spec própria, não um PR automático. **Dependency review** (`actions/dependency-review-action`, gratuito em repositórios públicos) compara as dependências do PR com a base e reprova se o agente introduzir uma dependência vulnerável ([Dependency review](https://docs.github.com/en/code-security/concepts/supply-chain-security/dependency-review)); configure `fail-on-severity: high` e confira a versão atual da action. É a defesa automática contra pacotes alucinados e versões velhas que o agente adiciona sem perceber ([USENIX 2025](https://www.usenix.org/conference/usenixsecurity25/presentation/spracklen)). Fora do código, os estudos de prompt injection apontam para um controle de processo: não deixar o agente com shell e rede em auto-aprovação total, porque filtros não seguram ataques adaptativos e a recomendação é privilégio mínimo e sandbox ([SoK, arXiv 2601.17548](https://arxiv.org/abs/2601.17548)). As regras `ask` e `deny` da Fase 1 são esse controle.

### Fase 4: medir qualidade, uma ferramenta por vez e com catraca

Esta fase mede se o código é bom, não só se funciona. A regra de ouro é **adotar uma ferramenta por vez**, começar com o limite logo abaixo do estado atual e subir aos poucos (a "catraca"), e nunca deixar o agente baixar um limite no `pom.xml` sem você ver.

**Spotless** formata o código automaticamente e reprova no `verify` (`spotless:check`) o que estiver fora do padrão. Para código de agente, o ganho é que os diffs ficam pequenos e legíveis, sem ruído de formatação. Com `<ratchetFrom>origin/main</ratchetFrom>`, ele só cobra os arquivos alterados na branch, evitando um diff gigante de reformatação ([Spotless Maven](https://github.com/diffplug/spotless/blob/main/plugin-maven/README.md)). É aqui que entra o hook `PostToolUse` da Anthropic, que formata depois de cada `Edit|Write` sem depender de o Claude lembrar ([Hooks guide](https://code.claude.com/docs/en/hooks-guide)); com Maven, `./mvnw -q spotless:apply` a cada edição pode ser lento, então teste antes.

**JaCoCo** mede cobertura (quais linhas os testes executam). O `check` roda no `verify` e reprova o build abaixo do mínimo ([JaCoCo check](https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html)). Use-o só como **piso contra regressão**, com valores iniciais modestos que são julgamento, não recomendação oficial:

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.x</version> <!-- use a última release estável -->
  <executions>
    <execution><id>prepare</id><goals><goal>prepare-agent</goal></goals></execution>
    <execution><id>report</id><phase>verify</phase><goals><goal>report</goal></goals></execution>
    <execution><id>check</id><goals><goal>check</goal></goals>
      <configuration><rules><rule><element>BUNDLE</element><limits>
        <limit><counter>LINE</counter><value>COVEREDRATIO</value><minimum>0.70</minimum></limit>
        <limit><counter>BRANCH</counter><value>COVEREDRATIO</value><minimum>0.60</minimum></limit>
      </limits></rule></rules></configuration>
    </execution>
  </executions>
</plugin>
```

**Error Prone** é um plugin do compilador do Google que transforma bugs comuns (valor de retorno ignorado, `equals` errado) em erro de compilação, com pouco ruído; ele exige JDK 21 ou superior e alguns argumentos de compilador mais um `.mvn/jvm.config` com `--add-exports`, todos na página oficial de instalação ([Error Prone](https://errorprone.info/docs/installation)). Um ponto que as notas não verificaram, mas que é comum: ao declarar `annotationProcessorPaths` para o Error Prone, o Lombok também precisa entrar nessa lista, ou para de funcionar. Depois de estabilizado, o **NullAway** (sobre o Error Prone) ataca a classe de bug mais típica de IA, o null mal tratado ([NullAway](https://github.com/uber/NullAway)). **SpotBugs com FindSecBugs** é uma segunda camada de bugs e segurança; Checkstyle e PMD são os mais ruidosos e ficam dispensáveis se você usar Sonar.

**SonarQube Cloud** é gratuito para projetos públicos, com análise ilimitada de branches e PRs ([Sonar subscription plans](https://docs.sonarsource.com/sonarqube-cloud/administering-sonarcloud/managing-subscription/subscription-plans)), e resolve algo que o JaCoCo não faz: um gate só sobre **código novo**. O quality gate "Sonar way for agentic AI" exige no código novo zero problema novo de confiabilidade e segurança, **cobertura ≥ 80% e duplicação ≤ 3%** ([Quality gate for agentic AI](https://docs.sonarsource.com/sonarqube-cloud/standards/ai-code-assurance/quality-gate-for-agentic-ai)). A duplicação ≤ 3% é a "armadilha para blocos duplicados" que a GitClear recomenda, e as regras de manutenibilidade pegam parte do mascaramento de erro (catch vazio, exceção engolida) ([GitClear 2026](https://www.gitclear.com/the_ai_code_quality_maintainability_gap)). Ressalvas: as notas não confirmaram se esse gate específico está no plano gratuito, o projeto precisa ser marcado como contendo código de IA, e a condição de risco de dependências exige um add-on pago e fica desativada sem ele.

**PIT (mutation testing)** é o gate mais forte contra testes que executam o código mas não verificam nada. Ele faz pequenas mutações no código (troca `>` por `>=`, remove uma chamada) e confere se algum teste falha; o percentual de mutantes "mortos" é o mutation score. É a resposta direta ao dado de 100% de cobertura com 4% de mutation score, e os mutantes sobreviventes são feedback concreto para devolver ao agente ("mate estes mutantes") ([MutGen](https://arxiv.org/html/2506.02954v6)). Böckeler o posiciona como sensor pós-integração, por ser caro ([Harness engineering](https://martinfowler.com/articles/harness-engineering.html)). Comece com execução noturna (`schedule`) ou manual (`workflow_dispatch`), limitada à lógica de negócio e sem os testes lentos de Testcontainers:

```xml
<plugin>
  <groupId>org.pitest</groupId><artifactId>pitest-maven</artifactId><version>1.17.x</version>
  <dependencies><dependency>
    <groupId>org.pitest</groupId><artifactId>pitest-junit5-plugin</artifactId><version>1.2.x</version>
  </dependency></dependencies>
  <configuration>
    <targetClasses>
      <param>com.jansen.bot.rehearsal.domain.*</param>
      <param>com.jansen.bot.rehearsal.application.*</param>
      <param>com.jansen.bot.service.*</param>
    </targetClasses>
    <excludedTestClasses><param>*PostgresRehearsalAdapterTest</param></excludedTestClasses>
    <withHistory>true</withHistory>
    <threads>4</threads>
    <mutationThreshold>60</mutationThreshold> <!-- meça antes e ajuste para logo abaixo do atual -->
  </configuration>
</plugin>
```

As versões precisam ser conferidas, e o `mutationThreshold` reprova o build abaixo do score definido ([PIT Maven quickstart](https://pitest.org/quickstart/maven/)). Para rodar só no diff do PR, o antigo `scmMutationCoverage` parece ter sido removido; o caminho atual é o `pitest-git-plugin` da Arcmutate, cuja licença é **gratuita para projetos open source**, o que inclui o jansen-bot por ser público ([PIT blog: PR setup](https://blog.pitest.org/pitest-pr-setup/)).

**Property-based testing com jqwik, com cuidado.** Testes baseados em propriedades geram centenas de entradas aleatórias para verificar uma regra geral, o que é útil para regras como contagem de votos. Mas o jqwik declara que, **a partir da versão 1.10, vem com uma "Anti-AI Usage Clause"**, resumida no guia como "o projeto não é destinado a agentes de IA de código" ([jqwik.net](https://jqwik.net/); [jqwik user guide](https://jqwik.net/docs/current/user-guide.html)). Num projeto escrito pelo Claude Code, leia a cláusula inteira antes de adotar a 1.10+; as notas não leram o texto completo.

### Fase 5: um revisor de IA que comenta, mas não aprova

O `anthropics/claude-code-action@v1` roda o plugin oficial `code-review` em cada PR e posta comentários inline. Com `CLAUDE_CODE_OAUTH_TOKEN` (gerado por `claude setup-token`), a execução usa a sua assinatura do Claude em vez de cobrança por API, e a instalação mais simples é o comando `/install-github-app` ([Claude Code GitHub Actions](https://code.claude.com/docs/en/github-actions)):

```yaml
# .github/workflows/claude-review.yml (exemplo oficial, com token OAuth)
name: Code Review
on:
  pull_request:
    types: [opened, synchronize, ready_for_review, reopened]
jobs:
  review:
    runs-on: ubuntu-latest
    permissions: { contents: read, pull-requests: read, issues: read, id-token: write }
    steps:
      - uses: actions/checkout@v6
        with: { fetch-depth: 1 }
      - uses: anthropics/claude-code-action@v1
        with:
          claude_code_oauth_token: ${{ secrets.CLAUDE_CODE_OAUTH_TOKEN }}
          plugin_marketplaces: "https://github.com/anthropics/claude-plugins-official.git"
          plugins: "code-review@claude-plugins-official"
          prompt: "/code-review:code-review --comment ${{ github.repository }}/pull/${{ github.event.pull_request.number }}"
          claude_args: '--allowedTools "mcp__github_inline_comment__create_inline_comment"'
```

Ele entra por último e **nunca como check obrigatório**. É um controle inferencial, não determinístico, e vem da mesma família de modelos que escreveu o código, então tende a compartilhar pontos cegos. Na escala de rigor da Anthropic, um revisor que não escreveu o código é o nível mais forte de *verificação*, mas a decisão de merge continua sendo da proteção de branch e de uma pessoa ([Best practices](https://code.claude.com/docs/en/best-practices)). Para reduzir a correlação, use um prompt diferente do de implementação, focado em rastreabilidade com a spec e em qualidade dos testes. E o humano revisa de verdade: estudos com milhares de PRs de agentes encontraram PRs fechados sem nenhum comentário ou discussão ([arXiv 2601.21102](https://www.arxiv.org/pdf/2601.21102)), e a Thoughtworks colocou a complacência com código gerado por IA em "Hold", citando viés de automação e fadiga de revisão ([Thoughtworks Radar](https://www.thoughtworks.com/radar/techniques/complacency-with-ai-generated-code)). Um checklist simples para você: ler o diff de testes antes do diff de produção, recusar teste apagado ou `@Disabled` sem justificativa escrita, procurar catch vazio e `catch (Exception e)` genérico, e conseguir explicar a mudança com suas próprias palavras.

## Três atalhos que parecem gates mas enfraquecem o projeto

**Cobertura como meta única.** É o gate mais fraco segundo a evidência. Um agente instruído a "chegar a 80%" escreve testes que chamam o código com asserts triviais, ou que espelham a implementação, e a cobertura sobe sem que a detecção de falhas acompanhe ([MutGen](https://arxiv.org/html/2506.02954v6); [arXiv 2407.00225](https://arxiv.org/html/2407.00225v3)). Cobertura serve como piso; quem mede se o teste presta é o mutation score, e quem garante que o teste mede o comportamento certo é ele vir da spec e ser aprovado por você antes do código.

**Deixar o agente editar testes durante a implementação.** Se o mesmo agente escreve o código e pode reescrever o teste quando ele falha, o caminho mais curto para o verde é mudar o teste. Kent Beck descreve agentes fazendo exatamente isso ([kentbeck.com](https://kentbeck.com/summaries/genie-wants-to-leap/)), e o estudo de geradores de teste mostra o mesmo mecanismo transformando bugs em comportamento esperado ([arXiv 2412.14137](https://arxiv.org/html/2412.14137v1)). Um aviso no prompt não basta; a Anthropic lembra que instruções de "nunca faça X" se perdem quando a conversa é compactada e pertencem a hooks ou regras `deny` ([Best practices](https://code.claude.com/docs/en/best-practices)). Por isso o roteiro combina trava no hook, guarda no CI e sua revisão do diff de `src/test`.

**Ligar todos os linters de uma vez.** Checkstyle, PMD, SpotBugs, Error Prone e Sonar juntos num código existente produzem centenas de alertas, a maioria de estilo, e o agente passa a "corrigir" ruído com refatorações que você não pediu, o tipo de piora bem-intencionada que Böckeler descreve ([SDD tools](https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html)). A própria Anthropic avisa que um conjunto grande de regras impostas é sinal de que a maioria é preferência ([Best practices](https://code.claude.com/docs/en/best-practices)). Entre um por vez, com `ratchetFrom`, `FreezingArchRule` ou gate só em código novo, e só promova a obrigatório o que dá sinal alto. O mesmo vale para o processo do spec-kit: para correções pequenas, um teste que falha mais a correção basta, sem o ciclo completo de spec, plan e tasks, que Böckeler chamou de marreta para quebrar noz.

## Conclusão

A pergunta "como garantir qualidade num projeto 100% escrito por IA" tem uma resposta menos óbvia do que parece: o gargalo do jansen-bot não é falta de instrução, é falta de verificação. O projeto já investiu bastante em guias (spec-kit, constituição, AGENTS.md, skills de auditoria), e o próximo real investido rende muito mais em sensores, porque cada regra que vira teste, hook ou check deixa de depender de o modelo lembrar. Isso muda o papel do Breno de forma interessante: em vez de escrever o código, ele passa a **manter o harness**. Böckeler descreve isso como prática contínua, e a regra operacional é simples: todo erro do agente que aparecer duas vezes vira um teste, uma regra ArchUnit, um hook ou uma linha no CLAUDE.md, nessa ordem de preferência ([Harness engineering](https://martinfowler.com/articles/harness-engineering.html); [Best practices](https://code.claude.com/docs/en/best-practices)).

Para quem está aprendendo, o roteiro tem um efeito colateral valioso. Os gates que mais protegem o projeto (ler e aprovar o teste antes da implementação, ler o diff de testes primeiro, decidir o merge) são justamente os que mantêm você entendendo o sistema, enquanto os que você poderia terceirizar sem perda (formatação, varredura de segredos, CodeQL, Dependabot) são automáticos. A evidência ainda tem lacunas importantes: nenhum estudo mede agentes iterando com testes e ferramentas em segurança, nem compara a eficácia dos gates entre si, e boa parte dos números vem de fornecedores. Mas a direção é consistente entre fontes com interesses opostos, e todos os passos das Fases 0 a 3 custam zero num repositório público.

## Fontes

**Documentação oficial**
- Anthropic, Claude Code best practices: https://code.claude.com/docs/en/best-practices
- Anthropic, Hooks guide: https://code.claude.com/docs/en/hooks-guide
- Anthropic, Memory (CLAUDE.md e AGENTS.md): https://code.claude.com/docs/en/memory
- Anthropic, Claude Code GitHub Actions: https://code.claude.com/docs/en/github-actions
- GitHub, About rulesets: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets
- GitHub, About protected branches: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches
- GitHub, CodeQL em repositório privado: https://docs.github.com/en/code-security/how-tos/scan-code-for-vulnerabilities/troubleshooting/troubleshooting-analysis-errors/cannot-enable-codeql-in-a-private-repository
- GitHub, Dependency review: https://docs.github.com/en/code-security/concepts/supply-chain-security/dependency-review
- GitHub, Security features: https://docs.github.com/en/code-security/getting-started/github-security-features
- GitHub, Push protection gratuito em repositórios públicos: https://github.blog/news-insights/product-news/push-protection-is-generally-available-and-free-for-all-public-repositories/
- actions/setup-java: https://github.com/actions/setup-java
- Spring Boot, Testcontainers: https://docs.spring.io/spring-boot/reference/testing/testcontainers.html
- JaCoCo check: https://www.jacoco.org/jacoco/trunk/doc/check-mojo.html
- PIT Maven quickstart: https://pitest.org/quickstart/maven/ e PR setup: https://blog.pitest.org/pitest-pr-setup/
- Error Prone: https://errorprone.info/docs/installation; NullAway: https://github.com/uber/NullAway
- ArchUnit user guide: https://www.archunit.org/userguide/html/000_Index.html
- Spotless Maven: https://github.com/diffplug/spotless/blob/main/plugin-maven/README.md
- gitleaks: https://github.com/gitleaks/gitleaks
- SonarQube Cloud, Quality gate for agentic AI: https://docs.sonarsource.com/sonarqube-cloud/standards/ai-code-assurance/quality-gate-for-agentic-ai; planos: https://docs.sonarsource.com/sonarqube-cloud/administering-sonarcloud/managing-subscription/subscription-plans
- jqwik: https://jqwik.net/ e https://jqwik.net/docs/current/user-guide.html
- GitHub spec-kit, spec-driven.md: https://raw.githubusercontent.com/github/spec-kit/main/spec-driven.md

**Estudos e análises** ([PR] revisado por pares, [PP] preprint, [V] fornecedor com conflito de interesse)
- [V] Veracode, out/2026: https://veracode.com/press-release/veracode-finds-first-meaningful-gain-in-ai-code-security-since-2025-as-average-pass-rate-hits-62; jul/2025: https://www.veracode.com/blog/genai-code-security-report/
- [V] GitClear 2026: https://www.gitclear.com/the_ai_code_quality_maintainability_gap
- [V/PP] Sonar, arXiv 2508.14727: https://arxiv.org/pdf/2508.14727v1
- [V] GitGuardian 2026: https://www.gitguardian.com/state-of-secrets-sprawl-report-2026; Cybernews/Apiiro: https://cybernews.com/security/ai-agents-leaking-secrets-on-github/
- [PR] Perry et al., CCS 2023: https://arxiv.org/abs/2211.03622
- [PR] Spracklen et al., USENIX Security 2025: https://www.usenix.org/conference/usenixsecurity25/presentation/spracklen
- [PP] AIShellJack, arXiv 2509.22040: https://arxiv.org/html/2509.22040v2; SoK prompt injection, arXiv 2601.17548: https://arxiv.org/abs/2601.17548
- DORA 2024: https://cloud.google.com/blog/products/devops-sre/announcing-the-2024-dora-report; DORA 2025: https://services.google.com/fh/files/misc/2025_state_of_ai_assisted_software_development.pdf; AI Capabilities Model: https://dora.dev/research/2025/ai-capabilities-model
- METR 2025: https://metr.org/blog/2025-07-10-early-2025-AI-experienced-os-dev-study
- [PP] Kraishan, arXiv 2609.17598: https://arxiv.org/abs/2609.17598; MSR '26, arXiv 2601.20109: https://arxiv.org/abs/2601.20109; PRs silenciosos, arXiv 2601.21102: https://www.arxiv.org/pdf/2601.21102
- [PP] Testes por LLM validam bugs, arXiv 2412.14137: https://arxiv.org/html/2412.14137v1; oráculos em Java, arXiv 2410.21136: https://arxiv.org/html/2410.21136v1; arXiv 2407.00225: https://arxiv.org/html/2407.00225v3; MutGen, arXiv 2506.02954: https://arxiv.org/html/2506.02954v6; requisitos para asserts, arXiv 2607.10277: https://arxiv.org/pdf/2607.10277
- Böckeler, Harness engineering (abr/2026): https://martinfowler.com/articles/harness-engineering.html; Understanding SDD (out/2025): https://martinfowler.com/articles/exploring-gen-ai/sdd-3-tools.html
- Thoughtworks Radar, Complacency with AI-generated code: https://www.thoughtworks.com/radar/techniques/complacency-with-ai-generated-code
- Kent Beck (resumo secundário): https://kentbeck.com/summaries/genie-wants-to-leap/
