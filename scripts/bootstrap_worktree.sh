#!/usr/bin/env bash
# Copies git-ignored local.properties from the main Git checkout into the current
# worktree when missing, without printing any secrets. Safe no-op if already present.

set -euo pipefail

CURRENT_ROOT="$(git rev-parse --show-toplevel)"
MAIN_ROOT="$(git worktree list --porcelain | awk '/^worktree / { print substr($0, 10); exit }')"

if [[ -z "$MAIN_ROOT" || "$MAIN_ROOT" == "$CURRENT_ROOT" ]]; then
  echo "Already in main checkout ($CURRENT_ROOT); nothing to bootstrap."
  exit 0
fi

TARGET="$CURRENT_ROOT/local.properties"
SOURCE="$MAIN_ROOT/local.properties"

if [[ -f "$TARGET" ]]; then
  echo "local.properties already exists in $CURRENT_ROOT."
  exit 0
fi

if [[ ! -f "$SOURCE" ]]; then
  echo "No local.properties found in main checkout ($MAIN_ROOT); skipping."
  exit 0
fi

cp "$SOURCE" "$TARGET"
echo "Copied local.properties into $CURRENT_ROOT from $MAIN_ROOT."
