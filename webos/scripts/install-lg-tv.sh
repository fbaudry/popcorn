#!/usr/bin/env bash
set -euo pipefail

DEVICE="${LG_WEBOS_DEVICE:-lg-tv}"
APP_ID="com.popcorn.live.webos"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

cd "$APP_ROOT"

if ! command -v ares-install >/dev/null 2>&1; then
  echo "ares-install is not installed. Install LG webOS TV CLI or webOS Studio first." >&2
  exit 1
fi

if ! command -v ares-launch >/dev/null 2>&1; then
  echo "ares-launch is not installed. Install LG webOS TV CLI or webOS Studio first." >&2
  exit 1
fi

IPK="$(ls -t ./*.ipk 2>/dev/null | head -n 1 || true)"
if [[ -z "$IPK" ]]; then
  echo "No IPK found in webos/. Run npm run package first." >&2
  exit 1
fi

if [[ "${POPCORN_RESET_APP:-0}" == "1" ]]; then
  if ares-install --device "$DEVICE" --list | grep -q "$APP_ID"; then
    ares-install --device "$DEVICE" --remove "$APP_ID"
  fi
fi

ares-install --device "$DEVICE" "$IPK"
ares-launch --device "$DEVICE" "$APP_ID"
