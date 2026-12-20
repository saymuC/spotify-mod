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
/spotify previous
/spotify volume <0-100>
```

Credentials and the track cache are stored in `<game dir>/config/spotify-mod/`.

After the first `/spotify login`, the mod reconnects automatically every time you enter a world
using the saved credentials. If that saved login stops working, it asks you to run `/spotify login`
again.

## Status / roadmap

Implemented:

- [x] In-game player with synchronized lyrics, covers and playback controls
- [x] Search + library/playlist browser
- [x] Automatic reconnect and keyboard shortcut to open the player
- [ ] Dedicated keybinds (play/pause, next, previous, volume)
- [ ] Now-playing HUD
- [ ] Config screen (device name, audio quality, output device)

## Architecture

- `SpotifyService`: session lifetime, playback, scheduling and events.
- `SpotifyBrowser`: search, library, playlist metadata and browser networking.
- `SpotifyScreen`: UI and stale-response guards.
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
