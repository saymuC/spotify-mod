# Verification checklist

## Automated checks

Run `bash scripts/check-core.sh` on JDK 21+ for dependency-free behavioral checks.
Run `./gradlew clean build` (or `gradlew.bat clean build` on Windows) on JDK 25+
for compilation, JUnit 5 and packaging. CI attempts both Linux and Windows.
The reports and compiled JAR are uploaded as workflow artifacts only after the relevant
steps succeed. Passing these checks does **not** demonstrate live Spotify playback.

## Runtime acceptance (requires Minecraft 1.21.11, Fabric API and a Premium account)

Use a clean Minecraft profile and install the CI-built JAR, not an IDE classpath.
Keep credentials and tokens out of screenshots and logs.

| Scenario | Expected observable behavior |
|---|---|
| First login | Browser authorization, then the mod displays the actual account and appears as a Connect device |
| Restart / reconnect | Stored credentials reconnect without a second authorization |
| Invalid/revoked credentials | Login reports failure or opens authorization; no false connected state |
| Start real playback | Audible audio through the local device and correct title, artist, duration and cover |
| Pause / resume / seek | Audio responds, the displayed clock stops immediately on pause, and the lyrics follow the actual audio |
| Rapid track changes | No crash or old metadata/lyrics replacing the new track |
| Search while playing | Play/pause remains responsive while searching; offline search shows a failure, not empty results |
| Library | Private/public saved playlists are visible, filter works, and tracks preserve playlist order |
| Login while UI is open | Open before automatic login finishes; playback controls appear without reopening the screen |
| Rapid loads / timeout | Repeated play requests return promptly; if a load stays stuck, retry and reconnect without restarting Minecraft |
| Filter while loading | The loading indicator remains visible until the library response arrives |
| Large library and playlist | Verify more than 120 rows, including folders and duplicates, and compare against the Spotify app; interrupted pages are marked partial |
| Temporary lyrics failure | A failed request is not reported as missing lyrics; after 20 seconds the current track is retried once |
| Long playlist | Scroll through over 128 distinct covers and return to the first row; old covers reload |
| Temporary image failure | Restore the network and wait for retry; cover can load again |
| Mode switching | Start a slow library request, switch to search before completion; no stale rows |
| Spotify service failure | Search / library / playlist show errors; game remains responsive |
| Multi-hour session | Monitor heap, GPU usage, FPS, sound and disconnect/reconnect behavior |

Record mod/JDK versions, OS, track/playlist type, expected vs actual, and relevant
redacted logs for failures. Live acceptance is not marked passed until someone
actually hears audio and verifies the interactions in Minecraft.
