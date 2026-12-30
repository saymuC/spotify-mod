#!/usr/bin/env python3
"""Fail closed on production changes outside the reviewed unified UI scope."""
import argparse
import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
SHARED = "common/src/main/java/com/saymuc/spotifymod/ui/"
ALLOWED_PREFIXES = (
    SHARED, "docs/ui/", "src/test/java/com/saymuc/spotifymod/ui/",
    "src/main/java/com/saymuc/spotifymod/ui/platform/",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/ui/platform/",
)
ALLOWED_FILES = {
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicLoginScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacyLoginScreen.java",
    "src/test/java/com/saymuc/spotifymod/client/HudElementBindingTest.java",
    "common/src/main/java/com/saymuc/spotifymod/client/HudElementBinding.java",
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicElementScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicKeysScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacyElementScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacyKeysScreen.java",
    "common/src/main/java/com/saymuc/spotifymod/client/PlayerUiBinding.java",
    "common/src/main/java/com/saymuc/spotifymod/client/SettingsUiBinding.java",
    "common/src/main/java/com/saymuc/spotifymod/client/HudAppearanceBinding.java",
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicPlayerScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicSettingsScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/SharedMusicHudScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/SpotifyModClient.java",
    "src/main/java/com/saymuc/spotifymod/client/MiniPlayers.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacyPlayerScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacySettingsScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/SharedLegacyHudScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/LegacyCommands.java",

    "common/src/main/java/com/saymuc/spotifymod/client/PartyUiBinding.java",
    "src/main/java/com/saymuc/spotifymod/client/MusicRoomsScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/ClassicMusicRoomsScreen.java",
    "src/main/java/com/saymuc/spotifymod/client/FabricClientPlatform.java",
    "src/main/java/com/saymuc/spotifymod/client/SpotifyKeys.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/LegacyRoomsScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/ClassicLegacyRoomsScreen.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/ForgeClientPlatform.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/ForgeKeys.java",
    "versions/forge-1.8.9/src/main/java/com/saymuc/spotifymod/client/ForgeSpotifyMod.java",

    "scripts/check-ui-scope.py", "scripts/check-ui-core.sh", "scripts/verify-ui-archive.py", "scripts/test-ui-evidence.py",
    ".github/workflows/ui-core.yml", ".github/workflows/ci.yml", "scripts/compare-ui-catalogue.py",
    "src/gametest/java/com/saymuc/spotifymod/client/MiniPlayerClientGameTest.java",
    "versions/forge-1.8.9/src/clientFixture/java/com/saymuc/spotifymod/client/LegacyClientSmoke.java",
}
FORBIDDEN = re.compile(r"\b(?:net\s*\.\s*(?:minecraft|minecraftforge|fabricmc)|org\s*\.\s*lwjgl|java\s*\.\s*(?:net|io|nio\s*\.\s*file)|com\s*\.\s*saymuc\s*\.\s*spotifymod\s*\.\s*(?:party|client))\s*\.")


def allowed(path):
    return path in ALLOWED_FILES or path.startswith(ALLOWED_PREFIXES)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("base")
    parser.add_argument("head")
    args = parser.parse_args()
    # --no-renames reports both old and new paths, including protected file deletes.
    merge_base = subprocess.check_output(
        ["git", "merge-base", args.base, args.head], cwd=ROOT
    ).decode().strip()
    diff = subprocess.check_output(
        ["git", "diff", "--no-renames", "--name-only", "-z", merge_base, args.head],
        cwd=ROOT,
    )
    violations = [f"Out-of-scope file: {p}" for p in diff.decode().split("\0") if p and not allowed(p)]
    files = subprocess.check_output(
        ["git", "ls-tree", "-r", "--name-only", "-z", args.head, "--", SHARED], cwd=ROOT
    ).decode().split("\0")
    for file in files:
        if not file.endswith(".java"):
            continue
        content = subprocess.check_output(
            ["git", "show", f"{args.head}:{file}"], cwd=ROOT
        ).decode("utf-8")
        if FORBIDDEN.search(content):
            violations.append(f"Forbidden dependency in shared UI: {file}")
    if violations:
        print("\n".join(violations), file=sys.stderr)
        return 1
    print("PASS: unified UI change scope and shared dependency isolation")
    return 0


if __name__ == "__main__":
    sys.exit(main())
