#!/usr/bin/env python3
"""Find the hscan_mux bits that follow one body action (a door, the boot, the bonnet, a window).

    python3 apps/g70probe/tools/body_diff.py CAPTURE_FOLDER...

Each folder comes from `./run-probe.sh body`: g70_hscan.bin (the raw stream) and steps.txt (when the action was open).
The stream has no clock, so a frame's time is its position in the file times the capture's length. A bit is reported
when it holds one value while the action is open and the other value while it is closed, in at least 90 % of the frames
of each. Counters and readings that move on their own do not pass that. The list is candidates to confirm with a second
capture, not a decoded signal.
"""
import sys
from collections import defaultdict
from pathlib import Path

FRAME, HEADER = 264, bytes((255, 11, 142, 1, 139, 199, 1, 0))
MARGIN = 3.0   # seconds ignored after each cue: the hand needs that long, and the cue's second is rounded


def entries(frame):
    """[(function, bytes)] of one 264-byte frame, or None (the container apps/g70probe/tools/G70HscanScan.java checks)."""
    if len(frame) != FRAME or frame[:8] != HEADER or frame[8] != 0xc7:   # the one batch kind the app decodes
        return None
    x = 0
    for b in frame:
        x ^= b
    count, at, out = frame[9] | frame[10] << 8, 11, []
    if x or count > 84:
        return None
    for _ in range(count):
        if at + 2 > 263:
            return None
        function, size = frame[at], frame[at + 1]
        if not 1 <= size <= 8 or at + 2 + size > 263:
            return None
        out.append((function, frame[at + 2:at + 2 + size]))
        at += 2 + size
    return out


def frames(data):
    """Frames from the stream, resynchronising on the header after a damaged stretch."""
    at = data.find(HEADER)
    while 0 <= at <= len(data) - FRAME:
        found = entries(data[at:at + FRAME])
        if found is None:
            at = data.find(HEADER, at + 1)
        else:
            yield at, found
            at += FRAME


def steps(text):
    values = dict(line.split(None, 1) for line in text.splitlines() if line.strip())
    return values["action"].strip(), float(values["open"]), float(values["close"]), float(values["duration"])


def candidates(data, opened, closed, duration):
    """[(function, size, byte, bit, value while open, frames open, frames closed)]"""
    seen = defaultdict(lambda: [[], []])   # (function, size) -> [values while closed, values while open]
    for at, found in frames(data):
        t = duration * at / len(data)
        if opened + MARGIN <= t < closed:
            state = 1
        elif t < opened or t >= closed + MARGIN:
            state = 0
        else:
            continue
        for function, value in found:
            seen[function, len(value)][state].append(value)
    out = []
    for (function, size), (shut, wide) in sorted(seen.items()):
        if len(shut) < 5 or len(wide) < 5:
            continue
        for byte in range(size):
            for bit in range(8):
                closed_share = sum(v[byte] >> bit & 1 for v in shut) / len(shut)
                open_share = sum(v[byte] >> bit & 1 for v in wide) / len(wide)
                if abs(open_share - closed_share) >= 0.9:
                    out.append((function, size, byte, bit, int(open_share > closed_share), len(wide), len(shut)))
    return out


def main(folders):
    for folder in map(Path, folders):
        try:
            action, opened, closed, duration = steps((folder / "steps.txt").read_text(encoding="utf-8"))
            data = (folder / "g70_hscan.bin").read_bytes()
        except (OSError, KeyError, ValueError) as error:
            print("%s: skipped (%s)" % (folder.name, error))
            continue
        found = candidates(data, opened, closed, duration)
        print("%s  (%s, %d bytes, %.0f s)" % (action, folder.name, len(data), duration))
        for function, size, byte, bit, value, wide, shut in found:
            print("   function 0x%02x (size %d) byte %d bit %d: %d while open, %d while closed   [%d / %d frames]"
                  % (function, size, byte, bit, value, 1 - value, wide, shut))
        if not found:
            print("   nothing follows this action in hscan_mux")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1:])
