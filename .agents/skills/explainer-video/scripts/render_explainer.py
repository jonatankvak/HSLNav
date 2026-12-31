#!/usr/bin/env python3
"""
Reusable beat-synced neural-voice explainer video renderer.

Inputs:
  --stage       Path to HTML5 stage implementing window.renderBeat(...)
  --script      Path to scenes JSON: [{"id": 0, "title": "...", "beats": ["...", ...]}]
  --out         Final MP4 path (required unless --preview-only)
  --work-dir    Scratch directory for audio clips, segments, previews, and timeline.json

Features:
  - Neural TTS via `uvx --from edge-tts edge-tts` (with automatic retry & voice fallback)
  - Exact frame-locked A/V sync per beat with natural breath pauses
  - Parallel Playwright Chrome tabs + CDP Emulation.setDeviceMetricsOverride(1280x720)
  - Universal H.264 yuv420p + 44.1kHz stereo AAC + faststart MP4 output
  - Fast --preview-only mode and --reuse-audio mode for rapid visual iteration
"""

from __future__ import annotations

import argparse
import asyncio
import base64
import json
import shutil
import subprocess
import sys
import time
from pathlib import Path

DEFAULT_CHROME_CANDIDATES = [
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/Applications/Chromium.app/Contents/MacOS/Chromium",
    "/usr/bin/google-chrome",
    "/usr/bin/chromium",
    "/usr/bin/chromium-browser",
]


def find_chrome(explicit: str | None) -> str:
    if explicit:
        return explicit
    for candidate in DEFAULT_CHROME_CANDIDATES:
        if Path(candidate).exists():
            return candidate
    for name in ("google-chrome", "chromium", "chromium-browser"):
        found = shutil.which(name)
        if found:
            return found
    raise FileNotFoundError(
        "Chrome/Chromium executable not found. Pass --chrome /path/to/chrome."
    )


def probe_duration(path: Path) -> float:
    out = subprocess.check_output(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(path),
        ],
        text=True,
    ).strip()
    return float(out)


async def synth_one_beat(
    sid: int,
    bid: int,
    total_beats_in_scene: int,
    text: str,
    voice: str,
    rate: str,
    fps: int,
    audio_dir: Path,
    sem: asyncio.Semaphore,
):
    mp3 = audio_dir / f"s{sid}_b{bid}.mp3"
    wav = audio_dir / f"s{sid}_b{bid}.wav"
    fallback_voices = [voice, "en-US-ChristopherNeural", "en-US-GuyNeural", "en-US-AriaNeural"]
    # Deduplicate preserving order
    tried_voices = list(dict.fromkeys(fallback_voices))

    async with sem:
        last_err = ""
        ok = False
        for v in tried_voices:
            for attempt in range(2):
                proc = await asyncio.create_subprocess_exec(
                    "uvx",
                    "--from",
                    "edge-tts",
                    "edge-tts",
                    "--voice",
                    v,
                    f"--rate={rate}",
                    "--text",
                    text,
                    "--write-media",
                    str(mp3),
                    stdout=asyncio.subprocess.DEVNULL,
                    stderr=asyncio.subprocess.PIPE,
                )
                _, err = await proc.communicate()
                if proc.returncode == 0 and mp3.exists() and mp3.stat().st_size > 1000:
                    ok = True
                    if v != voice:
                        print(f"  [note] s{sid}_b{bid} fell back to {v}", flush=True)
                    break
                last_err = err.decode(errors="replace").strip()
                await asyncio.sleep(1.2)
            if ok:
                break
        if not ok:
            raise RuntimeError(f"edge-tts failed for s{sid}_b{bid}: {last_err}")

    is_first = bid == 0
    is_last = bid == total_beats_in_scene - 1
    lead_ms = 280 if is_first else 80
    tail_s = 0.72 if is_last else 0.34

    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-i",
            str(mp3),
            "-af",
            f"adelay={lead_ms}|{lead_ms},apad=pad_dur={tail_s},aresample=44100",
            "-ac",
            "2",
            "-c:a",
            "pcm_s16le",
            str(wav),
        ],
        check=True,
    )
    dur = probe_duration(wav)
    frames = max(1, int(round(dur * fps)))
    exact_dur = frames / fps
    exact_wav = audio_dir / f"s{sid}_b{bid}_exact.wav"
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-i",
            str(wav),
            "-af",
            f"apad,atrim=0:{exact_dur:.6f}",
            "-ac",
            "2",
            "-ar",
            "44100",
            "-c:a",
            "pcm_s16le",
            str(exact_wav),
        ],
        check=True,
    )
    return sid, bid, exact_wav, exact_dur, frames


