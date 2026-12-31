#!/usr/bin/env python3
"""Stage an offline, checksum-verified release bundle; never publishes or reads secrets."""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]


def version_of(root):
    for line in (root / "gradle.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith("mod_version="):
            version = line.split("=", 1)[1].strip()
            if not version or any(c not in "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ.-+" for c in version):
                raise ValueError("Invalid mod_version")
            return version
    raise ValueError("Missing mod_version")


def next_patch(version):
    """Preview the next version; does not allocate it or change any tracked file."""
    if not re.fullmatch(r"(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})", version):
        raise ValueError("Expected numeric MAJOR.MINOR.PATCH")
    major, minor, patch = map(int, version.split("."))
    if patch == 999_999_999:
        raise ValueError("Patch overflow; choose a new minor version")
    return f"{major}.{minor}.{patch + 1}"


def metadata_target(jar, target, version):
    """Reject development, wrong-loader, wrong-version, or wrong-JVM artifacts."""
    loader = target["loader"]
    game = target["minecraft"]
    limit = target["javaRuntime"] + 44
    with zipfile.ZipFile(jar) as z:
        names = set(z.namelist())
        if loader == "fabric":
            meta = json.loads(z.read("fabric.mod.json"))
            if "mcmod.info" in names or meta.get("id") != "spotify-mod":
                raise ValueError("Not the expected Fabric mod")
            if meta.get("version") != version:
                raise ValueError("Fabric mod version mismatch")
            declared = meta["depends"]["minecraft"]
            # The present targets are individually certified exact game versions.
            # Do not accidentally accept 1.21.111 as evidence of 1.21.11.
            if len(game) != 1 or declared not in (game[0], "~" + game[0], "=" + game[0]):
                raise ValueError("Fabric Minecraft version mismatch")
            if any(dep not in meta["depends"] for dep in target.get("requiredDependencies", [])):
                raise ValueError("Missing declared Fabric dependency")
            if not any(n.startswith("META-INF/jars/librespot-player-") and n.endswith(".jar") for n in names):
                raise ValueError("Missing embedded playback dependency")
        elif loader == "forge":
            data = json.loads(z.read("mcmod.info"))
            meta = next((m for m in data if m.get("modid") == "spotify-mod"), {})
            if "fabric.mod.json" in names or meta.get("version") != version or meta.get("mcversion") not in game:
                raise ValueError("Not the expected Forge mod/version")
            if "com/saymuc/spotifymod/client/ForgeSpotifyMod.class" not in names:
                raise ValueError("Missing Forge entry point")
            if "xyz/gianlu/librespot/core/Session.class" not in names:
                raise ValueError("Missing bundled playback dependency")
        else:
            raise ValueError("Unrecognized loader")
        for name in names:
            if name.endswith(".class") and not name.startswith("META-INF/versions/"):
                with z.open(name) as stream:
                    h = stream.read(8)
                if len(h) != 8 or h[:4] != b"\xca\xfe\xba\xbe" or int.from_bytes(h[6:], "big") > limit:
                    raise ValueError("Incompatible class in {}: {}".format(target["id"], name))


def prepare(root, out, target_ids=None, source_commit=None):
    manifest = json.loads((root / "distribution/targets.json").read_text(encoding="utf-8"))
    if manifest.get("publicationEnabled") is not False:
        raise ValueError("This offline tool must not be used as a publisher")
    version = version_of(root)
    candidate = next_patch(version)
    if source_commit is not None and not re.fullmatch(r"[0-9a-f]{40}", source_commit):
        raise ValueError("Invalid source commit")
    targets = [t for t in manifest["targets"] if not target_ids or t["id"] in target_ids]
    if not targets or target_ids and set(target_ids) != {t["id"] for t in targets}:
        raise ValueError("Unknown target")
    checked = []
    for target in targets:
        relative = target["artifact"].format(version=version)
        artifact = (root / relative).resolve()
        if not artifact.is_relative_to(root.resolve()) or not artifact.is_file():
            raise ValueError("Build target first: " + relative)
        metadata_target(artifact, target, version)
        checked.append((target, artifact))
    # No partially staged bundle on validation failure; refuse to overwrite existing output.
    out.mkdir(parents=True, exist_ok=False)
    plan = {"version": version, "nextVersionCandidate": candidate,
            "sourceCommit": source_commit, "publicationEnabled": False, "artifacts": []}
    for target, artifact in checked:
        dest = out / (target["id"] + "-" + version + ".jar")
        shutil.copyfile(artifact, dest)
        digest = hashlib.sha256()
        with dest.open("rb") as stream:
            for block in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(block)
        plan["artifacts"].append({
            "target": target["id"], "minecraft": target["minecraft"], "loader": target["loader"],
            "channel": target["channel"], "file": dest.name, "sha256": digest.hexdigest(),
            "versionNumber": version + "+" + target["id"],
            "requiredDependencies": target.get("requiredDependencies", []),
        })
    (out / "release-plan.json").write_text(json.dumps(plan, indent=2) + "\n", encoding="utf-8")
    return plan


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=pathlib.Path, required=True, help="new output directory")
    parser.add_argument("--target", action="append", help="stage only this target; repeat as needed")
    parser.add_argument("--source-commit", help="exact Git commit of the tested build")
    args = parser.parse_args()
    try:
        print(json.dumps(prepare(ROOT, args.output, args.target, args.source_commit), indent=2))
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        sys.exit("Distribution preparation failed: " + str(exc))
