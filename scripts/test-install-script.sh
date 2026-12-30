#!/usr/bin/env bash
# Tests scripts/install.sh without a network and without installing anything: `uname`, `curl`, `sudo`, `apt-get`, `hdiutil`
# and friends are replaced by fakes that write down what they were asked, so each system and each failure can be tried.
set -uo pipefail
HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SCRIPT="$HERE/install.sh"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
FAILED=0
ok() { echo "  ok    $*"; }
bad() { echo "  FAIL  $*"; FAILED=1; }

mkdir -p "$WORK/bin"
fake() { printf '#!/bin/sh\n%s\n' "$2" > "$WORK/bin/$1"; chmod +x "$WORK/bin/$1"; }
fake uname 'case "$1" in -s) echo "$FAKE_OS";; -m) echo "$FAKE_ARCH";; esac'
# a download: remembers the address, writes "fake" (or the checksums the test wants) where it was told to
fake curl 'out=""; url=""
while [ $# -gt 0 ]; do case "$1" in -o) out="$2"; shift;; -*) ;; *) url="$1";; esac; shift; done
echo "$url" >> "$FAKE_LOG"
case "$url" in
  *SHA256SUMS.txt) [ "$FAKE_SUMS" = none ] && exit 22; printf "%s\n" "$FAKE_SUMS" > "$out";;
  *) printf fake > "$out";;
esac'
fake sudo 'exec "$@"'
fake apt-get 'echo "apt-get $*" >> "$FAKE_LOG"'
# like the real one: it mounts where it is told, and with -quiet it prints nothing
fake hdiutil 'case "$1" in
  attach) where="$FAKE_MOUNT"; quiet=""; while [ $# -gt 0 ]; do case "$1" in -mountpoint) where="$2"; shift;; -quiet) quiet=1;; esac; shift; done
          mkdir -p "$where"; [ -n "$FAKE_EMPTY_DISK" ] || { mkdir -p "$where/SimpleLingo.app"; echo new > "$where/SimpleLingo.app/version"; }
          [ -n "$quiet" ] || printf "x\ty\t%s\n" "$where";;
  detach) echo "detach" >> "$FAKE_LOG";;
esac'
fake xattr 'echo "xattr $*" >> "$FAKE_LOG"'
fake mktemp 'exec /usr/bin/mktemp "$@"'
export PATH="$WORK/bin:$PATH"
export FAKE_EMPTY_DISK="" FAKE_LOG="$WORK/log" FAKE_MOUNT="$WORK/mount" SIMPLELINGO_APPLICATIONS="$WORK/Applications"
mkdir -p "$SIMPLELINGO_APPLICATIONS"
FAKE_HASH="$(printf fake | sha256sum | cut -d' ' -f1)"

run() { # run OS ARCH SUMS -> output in $WORK/out, status in $STATUS
    : > "$FAKE_LOG"
    FAKE_OS="$1" FAKE_ARCH="$2" FAKE_SUMS="$3" sh "$SCRIPT" > "$WORK/out" 2>&1
    STATUS=$?
}
asked() { grep -q "$1" "$FAKE_LOG"; }

echo "Each system gets its own installer"
for case in "Linux x86_64 SimpleLingo-linux-x64.deb" "Linux aarch64 SimpleLingo-linux-arm64.deb" "Linux arm64 SimpleLingo-linux-arm64.deb" \
            "Darwin x86_64 SimpleLingo-macos-x64.dmg" "Darwin arm64 SimpleLingo-macos-arm64.dmg"; do
    set -- $case
    run "$1" "$2" "$FAKE_HASH  $3"
    if [[ $STATUS -eq 0 ]] && asked "releases/latest/download/$3\$"; then ok "$1 $2 downloads $3"; else bad "$1 $2 should download $3 (status $STATUS)"; cat "$WORK/out"; fi
done

echo "What it does with the file"
run Linux x86_64 "$FAKE_HASH  SimpleLingo-linux-x64.deb"
asked "^apt-get install -y .*SimpleLingo-linux-x64.deb" && ok "Linux: installs the .deb with apt" || bad "Linux: apt-get was not asked to install the .deb"
grep -q "/opt/simplelingo/bin/SimpleLingo" "$WORK/out" && ok "Linux: says where the program is" || bad "Linux: does not say where the program is"
rm -rf "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app"
mkdir -p "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app"; echo old > "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app/leftover"
run Darwin arm64 "$FAKE_HASH  SimpleLingo-macos-arm64.dmg"
[[ ! -e "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app/leftover" && -e "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app/version" ]] && ok "macOS: replaces the old version, it does not mix with it" || bad "macOS: files of the old version are still there"
[[ -d "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app" ]] && ok "macOS: puts SimpleLingo.app in Applications" || bad "macOS: the app was not copied"
asked "xattr -dr com.apple.quarantine" && ok "macOS: removes the quarantine mark" || bad "macOS: quarantine mark kept"
asked "detach" && ok "macOS: ejects the disk image" || bad "macOS: the disk image stays mounted"

echo "Safety"
run Linux x86_64 "0000000000000000000000000000000000000000000000000000000000000000  SimpleLingo-linux-x64.deb"
if [[ $STATUS -ne 0 ]] && grep -qi "corrupt" "$WORK/out" && ! asked "^apt-get"; then ok "a download whose checksum does not match is refused, and nothing is installed"; else bad "a corrupt download was accepted (status $STATUS)"; fi
run Linux x86_64 none
if [[ $STATUS -ne 0 ]] && ! asked "^apt-get"; then ok "without a checksum list nothing is installed"; else bad "installed something that could not be verified"; fi
run Linux x86_64 "$FAKE_HASH  SimpleLingo-another.deb"
if [[ $STATUS -ne 0 ]] && ! asked "^apt-get"; then ok "nor when the list does not name the file"; else bad "installed a file the list does not name"; fi
FAKE_EMPTY_DISK=1 run Darwin arm64 "$FAKE_HASH  SimpleLingo-macos-arm64.dmg"
if [[ $STATUS -ne 0 ]] && asked detach && [[ -e "$SIMPLELINGO_APPLICATIONS/SimpleLingo.app/version" ]]; then ok "a disk image without the app is refused, ejected, and the installed app is kept"; else bad "a disk image without the app was handled badly"; fi
run FreeBSD amd64 "$FAKE_HASH  x"
if [[ $STATUS -ne 0 ]] && grep -q "No installer" "$WORK/out" && ! asked "releases"; then ok "an unsupported system gets a clear message and downloads nothing"; else bad "unsupported system handled badly (status $STATUS)"; fi

echo
[[ $FAILED -eq 0 ]] && echo "The install script works." || echo "The install script has problems."
exit $FAILED