async def generate_all_audio(scenes: list, voice: str, rate: str, fps: int, work_dir: Path):
    audio_dir = work_dir / "audio"
    audio_dir.mkdir(parents=True, exist_ok=True)
    sem = asyncio.Semaphore(5)
    tasks = [
        synth_one_beat(
            scene["id"],
            bid,
            len(scene["beats"]),
            text,
            voice,
            rate,
            fps,
            audio_dir,
            sem,
        )
        for scene in scenes
        for bid, text in enumerate(scene["beats"])
    ]
    results = await asyncio.gather(*tasks)
    by_key = {(sid, bid): (wav, dur, frames) for sid, bid, wav, dur, frames in results}

    timeline = []
    all_wavs = []
    cur = 0.0
    for scene in scenes:
        sid = scene["id"]
        scene_start = cur
        scene_beats = []
        scene_frames = 0
        for bid, text in enumerate(scene["beats"]):
            wav, dur, frames = by_key[(sid, bid)]
            all_wavs.append(wav)
            scene_beats.append(
                {
                    "bid": bid,
                    "text": text,
                    "start_in_scene": cur - scene_start,
                    "duration": dur,
                    "frames": frames,
                }
            )
            cur += dur
            scene_frames += frames
        timeline.append(
            {
                "id": sid,
                "title": scene.get("title", f"Scene {sid}"),
                "start": scene_start,
                "duration": cur - scene_start,
                "frames": scene_frames,
                "beats": scene_beats,
            }
        )

    concat_txt = audio_dir / "concat.txt"
    concat_txt.write_text("\n".join(f"file '{w.resolve()}'" for w in all_wavs))
    full_audio = audio_dir / "narration.m4a"
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-f",
            "concat",
            "-safe",
            "0",
            "-i",
            str(concat_txt),
            "-af",
            "loudnorm=I=-16:TP=-1.5:LRA=11",
            "-c:a",
            "aac",
            "-ar",
            "44100",
            "-b:a",
            "160k",
            str(full_audio),
        ],
        check=True,
    )
    (work_dir / "timeline.json").write_text(json.dumps(timeline, indent=2))
    return timeline, cur, full_audio


