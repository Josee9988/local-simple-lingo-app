#!/usr/bin/env bash
# Scaffolds the interface translation for a new language: scripts/new-locale.sh nl
set -euo pipefail

code="${1:-}"
if [[ ! "$code" =~ ^[a-z]{2}$ ]]; then
    echo "Uso: $0 <código ISO 639-1 de dos letras>   (p. ej. pt, fr, de)" >&2
    exit 2
fi

dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)/src/main/resources/static/i18n"
target="$dir/$code.json"
if [[ -e "$target" ]]; then
    echo "$target ya existe." >&2
    exit 1
fi

cp "$dir/en.json" "$target"
cat <<MSG
Creado $target (copia de en.json).

Siguientes pasos:
  1. Traduce los VALORES del archivo (nunca las claves) y conserva los marcadores {0}, {1}...
  2. ./mvnw test -Dtest=TranslationFilesTest
  3. make up

Guía completa: documentation/i18n.md
MSG
