# CLAUDE.md

As regras do projeto ficam no AGENTS.md (compartilhado com outras ferramentas de IA).
O import abaixo faz o Claude Code carregar esse arquivo em toda sessão.

@AGENTS.md

## Notas específicas do Claude Code
- No Windows/PowerShell, use `.\mvnw.cmd` no lugar de `./mvnw` (no Git Bash, `./mvnw` funciona).
- Antes de dizer que uma tarefa terminou, rode `./mvnw test` e mostre o resultado.

## Quality gates locais (Fase 1)
Configurados em `.claude/settings.json`; só o Breno altera esses arquivos.
- `protect-files.sh` bloqueia edição de `.env`, credenciais, migrations Flyway já existentes
  (crie uma nova `V<n>__*.sql`), dos próprios gates e de `src/test` enquanto existir `.claude/.lock-tests`.
- `verify-on-stop.sh` roda `./mvnw test` ao encerrar o turno se houver mudança em `src/` ou no `pom.xml`;
  com teste falhando, corrija o código antes de encerrar.
- `ArchitectureTest` (ArchUnit) transforma as regras de arquitetura deste arquivo em testes.
- O pre-commit roda o gitleaks em todo commit. Nunca use `--no-verify`.
- No pacote `rehearsal`, todo valor que pode ser nulo por design leva `@Nullable` (`org.jspecify.annotations`);
  o NullAway reprova a compilação se um nulo for usado sem checagem. Não use `@SuppressWarnings("NullAway")`.
- Depois de editar `.java`, rode `./mvnw spotless:apply` (o Spotless reprova arquivo alterado fora do padrão).
- Antes de abrir PR rode `./mvnw verify` (cobertura, PMD, duplicação e SpotBugs e Spotless falham ali).
  O CI repete tudo e acrescenta PIT, Trivy, CodeQL e Sonar: veja `docs/QUALITY-GATES.md`.
- Nunca enfraqueça um gate para passar (baixar piso de cobertura, excluir regra, `@Disabled`,
  adicionar ignore). Se achar que uma regra está errada, pare e pergunte ao Breno.

Fluxo de feature: escreva os testes a partir dos critérios de aceite da spec, o Breno revisa,
os testes são commitados, cria-se `.claude/.lock-tests` e só então se implementa. Ao final, a trava é removida.
