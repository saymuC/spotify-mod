# Spotify Mod

Play your Spotify library inside the Minecraft client, using your real Spotify account.

A Fabric client-side mod that embeds [librespot-java](https://github.com/librespot-org/librespot-java)
(an unofficial Spotify Connect client) and exposes playback through a `/spotify` command.

## Requirements

- **Spotify Premium** — the account used must be Premium, otherwise streaming is blocked.
- **JDK 25 or newer to run Gradle.** Fabric Loom for Minecraft 1.21.11 refuses to load on Java 21,
  even though the mod itself is compiled for Java 21. Point `org.gradle.java.home` in
  `gradle.properties` at a JDK 25+ install (or set `JAVA_HOME`).
- Minecraft **1.21.11** + Fabric Loader and [Fabric API](https://modrinth.com/mod/fabric-api) to play.

## Build

```bash
./gradlew build      # output: build/libs/spotify-mod-<version>.jar
./gradlew runClient  # launch a dev client with the mod
```

In IntelliJ: open the folder as a Gradle project, set the Gradle JVM to a JDK 25+ install.
The local Gradle used during development lives at `D:\Downloads\gradle-9.9.4-bin\gradle-9.9.4`.

## Usage

Run these client-side (single player or on a server):

```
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

First cut: authentication + playback control via command.

- [ ] Keybinds (play/pause, next, previous, volume)
- [ ] Now-playing HUD
- [ ] Search + library/playlist browser
- [ ] Config screen (device name, audio quality, output device)

## Unofficial Spotify endpoints

Playback (librespot) and browsing use Spotify's internal, undocumented APIs: Pathfinder
(`api-partner.spotify.com`) for search, spclient for the library and metadata, and
`clienttoken.spotify.com` for the client token. Spotify does not support any of these, so any of
them may change or start refusing requests without notice. When that happens a feature degrades
gracefully instead of breaking the mod: a failed search says so, and an empty or partial library
is shown as-is. A search that starts failing with HTTP 412 means Spotify rotated a persisted-query
hash; copy the new hashes into `SpotifyService.TABS`.

## Disclaimer

librespot is an unofficial, reverse-engineered implementation of the Spotify Connect protocol;
Spotify has never supported third-party clients. Using it may violate the Spotify Terms of Service.
Use at your own risk, with your own account.
