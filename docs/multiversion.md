# Multi-version architecture and release preparation

This PR introduces a shared source module plus isolated game adapters. It is **not** a release.
Do not install the 1.8.9 port in production until its packaged JVM and graphical client
acceptance gates pass. Keep Java 8 updated; Minecraft 1.8.9/Forge is an old platform.

| Area | Location |
|---|---|
| Spotify service, transport recovery, caches, preferences, room protocol | `common/src/main/java` |
| Identical HUD drawing and geometry (logical GUI pixels) | `HudRenderer`, `HudCanvas`, `PanelLayout` |
| Fabric 1.21.11 adapter, existing screens, native room packets | `src/main/java` |
| Forge 1.8.9 adapter, LWJGL 2, GUI and controls | `versions/forge-1.8.9` |
| Standalone room relay | `src/relay/java` |
| Future release target manifest (disabled) | `distribution/targets.json` |

New ports should implement ClientPlatform and HudCanvas, reuse the common models,
and keep Minecraft dependencies, mappings, entry points and build toolchains in their
own project. Do not simply declare untested Minecraft versions compatible in mod metadata.
A Fabric client on a server without this mod needs the existing relay for rooms; the initial
Forge adapter uses the same relay protocol only (no native Forge room server yet).
Keep existing authorized audio endpoints only; no new audio distribution mechanism.

## Building
- Fabric: JDK 25 runs the existing root wrapper; Java 21 runtime.
- Forge: JDK 17 runs the dedicated Gradle 8.8 wrapper; Java 8 is the target runtime.
  Install Java 8 as well for the packaged runtime probe. From root:
  `bash versions/forge-1.8.9/gradlew -p versions/forge-1.8.9 clean build`
  The legacy build targets JVM 17 at compile time and downgrades/shades the final bytecode
  to Java 8, then remaps the Minecraft references. Verify every final class has major
  version <=52. The Java 8 runtime probe tests real packaged core/config/JSON.
  The preview keeps a 32-cover cache (~18 MiB maximum raw RGBA vs ~72 MiB in modern).
  Java 8, Forge, lib isolation and downgrade compatibility must be checked before distribution.

## Acceptance matrix
- [ ] Root build, offline regression suites and graphical 1.21.11 client fixture.
- [ ] Legacy Forge build, final bytecode scan and actual Java 8 runtime probe.
- [ ] Launch 1.8.9 game, singleplayer and unmodded multiplayer; no account required for fixtures.
- [ ] HUD preset comparison at GUI scale 1–4, Unicode, long titles/lyrics, pause, chat, containers,
  overlay hitboxes, drag/resize, editor color transparency and JSON round trip.
- [ ] Key rebind both ways, punctuation, held keys, double previous, text-field conflicts.
- [ ] All browser tabs, cached searches/playlists, editor/profile flows and room administration
  compared against the modern version. The legacy screens are newly implemented, not yet parity certified.
- [ ] Room cross-version relay integration, host migration, guest metadata, queue, bans, reconnect and logout.
- [ ] Real Spotify Premium authentication/playback, several track changes, network outage and recovery.
- [ ] Measure FPS/frame time and memory with/without HUD on a low-end 1.8.9 client;
  geometry microbenchmarks alone do not prove game performance.

The initial legacy UI uses a simple native layout for menus; the shared HUD is the source of
visual parity. Friends, invitations, room settings and queue controls have initial screens,
but require graphical and relay testing. Remaining items include native Forge room transport,
full graphical test coverage, advanced menu parity and client performance measurement. Do not mark these items as implemented or tested
until verified.

## Future publication (disabled)
No release workflow, automatic upload, API token, store account or project ID has been added.
The target manifest records loader, exact Minecraft versions, channel, JVM, and artifact path.
After both artifacts are built, run `python scripts/prepare-distribution.py --output dist-preview`
to validate exact loader/version/bytecode, copy the two JARs and write SHA-256 hashes and
`release-plan.json`. Use `--target forge-1.8.9` to stage only that target. The script does not
contact any external service. Run `python scripts/test-prepare-distribution.py` for its fixtures.
Once the owner asks to launch, create projects on Modrinth and CurseForge (or select
their IDs), configure scoped Actions secrets and a protected publishing environment, require a
version tag/approved release and successful per-target CI, and upload exactly the remapped
JAR, dependencies metadata, changelog and checksums. Keep the preview alpha until certified.
Never upload from pull requests; never publish unsupported versions or expose keys.
