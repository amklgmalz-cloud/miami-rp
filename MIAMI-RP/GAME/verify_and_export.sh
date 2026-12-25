#!/usr/bin/env bash
set -eu

GODOT_BIN="${GODOT_BIN:-godot4}"
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"

if ! command -v "$GODOT_BIN" >/dev/null 2>&1; then
  echo "ERROR: '$GODOT_BIN' not found. Install Godot 4.4+ and Android export templates, or pass GODOT_BIN=/path/to/godot."
  exit 1
fi

echo "==> Checking Godot 4.4 project import & script syntax..."
"$GODOT_BIN" --headless --path "$PROJECT_DIR" --quit

mkdir -p "$PROJECT_DIR/build"
echo "==> Exporting Android Debug APK..."
"$GODOT_BIN" --headless --path "$PROJECT_DIR" --export-debug "Android" "$PROJECT_DIR/build/MIAMI-RP-v16.apk"

echo "DONE: $PROJECT_DIR/build/MIAMI-RP-v16.apk"
