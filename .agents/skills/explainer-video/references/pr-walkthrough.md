# PR Walkthrough Guide

Use this reference when explaining a PR or branch diff.

## 1. Extract Complete Change Evidence

Gather real evidence before writing a single beat — never guess or invent rejected alternatives:

1. **Diff & shape**:
   ```bash
   git diff --stat <base>...HEAD
   git log --oneline <base>...HEAD
   ```
2. **Design rationale**: read the linked issue/ticket, PR description, commit messages, and any new/updated ADRs or design docs to collect:
   - What triggered the change (bug, scaling limit, architectural smell, product requirement).
   - Which alternative designs were evaluated.
   - Concrete trade-offs that disqualified each rejected option and favored the chosen one.
3. **Missing rationale**: if the diff and docs do not state which alternatives were considered, inspect the obvious architectural alternatives implied by the code and **explicitly ask the author**, or say in the narration that the options are your reading of the code.

## 2. Required 5-Act Storyboard Structure

Every PR explainer video must walk cleanly through these five acts:

| Act | Scene Goal | Visual Visualization (Minimal Text) |
|---|---|---|
| **1. Problem & Why** | Show the concrete pain, bottleneck, or constraint that motivated the PR. | Animated metric/red bottleneck diagram or broken path pulsing red on the old flow (just short labels + icon). |
| **2. What Changed (Before → After)** | Show the structural shift at a glance (modules, components, or data paths added/removed/rewired). | Split-screen or morphing **Before → After** SVG architecture graph: removed edges fade/cross out in coral, new edges draw in green. |
| **3. Options Considered & Decision** | Explain **every serious option**, **why the winner was picked**, and **why each alternative was left out**. | Visual comparison board: Option A / Option B / Option C enter as compact visual mini-diagrams; rejected options show 1–2 visual failure badges (e.g., `O(n²)`, `Leaky Coupling`, `Offline Loss`) and strike/dim out while the chosen option locks in with a green check & spotlight. |
| **4. Deep-Dive Flow / Logic** | Trace how the new code actually executes at runtime (1–2 scenes for complex PRs). | Animated SVG sequence or state machine with **moving packets** tracing step-by-step execution, branches, edge cases, and failure recovery. |
| **5. Blast Radius & Verification** | Summarize what is affected, migration/rollback risk (one-way vs two-way door), and how it was proven safe. | Compact visual dashboard: touched-module heat badges, animated green checkmarks for tests/CI gates, and rollback/door indicator. |

## 3. Pacing & Scope Guardrails

- When you show the PR's size, count generated files (schemas, lockfiles, baselines) separately.
- Group changes by **concept / subsystem**, never file-by-file. A 2,500-line PR usually has 2–4 core ideas; animate those ideas instead of reading filenames.
- Keep target runtime around **2:30–4:30** (~20–35 short beats). If a PR is massive, add a second Deep-Dive Flow scene rather than stuffing extra text onto one slide.

## 4. Attaching the Video to a GitHub PR

Render with `--max-mb 9.5` so the MP4 fits GitHub's 10 MB free-tier `user-attachments` limit, then attach directly via `gh` (`>= 2.99.0`):

```bash
# Attach as a PR comment (renders an inline HTML5 player directly in the PR)
gh pr comment <pr-number> \
  --body "### PR Walkthrough Video" \
  --attach <path/to/pr-walkthrough.mp4>
```

Never commit the `.mp4` binary into the PR branch.
