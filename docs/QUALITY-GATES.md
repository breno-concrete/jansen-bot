# Quality gates do jansen-bot

Por que existem: o código é escrito quase todo por agentes de IA. Instruções (AGENTS.md, specs)
orientam o agente; os gates abaixo **verificam** e falham sozinhos. Pesquisa e motivos:
`reports/Quality gates para código com IA.md`.

## Onde cada gate roda

| Gate | Local (antes do commit) | CI (todo PR e push em main/develop) | Falha quando |
|---|---|---|---|
| Testes (JUnit + Testcontainers) | hook `Stop` do Claude Code | job *Build* | qualquer teste falha; no CI também se o teste do Postgres for pulado |
| Arquitetura (ArchUnit) | `./mvnw test` | job *Build* | controller acessa repository; domínio do `rehearsal` depende de infra |
| Cobertura (JaCoCo) | `./mvnw verify` | job *Build* | linhas < 33% ou branches < 26% no total; `rehearsal.domain`/`application` < 90% |
| Lint (PMD) | `./mvnw verify` | job *Build* | qualquer violação (`config/pmd/ruleset.xml` + padrão do plugin) |
| Duplicação (CPD) | `./mvnw verify` | job *Build* | bloco de 100+ tokens repetido |
| Bugs e segurança no bytecode (SpotBugs + FindSecBugs) | `./mvnw verify` | job *Build* | achado de prioridade média ou alta (exclusões em `config/spotbugs/exclude.xml`) |
| Mutation testing (PIT) | comando abaixo | job *Mutation testing* | menos de 90% dos mutantes mortos |
| Testes desativados/removidos | — | job *Guarda dos testes* (PR) | PR adiciona `@Disabled` ou remove mais testes do que adiciona |
| Segredos (gitleaks) | pre-commit | job *Segredos* | segredo em qualquer commit do histórico |
| Vulnerabilidades e config (Trivy) | `trivy fs ...` | job *Trivy* | CVE HIGH/CRITICAL com correção na imagem Docker (sistema + jar com todas as dependências); Dockerfile inseguro |
| Dependência nova vulnerável | — | job *Revisão de dependências* (PR) | dependência nova com CVE HIGH+ ou licença GPL/AGPL |
| SAST (CodeQL, `security-extended`) | — | workflow *CodeQL* | alerta de segurança no código |
| Qualidade do código novo (SonarQube Cloud) | — | job *Build*, se `SONAR_TOKEN` existir | quality gate do Sonar reprova |
| Proteção de arquivos | hook `PreToolUse` do Claude Code | — | agente tenta editar segredo, migration antiga, gate ou teste travado |
| Bugs na compilação (Error Prone) | `./mvnw compile` | jobs *Build* e *CodeQL* | erro padrão do Error Prone; também `EmptyCatch`, `FutureReturnValueIgnored` e `JavaTimeDefaultTimeZone` (use `DateUtils.ZONE_BR`) |
| Nulos no `rehearsal` (NullAway + JSpecify) | `./mvnw compile` | jobs *Build* e *CodeQL* | valor que pode ser nulo usado sem checagem; só código de produção do pacote `rehearsal` |
| Formatação (Spotless + palantir-java-format) | `./mvnw spotless:apply` | job *Build* | arquivo `.java` alterado em relação à `develop` fora do padrão (catraca: arquivos não tocados não são cobrados) |
| Revisão por IA (consultiva) | — | workflow *Revisão por IA*, se `CLAUDE_CODE_OAUTH_TOKEN` existir | nunca bloqueia: só comenta no PR |
| Merge sem CI verde | — | rulesets da `main` e da `develop` | PR sem os 8 checks obrigatórios verdes, push direto, force push |

Exceções aceitas ficam versionadas e com justificativa: `.trivyignore.yaml` (com data de validade),
`.gitleaksignore` e `config/spotbugs/exclude.xml`.

## Comandos locais

```bash
./mvnw verify                                                  # testes + cobertura + lint + SpotBugs
./mvnw test-compile org.pitest:pitest-maven:mutationCoverage   # mutation testing (~30 s)
trivy fs --scanners vuln,misconfig --severity HIGH,CRITICAL --ignore-unfixed --ignorefile .trivyignore.yaml .
```

Sem Docker rodando, o teste do Postgres é pulado localmente; no CI ele é obrigatório.

## Catraca de cobertura

Os pisos (`coverage.line.minimum` e `coverage.branch.minimum` no `pom.xml`) são o nível medido em
2026-12. Quando a cobertura subir, suba os pisos; nunca desça. Código novo é cobrado pelo Sonar (80%).

## Configurar o SonarQube Cloud (uma vez)

1. Entrar em https://sonarcloud.io com a conta do GitHub e importar a organização `breno-concrete`
   e o repositório `jansen-bot` (plano gratuito para repositório público).
2. Em *Administration > Analysis Method*, **desligar a Automatic Analysis** (a análise vem do CI).
3. Em *My Account > Security*, gerar um token.
4. No GitHub: *Settings > Secrets and variables > Actions > New repository secret*,
   nome `SONAR_TOKEN`, valor = o token.
5. Conferir que o *Quality Gate* do projeto é o "Sonar way" (ou o "Sonar way for AI Code").

Se a organização ou a chave do projeto no Sonar forem diferentes de `breno-concrete` e
`breno-concrete_jansen-bot`, ajuste `sonar.organization` e `sonar.projectKey` no `pom.xml`.

## Ativar a revisão por IA (uma vez)

1. No terminal: `claude setup-token` (usa a sua assinatura do Claude, sem cobrança por API).
2. GitHub → Settings → Secrets and variables → Actions → *New repository secret*:
   nome `CLAUDE_CODE_OAUTH_TOKEN`, valor = token gerado.
3. Instale o app do Claude no repositório (`/install-github-app` no Claude Code) se o workflow pedir.

A revisão **não** entra no ruleset: ela comenta, a decisão de merge continua sendo dos checks e sua.

## Ainda não adotado

- **NullAway no resto do código**: hoje só cobre `com.jansen.bot.rehearsal`. Para estender, some o pacote em
  `-XepOpt:NullAway:AnnotatedPackages` no `pom.xml` e anote com `@Nullable` o que pode ser nulo por design.
- Avisos do Error Prone que ainda não reprovam (aparecem no log do build): `StringCaseLocaleUsage`,
  `StringSplitter`, `UnusedVariable` (nos testes são os `@Mock` do `@InjectMocks`: falso positivo).