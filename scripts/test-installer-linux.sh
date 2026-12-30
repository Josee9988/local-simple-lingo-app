#!/usr/bin/env bash
# Builds the .deb, unpacks it into a temporary folder (no root needed, nothing is installed on this computer) and uses the
# program in there like a person would: scripts/test-installer.sh. SKIP_BUILD=1 reuses target/simplelingo-*.jar.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."
TYPE=deb ./scripts/package.sh
mkdir -p target
unpacked="$(mktemp -d "$PWD/target/unpacked.XXXXXX")"
trap 'rm -rf "$unpacked"' EXIT   # about 200 MB
dpkg-deb -x target/installer/simplelingo_*.deb "$unpacked"
./scripts/test-installer.sh "$unpacked/opt/simplelingo/bin/SimpleLingo"
