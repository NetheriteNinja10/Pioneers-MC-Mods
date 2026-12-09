#!/usr/bin/env python3
"""Points client-pins.json at a mod release, so the launcher installs it without being updated.

    python scripts/pin-client.py utility-0.5.2        (or renderer-0.8.0)

Needs the GitHub CLI (`gh`). For every component of the list that belongs to the release's mod, the jar of that
release with the same ending (mc1.21.1, mc1.21.1-neoforge, ...) replaces it: new file name, URL, SHA-1 and size.
Prints what changed; changes nothing when the release has no matching jar.
"""
import hashlib
import json
import re
import subprocess
import sys
import urllib.request
from pathlib import Path

LIST = Path(__file__).resolve().parent.parent / "client-pins.json"
REPO = "NetheriteNinja10/Pioneers-MC-Mods"


def ending(name: str, kind: str) -> str | None:
    """mc1.21.1 from pioneers-utility-0.5.2-mc1.21.1.jar"""
    m = re.fullmatch(rf"pioneers-{kind}-\d+(?:\.\d+)*-(mc.+)\.jar", name)
    return m.group(1) if m else None


def main(tag: str) -> int:
    m = re.fullmatch(r"(utility|renderer)-\d+(?:\.\d+)*", tag)
    if not m:
        print("tag must look like utility-0.5.2 or renderer-0.8.0")
        return 2
    kind = m.group(1)
    out = subprocess.run(["gh", "release", "view", tag, "--repo", REPO, "--json", "assets"], capture_output=True,
                         text=True, check=True).stdout
    assets = {}
    for a in json.loads(out)["assets"]:
        e = ending(a["name"], kind)
        if e:
            assets[e] = a
    data = json.loads(LIST.read_text(encoding="utf-8"))
    changed = 0
    for t in data["targets"]:
        for c in t["components"]:
            if c["id"] != f"pioneers-{kind}":
                continue
            e = ending(c["file"], kind)
            a = assets.get(e)
            if not a or a["name"] == c["file"]:
                continue
            url = f"https://github.com/{REPO}/releases/download/{tag}/{a['name']}"
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "PioneersMC"})) as r:
                body = r.read()
            if len(body) != a["size"]:
                raise SystemExit(f"{a['name']}: downloaded {len(body)} bytes, the release says {a['size']}")
            print(f"{t['mc']} {t['loader']}: {c['file']} -> {a['name']}")
            c.update(file=a["name"], url=url, sha1=hashlib.sha1(body).hexdigest(), size=len(body))
            changed += 1
    if changed:
        LIST.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    print(f"{changed} component(s) updated")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]) if len(sys.argv) == 2 else 2)
