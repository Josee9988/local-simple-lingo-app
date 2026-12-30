#!/usr/bin/env bash
# Installs (or removes with --uninstall) the systemd user timer that shows the daily notification.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UNIT_DIR="${XDG_CONFIG_HOME:-$HOME/.config}/systemd/user"

if [[ "${1:-}" == "--uninstall" ]]; then
    systemctl --user disable --now simplelingo-notify.timer 2>/dev/null || true
    rm -f "$UNIT_DIR/simplelingo-notify.service" "$UNIT_DIR/simplelingo-notify.timer"
    systemctl --user daemon-reload
    echo "Notificación desinstalada."
    exit 0
fi

for tool in notify-send curl xdg-open systemctl; do
    command -v "$tool" >/dev/null || { echo "Falta '$tool' (en Ubuntu: sudo apt install libnotify-bin curl xdg-utils)" >&2; exit 1; }
done

mkdir -p "$UNIT_DIR"
# what sed (& \ #) and systemd (% \) would take for something else in the path is escaped
script="$(printf '%s' "$ROOT/scripts/simplelingo-notify.sh" | sed -e 's/\\/\\\\/g' -e 's/%/%%/g' | sed -e 's/[&#\\]/\\&/g')"
sed "s#@SCRIPT@#$script#" "$ROOT/scripts/systemd/simplelingo-notify.service" >"$UNIT_DIR/simplelingo-notify.service"
cp "$ROOT/scripts/systemd/simplelingo-notify.timer" "$UNIT_DIR/simplelingo-notify.timer"

systemctl --user daemon-reload
systemctl --user enable --now simplelingo-notify.timer
echo "Instalado. A partir del próximo inicio de sesión verás un aviso diario si hay tarjetas."
echo "Probarlo ahora:  rm -f ~/.local/state/simplelingo/last-notified && systemctl --user start simplelingo-notify.service"
