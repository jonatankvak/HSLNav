---
name: push
description: >-
  Standard workflow for committing changes, running required local verification
  checks (verifyLocal: verifyModuleBoundaries, ktlintCheck, detekt, test, lint,
  assembleDebug, and :app:assembleRelease), capturing before/after UI
  screenshots when applicable, pushing the branch, opening a compliant PR/MR on
  HelStop, running an independent post-push code review on major updates, and
  attaching an explainer video to PRs that are hard to follow.
  This is the only way an agent may commit changes in this repository.
---

# Push

Use this skill whenever the user invokes `/push` or asks to commit, push, and
open/update a PR. **Agents must not commit changes outside this skill.**

Reference: `docs/adr/0001-ci-cd-verification-and-release-pipeline.md`.

## Push sequence

Follow these steps in order:

### 1. Validate branch and changes

- Run `git status -sb` and `git diff --stat` to inspect all modified and
  untracked files.
- Verify no credentials, local config (`local.properties`), generated output,
  or IDE-local files are included.
- Verify the current branch matches the `pr-metadata` CI rules:
  - Linear issue work: `jon-<id>-<short-kebab-description>` matching
    `^(jon|JON)-[1-9][0-9]*-[a-z0-9]+(-[a-z0-9]+)*$`
  - Version bump (`app/version.properties` only):
    `release/<versionName>-<versionCode>`
- If the branch is non-compliant, stop and fix it before pushing.

### 2. Run required local verification checks

Run the full local verification suite (which matches CI: module boundaries,
ktlint, detekt, unit tests, Android Lint, debug APK, and unsigned R8 release
APK) before committing:

```bash
./gradlew verifyLocal
```

- All checks must pass before committing and pushing.
- PR checks do not run instrumented tests, only `main` does. When the change
  touches Hilt modules, singletons, storage, navigation, or app start, also run
  `./gradlew :app:connectedDebugAndroidTest` on a scratch emulator, plus the
  same task of every changed module that has an `androidTest` folder.
- If a check fails, fix the issue and re-run; do not bypass checks or push
  known failures unless the user explicitly asks.
