import importlib.util
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location("body_diff", ROOT / "apps/g70probe/tools/body_diff.py")
body_diff = importlib.util.module_from_spec(spec)
spec.loader.exec_module(body_diff)


def frame(items):
    body = bytearray(body_diff.HEADER) + bytes((0xc7, len(items), 0))
    for function, value in items:
        body += bytes((function, len(value))) + bytes(value)
    body += bytes(263 - len(body))
    x = 0
    for b in body:
        x ^= b
    return bytes(body) + bytes((x,))


class BodyDiffTest(unittest.TestCase):
    def stream(self, frames=400, noise=b""):
        """40 s: a door bit (function 0x41 byte 1 bit 3) set from 12 s to 25 s, beside a counter and an engine reading."""
        out = bytearray()
        for i in range(frames):
            t = 40.0 * i / frames
            door = bytes((0x10, 0x08 if 12 <= t < 25 else 0x00, 0x00))
            out += frame([(0x41, door), (0x0b, bytes(((i * 3) & 255, (i * 7) & 255))), (0x20, bytes((i & 1,)))])
            if i == 200:
                out += noise
        return bytes(out)

    def test_finds_only_the_bit_that_follows_the_action(self):
        self.assertEqual(body_diff.candidates(self.stream(), 10, 24, 40), [(0x41, 3, 1, 3, 1, 110, 230)])

    def test_resynchronises_after_a_damaged_stretch(self):
        found = body_diff.candidates(self.stream(noise=b"\xff\x0b\x8e garbage"), 10, 24, 40)
        self.assertEqual([c[:5] for c in found], [(0x41, 3, 1, 3, 1)])

    def test_rejects_a_frame_with_a_bad_checksum_or_size(self):
        good = frame([(0x41, b"\x01")])
        self.assertEqual(body_diff.entries(good), [(0x41, b"\x01")])
        self.assertIsNone(body_diff.entries(good[:-1] + bytes((good[-1] ^ 1,))))
        self.assertIsNone(body_diff.entries(frame([(0x41, b"")])))

    def test_reads_the_steps_file(self):
        self.assertEqual(body_diff.steps("action door_fl\nopen 10\nclose 24\nduration 41\n"), ("door_fl", 10.0, 24.0, 41.0))


if __name__ == "__main__":
    unittest.main()
