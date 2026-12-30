#!/usr/bin/env bash
# Shows ONE low-key desktop notification per day when there are cards to review.
# Clicking it opens the review session in the default browser.
#
# Environment (all optional):
#   SIMPLELINGO_URL             base URL of the app            (default http://localhost:65517)
#   SIMPLELINGO_WAIT_SECONDS    how long to wait for the app   (default 150: Docker may still be starting)
#   SIMPLELINGO_NOTIFY_SECONDS  how long to wait for a click  (default 120)
#   SIMPLELINGO_OPEN_CMD        how to open the session         (default: xdg-open)
#                               e.g. 'google-chrome --app={url}' opens a chromeless window, like a native app
set -uo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PORT="${SIMPLELINGO_PORT:-$(sed -n 's/^SIMPLELINGO_PORT=\([0-9]*\).*/\1/p' "$ROOT/.env" 2>/dev/null | tail -1)}" # .env: where Docker Compose reads it
BASE_URL="${SIMPLELINGO_URL:-http://localhost:${PORT:-65517}}"
WAIT_SECONDS="${SIMPLELINGO_WAIT_SECONDS:-150}"
NOTIFY_SECONDS="${SIMPLELINGO_NOTIFY_SECONDS:-120}"
STATE_DIR="${XDG_STATE_HOME:-$HOME/.local/state}/simplelingo"
STAMP="$STATE_DIR/last-notified"
TODAY="$(date +%F)"

mkdir -p "$STATE_DIR"
if [[ -f "$STAMP" && "$(cat "$STAMP")" == "$TODAY" ]]; then
    exit 0 # already reminded today
fi

# The app lives in Docker, which can take a moment after login.
pending=""
deadline=$((SECONDS + WAIT_SECONDS))
while ((SECONDS < deadline)); do
    body="$(curl -fsS --max-time 3 "$BASE_URL/api/session/notification" 2>/dev/null)" || body=""
    pending="$(sed -n 's/.*"pending":\([0-9][0-9]*\).*/\1/p' <<<"$body")"
    [[ -n "$pending" ]] && break
    sleep 5
done

if [[ -z "$pending" ]]; then
    echo "simplelingo: app not reachable at $BASE_URL" >&2
    exit 0
fi
if ((pending == 0)); then
    exit 0 # nothing to review: stay quiet
fi

# The server writes the text in the learner's language
field() { sed -n "s/.*\"$1\":\"\([^\"]*\)\".*/\1/p" <<<"$body"; }
title="$(field title)"
message="$(field body)"
action_label="$(field action)"

echo "$TODAY" >"$STAMP"

# "default" is the action GNOME triggers when the notification itself is clicked.
action="$(timeout "$NOTIFY_SECONDS" notify-send \
    --app-name=SimpleLingo --urgency=low --expire-time=20000 \
    --action=default="${action_label:-Start}" \
    "${title:-SimpleLingo}" "${message:-$pending}")" || true

# The session page already carries its first card: opening it IS starting to practise.
if [[ "$action" == "default" ]]; then
    url="$BASE_URL/session"
    command_line="${SIMPLELINGO_OPEN_CMD:-xdg-open {url}}"
    [[ "$command_line" == *"{url}"* ]] || command_line="$command_line {url}"
    read -ra argv <<<"${command_line//\{url\}/$url}"
    "${argv[@]}" >/dev/null 2>&1 &
fi
