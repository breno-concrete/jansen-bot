#!/usr/bin/env bash
# Hook Stop: se houver mudança em src/ ou no pom.xml, exige testes verdes
# antes de o Claude encerrar. Saída 2 = não deixa parar e devolve o erro.

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT" || exit 0

# Sem mudança no código, nada a verificar (ex.: o Claude só respondeu uma pergunta).
if ! git status --porcelain -- src pom.xml | grep -q .; then
  exit 0
fi

LOG="$(mktemp)"
if ./mvnw -q -B test >"$LOG" 2>&1; then
  rm -f "$LOG"
  exit 0
fi

{
  echo "Testes falhando: corrija antes de encerrar. Últimas linhas do ./mvnw test:"
  grep -E "Tests run:|FAIL|ERROR|expected|but was" "$LOG" | tail -n 40
} >&2
rm -f "$LOG"
exit 2
