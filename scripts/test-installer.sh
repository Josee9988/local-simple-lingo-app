#!/usr/bin/env bash
# Smoke test of an installed SimpleLingo (the installer's launcher, with no Docker and no database of your own):
#
#   scripts/test-installer.sh /opt/simplelingo/bin/SimpleLingo          # Linux, after installing the .deb
#   scripts/test-installer.sh /Applications/SimpleLingo.app/Contents/MacOS/SimpleLingo
#   scripts/test-installer.sh "$LOCALAPPDATA/SimpleLingo/SimpleLingo.exe"   (Git Bash on Windows)
#
# It starts the program the way a double click does, uses it, stops it, starts it again and checks the data is still there,
# starts it a second time while it runs (it must only show the page), and finally kills it the hard way and starts it
# again. Browsers are replaced by a fake that only writes down what it was asked to open. Everything happens in a temporary
# folder: nothing of the person's own data is touched. On Windows it closes every SimpleLingo.exe: use it on a test machine.
set -uo pipefail

LAUNCHER="${1:?Usage: $0 /path/to/SimpleLingo [port]}"
PORT="${2:-65533}"
BASE="http://localhost:$PORT"
SYSTEM="$(uname -s)"
WORK="$(mktemp -d)"
export SIMPLELINGO_HOME="$WORK/home"
# the program is a Windows one in Git Bash: it must be given a path it understands
[[ "$SYSTEM" == MINGW* ]] && export SIMPLELINGO_HOME="$(cygpath -m "$WORK/home")"
LOG="$WORK/app.log"
PID=""
FAILED=0

# a browser that only takes note
mkdir -p "$WORK/bin"
for name in xdg-open open gio sensible-browser x-www-browser gnome-open kde-open; do
    printf '#!/bin/sh\necho "$@" >> "%s/opened.log"\n' "$WORK" > "$WORK/bin/$name"
    chmod +x "$WORK/bin/$name"
done
export PATH="$WORK/bin:$PATH"

ok() { echo "  ok    $*"; }
bad() { echo "  FAIL  $*"; FAILED=1; }
check() { # check "what" command...
    local what="$1"; shift
    if "$@" >/dev/null 2>&1; then ok "$what"; else bad "$what"; fi
}
json() { curl -fsS -H 'Content-Type: application/json' "$@"; }

start() {
    "$LAUNCHER" "--server.port=$PORT" --simplelingo.open-browser=false >> "$LOG" 2>&1 &
    PID=$!
}

waitUp() { # waitUp seconds
    for _ in $(seq 1 "$1"); do
        curl -fsS "$BASE/actuator/health" 2>/dev/null | grep -q '"UP"' && return 0
        kill -0 "$PID" 2>/dev/null || return 1 # it ended on its own
        sleep 1
    done
    return 1
}

# the command lines of the database of this test, however each system lists its processes
databaseProcesses() {
    if [[ "$SYSTEM" == MINGW* ]]; then
        powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='postgres.exe'\" | ForEach-Object { \$_.CommandLine }" 2>/dev/null | tr '\\' '/' | grep -F "$(cygpath -m "$WORK")"
    else
        ps -axww -o command= | grep "[p]ostgres" | grep -F "$WORK"
    fi
}

waitGone() { # waitGone seconds: until the program is gone and its database with it
    for _ in $(seq 1 "$1"); do
        if ! kill -0 "$PID" 2>/dev/null && ! databaseProcesses >/dev/null; then return 0; fi
        sleep 1
    done
    return 1
}

hardKill() {
    kill -9 "$PID" 2>/dev/null
    [[ "$SYSTEM" == MINGW* ]] && taskkill //F //IM SimpleLingo.exe >/dev/null 2>&1
    return 0
}

stopSoftly() {
    kill -TERM "$PID" 2>/dev/null
    waitGone 60
}

