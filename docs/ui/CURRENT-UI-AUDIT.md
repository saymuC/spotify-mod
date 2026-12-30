# Baseline: audit of main at f884ac2655aa890c13ee617aa7b8e5215a78031c

> Historical round record. For the current implementation and acceptance status, see [UI overview](README.md); for reporting, see [error reports](../ERROR-REPORTS.md).

The common source set is included in both builds; modern classes target Java 21;
Forge builds on Java 17 and downgrades/remaps to Java 8. Existing CI uses JDK 25 for
the modern build and Java 8 + 17 for legacy. The UI core itself must be Java 8 source/APIs.

| Capability | Fabric | Forge 1.8.9 | Migration requirement |
|---|---|---|---|
| Party | MusicRoomsScreen | LegacyRoomsScreen | One shared screen/state, preserve all commands |
| Player, lyrics, library | SpotifyScreen | LegacyPlayerScreen | Reuse shared PlayerScreenLayout/Renderer and models |
| Miniplayer | MiniPlayerPanel, MiniPlayers | ForgeCanvas, ForgeSpotifyMod | Reuse HudCanvas/HudRenderer and shared preferences |
| HUD studio/editor | HudStudioScreen, HudEditorScreen | LegacyHudScreen, LegacyPositionScreen | Preserve drag, resize, preview, colors, keys |
| Formats and profiles | HudFormatsScreen, HudProfilesScreen | LegacyHudScreen | Preserve shared HudProfile/HudProfiles/HudProfileJson |
| Color picker | HudColorPickerScreen, HudColorPopup | ForgeColorPalette, LegacyHudScreen | Preserve ColorPickerModel, opacity independently |
| Settings, login and keys | SpotifySettingsScreen, SpotifyLoginScreen, SpotifyKeybindScreen | LegacySettingsScreen, LegacyCommands, ForgeKeys | Do not touch authentication internals |
| Text/input | EditBox + native input events | GuiTextField + LWJGL 2 | Translate physical events, suppress player key conflicts |
| Covers | CoverTextures | ForgeCovers | Existing bounded caches; backend consumes prepared textures |

PartyClient, RoomProtocol, RoomManager, PlaybackSync, RoomRelayClient, FabricPartyHooks,
RoomPackets, RoomServer and RoomRelay own protected domain/transport behavior.
The modern browser already filters server/friends, searches, handles room capacity/PIN,
pending commands, tabs, and room settings. Legacy uses different geometry and widgets.
Both screens must remain available until replaced and certified. The common UI cannot
infer permissions or audio success; future view models must consume public snapshots.

Existing graphical baseline harnesses: modern MiniPlayerClientGameTest and legacy
clientFixture. CI already stores screenshots; no new screenshots were captured locally
because the Gradle distribution is unavailable here. Capture these baselines in both
clients before switching any screen. Do not represent a fake renderer as a game screenshot.

Local baseline: scripts/check-core.sh passed before UI changes (offline behavioral,
player layout, room, synthetic audio pipeline, authorized catalog checks).
