---
name: kickoff-work
description: >-
  Standard workflow for starting new work on HelStop from a Linear issue link or
  JON-<id> key (or a release/* version-bump PR). Pulls full issue context, links
  the issue, creates a compliant worktree and branch from origin/main, and
  pauses to confirm with the user before exploring or implementing.
---

# Kickoff Work

Use this skill whenever starting a new task, taking on a Linear `JON-*` issue,
creating a new worktree/branch, or preparing a `release/*` version-bump PR.

Reference: `docs/adr/0001-ci-cd-verification-and-release-pipeline.md`.

## Kickoff sequence

Follow these four steps in order when invoked with a Linear issue link or
`JON-<id>` key:

### 1. Identify the Linear issue (or release bump)

- Accept a Linear issue URL (for example,
  `https://linear.app/.../issue/JON-22/...`) or issue key (`JON-22`).
- Every non-release change must be tied to a Linear `JON-*` issue.
- If no issue was provided and the work is not a dedicated `release/*`
  version-bump PR touching only `app/version.properties`, ask the user for the
  `JON-*` issue (or offer to file one via `create_issue`) before creating a
  branch.

### 2. Pull full issue context and link the issue

- Call `read_issue` for the issue to retrieve its title, scope, done-when
  criteria, comments (including dependency blockers and recommended ordering),
  and linked PRs.
- Read any ADRs or docs referenced by the issue (such as `docs/adr/*`,
  `PRODUCT_BRIEF.md`, or `FIRST_PLAYABLE.md`).
- Call `link_issue` to attach the issue to the current thread.

### 3. Create a compliant worktree and branch from `origin/main`

- Check `t3_worktree_status` (or `git branch --show-current`) first. If the
  thread is already in a dedicated worktree on a compliant branch for this
  issue, keep it.
- Otherwise, create a new worktree and branch from `origin/main`:
  - In T3 Code: call `t3_worktree_handoff` with `baseRef: "origin/main"`,
    `startFromOrigin: true`, and a compliant `branch` name. Because
    `t3_worktree_handoff` ends the live session, pass a `continuationPrompt`
    instructing the next turn to complete Step 4 (summarize the pulled issue
    context, blockers, and created branch/worktree, then pause and ask whether
    to start exploring).
  - Outside T3 Code: fetch `origin/main` and create the worktree with
    `git worktree add -b <branch> <path> origin/main`.
- For `release/*` version-bump PRs, prefer `bash scripts/cut_release.sh`
  (supports `--version-name <X.Y.Z>` and checks whether `origin/main` is
  already tagged).
- Right after entering a new worktree, run `bash scripts/bootstrap_worktree.sh`
  so git-ignored `local.properties` (`DIGITRANSIT_API_KEY`) is copied from the
  main checkout without printing any secrets.

#### Branch naming rules

| Change type | Required branch format | Example |
| :--- | :--- | :--- |
| Linear issue work | `jon-<id>-<short-kebab-description>` | `jon-22-kickoff-work-skill` |
| Version bump (`app/version.properties` only) | `release/<versionName>-<versionCode>` | `release/0.1.0-2` |

- Issue branches must match the `pr-metadata` CI regex:
  `^(jon|JON)-[1-9][0-9]*-[a-z0-9]+(-[a-z0-9]+)*$`
- Prefer lowercase `jon-<id>-<short-kebab-description>` with concise kebab-case
  words.

### 4. Pause and ask before exploring

Stop here before exploring the codebase or editing files. Present a concise
kickoff summary covering:

1. **Issue**: key, title, and link.
2. **Scope & done-when**: concise summary of requirements.
3. **Dependencies / blockers**: any blockers, ordering notes, or linked PRs from
   the issue and its comments.
4. **Referenced docs**: any ADRs or docs cited in the issue.
5. **Workspace**: the active branch name and worktree path.

Then ask the user whether to start exploring the codebase and implementing.

## Next step when ready to commit & open a PR

Do **not** commit changes directly during implementation. When the work is ready
to commit, verify, push, and open a PR, use the `push` project skill
(`.agents/skills/push/SKILL.md`).