cleanup() {
    hardKill
    [[ "$SYSTEM" == MINGW* ]] && { sleep 1; taskkill //F //IM postgres.exe >/dev/null 2>&1; }
    pkill -9 -f "$WORK" 2>/dev/null
    [[ $FAILED -ne 0 ]] && { echo; echo "--- the program's output ---"; tail -60 "$LOG"; }
    rm -rf "$WORK"
}
trap cleanup EXIT

echo "1. First start (it makes its own database)"
start
if waitUp 180; then ok "answers on $BASE within three minutes"; else bad "never became healthy"; exit 1; fi
check "serves the web app" bash -c "curl -fsS '$BASE/' | grep -q 'id=\"root\"'"
check "serves the API" bash -c "curl -fsS '$BASE/api/profile' | grep -q dailyGoal"
check "keeps its data in SIMPLELINGO_HOME" test -f "$SIMPLELINGO_HOME/data/postgres/PG_VERSION"
# the database library is meant for tests and starts without safety by default: it must be told to keep the data safe
SETTINGS="$(databaseProcesses)"
if [[ "$SETTINGS" == *fsync=on* && "$SETTINGS" == *synchronous_commit=on* ]]; then ok "its database writes safely (fsync on)"; else bad "its database does not write safely: $SETTINGS"; fi

echo "2. Using it"
check "starts studying a language" json -X POST "$BASE/api/languages" -d '{"code":"it"}'
check "adds an entry" json -X POST "$BASE/api/entries" -d '{"front":"la zanzara di prova","back":"el mosquito de prueba"}'
check "makes a backup" json -X POST "$BASE/api/backups"
check "the backup is a file in the backups folder" bash -c "ls '$SIMPLELINGO_HOME'/backups/simplelingo-*.json.gz"

echo "3. Opening it again while it runs"
: > "$WORK/opened.log"
SECOND_START=$(date +%s)
"$LAUNCHER" "--server.port=$PORT" > "$WORK/second.log" 2>&1 &
SECOND=$!
for _ in $(seq 1 40); do kill -0 "$SECOND" 2>/dev/null || break; sleep 1; done
if kill -0 "$SECOND" 2>/dev/null; then bad "the second copy stayed running"; kill -9 "$SECOND" 2>/dev/null; else ok "the second copy ended by itself ($(( $(date +%s) - SECOND_START )) s)"; fi
sleep 1
if [[ "$SYSTEM" == MINGW* ]]; then echo "  skip  (the page is opened by Windows itself: it cannot be intercepted here)"; else check "and only asked the browser to show the page" grep -q "$BASE" "$WORK/opened.log"; fi
check "the first copy is still healthy" bash -c "curl -fsS '$BASE/actuator/health' | grep -q UP"

echo "4. Closing it"
if [[ "$SYSTEM" == MINGW* ]]; then
    # Windows has no polite way to close a program without a window from a script: "Quit" in the tray icon is not tried here
    echo "  skip  (closing it from the tray icon)"
    hardKill; sleep 2
elif stopSoftly; then ok "it stops and takes its database with it"; else bad "it did not stop (or left a database behind)"; fi

echo "5. Opening it again: the data is still there"
start
if waitUp 180; then ok "starts again"; else bad "did not start again"; exit 1; fi
check "the entry is there" bash -c "curl -fsS '$BASE/api/entries' | grep -q 'zanzara di prova'"
check "the backup is still listed" bash -c "curl -fsS '$BASE/api/backups' | grep -q simplelingo-"

echo "6. After a crash (killed without warning)"
hardKill
sleep 2
start
if waitUp 180; then ok "starts after being killed"; else bad "did not start after being killed"; exit 1; fi
check "the entry survived" bash -c "curl -fsS '$BASE/api/entries' | grep -q 'zanzara di prova'"
[[ "$SYSTEM" == MINGW* ]] || stopSoftly || bad "it did not stop at the end"

echo
if [[ $FAILED -eq 0 ]]; then echo "The installer works."; else echo "The installer has problems."; fi
exit $FAILED
