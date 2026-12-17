"""The committed G70 car model is what scripts/car3d_g70.py makes, on every run; no Android or vehicle required."""
import os
from pathlib import Path
import subprocess
import sys
import unittest

ROOT = Path(__file__).resolve().parents[1]


class G70ModelTests(unittest.TestCase):
    def test_committed_assets_are_the_generators_output(self):
        for seed in ("1", "2"):   # nothing may depend on hash order
            with self.subTest(seed=seed):
                result = subprocess.run([sys.executable, str(ROOT / "scripts/car3d_g70.py"), "--check"], capture_output=True, text=True,
                                        env=dict(os.environ, PYTHONHASHSEED=seed))
                self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_same_bytes_on_every_run(self):
        sys.path.insert(0, str(ROOT / "scripts"))
        try:
            import car3d_g70
        finally:
            sys.path.pop(0)
        first, _ = car3d_g70.outputs()
        second, triangles = car3d_g70.outputs()
        self.assertEqual(first, second)
        self.assertLess(triangles, 40000)


if __name__ == "__main__":
    unittest.main()
