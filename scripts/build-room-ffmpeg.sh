#!/usr/bin/env bash
# Build a small, network-disabled LGPL FFmpeg command-line decoder for the mod.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
out="$(realpath -m "${1:?output resource directory required}")"
target="${2:-linux-x86_64}"
version=7.1.6
sha=d1406dea139dba8b99409d78222272fe25fe30cc5dad7e11c70874f45e4ed17f
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
curl --fail --silent --show-error --location --retry 3 --max-time 180 \
    "https://ffmpeg.org/releases/ffmpeg-$version.tar.xz" -o source.tar.xz
printf '%s  source.tar.xz\n' "$sha" | sha256sum --check --strict
tar xf source.tar.xz
src="$work/ffmpeg-$version"
mkdir build && cd build
opts=(--disable-everything --disable-autodetect --disable-network --disable-doc
      --disable-ffplay --disable-ffprobe --disable-avdevice --disable-swscale
      --enable-decoder=mp3,mp3float,aac,opus,vorbis,flac,pcm_s16le,pcm_s24le,pcm_s32le,pcm_f32le
      --enable-demuxer=mp3,mov,matroska,ogg,wav,flac,aac --enable-parser=aac,opus,vorbis,flac,mpegaudio
      --enable-encoder=pcm_s16le
      --enable-muxer=pcm_s16le --enable-protocol=pipe --enable-filter=aresample,aformat,anull
      --disable-x86asm)
name=ffmpeg
case "$target" in
   linux-x86_64)
       [[ "$(uname -m)" == x86_64 ]]
       ;;
   windows-x86_64)
       opts+=(--enable-cross-compile --target-os=mingw32 --arch=x86_64
              --cross-prefix=x86_64-w64-mingw32- --extra-ldflags=-static)
       name=ffmpeg.exe
       ;;
   *) echo "Unsupported target: $target" >&2; exit 1 ;;
esac
"$src/configure" "${opts[@]}"
make -j"${JOBS:-4}" "$name"
dest="$out/spotify-room-native/ffmpeg/$target"
mkdir -p "$dest"
install -m 755 "$name" "$dest/$name"
if [[ "$target" == linux-x86_64 ]]; then
    strip "$dest/$name"
    "$dest/$name" -hide_banner -loglevel error -nostdin -protocol_whitelist pipe -threads 1 \
        -f mp3 -i pipe:0 -vn -sn -dn -filter_threads 1 -ac 2 -ar 44100 -c:a pcm_s16le \
        -f s16le pipe:1 < "$root/src/test/resources/room-audio-sine.mp3" > fixture.pcm
    test "$(wc -c < fixture.pcm)" -gt 300000
else
    x86_64-w64-mingw32-strip "$dest/$name"
fi
sha256sum "$dest/$name" | cut -d ' ' -f 1 > "$dest/$name.sha256"
mkdir -p "$out/spotify-room-native/ffmpeg"
cp "$src/COPYING.LGPLv2.1" "$out/spotify-room-native/ffmpeg/COPYING.LGPLv2.1"
printf 'FFmpeg %s (LGPL 2.1 or later). Copyright the FFmpeg developers.\nSource: https://ffmpeg.org/releases/ffmpeg-%s.tar.xz\nSHA-256: %s\nBuild recipe: scripts/build-room-ffmpeg.sh in the spotify-mod source repository.\n' \
    "$version" "$version" "$sha" > "$out/spotify-room-native/ffmpeg/NOTICE.txt"
cp "$root/scripts/build-room-ffmpeg.sh" "$out/spotify-room-native/ffmpeg/build-room-ffmpeg.sh"

