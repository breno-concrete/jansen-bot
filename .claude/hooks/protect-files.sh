#!/usr/bin/env bash
# Hook PreToolUse (Edit|Write|MultiEdit): bloqueia edição de arquivos protegidos.
# Saída 2 = bloqueia; o texto no stderr volta para o Claude como motivo.
# Lê o JSON da entrada sem jq (não vem instalado no Windows).

INPUT=$(cat)
FILE_PATH=$(printf '%s' "$INPUT" | tr -d '\n' \
  | sed -n 's/.*"file_path"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p')
FILE_PATH="${FILE_PATH//\\\\//}"   # JSON escapa "\" como "\\": vira "/"
FILE_PATH="${FILE_PATH//\\//}"

if [[ -z "$FILE_PATH" ]]; then
  echo "protect-files: não consegui ler file_path da chamada; bloqueando por segurança." >&2
  exit 2
fi

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"

case "$FILE_PATH" in
  */.env.example) ;;  # o modelo de variáveis pode ser editado
  */.env|*/.env.*|*/credentials/*|*/google-credentials.json|*/.git/*)
    echo "Bloqueado: $FILE_PATH tem segredos ou é interno do Git. Peça ao Breno." >&2
    exit 2 ;;
  */.claude/settings.json|*/.claude/hooks/*|*/.pre-commit-config.yaml)
    echo "Bloqueado: $FILE_PATH é um quality gate. Só o Breno altera os gates." >&2
    exit 2 ;;
esac

# Migration Flyway já existente é imutável: crie uma nova V<n>__*.sql.
if [[ "$FILE_PATH" == */src/main/resources/db/migration/* && -f "$FILE_PATH" ]]; then
  echo "Bloqueado: migration já aplicada não se edita. Crie uma nova versão (V<n>__descricao.sql)." >&2
  exit 2
fi

# Fase de implementação: testes travados enquanto existir .claude/.lock-tests.
if [[ -f "$ROOT/.claude/.lock-tests" && "$FILE_PATH" == */src/test/* ]]; then
  echo "Bloqueado: testes travados durante a implementação (.claude/.lock-tests). Ajuste o código de produção, não o teste." >&2
  exit 2
fi

exit 0
