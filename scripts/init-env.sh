#!/usr/bin/env bash
# Crea .env a partir de .env.example, con un secreto aleatorio distinto en cada variable.
# Si .env ya existe no lo toca: la base de datos conserva la contraseña con la que se creó.
set -euo pipefail
cd "$(dirname "$0")/.."

[ ! -e .env ] || { echo ".env ya existe; no se modificó."; exit 0; }

umask 077
created=$(mktemp .env.XXXXXX)
trap 'rm -f "$created"' EXIT

while IFS= read -r line || [ -n "$line" ]; do
  line=${line%$'\r'}
  case $line in
    [A-Z]*=change-me*) printf '%s=%s\n' "${line%%=*}" "$(openssl rand -hex 32)" ;;
    *) printf '%s\n' "$line" ;;
  esac
done < .env.example > "$created"

mv "$created" .env
echo ".env creado con secretos aleatorios."
