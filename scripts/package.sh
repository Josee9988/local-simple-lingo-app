#!/usr/bin/env bash
# Builds the installer of this system: .deb on Linux, .msi on Windows, .dmg on macOS. Each one carries its own Java and
# its own database, so whoever installs it needs nothing else: no Java, no Docker.
#
#   scripts/package.sh                 builds the web app and the jar first
#   SKIP_BUILD=1 scripts/package.sh    uses target/simplelingo-*.jar as it is
#   VERSION=1.2.0 scripts/package.sh   version of the installer (digits and dots only)
#   TYPE=app-image scripts/package.sh  a plain folder instead of an installer (Linux: portable, no root needed)
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

# jpackage wants a plain number, and macOS refuses one that starts with 0
VERSION="${VERSION:-1.0.0}"
VERSION="${VERSION#v}"
[[ "$VERSION" =~ ^[1-9][0-9]*(\.[0-9]+){0,2}$ ]] || { echo "VERSION must look like 1.2.3 and not start with 0: $VERSION" >&2; exit 1; }
OUT="target/installer"
INPUT="target/jpackage-input"

if [[ -z "${SKIP_BUILD:-}" ]]; then
    rm -f target/simplelingo-*.jar   # one of an older version would be picked up below
    ./mvnw -B -q -DskipTests "-Drevision=${REVISION:-$VERSION}" package
fi
JAR="$(ls -t target/simplelingo-*.jar 2>/dev/null | head -1)"   # the newest
[[ -n "$JAR" ]] || { echo "No target/simplelingo-*.jar: build it first (or do not set SKIP_BUILD)" >&2; exit 1; }

rm -rf "$INPUT" "$OUT" && mkdir -p "$INPUT" "$OUT"
cp "$JAR" "$INPUT/simplelingo.jar"
PYTHON="$(command -v python3 || command -v python)"   # Windows has "python" only
"$PYTHON" scripts/make-icons.py target/icons >/dev/null

case "$(uname -s)" in
    Linux*)  DEFAULT_TYPE=deb;  ICON=target/icons/simplelingo.png; OS_OPTS=(--linux-shortcut --linux-menu-group Education --linux-app-category education --linux-deb-maintainer "SimpleLingo" --linux-package-name simplelingo --resource-dir scripts/jpackage/linux) ;;
    Darwin*) DEFAULT_TYPE=dmg;  ICON=target/icons/simplelingo.icns; OS_OPTS=(--mac-package-name SimpleLingo) ;;
    MINGW*|MSYS*|CYGWIN*) DEFAULT_TYPE=msi; ICON=target/icons/simplelingo.ico; OS_OPTS=(--win-menu --win-shortcut --win-per-user-install --win-dir-chooser --win-menu-group SimpleLingo --win-upgrade-uuid 4f1d6b8e-7a52-4c1b-9d43-5e2a7c9b0f61) ;;
    *) echo "Unsupported system: $(uname -s)" >&2; exit 1 ;;
esac

TYPE="${TYPE:-$DEFAULT_TYPE}"
[[ "$TYPE" == "app-image" ]] && OS_OPTS=()   # the shortcut and menu options only belong to installers

jpackage \
    --type "$TYPE" \
    --name SimpleLingo \
    --app-version "$VERSION" \
    --vendor SimpleLingo \
    --description "Learn vocabulary with spaced repetition, on your own computer" \
    --input "$INPUT" \
    --main-jar simplelingo.jar \
    --main-class org.springframework.boot.loader.launch.JarLauncher \
    --add-modules java.se,jdk.unsupported,jdk.crypto.ec,jdk.zipfs,jdk.management,jdk.naming.dns \
    --java-options "-XX:MaxRAMPercentage=50" \
    --icon "$ICON" \
    --dest "$OUT" \
    ${OS_OPTS[@]+"${OS_OPTS[@]}"}   # the bash 3.2 of macOS takes an empty list for an unset variable

echo
echo "Ready:"
ls -lh "$OUT"
