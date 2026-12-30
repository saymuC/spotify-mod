#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
base=com/saymuc/spotifymod/ui
mapfile -t sources < <(find "common/src/main/java/$base" -name '*.java' | sort)
flags=(--release 8)
if [[ "${UI_CORE_SOURCE_TARGET_ONLY:-}" == 1 ]]; then flags=(-source 8 -target 8); fi
java -m jdk.compiler/com.sun.tools.javac.Main "${flags[@]}" -encoding UTF-8 -d "$out" \
    "${sources[@]}" "src/test/java/$base/UiCoreChecks.java"
python3 - "$out" <<'PYCODE'
import pathlib, struct, sys
classes = list(pathlib.Path(sys.argv[1]).rglob("*.class"))
assert classes
for path in classes:
    magic, minor, major = struct.unpack(">IHH", path.read_bytes()[:8])
    assert magic == 0xCAFEBABE and major == 52, path
print("PASS: all UI classes target Java 8 (classfile 52)")
PYCODE
java -cp "$out" com.saymuc.spotifymod.ui.UiCoreChecks