async def render_previews(stage_html: Path, scenes: list, work_dir: Path, chrome_path: str):
    from playwright.async_api import async_playwright

    prev_dir = work_dir / "previews"
    prev_dir.mkdir(parents=True, exist_ok=True)
    clip = {"x": 0, "y": 0, "width": 1280, "height": 720, "scale": 1}

    async with async_playwright() as p:
        browser = await p.chromium.launch(
            executable_path=chrome_path,
            headless=True,
            args=["--window-size=1280,840"],
        )
        context = await browser.new_context(
            viewport={"width": 1280, "height": 720},
            device_scale_factor=1,
        )
        page = await context.new_page()
        await page.goto(stage_html.resolve().as_uri(), wait_until="load")
        await page.evaluate("() => document.fonts.ready")
        cdp = await context.new_cdp_session(page)
        await cdp.send(
            "Emulation.setDeviceMetricsOverride",
            {"width": 1280, "height": 720, "deviceScaleFactor": 1, "mobile": False},
        )

        # Every beat in the middle and at the end: most faults appear between beats.
        beats = [(s["id"], bid, text) for s in scenes for bid, text in enumerate(s["beats"])]
        seconds_per_beat = 8.0
        total_est = len(beats) * seconds_per_beat
        shots = []
        for index, (sid, bid, caption) in enumerate(beats):
            for moment in (0.45, 0.97):
                await page.evaluate(
                    "([s, b, bp, sp, gt, td, cap]) => window.renderBeat(s, b, bp, sp, gt, td, cap)",
                    [sid, bid, moment, moment, (index + moment) * seconds_per_beat, total_est, caption],
                )
                shot = await cdp.send("Page.captureScreenshot", {"format": "png", "clip": clip})
                out_png = prev_dir / f"beat_s{sid}_b{bid}_{int(moment * 100)}.png"
                out_png.write_bytes(base64.b64decode(shot["data"]))
                shots.append(out_png)

        await browser.close()

    # Small tiles on shared sheets cost a reviewing model far less than one image per beat.
    tiles_per_sheet = 36
    sheets = []
    for start in range(0, len(shots), tiles_per_sheet):
        chunk = shots[start : start + tiles_per_sheet]
        listing = prev_dir / "sheet.txt"
        listing.write_text("\n".join(f"file '{shot.resolve()}'" for shot in chunk))
        sheet = prev_dir / f"sheet_{len(sheets) + 1}.png"
        rows = -(-len(chunk) // 4)
        subprocess.run(
            ["ffmpeg", "-y", "-v", "error", "-f", "concat", "-safe", "0", "-i", str(listing),
             "-vf", f"scale=480:-1,tile=4x{rows}:padding=5", "-frames:v", "1", str(sheet)],
            check=True,
        )
        sheets.append(sheet)
    print(f"Saved {len(shots)} beat previews. Review these sheets:", flush=True)
    for sheet in sheets:
        print(f"  {sheet}", flush=True)


async def render_scene(
    browser,
    stage_html: Path,
    scene_info: dict,
    total_duration: float,
    fps: int,
    seg_dir: Path,
    frames_dir: Path,
    sem: asyncio.Semaphore,
):
    async with sem:
        sid = scene_info["id"]
        scene_start = scene_info["start"]
        total_scene_frames = scene_info["frames"]
        seg_mp4 = seg_dir / f"seg_{sid}.mp4"
        t0 = time.time()

        context = await browser.new_context(
            viewport={"width": 1280, "height": 720},
            device_scale_factor=1,
        )
        page = await context.new_page()
        await page.goto(stage_html.resolve().as_uri(), wait_until="load")
        await page.evaluate("() => document.fonts.ready")
        cdp = await context.new_cdp_session(page)
        await cdp.send(
            "Emulation.setDeviceMetricsOverride",
            {"width": 1280, "height": 720, "deviceScaleFactor": 1, "mobile": False},
        )

        ffmpeg_cmd = [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-f",
            "image2pipe",
            "-vcodec",
            "mjpeg",
            "-r",
            str(fps),
            "-i",
            "-",
            "-vf",
            "scale=1280:720:in_range=full:out_range=tv,format=yuv420p",
            "-c:v",
            "libx264",
            "-preset",
            "fast",
            "-crf",
            "19",
            "-pix_fmt",
            "yuv420p",
            "-color_range",
            "tv",
            str(seg_mp4),
        ]
        proc = subprocess.Popen(ffmpeg_cmd, stdin=subprocess.PIPE)
        clip = {"x": 0, "y": 0, "width": 1280, "height": 720, "scale": 1}

        frame_cursor = 0
        try:
            for beat in scene_info["beats"]:
                bid = beat["bid"]
                b_frames = beat["frames"]
                caption = beat["text"]
                for bf in range(b_frames):
                    beat_p = bf / max(1, b_frames - 1)
                    scene_p = frame_cursor / max(1, total_scene_frames - 1)
                    global_t = scene_start + (frame_cursor / fps)
                    await page.evaluate(
                        "([s, b, bp, sp, gt, td, cap]) => window.renderBeat(s, b, bp, sp, gt, td, cap)",
                        [sid, bid, beat_p, scene_p, global_t, total_duration, caption],
                    )
                    shot = await cdp.send(
                        "Page.captureScreenshot",
                        {"format": "jpeg", "quality": 92, "clip": clip},
                    )
                    jpg_bytes = base64.b64decode(shot["data"])
                    proc.stdin.write(jpg_bytes)
                    if bid == len(scene_info["beats"]) - 1 and bf == int(b_frames * 0.5):
                        (frames_dir / f"scene_{sid}.jpg").write_bytes(jpg_bytes)
                    frame_cursor += 1
        finally:
            proc.stdin.close()
            rc = proc.wait()
            await context.close()

        if rc != 0:
            raise RuntimeError(f"ffmpeg exited {rc} on scene {sid}")
        print(f"  Scene {sid} done ({total_scene_frames} frames in {time.time() - t0:.1f}s)", flush=True)
        return sid, seg_mp4


async def run(args):
    stage_html = Path(args.stage)
    script_json = Path(args.script)
    work_dir = Path(args.work_dir)
    work_dir.mkdir(parents=True, exist_ok=True)
    chrome_path = find_chrome(args.chrome)
    scenes = json.loads(script_json.read_text())

    if args.preview_only:
        await render_previews(stage_html, scenes, work_dir, chrome_path)
        return

    if not args.out:
        raise ValueError("--out is required unless --preview-only is set.")
    out_video = Path(args.out)
    out_video.parent.mkdir(parents=True, exist_ok=True)

    t0 = time.time()
    timeline_path = work_dir / "timeline.json"
    full_audio = work_dir / "audio" / "narration.m4a"

    if args.reuse_audio and timeline_path.exists() and full_audio.exists():
        print("[1/3] Reusing existing narration audio & timeline...", flush=True)
        timeline = json.loads(timeline_path.read_text())
        total_duration = sum(s["duration"] for s in timeline)
    else:
        beat_count = sum(len(s["beats"]) for s in scenes)
        print(f"[1/3] Synthesizing {beat_count} neural voice beats ({args.voice}, rate {args.rate})...", flush=True)
        timeline, total_duration, full_audio = await generate_all_audio(
            scenes, args.voice, args.rate, args.fps, work_dir
        )
        print(
            f"      Audio ready: {total_duration:.2f}s ({sum(s['frames'] for s in timeline)} frames) in {time.time() - t0:.1f}s",
            flush=True,
        )

    seg_dir = work_dir / "segments"
    frames_dir = work_dir / "frames"
    seg_dir.mkdir(parents=True, exist_ok=True)
    frames_dir.mkdir(parents=True, exist_ok=True)

    print(f"[2/3] Rendering {len(timeline)} scenes ({args.concurrency} concurrent tabs)...", flush=True)
    t_r = time.time()
    sem = asyncio.Semaphore(args.concurrency)
    from playwright.async_api import async_playwright

    async with async_playwright() as p:
        browser = await p.chromium.launch(
            executable_path=chrome_path,
            headless=True,
            args=["--window-size=1280,840"],
        )
        results = await asyncio.gather(
            *[
                render_scene(
                    browser,
                    stage_html,
                    s,
                    total_duration,
                    args.fps,
                    seg_dir,
                    frames_dir,
                    sem,
                )
                for s in timeline
            ]
        )
        await browser.close()
    print(f"      Rendered all scenes in {time.time() - t_r:.1f}s", flush=True)

    seg_map = dict(results)
    concat_file = seg_dir / "concat_video.txt"
    concat_file.write_text(
        "\n".join(f"file '{seg_map[s['id']].resolve()}'" for s in timeline)
    )

    print("[3/3] Muxing final MP4...", flush=True)
    subprocess.run(
        [
            "ffmpeg",
            "-y",
            "-v",
            "error",
            "-f",
            "concat",
            "-safe",
            "0",
            "-i",
            str(concat_file),
            "-i",
            str(full_audio),
            "-c:v",
            "copy",
            "-c:a",
            "copy",
            "-movflags",
            "+faststart",
            "-shortest",
            str(out_video),
        ],
        check=True,
    )
    size_mb = out_video.stat().st_size / (1024 * 1024)
    if args.max_mb and size_mb > args.max_mb:
        print(
            f"[4/4] Size {size_mb:.2f} MB exceeds --max-mb {args.max_mb}; compressing for web/GitHub...",
            flush=True,
        )
        compressed = work_dir / "compressed.mp4"
        for fps_cap, crf, ab in [(15, 27, "64k"), (15, 29, "56k"), (12, 30, "48k")]:
            subprocess.run(
                [
                    "ffmpeg",
                    "-y",
                    "-v",
                    "error",
                    "-i",
                    str(out_video),
                    "-r",
                    str(fps_cap),
                    "-c:v",
                    "libx264",
                    "-preset",
                    "slow",
                    "-crf",
                    str(crf),
                    "-tune",
                    "stillimage",
                    "-g",
                    str(fps_cap * 10),
                    "-pix_fmt",
                    "yuv420p",
                    "-c:a",
                    "aac",
                    "-ar",
                    "44100",
                    "-ac",
                    "1",
                    "-b:a",
                    ab,
                    "-movflags",
                    "+faststart",
                    str(compressed),
                ],
                check=True,
            )
            new_mb = compressed.stat().st_size / (1024 * 1024)
            print(f"      Try ({fps_cap}fps, crf={crf}, audio={ab}): {new_mb:.2f} MB", flush=True)
            if new_mb <= args.max_mb:
                shutil.move(str(compressed), str(out_video))
                size_mb = new_mb
                break
        else:
            shutil.move(str(compressed), str(out_video))
            size_mb = out_video.stat().st_size / (1024 * 1024)

    print(f"DONE! {out_video} ({size_mb:.2f} MB) in {time.time() - t0:.1f}s", flush=True)
    print("Chapters:", flush=True)
    for s in timeline:
        m, sec = divmod(int(s["start"]), 60)
        print(f"  {m}:{sec:02d} — {s['title']}", flush=True)


def parse_args():
    p = argparse.ArgumentParser(description="Render a beat-synced narrated explainer MP4.")
    p.add_argument("--stage", required=True, help="Path to stage.html")
    p.add_argument("--script", required=True, help="Path to scenes.json")
    p.add_argument("--work-dir", required=True, help="Scratch directory for intermediate files")
    p.add_argument("--out", help="Output .mp4 path (required unless --preview-only)")
    p.add_argument("--voice", default="en-US-ChristopherNeural", help="edge-tts neural voice")
    p.add_argument("--rate", default="-4%", help="edge-tts speech rate (e.g. -4%%, +0%%, +8%%)")
    p.add_argument("--fps", type=int, default=24, help="Frames per second (default: 24)")
    p.add_argument(
        "--max-mb",
        type=float,
        default=None,
        help="Auto-compress if MP4 exceeds this size in MB (use 9.5 for GitHub free-tier --attach)",
    )
    p.add_argument("--concurrency", type=int, default=4, help="Parallel Chrome tabs (default: 4)")
    p.add_argument("--chrome", help="Explicit Chrome/Chromium binary path")
    p.add_argument("--preview-only", action="store_true", help="Capture every beat, write contact sheets, and exit")
    p.add_argument("--reuse-audio", action="store_true", help="Reuse work-dir audio & timeline")
    return p.parse_args()


if __name__ == "__main__":
    asyncio.run(run(parse_args()))
