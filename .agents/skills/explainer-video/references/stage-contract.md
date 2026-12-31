# Stage HTML Contract & Visual-First Motion Patterns (`stage.html`)

`render_explainer.py` drives `stage.html` frame-by-frame at `1280×720` via `window.renderBeat(...)`.

## Visual-First Design Rules (Show, Don't Tell)

The narrator and live caption bar carry full sentences; **the canvas carries visuals**:

- **Text budget**: keep every box, node, and pill to **2–5 words** (a short name + optional metric/icon badge). Never put multi-sentence prose paragraphs inside cards.
- **Prefer SVG diagrams over text lists**: render architectures, pipelines, state machines, and option trade-offs as crisp `<svg>` graphs with animated connectors, moving packets, and clear color coding.
- **Animate continuously with `beatProgress` (`0 → 1`)**: don't just fade static cards in — draw arrows progressively, move data packets along paths, morph states, and cross out rejected options right as the narrator speaks.
- **Match project identity**: load project TTF fonts (`@font-face`) and real screenshots (`file:///...`) when available.

## Required Layout Geometry

Wrap everything in a fixed `1280×720` `.stage` container and position chrome, scenes, captions, and the footer with `position: absolute` (never `position: fixed`):

```css
html, body { width: 1280px; height: 720px; overflow: hidden; margin: 0; }
.stage { position: relative; width: 1280px; height: 720px; overflow: hidden; }
.chrome-header { position: absolute; top: 18px; left: 42px; right: 42px; }
.scene { position: absolute; top: 64px; left: 42px; right: 42px; bottom: 92px; display: none; }
.scene.active { display: block; }
.caption-wrap { position: absolute; left: 42px; right: 42px; bottom: 38px; display: flex; justify-content: center; }
.chrome-footer { position: absolute; bottom: 12px; left: 42px; right: 42px; }
```

Keeping `92px` reserved at the bottom guarantees two-line captions never collide with scene content or the progress bar.

## Beat Visibility & Spotlighting Attributes

- `data-beat="<k>"`: Hidden (`opacity: 0`) before beat `k`, eases in when beat `k` starts, stays visible afterward.
- `data-spot="<k>"`: Gets `.spot-focus` (accent outline/glow) during beat `k`, and `.spot-dim` (`opacity: 0.38`) when another beat holds focus. Place only on leaf nodes/cards — never on a container wrapping later `data-spot` children.
- `data-keep="1"`: Stays full brightness regardless of spotlight focus (headings, SVG canvas wrappers, phone mockups).

## Reusable SVG Animation Helpers

Include these deterministic helpers in `stage.html` and call them inside `window.renderBeat(...)`:

```js
function clamp01(x) { return Math.max(0, Math.min(1, x)); }
function easeOutCubic(x) { const c = clamp01(x); return 1 - Math.pow(1 - c, 3); }
function easeInOut(x) { const c = clamp01(x); return c < 0.5 ? 2*c*c : 1 - Math.pow(-2*c + 2, 2)/2; }

// 1. Progressive SVG arrow / connector drawing (0 = hidden, 1 = fully drawn)
function drawSvgPath(pathEl, progress) {
  const len = pathEl.getTotalLength();
  pathEl.style.strokeDasharray = `${len}`;
  pathEl.style.strokeDashoffset = `${len * (1 - easeOutCubic(progress))}`;
}

// 2. Traveling data packet pulsing along an SVG path
function movePacketAlongPath(pathEl, dotEl, progress) {
  const p = clamp01(progress);
  if (p <= 0 || p >= 1) { dotEl.style.opacity = '0'; return; }
  const pt = pathEl.getPointAtLength(easeInOut(p) * pathEl.getTotalLength());
  dotEl.setAttribute('cx', pt.x.toFixed(2));
  dotEl.setAttribute('cy', pt.y.toFixed(2));
  dotEl.style.opacity = '1';
}

// 3. Animated strike-through / rejection for discarded options
function animateStrike(lineEl, cardEl, progress) {
  drawSvgPath(lineEl, progress);
  cardEl.style.opacity = (1 - 0.55 * easeOutCubic(progress)).toFixed(3);
}

// 4. Live pulsing ring around the active node in a flow/state machine
function pulseNode(ringEl, globalTime, active) {
  if (!active) { ringEl.style.opacity = '0'; return; }
  const wave = (globalTime * 1.4) % 1;
  ringEl.setAttribute('r', (28 + wave * 14).toFixed(1));
  ringEl.style.opacity = ((1 - wave) * 0.7).toFixed(3);
}
```

## Visualization Playbook by Scene Type

- **Before → After**: Two side-by-side SVG mini-graphs (or one graph that morphs): fade/strike removed edges in red while drawing new edges in green with a traveling packet.
- **Options Considered (Why Picked vs. Left Out)**: 2–4 compact visual cards side by side, each with a tiny icon/diagram and 1–2 short trade-off pills (`Fast`, `No DB migration`, `Fails offline`). Animate an SVG red X / strike-through over each rejected card on its beat, then highlight the winning option with a green check and gold ring.
- **Logic / Data Flow**: Connected SVG nodes with `drawSvgPath` connectors and `movePacketAlongPath` glowing dots illustrating happy paths, branches (e.g., cache hit vs. miss), and retries.
- **State Machine**: Circular/pill state nodes with directed curved SVG arrows, `pulseNode` on the active state, and a moving token transitioning between states in sync with the narration.

## Required Global Entrypoint

```js
window.renderBeat = function(
  sceneIdx,      // 0-based scene index matching #scene-<sceneIdx>
  beatIdx,       // 0-based beat index within the scene
  beatProgress,  // 0.0 -> 1.0 across the current beat
  sceneProgress, // 0.0 -> 1.0 across the current scene
  globalTime,    // elapsed seconds in the full video
  totalDuration, // total seconds in the full video
  captionText    // exact sentence currently being spoken
) { /* update active scene, spotlighting, captions, and SVG animations */ };
```
