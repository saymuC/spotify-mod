#!/usr/bin/env python3
"""Validate the public notification catalog against distribution targets. No network or publishing."""
import json
import pathlib
import re
from urllib.parse import urlsplit

ROOT = pathlib.Path(__file__).resolve().parents[1]
VERSION = re.compile(r"(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})")
LINKS = {
    "modrinth": ("modrinth.com", r"/mod/[A-Za-z0-9_-]+/?"),
    "curseforge": ("www.curseforge.com", r"/minecraft/mc-mods/[A-Za-z0-9_-]+/?"),
    "github": ("github.com", r"/saymuC/spotify-mod/releases(?:/tag/[A-Za-z0-9._-]+)?/?"),
}

def validate(catalog, targets):
    if set(catalog) != {"schema", "enabled", "releases"} or type(catalog["schema"]) is not int or catalog["schema"] != 1 or type(catalog["enabled"]) is not bool:
        raise ValueError("Invalid catalog schema")
    if not isinstance(catalog["releases"], list) or catalog["enabled"] != bool(catalog["releases"]):
        raise ValueError("Enabled catalog must contain releases; disabled catalog must be empty")
    seen = set()
    channels = {t["id"]: t["channel"] for t in targets}
    for release in catalog["releases"]:
        if set(release) != {"target", "channel", "version", "links"}:
            raise ValueError("Invalid release fields")
        target = release["target"]
        if target in seen or channels.get(target) != release["channel"] or target not in channels:
            raise ValueError("Unknown/duplicate target or wrong channel")
        seen.add(target)
        if not VERSION.fullmatch(release["version"]) or not isinstance(release["links"], dict) or not release["links"]:
            raise ValueError("Invalid version or missing links")
        for name, url in release["links"].items():
            host, pattern = LINKS.get(name, ("", r"(?!)"))
            parsed = urlsplit(url)
            if parsed.scheme != "https" or parsed.netloc != host or parsed.query or parsed.fragment or not re.fullmatch(pattern, parsed.path) or any(p in (".", "..") for p in parsed.path.split("/")):
                raise ValueError("Invalid release URL")

if __name__ == "__main__":
    file = ROOT / "distribution/updates.json"
    if file.stat().st_size > 32768:
        raise ValueError("Update catalog too large")
    validate(json.loads(file.read_text(encoding="utf-8")), json.loads((ROOT / "distribution/targets.json").read_text(encoding="utf-8"))["targets"])
    print("PASS: public update manifest matches the supported distribution targets")
