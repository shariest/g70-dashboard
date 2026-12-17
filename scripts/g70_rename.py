#!/usr/bin/env python3
"""Rename the upstream (Veloster N Dashboard) names to this fork's Genesis G70 names in every tracked text file.

Idempotent: a second run changes nothing. After merging a newer upstream, run it on the upstream side first
(a branch at the upstream tag), then merge that branch, so both sides carry the same names.
It renames identifiers, file names and app names only. It never rewrites a sentence about what was checked on which
car, and it leaves the licence, third_party and the art receipts alone.

  python3 scripts/g70_rename.py          rename
  python3 scripts/g70_rename.py --check  exit 1 and list the files a rename would change
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
KEEP = ("LICENSE", "docs/G70.md", "docs/G70_ko.md", "third_party/", "apps/neondrive/art/", "apps/dashboard/assets/car3d/LICENSE.txt",
        "scripts/g70_rename.py")
B = r"(?<![A-Za-z0-9])"   # not inside a longer word
RULES = [(re.compile(a), b) for a, b in (
    (r"github\.com/reikop/veloster-n-dashboard/installer", "github.com/shariest/g70-dashboard/installer"),
    (r"com([./_])veloster", r"com\1github\1shariest\1g70"),
    (r"veloster\.local", "g70.local"),   # the phone web page's mDNS name
    (B + r"vn([-_])", r"g70\1"),
    (r"(?<![A-Za-z0-9_.])vn\.(?=[a-z])", "g70."),
    (r"-Dvn\.(?=[a-z])", "-Dg70."),   # a Java system property on a command line
    (B + r"vn(dashboard|Orig)", r"g70\1"),
    (B + r"VN([-_])", r"G70\1"),
    (B + r"VN(USB1|UPDATE|STEP|CarPlayHub)\b", r"G70\1"),
    (B + r"Vn(OsdBridge|Navi)", r"G70\1"),
    (B + r"N-(Dashboard|PAN|Web)\b", r"G70-\1"),
    (r'"NDashboard"', '"G70Dashboard"'),
    (r"(?<!벨로스터 )" + B + r"N ?계기판", "G70 계기판"),
    (r"(?<!Veloster )" + B + r"N ([Dd])ashboard", r"G70 \1ashboard"),
)]
# "N계기판설치.cmd" is a file name: no space there.
FIX = [(re.compile(r"G70 계기판설치\.cmd"), "G70계기판설치.cmd")]


def rename(text):
    for pattern, new in RULES + FIX:
        text = pattern.sub(new, text)
    return text


def main():
    check = "--check" in sys.argv[1:]
    names = subprocess.run(["git", "ls-files", "-z"], cwd=ROOT, check=True, stdout=subprocess.PIPE).stdout.decode().split("\0")
    changed = []
    for name in filter(None, names):
        if name.startswith(KEEP) or not (ROOT / name).is_file():
            continue
        target = rename(name)
        try:
            text = (ROOT / name).read_bytes().decode("utf-8")
        except UnicodeDecodeError:
            text = None   # a binary file: only its name can change
        new = None if text is None or "\0" in text else rename(text)
        if target == name and (new is None or new == text):
            continue
        changed.append(name)
        if check:
            continue
        if new is not None and new != text:
            (ROOT / name).write_bytes(new.encode("utf-8"))
        if target != name:
            (ROOT / target).parent.mkdir(parents=True, exist_ok=True)
            subprocess.run(["git", "mv", name, target], cwd=ROOT, check=True)
    print("%d file(s) %s" % (len(changed), "would change" if check else "renamed"))
    if check and changed:
        print("\n".join(changed))
        sys.exit(1)


if __name__ == "__main__":
    assert rename("com.veloster.dashboard vn-usb-update.zip N 계기판 Veloster N Dashboard 벨로스터 N 계기판 DEVNULL") == \
        "com.github.shariest.g70.dashboard g70-usb-update.zip G70 계기판 Veloster N Dashboard 벨로스터 N 계기판 DEVNULL"
    assert rename(rename("N-Dashboard-API17.apk vn.root VN_SERIAL")) == "G70-Dashboard-API17.apk g70.root G70_SERIAL"
    main()
