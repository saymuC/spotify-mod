# Guest audio sources

A guest without Spotify Premium follows the room timeline, while the host continues to play with their own Premium session. Guest audio is decoded locally. No Spotify audio, credentials or audio bytes are relayed between participants.

The common client code now tries an administrator-approved exact recording catalogue and then the existing authorized audio endpoint. Unknown tracks are unavailable; there is no title/artist search or automatic extraction of a commercial catalogue. The administrator must have permission to distribute or stream every mapped recording and verify that it is the same recording and duration as the room track. A URI alone does not establish permission.

## Catalogue

A distributor may use `-ProomAuthorizedCatalog=/absolute/path/catalogue.tsv` on either Gradle build to package `spotify-room-authorized-tracks.tsv` as a root classpath resource shared by all client versions. A local `config/spotify-mod/authorized-room-tracks.tsv` overrides it. Each non-comment line is exactly three tab-separated fields: canonical Spotify track URI, duration in milliseconds, and either `file:example.mp3` or an explicitly approved HTTPS source URL. Local files are resolved within `config/spotify-mod/room-media/`; symlinks outside that directory are rejected. No paths or URLs are accepted from room messages. Do not add credentials to URLs. Catalogue size is limited to 1 MiB / 4096 entries.

For approved URLs the adapter invokes `yt-dlp` directly, without a shell, playlist, plugins, configuration, media cache, or title search. It only selects native MP3 audio and consumes stdout; unsupported formats are unavailable. In this revision the executable must be supplied by the developer/distributor in PATH; it is not bundled. The existing FFmpeg CI bundle is unchanged. Local files do not require yt-dlp.

## Decoder and lifecycle

The existing incremental GDX JLayer MP3 decoder, FFmpeg fallback, Java Sound PCM output, and bounded source selection cache are shared with both clients. Decoder creation failures now also trigger FFmpeg once, except for explicitly unavailable media. LavaPlayer is not introduced: its current Java 11+ requirement and native/transitive dependencies require a separate verified packaging change for Forge 1.8.9 Java 8.

Run `bash scripts/check-core.sh` for offline checks of exact matching, catalogue limits, process argument isolation, bounded playback, decoder fallback and synthetic PCM. The extractor integration test uses a controlled child process emitting local fixture bytes; it does not access remote music or verify a real yt-dlp installation. Full Gradle CI remains required for both Minecraft distributions.
