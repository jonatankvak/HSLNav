#!/usr/bin/env bash
set -euo pipefail

# Validates PR changes to app/version.properties against the base branch (main).
# Enforces the release versioning rules from docs/adr/0001-ci-cd-verification-and-release-pipeline.md:
#   1. A PR that modifies app/version.properties must not modify any other file.
#   2. A release/* branch must modify app/version.properties (prevents bypassing pr-metadata).
#   3. VERSION_CODE must be a positive integer and strictly increase over the base branch.
#   4. VERSION_NAME must follow strict X.Y.Z semver format (no leading zeros, no suffixes).
#   5. The resulting release tag v<VERSION_NAME>-<VERSION_CODE> must not already exist.
#
# Usage:
#   check-version-properties.sh <base-ref> <head-ref> [pr-head-branch]
#
# Prerequisites:
#   - Both <base-ref> and <head-ref> must exist in local git history (e.g. checkout fetch-depth: 0).
#   - Remote tags must be fetched locally (fetch-tags: true) for tag collision detection.

BASE_REF="${1:?Missing base ref}"
HEAD_REF="${2:?Missing head ref}"
PR_HEAD_BRANCH="${3:-}"
VERSION_FILE="app/version.properties"

# Use triple-dot diff (merge-base..HEAD) so we inspect only files changed by this PR,
# ignoring unrelated commits that landed on main after the PR branch was created.
changed_files="$(git diff --name-only "${BASE_REF}...${HEAD_REF}")"

version_file_changed=false
if printf '%s\n' "$changed_files" | grep -Fxq "$VERSION_FILE"; then
  version_file_changed=true
fi

if [[ "$version_file_changed" == false ]]; then
  # release/* branches are exempted from JON-<id> branch naming in pr-metadata.yml,
  # so ensure they actually perform a version bump instead of carrying unrelated work.
  if [[ "$PR_HEAD_BRANCH" == release/* ]]; then
    echo "::error::Branch '${PR_HEAD_BRANCH}' uses the release/* prefix and must modify ${VERSION_FILE}."
    exit 1
  fi
  echo "${VERSION_FILE} was not modified; skipping version-bump guard."
  exit 0
fi

# 1. Version-bump PRs must touch ONLY app/version.properties so release commits on main
#    stay dedicated, auditable, and cleanly trigger the automatic Release workflow.
extra_files="$(printf '%s\n' "$changed_files" | grep -Fxv "$VERSION_FILE" || true)"
if [[ -n "$extra_files" ]]; then
  echo "::error::PRs modifying ${VERSION_FILE} must not modify any other files:"
  printf '%s\n' "$extra_files" | sed 's/^/  - /'
  exit 1
fi

# Extracts the last occurrence of `<key>=<value>` from Java .properties content,
# stripping CR line endings and surrounding whitespace.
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

# Read HEAD's proposed values and compare directly against BASE_REF (current main),
# not just the branch's merge-base, so concurrent version bumps cannot reuse a VERSION_CODE.
head_content="$(git show "${HEAD_REF}:${VERSION_FILE}")"
base_content="$(git show "${BASE_REF}:${VERSION_FILE}")"

head_code="$(read_prop "$head_content" "VERSION_CODE")"
head_name="$(read_prop "$head_content" "VERSION_NAME")"
base_code="$(read_prop "$base_content" "VERSION_CODE")"
base_name="$(read_prop "$base_content" "VERSION_NAME")"

# 2. Validate VERSION_CODE (positive integer, no leading zeros) and VERSION_NAME (strict X.Y.Z).
if [[ ! "$head_code" =~ ^[1-9][0-9]*$ ]]; then
  echo "::error::Invalid VERSION_CODE '${head_code}' in ${VERSION_FILE}; expected a positive integer."
  exit 1
fi

if [[ ! "$head_name" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
  echo "::error::Invalid VERSION_NAME '${head_name}' in ${VERSION_FILE}; expected X.Y.Z semver format."
  exit 1
fi

if [[ ! "$base_code" =~ ^[1-9][0-9]*$ ]]; then
  echo "::error::Invalid base VERSION_CODE '${base_code}' in ${BASE_REF}:${VERSION_FILE}."
  exit 1
fi

# 3. VERSION_CODE must strictly increase over main; changing VERSION_NAME alone is not allowed
#    because Android requires a higher versionCode for every installable upgrade.
if (( head_code <= base_code )); then
  if [[ "$head_name" != "$base_name" ]]; then
    echo "::error::VERSION_NAME changed (${base_name} -> ${head_name}) without strictly increasing VERSION_CODE (${base_code} -> ${head_code})."
  else
    echo "::error::VERSION_CODE must strictly increase over ${BASE_REF} (${base_code} -> ${head_code})."
  fi
  exit 1
fi

# 4. Ensure the release tag that CI will create on merge does not already exist.
release_tag="v${head_name}-${head_code}"
if git rev-parse -q --verify "refs/tags/${release_tag}" >/dev/null; then
  echo "::error::Release tag '${release_tag}' already exists."
  exit 1
fi

echo "Valid version bump: ${base_name} (${base_code}) -> ${head_name} (${head_code}), tag ${release_tag} is available."
