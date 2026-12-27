#!/usr/bin/env bash
# Copies HSLNav on-device field recordings from a connected phone over USB.
# Works for both release (com.proj.hslnav) and debug (com.proj.hslnav.debug) builds
# without root, storing files inside the git-ignored captures/field-recordings/ directory.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
OUT_DIR="$REPO_ROOT/captures/field-recordings"
ADB="${ADB:-$(command -v adb || echo "$HOME/Library/Android/sdk/platform-tools/adb")}"
SERIAL=""
PACKAGES=("com.proj.hslnav" "com.proj.hslnav.debug")

while [[ $# -gt 0 ]]; do
  case "$1" in
    --release)
      PACKAGES=("com.proj.hslnav")
      shift
      ;;
    --debug)
      PACKAGES=("com.proj.hslnav.debug")
      shift
      ;;
    --serial|-s)
      if [[ $# -lt 2 || -z "${2:-}" ]]; then
        echo "Missing value for $1" >&2
        exit 1
      fi
      SERIAL="$2"
      shift 2
      ;;
    --out|-o)
      if [[ $# -lt 2 || -z "${2:-}" ]]; then
        echo "Missing value for $1" >&2
        exit 1
      fi
      OUT_DIR="$2"
      shift 2
      ;;
    -h|--help)
      echo "Usage: $0 [--release|--debug] [--serial <device-serial>] [--out <dir>]"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 1
      ;;
  esac
done

if [[ ! -x "$ADB" ]]; then
  echo "adb not found. Set ADB=/path/to/adb or install Android platform-tools." >&2
  exit 1
fi

ADB_CMD=("$ADB")
if [[ -n "$SERIAL" ]]; then
  ADB_CMD+=(-s "$SERIAL")
fi

mkdir -p "$OUT_DIR"

PULLED_ANY=0
for pkg in "${PACKAGES[@]}"; do
  REMOTE_DIR="/sdcard/Android/data/${pkg}/files/field-recordings"
  if "${ADB_CMD[@]}" shell "ls \"$REMOTE_DIR\"/*.jsonl >/dev/null 2>&1"; then
    DEST="$OUT_DIR/$pkg"
    mkdir -p "$DEST"
    echo "Pulling recordings from $pkg ($REMOTE_DIR) -> $DEST"
    "${ADB_CMD[@]}" pull "$REMOTE_DIR/." "$DEST/"
    PULLED_ANY=1
  else
    echo "No recordings found for $pkg ($REMOTE_DIR)"
  fi
done

if [[ "$PULLED_ANY" -eq 0 ]]; then
  echo "No field recordings were found on the connected device."
  exit 0
fi

echo ""
echo "Pulled files (git-ignored under $OUT_DIR):"
find "$OUT_DIR" -name '*.jsonl' -type f | sort | while read -r file; do
  size=$(wc -c < "$file" | tr -d ' ')
  lines=$(wc -l < "$file" | tr -d ' ')
  echo "  $file ($lines lines, $size bytes)"
done
echo ""
echo "Read a timeline with:"
echo "  python3 \"$SCRIPT_DIR/read_field_recording.py\" <path-to-file.jsonl>"
