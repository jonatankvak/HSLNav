#!/usr/bin/env python3
"""Reads an HSLNav JSONL field recording as a human-readable timeline."""

from __future__ import annotations

from collections import Counter
from datetime import datetime, timezone
import json
import signal
import sys

signal.signal(signal.SIGPIPE, signal.SIG_DFL)


def fmt_ts(ms: int) -> str:
    dt = datetime.fromtimestamp(ms / 1000.0, tz=timezone.utc).astimezone()
    return dt.strftime("%H:%M:%S.%f")[:-3]


def summarize(event: dict) -> str | None:
    t = event.get("type")
    if t == "app_start":
        exit_info = f" lastExit={event.get('lastExitReason')}" if event.get("lastExitReason") else ""
        return (
            f"APP START v{event.get('versionName')}({event.get('versionCode')}) "
            f"debug={event.get('isDebug')} {event.get('device')} SDK {event.get('sdkInt')}{exit_info}"
        )
    if t == "lifecycle":
        screen = f" -> {event.get('screen')}" if event.get("screen") else ""
        return f"LIFECYCLE {event.get('state')}{screen}"
    if t == "mark":
        parts = [
            p
            for p in (
                event.get("note"),
                f"journey={event.get('ongoingJourneyId')}" if event.get("ongoingJourneyId") else None,
                f"phase={event.get('ongoingPhase')}" if event.get("ongoingPhase") else None,
            )
            if p
        ]
        detail = f" ({', '.join(parts)})" if parts else ""
        return f"*** PROBLEM MARKED on {event.get('screen')}{detail} ***"
    if t == "crash":
        return f"!!! CRASH [{event.get('thread')}] {event.get('exceptionClass')}: {event.get('message')}"
    if t == "location_status":
        detail = f" ({event.get('detail')})" if event.get("detail") else ""
        return f"LOCATION {event.get('kind')}{detail}"
    if t == "location_raw" and not event.get("accepted"):
        return (
            f"LOCATION REJECTED reason={event.get('rejectReason')} "
            f"acc={event.get('accuracyM')}m mock={event.get('isMock')} precise={event.get('precise')}"
        )
    if t == "vehicle_feed":
        detail = f" ({event.get('detail')})" if event.get("detail") else ""
        return f"FEED {event.get('event')}{detail}"
    if t == "trip_lookup":
        stops = len(event.get("stops") or [])
        err = f" err={event.get('error')}" if event.get("error") else ""
        return f"TRIP {event.get('outcome')} route={event.get('routeId')} trip={event.get('tripId')} stops={stops}{err}"
    if t == "request_result" and event.get("outcome") not in ("remote_ok", "cache_fresh"):
        return f"API {event.get('api')} {event.get('outcome')} target={event.get('target')} cause={event.get('cause')}"
    if t == "offline_period":
        return f"OFFLINE isOffline={event.get('isOffline')} periods={event.get('periodCount')}"
    if t == "ongoing_event":
        detail = f" ({event.get('detail')})" if event.get("detail") else ""
        return f"ONGOING {event.get('action')} phase={event.get('phase')}{detail}"
    if t == "ride_match":
        rides = event.get("rides") or []
        rejected = event.get("rejected") or []
        if rides or rejected:
            ride_desc = ", ".join(
                f"{r.get('status')}:{'/'.join(o.get('routeName') or '?' for o in r.get('options', []))}"
                for r in rides
            )
            rej_desc = ", ".join(f"{r.get('routeName') or '?'}:{r.get('reason')}" for r in rejected)
            return (
                f"MATCH [{event.get('phase')}] {event.get('elapsedMs')}ms "
                f"fixes={event.get('fixCount')} sightings={event.get('sightingCount')} "
                f"rides=[{ride_desc}] rejected=[{rej_desc}]"
            )
    return None


def main() -> int:
    if len(sys.argv) < 2:
        print("Usage: read_field_recording.py <recording.jsonl> [--all]", file=sys.stderr)
        return 1
    path = sys.argv[1]
    show_all = "--all" in sys.argv[2:]
    counts: Counter[str] = Counter()
    bad_lines = 0
    with open(path, "r", encoding="utf-8") as fh:
        for line_no, raw in enumerate(fh, start=1):
            raw = raw.strip()
            if not raw:
                continue
            try:
                event = json.loads(raw)
            except json.JSONDecodeError:
                bad_lines += 1
                print(f"[line {line_no}] <malformed JSON>")
                continue
            event_type = event.get("type", "unknown")
            counts[event_type] += 1
            line = summarize(event)
            if line is not None:
                print(f"{fmt_ts(event.get('ts', 0))}  {line}")
            elif show_all:
                print(f"{fmt_ts(event.get('ts', 0))}  {event_type}: {raw}")

    print("\n--- Summary ---")
    for key, count in sorted(counts.items()):
        print(f"  {key}: {count}")
    if bad_lines:
        print(f"  malformed_lines: {bad_lines}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
