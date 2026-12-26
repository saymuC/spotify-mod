#!/usr/bin/env bash
# Stage the pinned official standalone executables; no runtime downloads or PATH changes.
set -euo pipefail
out="$(realpath -m "${1:?output resource directory required}")/spotify-room-native/yt-dlp"
version=2026.12.12
base="https://github.com/yt-dlp/yt-dlp/releases/download/$version"
mkdir -p "$out/linux-x86_64" "$out/windows-x86_64"
fetch() {
    local name="$1" target="$2" digest="$3"
    curl --fail --silent --show-error --location --retry 3 --max-time 180 "$base/$name" -o "$target"
    printf '%s  %s\n' "$digest" "$target" | sha256sum --check --strict
    printf '%s\n' "$digest" > "$target.sha256"
}
fetch yt-dlp_linux "$out/linux-x86_64/yt-dlp" 57fb976d662123be366065e364f0f4a8924007c2988c7b1ca3b309201333cc7a
fetch yt-dlp.exe "$out/windows-x86_64/yt-dlp.exe" 4ecf269cf8d492df9a1e5c8b52658a2b531bb18cb7739045229707fa3d8c76b6
# Include upstream notices and identify corresponding source and build recipe.
for name in LICENSE THIRD_PARTY_LICENSES.txt; do
    curl --fail --silent --show-error --location --retry 3 --max-time 60 "https://raw.githubusercontent.com/yt-dlp/yt-dlp/$version/$name" -o "$out/$name"
done
printf 'Official unmodified yt-dlp %s standalone executables (GPLv3+ combined work).\nRelease and source: https://github.com/yt-dlp/yt-dlp/releases/tag/%s\nSource tree and build workflow: https://github.com/yt-dlp/yt-dlp/tree/%s\nThird-party notices and corresponding upstream source references: THIRD_PARTY_LICENSES.txt\n' "$version" "$version" "$version" > "$out/NOTICE.txt"
chmod 755 "$out/linux-x86_64/yt-dlp"
test "$("$out/linux-x86_64/yt-dlp" --ignore-config --version)" = "$version"
