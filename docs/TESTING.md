# Verification checklist

## Automated checks

Run `bash scripts/check-core.sh` on JDK 21+ for dependency-free behavioral checks.
Run `./gradlew clean build` (or `gradlew.bat clean build` on Windows) on JDK 25+
for compilation, JUnit 5 and packaging. CI attempts both Linux and Windows.
The reports and compiled JAR are uploaded as workflow artifacts only after the relevant
steps succeed. Passing these checks does **not** demonstrate live Spotify playback.

## HUD and input regression checks

The offline suite tests format/size combinations at 30 viewport
sizes and three placements, hit testing, progress seeking, drag capture and
clamping, key-repeat suppression, previous double-tap timing and immutable
preferences, custom profile CRUD, geometry bounds, hidden-element restoration, common
anchor migration, bounded resizing, lyric pagination and absolute volume steps. It also exercises 120,000 layout calculations. JUnit additionally
tests atomic configuration persistence, malformed fields, burst saves and
logarithmic lyric lookup, bounded cover response bytes and texture dimensions. A 5-second JUnit budget catches gross CPU layout
regressions; the printed benchmark is not a Minecraft FPS measurement.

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
| HUD formats and scale | Toggle M, cycle all five format options and all size presets; verify F1 hides it, cover, title, progress, lyrics and no duplicated overlay |
| Playlist playback | Open a playlist and click ▶; hear multiple tracks in order, then click the shuffle button and check the randomized queue; verify actual audio and next/previous |
| Volume | Use ordinary =/− and number pad +/−, slider and mini-player controls; check Spotify device volume, audio level and displayed percentage, including 0%, 100% and rapid changes |
| Session UI | Search, scroll, open a playlist, close O and reopen O; state stays in the same world and resets on leaving; typing O in a search field must not close the UI |
| HUD studio | Resize via all four edges/corners; click pencil, toggle elements, drag/resize within bounds, change palette, enter custom RGB for independent elements, create/rename/import/export/delete profiles, restart the game and verify autosaved appearance |
| HUD position | Press Numpad Enter, drag to each edge/corner, close, resize and change GUI scale; panel remains visible and survives restart |
| Keybindings | Bind via the mod settings, check Minecraft Controls and change back; confirm keyboard/mouse bindings, conflict coloring and Escape to unbind |
| Transport | Test pause/resume, next, a single previous press (restart), double press within 400ms (previous), slower separate presses, and rapid volume presses at 0/100% |
| No playback/connection | Open HUD editor and inventory before/after disconnect; no crash or unsolicited authentication |
| World screens | Inventory, creative inventory, crafting, chest, furnace, villager, horse, anvil, book, sign and Escape pause; verify shared anchor, overlay position, lyrics, controls and clicks outside its bounds |
| Container safety | Drag inside overlay and release outside; begin a slot drag outside and release inside; click the overlay while carrying an item (must not drop/move it), then place it outside the panel; no phantom stack actions |
| Config | Edit name/quality and reconnect; verify device name in Spotify Connect, valid audio, preference persistence; test missing/corrupt config using a clean profile |
| Performance | With a real track compare baseline/HUD/overlay FPS and frame time using F3, after warmup and across GUI scales; inspect GC/heap/VRAM and frame spikes while dragging or switching tracks |
| Multi-hour session | Monitor heap, GPU usage, FPS, sound and disconnect/reconnect behavior |

Record mod/JDK versions, OS, track/playlist type, expected vs actual, and relevant
redacted logs for failures. Live acceptance is not marked passed until someone
actually hears audio and verifies the interactions in Minecraft.

## Minecraft client integration

`./gradlew runClientGameTest` (JDK 25+, graphics display; Linux CI uses Xvfb)
launches a real client and a temporary singleplayer world. CI runs this expensive
test on pull requests and manual runs, using Fabric's documented network
synchronizer workaround to avoid runner-only world-load stalls. The test mod injects
an offline playback snapshot, generated cover texture and synchronized lyric
fixture, exercises native key input, settings edits and in-mod rebinds,
both-way key mapping visibility, format/size combinations, F1 hiding,
real pointer drags and resize in the HUD editor and inventory, the pause menu,
studio pencil, checkbox restoration, palette changes, profile creation, JSON clipboard
import/export and delete confirmation, and a server-backed chest's actual slot/pointer safety.
Screenshots and logs are uploaded. No Spotify credentials are used; audio,
live Spotify interactions and render FPS still require the runtime checklist.

Additional regression coverage: RGB overrides/legacy JSON, exact FIFO/shuffled track queue including duplicate tracks, animated indicator bounds, raw punctuation key input and disconnect clearing the local playback snapshot. The live Spotify audio/queue behavior remains a manual Premium-account check.


## Error-report acceptance (both loaders)

Offline checks cover data sanitization, capped diagnostics, rate limits, explicit consent,
keyboard preview navigation and a local HTTP endpoint using a mock delivery sink.
Real-client fixtures open the screen without sending data. For manual testing:

- Open **Reportar erro** via settings and command without Spotify login.
- Enter a synthetic description, review, cancel/edit and verify no message arrives.
- Trigger a controlled mod failure, verify only a suggestion appears; no automatic upload.
- After deploying the configured coordinator, confirm one synthetic report; verify the
  Discord embed, attachment, player and Premium state, and the in-game confirmation.
- Use a disabled coordinator for unavailable-service feedback. Do not spam a real webhook.
- Test Tab / arrow keys and mouse scrolling at 320×240; check all preview data is readable.

See [report configuration and privacy](ERROR-REPORTS.md). Live delivery remains a
manual acceptance gate and must not use real credentials in CI.
