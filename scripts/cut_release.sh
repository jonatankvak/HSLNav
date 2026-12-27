#!/usr/bin/env bash
# Creates a validated release/<versionName>-<versionCode> worktree and commit from origin/main.
# Bumps VERSION_CODE by 1 (and optionally updates VERSION_NAME), runs the CI version-bump guard,
# and prints the exact push/PR steps without pushing automatically.

set -euo pipefail

VERSION_NAME_ARG=""
ALLOW_RETAG=false
WORKTREE_DIR=""

usage() {
  echo "Usage: $0 [--version-name <X.Y.Z>] [--allow-retag] [--worktree-dir <path>]"
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --version-name|-v)
      if [[ $# -lt 2 || -z "${2:-}" ]]; then
        echo "Missing value for $1" >&2
        exit 1
      fi
      VERSION_NAME_ARG="$2"
      shift 2
      ;;
    --allow-retag)
      ALLOW_RETAG=true
      shift
      ;;
    --worktree-dir|-w)
      if [[ $# -lt 2 || -z "${2:-}" ]]; then
        echo "Missing value for $1" >&2
        exit 1
      fi
      WORKTREE_DIR="$2"
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

MAIN_ROOT="$(git worktree list --porcelain | awk '/^worktree / { print substr($0, 10); exit }')"
if [[ -z "$MAIN_ROOT" ]]; then
  echo "Could not resolve main Git repository root." >&2
  exit 1
fi

git -C "$MAIN_ROOT" fetch origin --tags

read_prop() {
  local content="$1"
  local key="$2"
  printf '%s\n' "$content" \
    | grep -E "^[[:space:]]*${key}=" \
    | tail -n 1 \
    | sed -E "s/^[[:space:]]*${key}=//" \
    | tr -d '\r' \
    | sed -E 's/^[[:space:]]+|[[:space:]]+$//g'
}

BASE_CONTENT="$(git -C "$MAIN_ROOT" show origin/main:app/version.properties)"
CURRENT_CODE="$(read_prop "$BASE_CONTENT" "VERSION_CODE")"
CURRENT_NAME="$(read_prop "$BASE_CONTENT" "VERSION_NAME")"

NEXT_NAME="${VERSION_NAME_ARG:-$CURRENT_NAME}"
NEXT_CODE=$((CURRENT_CODE + 1))

EXISTING_MAIN_TAGS="$(git -C "$MAIN_ROOT" tag --points-at origin/main 'v*')"
if [[ -n "$EXISTING_MAIN_TAGS" && "$NEXT_NAME" == "$CURRENT_NAME" && "$ALLOW_RETAG" == false ]]; then
  echo "origin/main already has release tag(s): ${EXISTING_MAIN_TAGS//$'\n'/, }" >&2
  echo "Pass --version-name <X.Y.Z> to bump VERSION_NAME or --allow-retag to force a new VERSION_CODE." >&2
  exit 1
fi

BRANCH="release/${NEXT_NAME}-${NEXT_CODE}"
TAG="v${NEXT_NAME}-${NEXT_CODE}"

if [[ -z "$WORKTREE_DIR" ]]; then
  PARENT_DIR="$(dirname "$MAIN_ROOT")"
  WORKTREE_DIR="${PARENT_DIR}/HSLNav-${NEXT_NAME}-${NEXT_CODE}"
fi

git -C "$MAIN_ROOT" worktree add -B "$BRANCH" "$WORKTREE_DIR" origin/main
printf 'VERSION_CODE=%s\nVERSION_NAME=%s\n' "$NEXT_CODE" "$NEXT_NAME" > "$WORKTREE_DIR/app/version.properties"

git -C "$WORKTREE_DIR" add app/version.properties
git -C "$WORKTREE_DIR" commit -m "Release ${TAG}"

(
  cd "$WORKTREE_DIR"
  bash .github/scripts/check-version-properties.sh origin/main HEAD "$BRANCH"
)

echo ""
echo "Prepared release branch ${BRANCH} in ${WORKTREE_DIR}."
echo "Next steps:"
echo "  git -C \"${WORKTREE_DIR}\" push -u origin \"${BRANCH}\""
echo "  Open PR titled: Release ${TAG}"
