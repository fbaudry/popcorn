#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

cd "$APP_ROOT"

if ! command -v ares-package >/dev/null 2>&1; then
  echo "ares-package is not installed. Install LG webOS TV CLI or webOS Studio first." >&2
  exit 1
fi

npm run check

PACKAGE_APP_ROOT="$(mktemp -d "${TMPDIR:-/tmp}/popcorn-webos-package.XXXXXX")"
trap 'rm -rf "$PACKAGE_APP_ROOT"' EXIT

cp appinfo.json package.json index.html "$PACKAGE_APP_ROOT/"
cp -R css js "$PACKAGE_APP_ROOT/"
mkdir -p "$PACKAGE_APP_ROOT/assets"
for asset in assets/*; do
  if [[ "$(basename "$asset")" != "generated" ]]; then
    cp -R "$asset" "$PACKAGE_APP_ROOT/assets/"
  fi
done

ares-package -e "assets/generated" -e "tests" -e "scripts" -o "$APP_ROOT" "$PACKAGE_APP_ROOT" "$APP_ROOT/services/xtream"
