# Spotify Mod

Play your Spotify library inside the Minecraft client, using your real Spotify account.

A Fabric client-side mod that embeds [librespot-java](https://github.com/librespot-org/librespot-java)
(an unofficial Spotify Connect client) and exposes playback through an in-game player and `/spotify` commands.

## Requirements

- **Spotify Premium** — the account used must be Premium, otherwise streaming is blocked.
- **JDK 25 or newer to run Gradle.** Fabric Loom for Minecraft 1.21.11 refuses to load on Java 21,
  even though the mod itself is compiled for Java 21. Set `JAVA_HOME` to a JDK 25+ install, or configure your local Gradle JVM.
- Minecraft **1.21.11** + Fabric Loader and [Fabric API](https://modrinth.com/mod/fabric-api) to play.

## Build

```bash
./gradlew build      # output: build/libs/spotify-mod-<version>.jar
./gradlew runClient  # launch a dev client with the mod
```

In IntelliJ: open the folder as a Gradle project, set the Gradle JVM to a JDK 25+ install.


## Usage

Run these client-side (single player or on a server):

```
/spotify ui                        # open player (default key: O)
/spotify login                     # opens a screen to open/copy the auth link; approve once, then it stores credentials
/spotify play spotify:track:<id>   # or a playlist/album URI, or an open.spotify.com link
/spotify pause
/spotify resume
/spotify next
/spotify previous                  # one press restarts, a second within 400ms skips back
/spotify settings                  # preferences and keybindings
/spotify hud                       # toggle now-playing HUD
/spotify volume <0-100>
```

Credentials and the track cache are stored in `<game dir>/config/spotify-mod/`.

After the first `/spotify login`, the mod reconnects automatically every time you enter a world
using the saved credentials. If that saved login stops working, it asks you to run `/spotify login`
again.

## Mini-player and controls

The HUD appears while a track is active, honors Minecraft's hide-HUD setting (F1),
and uses three layouts (compact, wide strip, card) and three sizes (small, medium,
large), with compact/small as the unobtrusive default. The same panel is available in world-interaction screens, including
inventory, chests, crafting menus, signs and books. Drag its top handle to move
it; controls inside the panel do not click through to inventory slots. The
full Spotify screen remains fixed.

All eight shortcuts are configurable in both **Spotify → Configurações → Atalhos / teclas**
and **Minecraft → Options → Controls → Key Binds**. Both edit the exact same
native key mappings, persisted by Minecraft in `options.txt`.

| Default | Action |
|---|---|
| O | Open full Spotify UI |
| M | Toggle mini-player HUD |
| Numpad Enter | Move HUD (drag handle; R resets; Esc to return) |
| Numpad 6 | Next |
| Numpad 4 | Restart track; double press within 400 ms = previous |
| Numpad 5 | Pause / resume |
| Numpad + / - | Volume up / down (approximately 5%) |

The bindings are handled only during gameplay, not while typing in screens.
For compact keyboards, rebind the number pad shortcuts in either controls menu.

Preferences are stored in `config/spotify-mod/config.json`, for example:

```json
{
  "deviceName": "Minecraft (Spotify Mod)",
  "audioQuality": "NORMAL",
  "hudEnabled": true,
  "screenPlayerEnabled": true,
  "lyricsEnabled": true,
  "format": "COMPACT",
  "size": "SMALL",
  "hudPosition": {"x": 1.0, "y": 0.0},
  "screenPosition": {"x": 0.0, "y": 0.0}
}
```

Quality: `NORMAL`, `HIGH`, `VERY_HIGH`. Formats: `COMPACT`, `WIDE`, `CARD`.
Sizes: `SMALL`, `MEDIUM`, `LARGE`. Position fractions range from 0 to 1 and
are clamped to available GUI space after window/GUI scale changes.
Device name and audio quality apply on the next connection; use the
explicit **Reconectar** button in settings to apply them immediately.
Changing settings never edits `credentials.json`. Corrupt configs are backed up
before defaults are saved.

## Architecture

- `SpotifyService`: session lifetime, playback, scheduling and events.
- `SpotifyBrowser`: search, library, playlist metadata and browser networking.
- `SpotifyScreen`: UI and stale-response guards.
- `MiniPlayers` / `MiniPlayerPanel`: Fabric HUD and world screen hooks, shared rendering.
- `PanelLayout` / `PanelPointer`: shared scaled geometry and captured pointer input.
- `ConfigFile` / `PreferencesStore`: validated JSON, atomic asynchronous persistence.
- `SpotifyKeys`: shared native mappings and playback shortcuts.
- `CoverCache` / `CoverTextures`: bounded resource lifetime and render-thread texture registration.
- `Playhead`, `SpotifyUri` and `LookupResult`: independently testable behavior.

## Testing and builds

- Run `bash scripts/check-core.sh` for offline behavioral checks (JDK 21+).
- Run `./gradlew clean build` for full compilation, JUnit tests and packaging (JDK 25+).
- The GitHub Actions workflow attempts a build on Windows and Linux and uploads test reports and JAR artifacts.
- See [runtime acceptance checklist](docs/TESTING.md) for the real Minecraft and Spotify Premium checks.
- Keep `config/spotify-mod/credentials.json` private; do not commit or share it.

## Unofficial Spotify endpoints

Playback (librespot) and browsing use Spotify's internal, undocumented APIs: Pathfinder
(`api-partner.spotify.com`) for search, spclient for the library and metadata, and
`clienttoken.spotify.com` for the client token. Spotify does not support any of these, so any of
them may change or start refusing requests without notice. When that happens a feature degrades
gracefully instead of breaking the mod: failed or partial searches and library lookups report their status without claiming that no results exist. A search that starts failing with HTTP 412 means Spotify rotated a persisted-query
hash; copy the new hashes into `SpotifyBrowser.TABS`.

## Disclaimer

librespot is an unofficial, reverse-engineered implementation of the Spotify Connect protocol;
Spotify has never supported third-party clients. Using it may violate the Spotify Terms of Service.
Use at your own risk, with your own account.
