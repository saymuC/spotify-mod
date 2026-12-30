#!/usr/bin/env python3
"""Verify actual distributable UI entries without launching, releasing or extracting JARs."""
import argparse
import pathlib
import struct
import zipfile

PREFIX = "com/saymuc/spotifymod/"
REQUIRED = [
    "ui/core/UiScene", "ui/typography/SharedFont", "ui/components/RgbPicker",
    "ui/screens/party/PartyScreen", "ui/screens/player/PlayerScreen",
    "ui/screens/settings/SettingsScreen", "ui/screens/hud/HudAppearanceScreen",
    "ui/screens/hud/HudElementScreen", "ui/screens/keys/KeybindScreen",
    "ui/screens/login/LoginScreen", "client/HudElementBinding",
    "ui/screens/report/ReportScreen", "client/ErrorReportClient", "report/ReportPayload", "report/ReportLog", "report/ReportProof", "report/ReportSendGate",
    "client/UpdateClient", "update/UpdateCatalog", "update/UpdateFetch",
]


def verify(directory, target):
    modern = target == "fabric"
    metadata = "fabric.mod.json" if modern else "mcmod.info"
    candidates = []
    for path in pathlib.Path(directory).glob("*.jar"):
        if path.stem.endswith(("-sources", "-dev")):
            continue
        with zipfile.ZipFile(path) as archive:
            if metadata in archive.namelist():
                candidates.append(path)
    if len(candidates) != 1:
        raise ValueError(f"Expected one {target} distributable: {candidates}")
    jar = candidates[0]
    host = "SharedMusic" if modern else "SharedLegacy"
    platform = "Fabric" if modern else "Forge"
    expected = REQUIRED + ["ui/platform/" + platform + "UiHost",
                           "client/" + ("MusicReportScreen" if modern else "LegacyReportScreen"),
                           "client/" + ("MusicUpdatesScreen" if modern else "LegacyUpdatesScreen")] + [
        "client/" + host + name + "Screen"
        for name in ("Player", "Settings", "Hud", "Element", "Keys", "Login")
    ]
    with zipfile.ZipFile(jar) as archive:
        names = set(archive.namelist())
        for entry in expected:
            if PREFIX + entry + ".class" not in names:
                raise ValueError(f"{jar.name}: missing {entry}")
        verified=0
        for name in names:
            if not name.endswith(".class") or not name.startswith(PREFIX):
                continue
            # Target the project's own bytecode. The existing legacy Gradle
            # check additionally validates all bundled classes.
            header = archive.read(name)[:8]
            magic, _, major = struct.unpack(">IHH", header)
            if magic != 0xCAFEBABE or major > (65 if modern else 52):
                raise ValueError(f"{jar.name}: incompatible class {name}: {major}")
            if name.endswith(("DiscordReportSink.class", "ReportEndpoint.class", "ReportAdmission.class")):
                raise ValueError(f"{jar.name}: shipped server-only report class {name}")
            if "/gametest/" in name or name.endswith(("ClientGameTest.class", "LegacyClientSmoke.class")):
                raise ValueError(f"{jar.name}: shipped test mod {name}")
            verified += 1
    print(f"PASS: {jar.name}, {target}, {verified} project classes and {len(expected)} required UI entries")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("target", choices=("fabric", "forge"))
    parser.add_argument("directory")
    args = parser.parse_args()
    verify(args.directory, args.target)
