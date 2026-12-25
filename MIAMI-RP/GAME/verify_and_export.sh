#!/usr/bin/env bash
set -euo pipefail

GODOT_BIN="${GODOT_BIN:-godot4}"
PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"

if ! command -v "$GODOT_BIN" >/dev/null 2>&1; then
  echo "ERROR: '$GODOT_BIN' not found. Install Godot 4.3+ and Android export templates, or pass GODOT_BIN=/path/to/godot."
  exit 1
fi

echo "==> Running Godot 4 headless smoke test..."
"$GODOT_BIN" --headless --path "$PROJECT_DIR" --script "res://Tests/SmokeTest.gd"

mkdir -p "$PROJECT_DIR/build"
echo "==> Exporting Android Debug APK..."
"$GODOT_BIN" --headless --path "$PROJECT_DIR" --export-debug "Android" "$PROJECT_DIR/build/miami_rp_prototype.apk"

echo "DONE: $PROJECT_DIR/build/miami_rp_prototype.apk"