- When running `connectedDebugAndroidTest` locally alongside T3 Code's
  `device_open` / `agent-device` session, avoid running tests that use
  `GrantPermissionRule` on an emulator with an active `agent-device` session
  (both claim Android's single `UiAutomation` slot); run instrumentation tests
  before `device_open` or on a separate emulator.

### 3. Capture UI screenshots (when applicable)

If the changes modify or add user-facing UI:

- Capture **Before** screenshots (when modifying existing UI, if applicable)
  and **After** screenshots of the affected screens/states (for example,
  default, loading, empty, or error states).
- In T3 Code, use the `device_*` tools (`device_list`, `device_open`,
  `device_screenshot`) and the bound `agent-device` CLI to capture screenshots.
- Do **not** commit temporary screenshot files into the repository branch.
- Organize screenshots in a Markdown table in the PR description for easy
  side-by-side comparison:

```markdown
## Screenshots

| Screen / State | Before | After |
| :--- | :---: | :---: |
| Explore — default | ![Before](<url>) | ![After](<url>) |
```

For net-new UI without a prior state, use a two-column `Screen / State | After`
table.

### 4. Commit changes

- Stage only the intended changes for this issue/PR.
- Write a concise, clear commit message summarizing what changed.

### 5. Push and open (or update) the PR

- Confirm the Linear issue is linked to the thread (`link_issue`).
- Push the branch and open the PR via `pull_request_create` (or push and update
  via `pull_request_update` if a PR already exists for this branch).
- Enforce the required PR title format (squash-only merges to `main` use the PR
  title as the commit subject):
  - **Issue PRs**: `JON-<id> - <short description>`
    (for example, `JON-22 - Add kickoff-work and push agent skills`)
  - **Version-bump PRs** (`app/version.properties` only):
    `Release v<versionName>-<versionCode>`
    (for example, `Release v0.1.0-2`)

#### PR description format

Keep the PR description short and easy to understand. For changes that alter
architecture, data flow, or non-trivial state transitions, include the smallest
visual in `## Summary` that makes the change clear (a compact Mermaid diagram,
component/call diff tree, or state-flow sketch):

```markdown
## Summary
- <Short, plain-language bullet explaining what changed and why>
- <Additional bullet if needed>

## Options considered
<!-- Only when there was a real choice: each option, and why it won or lost. Omit otherwise. -->

## Linear
- `JON-<id>` (<Linear issue URL>)

## Verification
- `./gradlew verifyLocal`

## Merge Danger
- **Door**: `Two-way` (easy to revert) | `One-way` (hard to reverse, e.g., Room schema/durable data migration, release signing, consent/telemetry change)
- **Blast radius**: <Concise scope of impact, e.g., Explore map overlay, live ride matching, docs/skills only>

## Screenshots
<!-- Include Before/After table only for UI changes; omit this section otherwise -->
```

### 6. Post-push code review (major updates)

After the PR is opened or updated, run an independent, read-only code review
whenever the push qualifies as a **major update**:

- **Qualifies as a major update** when `git diff --stat origin/main...HEAD`
  meets **any** of:
  - Touches Kotlin/Android production code (`app/`, `feature/`, `core/`,
    `build-logic/`) across **2+ files** or **> 100 changed lines**
  - Adds or modifies a UI screen, ViewModel, repository/cache/Room schema,
    map layer, `AndroidManifest.xml`, or permission/location flow
- **Skip automatically** for `release/*` version-bump PRs, docs/skills-only
  changes, or trivial single-file tweaks (`<= 100` lines with no new behavior).

When triggered:

1. Launch a **fresh read-only review subagent** (so the reviewer has zero
   author bias from the implementation session) instructed to follow
   `.agents/skills/code-review/SKILL.md` (including the matching installed
   `android` CLI specialist skills: `jetpack-compose-performance`,
   `anr-audit-and-fix`, `edge-to-edge`, `android-permissions-security`) against
   `git diff origin/main...HEAD`.
2. Present the reviewer's verdict and findings directly to the user after the
   PR link.
3. If the review returns **Must Fix** findings, do not push silently — offer to
   fix them in a follow-up commit and re-run `/push` (or let the user decide).

### 7. Explainer video (complex changes)

Decide once the review has no open **Must Fix** findings, so the video shows the
code that will merge. Judge **complexity**, not size: make the video when a
teammate could not explain how the change works after reading the PR description
and its diagram.

- **Signs of complexity** (one strong sign is enough):
  - Responsibility moves between modules or classes, or a runtime flow gets a
    different order, source, or fallback
  - Concurrency, lifecycle, or state-machine behavior changes
  - The **Door** is `One-way`, such as a Room migration
  - Several serious designs were possible, and the reason for the choice is not
    visible in the diff
- **Size only prompts a closer look**: at 500+ handwritten lines (without
  `core/database/schemas/` and detekt baselines), name the reason if you skip it.
- **Skip** changes that are mechanical however large: renames, moved files, dead
  code, tests only, docs or skills, dependency or version bumps, and UI changes
  that the screenshots already explain.

When the answer is yes:

1. Launch a **fresh subagent** that follows
   `.agents/skills/explainer-video/SKILL.md` in PR mode. It does not re-read this
   session's history, which costs far fewer tokens. Give it the PR URL, the
   Linear issue, and the options considered with the reasons from this session.
2. Check its preview sheets against the diff, then attach the video:
   `gh pr comment <number> --body "### Explainer video" --attach <file.mp4>`.
   The repository is public, so the video must show only what the PR shows.
3. On later pushes, make a new video only when the explained flow or decision
   changed.

If a tool that the video needs is missing, say which one and continue without it.

End with one line for the user: `Explainer video: <yes | no> - <reason>`.

### 8. Post-merge cleanup

Once a PR is merged and its worktree is clean (`git status --porcelain` is
empty), remove the temporary worktree (`git worktree remove <path>` and
`git worktree prune`) so Gradle does not keep watching stale checkouts.
