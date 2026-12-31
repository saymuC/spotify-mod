#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
pkg=com/saymuc/spotifymod/client
java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -d "$out" \
    common/src/main/java/"$pkg"/{CoverCache,CoverImages,LookupResult,SpotifyUri,Playhead,PlaybackState,TextWrap,PlaybackLoadGate,LyricsRequests,LibraryView,SearchItem,PlaylistCache,PlaylistPages,HudProfile,HudProfiles,PlayerPreferences,PanelLayout,PanelPointer,PanelResize,MiniText,VolumeSteps,PreviousPress,KeyPressPolicy,PlaylistPlayback,PlayingIndicator,TrackCache,PlaylistWindow,PlaybackRecovery,ColorPickerModel,ConnectionFeedback,TransportWatchdog,StoredLoginFailures,TransientRetry,PlaylistCatalog,DisplayText,PlayerScreenLayout,RoomDeployment}.java \
    src/test/java/"$pkg"/{CoreBehaviorChecks,PlayerBehaviorChecks,PlayerLayoutChecks}.java
java -cp "$out" com.saymuc.spotifymod.client.CoreBehaviorChecks
java -cp "$out" com.saymuc.spotifymod.client.PlayerBehaviorChecks
java -cp "$out" com.saymuc.spotifymod.client.PlayerLayoutChecks
party=com/saymuc/spotifymod/party
java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -d "$out" \
    common/src/main/java/"$party"/{RoomProtocol,RoomManager,RoomBans,PlaybackSync,RelayWire}.java \
    src/test/java/"$party"/RoomBehaviorChecks.java
java -cp "$out" com.saymuc.spotifymod.party.RoomBehaviorChecks

java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -cp "$out" -d "$out" \
    common/src/main/java/"$pkg"/{RoomCreateSeed,RoomSearchAccess,RoomPlaybackView}.java \
    src/test/java/"$pkg"/RoomCreateSeedChecks.java
java -cp "$out" com.saymuc.spotifymod.client.RoomCreateSeedChecks

# Privacy and rate limits are dependency-free; real HTTP ingress uses the relay JUnit test.
report=com/saymuc/spotifymod/report
java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -d "$out" \
    common/src/main/java/"$report"/{ReportPayload,ReportLog,ReportDiagnostics,ReportRateGate,ReportProof,ReportSendGate}.java \
    src/test/java/"$report"/ReportChecks.java
java -cp "$out" com.saymuc.spotifymod.report.ReportChecks

java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -cp "$out" -d "$out" \
    common/src/main/java/"$pkg"/RoomAudioPlayback.java \
    src/test/java/"$pkg"/RoomAudioPlaybackChecks.java
java -cp "$out" com.saymuc.spotifymod.client.RoomAudioPlaybackChecks

java -m jdk.compiler/com.sun.tools.javac.Main -source 21 -target 21 -cp "$out" -d "$out" \
    common/src/main/java/"$pkg"/{RoomAudioSource,RoomAudioResolver,RoomAudioEngine,RoomFfmpeg,RoomFfmpegBinary,RoomAuthorizedCatalog,RoomYtDlp,RoomYtDlpBinary,RoomVideoSearch}.java \
    src/test/java/"$pkg"/{RoomAudioPipelineChecks,RoomAuthorizedCatalogChecks,RoomVideoSearchChecks}.java
if [[ -n "${ROOM_FFMPEG_RESOURCES:-}" ]]; then
    java -cp "$out:$ROOM_FFMPEG_RESOURCES" com.saymuc.spotifymod.client.RoomAudioPipelineChecks src/test/resources/room-audio-sine.mp3 bundled
    java -cp "$out:$ROOM_FFMPEG_RESOURCES" com.saymuc.spotifymod.client.RoomAuthorizedCatalogChecks src/test/resources/room-audio-sine.mp3
elif command -v ffmpeg >/dev/null 2>&1; then
    java -cp "$out" com.saymuc.spotifymod.client.RoomAudioPipelineChecks src/test/resources/room-audio-sine.mp3
    java -cp "$out" com.saymuc.spotifymod.client.RoomAuthorizedCatalogChecks src/test/resources/room-audio-sine.mp3
else
    java -cp "$out" com.saymuc.spotifymod.client.RoomAudioPipelineChecks
    java -cp "$out" com.saymuc.spotifymod.client.RoomAuthorizedCatalogChecks
fi
java -cp "$out" com.saymuc.spotifymod.client.RoomVideoSearchChecks
