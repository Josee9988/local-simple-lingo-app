#!/usr/bin/env bash
# Makes sure SimpleLingo comes up by itself whenever the machine starts.
#
#   scripts/autostart.sh             check the whole chain (default)
#   scripts/autostart.sh --install   also install a systemd unit that runs `docker compose up -d` at boot
#   scripts/autostart.sh --uninstall remove that unit
#
# The chain: Docker enabled at boot  ->  containers with `restart: unless-stopped`  ->  app healthy.
# The optional unit is a safety net for when the containers were removed (`docker compose down`).
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
UNIT=/etc/systemd/system/simplelingo.service
ok=0
bad=0

pass() { printf '  \033[32m✓\033[0m %s\n' "$1"; ok=$((ok + 1)); }
fail() { printf '  \033[31m✗\033[0m %s\n' "$1"; [[ -n "${2:-}" ]] && printf '      %s\n' "$2"; bad=$((bad + 1)); }

install_unit() {
    local tz root
    tz="${TZ:-$(cat /etc/timezone 2>/dev/null || readlink /etc/localtime | sed 's|.*/zoneinfo/||')}"
    root="$(printf '%s' "$ROOT" | sed -e 's/%/%%/g' -e 's/[&#\\]/\\&/g')"
    sed -e "s#@ROOT@#$root#" -e "s#@TZ@#${tz:-UTC}#" "$ROOT/scripts/systemd/simplelingo.service" | sudo tee "$UNIT" >/dev/null
    sudo systemctl daemon-reload
    sudo systemctl enable simplelingo.service
    echo "Unidad instalada: $UNIT"
}

case "${1:-}" in
    --install) install_unit ;;
    --uninstall)
        sudo systemctl disable simplelingo.service 2>/dev/null || true
        sudo rm -f "$UNIT"
        sudo systemctl daemon-reload
        echo "Unidad eliminada."
        exit 0
        ;;
    ""|--check) ;;
    *) echo "Uso: $0 [--check|--install|--uninstall]" >&2; exit 2 ;;
esac

echo "Autoarranque de SimpleLingo"

for service in docker containerd; do
    if systemctl is-enabled --quiet "$service" 2>/dev/null; then
        pass "$service arranca con el sistema"
    else
        fail "$service no arranca con el sistema" "sudo systemctl enable --now $service"
    fi
done

for container in $(docker compose -f "$ROOT/compose.yaml" ps -aq 2>/dev/null); do
    name="$(docker inspect -f '{{.Name}}' "$container" | tr -d /)"
    policy="$(docker inspect -f '{{.HostConfig.RestartPolicy.Name}}' "$container")"
    if [[ "$policy" == "unless-stopped" || "$policy" == "always" ]]; then
        pass "$name se reinicia solo ($policy)"
    else
        fail "$name no tiene política de reinicio" "make up"
    fi
done

if [[ -z "$(docker compose -f "$ROOT/compose.yaml" ps -aq 2>/dev/null)" ]]; then
    fail "los contenedores no existen todavía" "make up"
fi

PORT="${SIMPLELINGO_PORT:-$(sed -n 's/^SIMPLELINGO_PORT=\([0-9]*\).*/\1/p' "$ROOT/.env" 2>/dev/null | tail -1)}" # .env: where Docker Compose reads it
URL="http://localhost:${PORT:-65517}"
if curl -fsS --max-time 5 "$URL/actuator/health" >/dev/null 2>&1; then
    pass "la app responde en $URL"
else
    fail "la app no responde en $URL" "make up   (o: make logs)"
fi

if systemctl is-enabled --quiet simplelingo.service 2>/dev/null; then
    pass "unidad systemd simplelingo.service instalada (red de seguridad)"
else
    echo "  · unidad systemd opcional no instalada (scripts/autostart.sh --install)"
fi

if systemctl --user is-enabled --quiet simplelingo-notify.timer 2>/dev/null; then
    pass "aviso diario de escritorio activo"
else
    echo "  · aviso diario de escritorio no instalado (make install-desktop)"
fi

((bad == 0)) && echo "Todo en orden: ${ok} comprobaciones correctas." || { echo "${bad} problema(s) por resolver."; exit 1; }
