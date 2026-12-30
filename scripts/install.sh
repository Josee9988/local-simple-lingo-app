#!/usr/bin/env sh
# Installs SimpleLingo on Linux or macOS without Docker:
#   curl -fsSL https://raw.githubusercontent.com/josee9988/local-simple-lingo-app/master/scripts/install.sh | sh
# It downloads the installer of this system from the latest release (it carries its own Java and its own database) and
# checks it against the published checksums before installing anything.
set -eu

REPO="josee9988/local-simple-lingo-app"
BASE="${SIMPLELINGO_RELEASES:-https://github.com/$REPO/releases/latest/download}"
APPS="${SIMPLELINGO_APPLICATIONS:-/Applications}" # where the Mac app goes

tmp=""
mounted=""

fail() { echo "$*" >&2; exit 1; }

cleanup() {
    [ -z "$mounted" ] || hdiutil detach -quiet "$mounted" || true
    [ -z "$tmp" ] || rm -rf "$tmp"
}

sha256() {
    if command -v sha256sum >/dev/null 2>&1; then sha256sum "$1" | cut -d' ' -f1; else shasum -a 256 "$1" | cut -d' ' -f1; fi
}

main() {
    os="$(uname -s)"; arch="$(uname -m)"
    case "$os-$arch" in
        Linux-x86_64)              asset="SimpleLingo-linux-x64.deb" ;;
        Linux-aarch64|Linux-arm64) asset="SimpleLingo-linux-arm64.deb" ;;
        Darwin-x86_64)             asset="SimpleLingo-macos-x64.dmg" ;;
        Darwin-arm64)              asset="SimpleLingo-macos-arm64.dmg" ;;
        *) fail "No installer for $os $arch. Run it with Docker instead: see the README." ;;
    esac
    if [ "$os" = Linux ] && ! command -v apt-get >/dev/null 2>&1; then
        fail "The Linux installer is a .deb (Debian, Ubuntu, Mint...). On this system use Docker or the jar instead: see the README."
    fi

    trap cleanup EXIT
    trap 'exit 1' HUP INT TERM
    tmp="$(mktemp -d)"
    echo "Downloading $asset ..."
    curl -fL --progress-bar -o "$tmp/$asset" "$BASE/$asset"
    curl -fsSL -o "$tmp/SHA256SUMS.txt" "$BASE/SHA256SUMS.txt" || fail "The checksums could not be downloaded, so the installer cannot be verified. Nothing was installed."
    expected="$(grep " $asset\$" "$tmp/SHA256SUMS.txt" | cut -d' ' -f1 || true)"
    [ -n "$expected" ] || fail "There is no checksum for $asset, so it cannot be verified. Nothing was installed."
    [ "$expected" = "$(sha256 "$tmp/$asset")" ] || fail "The download is corrupt (checksum does not match). Nothing was installed."

    case "$asset" in
        *.deb)
            echo "Installing (asks for your password) ..."
            chmod 755 "$tmp" # apt reads the file as its own user
            sudo apt-get install -y "$tmp/$asset"
            echo "Done. Open SimpleLingo from your applications menu, or run: /opt/simplelingo/bin/SimpleLingo" ;;
        *.dmg)
            mkdir "$tmp/disk"
            hdiutil attach -nobrowse -readonly -quiet -mountpoint "$tmp/disk" "$tmp/$asset"
            mounted="$tmp/disk"
            [ -d "$mounted/SimpleLingo.app" ] || fail "The disk image does not contain SimpleLingo.app. Nothing was installed."
            # copied next to the old one first: a failed copy must not leave you without the program
            rm -rf "$APPS/SimpleLingo.app.new"
            cp -R "$mounted/SimpleLingo.app" "$APPS/SimpleLingo.app.new"
            rm -rf "$APPS/SimpleLingo.app"
            mv "$APPS/SimpleLingo.app.new" "$APPS/SimpleLingo.app"
            xattr -dr com.apple.quarantine "$APPS/SimpleLingo.app" 2>/dev/null || true
            echo "Done. Open SimpleLingo from Applications." ;;
    esac
}

main # last line on purpose: a download of this script that is cut half-way runs nothing
