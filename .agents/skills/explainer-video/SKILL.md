---
name: explainer-video
description: Generate a visual-first, narrated MP4 explainer video (animated SVG flows, minimal on-screen text, neural TTS, beat-synced spotlighting and captions) for complex PRs or codebase/architecture/feature walkthroughs. Use when a PR changes a flow, responsibility, or design that is hard to follow from its description, or when the user asks for an explainer video, PR walkthrough video, or animated visual explanation.
---

# Explainer Video

Builds a 1280×720 narrated, **visual-first** animated MP4 where motion and SVG diagrams explain the logic while the voice carries the prose.

`<skill-dir>` below is the folder that contains this file.

## Pipeline

1. **Gather ground truth**:
   - **PR / branch mode** (a complex PR or a PR walkthrough request): read [`references/pr-walkthrough.md`](references/pr-walkthrough.md) first to extract the **What**, **Why**, **Options considered**, **Why chosen vs. why rejected**, and **Before → After** flow from git history, diff, ADRs, and linked issues.
   - **Codebase / feature mode**: inspect the real source files, fonts, brand palette, and app screenshots before scripting.
2. **Storyboard beat by beat (`scenes.json`)**:
   - Aim for **5–8 scenes**, **3–6 beats per scene**, **1 crisp spoken sentence per beat** (10–25 words, written for the ear).
   - For PR walkthroughs, cover every required question: *what changed*, *why it was needed*, *which alternatives were considered*, *why the chosen design won*, and *why the others were left out*.
   - Schema:
     ```json
     [
       {
         "id": 0,
         "title": "01 / 06 — WHY THIS CHANGE",
         "beats": ["Short spoken sentence one.", "Short spoken sentence two."]
       }
     ]
     ```
3. **Author visual-first `stage.html`** following [`references/stage-contract.md`](references/stage-contract.md):
   - **Minimal text on screen**: use 2–5 word node labels, icons, numbers, and compact badges. Keep prose in the voiceover and live caption bar — slides contain diagrams, not paragraphs.
   - **Animate the logic**: drive SVG path drawing (`stroke-dashoffset`), moving data packets along arrows, Before → After morphs, state-machine pulses, and rejected-option strike-throughs directly from `beatProgress` (`0 → 1`).
   - Wrap the layout in a `1280×720` `.stage` using `position: absolute`, and place `data-spot` only on leaf elements (leave parent containers `data-keep="1"`).
4. **Run the preview gate first** (a few seconds):
   ```bash
   python3 <skill-dir>/scripts/render_explainer.py \
     --stage <path/to/stage.html> \
     --script <path/to/scenes.json> \
     --work-dir <path/to/scratch> \
     --preview-only
   ```
   Read every `previews/sheet_*.png`. Each sheet shows every beat twice, in the middle and at the end, because most faults appear between beats. Open a single `previews/beat_*.png` only when a tile needs a closer look. Confirm minimal text density, clean diagram alignment, and zero clipping or caption overlap before rendering.
   *Completion criterion*: every beat verified visually clean and diagram-driven.
5. **Render the MP4**:
   ```bash
   python3 <skill-dir>/scripts/render_explainer.py \
     --stage <path/to/stage.html> \
     --script <path/to/scenes.json> \
     --work-dir <path/to/scratch> \
     --out <path/to/output.mp4> \
     --max-mb 9.5
   ```
   - `--max-mb 9.5` automatically compresses to `< 10 MB` so the video uploads cleanly to GitHub `user-attachments` (free tier cap is 10 MB; omit or raise for local-only / Pro repos).
   - Default voice: `en-US-ChristopherNeural` (`--rate -4%`). Override with `--voice`, `--rate`, `--fps`, or `--reuse-audio`.
6. **Verify & deliver**:
   - Inspect at least two encoded `frames/scene_*.jpg` captures and verify `ffprobe` (`1280×720`, `h264`, `yuv420p`, `aac`, `44100 Hz`).
   - Bump the filename (`_v2.mp4`, etc.) when regenerating in the same conversation to avoid cached playback.
   - Embed in chat with `![Title](/abs/path/to/video.mp4)` and chapter timestamps.
   - To attach directly to a GitHub PR (inline player, zero git bloat), use `gh pr comment <num> --attach <output.mp4>` or `gh pr edit <num> --attach <output.mp4>` (requires `gh >= 2.99.0`).

## Environment Prerequisites

- `ffmpeg`, `ffprobe`, `uvx` (runs `edge-tts` neural voices), Python 3 + `playwright`, local Chrome/Chromium (`--chrome` to override), and `gh >= 2.99.0` for PR attachment.
- The narration text is sent to an online voice service (`edge-tts`, Microsoft). Write only what may leave the machine.
- Keep scratch scripts, audio clips, and segments outside the repo worktree.
