#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
pkg=com/saymuc/spotifymod/client
java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -d "$out" \
    src/main/java/"$pkg"/{CoverCache,LookupResult,SpotifyUri,Playhead,PlaybackState,TextWrap,PlaybackLoadGate,LyricsRequests,LibraryView,PlaylistPages}.java \
    src/test/java/"$pkg"/CoreBehaviorChecks.java
java -cp "$out" com.saymuc.spotifymod.client.CoreBehaviorChecks
