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

def validate(catalog, targets, preview=False):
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
            host, pattern = (("github.com", r"/saymuC/spotify-mod/actions") if name == "github" else ("", r"(?!)")) if preview else LINKS.get(name, ("", r"(?!)"))
            parsed = urlsplit(url)
            if parsed.scheme != "https" or parsed.netloc != host or parsed.query or parsed.fragment or not re.fullmatch(pattern, parsed.path) or any(p in (".", "..") for p in parsed.path.split("/")):
                raise ValueError("Invalid release URL")

if __name__ == "__main__":
    targets = json.loads((ROOT / "distribution/targets.json").read_text(encoding="utf-8"))["targets"]
    version = next(line.split("=", 1)[1].strip() for line in (ROOT / "gradle.properties").read_text(encoding="utf-8").splitlines() if line.startswith("mod_version="))
    for name, preview in (("updates.json", False), ("updates-preview.json", True)):
        file = ROOT / "distribution" / name
        if file.stat().st_size > 32768:
            raise ValueError("Update catalog too large")
        catalog = json.loads(file.read_text(encoding="utf-8"))
        validate(catalog, targets, preview)
        if preview and catalog["enabled"] and ({r["target"] for r in catalog["releases"]} != {t["id"] for t in targets} or any(r["version"] != version for r in catalog["releases"])):
            raise ValueError("Preview versions must match mod_version for both targets")
    print("PASS: public update manifest matches the supported distribution targets")
