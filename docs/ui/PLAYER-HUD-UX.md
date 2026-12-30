# Round 4 — shared player, settings and HUD appearance (steps 08–09)

> Historical round record. For the current implementation and acceptance status, see [UI overview](README.md); for reporting, see [error reports](../ERROR-REPORTS.md).

## Keyboard regression from PR #29

At a 320×240 logical GUI viewport the PIN toggle was completely outside the
scroll form; Tab used to skip it. Retained scroll containers now expose a
reveal contract. UiScene traverses visible/enabled focusable descendants,
reveals them from the innermost scroll ancestor outward, relayouts, and only
assigns focus when the target is actually visible. Shift+Tab uses the same
path, and partially clipped text input is additionally clipped to its
ancestors. Offscreen ordinary controls still cannot receive focus.

The regression test opens the actual Party creation form using the keyboard,
tabs to protection, enables it, types a PIN, navigates backward and forward,
and submits. It also reaches the bottom management control in room settings,
and covers nested scroll forms and disabled controls.

## Player and navigation
- Shared retained screen and separate presentation projection/binding on both
  loaders. Responsive split or stacked layout; prepared cover textures,
  transport buttons, keyboard/pointer seek, volume, search, library filtering,
  playlist navigation/play/shuffle, local audio status and lyrics.
- Request generation rejects late responses when navigating, closing or
  changing access; search state is kept per world, library/playlist metadata
  is reloaded through the existing service cache on reopen.
- Shared text measurement, bounded Unicode wrap/ellipsis and animated lyric
  cursor rendering, with layouts cached for neighbouring lyric lines only.
- Guest suggestions and host transport remain subject to existing domain
  validation. The UI does not fetch audio, metadata or lyrics independently.

## Settings and appearance
- Shared searchable settings categories. Device name, quality, HUD, menus,
  lyrics, scale and shortcut label mutations use the existing preferences
  methods and schema.
- Shared HUD appearance workbench: all presets, scale, palette, profile
  selection/rename/add/delete (explicit confirmation), clipboard JSON
  import/export, and a live synthetic preview through the existing HudRenderer
  and shared glyph backend.
- Existing per-element editor, RGB/transparency, drag/resize, native key
  capture and OAuth screens are linked rather than removed. World overlay
  behavior continues using the existing common HudRenderer/PanelLayout.
  Granular editor and key capture migration, visual parity, and performance
  certification are still outstanding.

## Enable and test

The new player/settings/appearance routes are opt-in for both clients via
JVM argument `-Dspotify.ui.sharedPlayer=true`. The existing player remains
the default until actual client acceptance, preserving its proven workflow.
The shared Party screens remain default, including the keyboard correction.
Existing keyboard/command entrypoints and world exit reset hooks select the
appropriate UI. No preference schema or dependencies have been added.

The real-client fixtures explicitly select the shared routes and capture
player/settings/appearance screenshots with offline synthetic metadata.
The Fabric fixture navigates between the new screens via actual input. The
Forge fixture opens the three actual production hosts. The original fixtures
remain in place to protect the existing workflows.

Local tests: 2,635 shared UI assertions and Java 8 classfile version 52 using
source/target mode; original core/Party/player/audio and six distribution
tests passed. The local JDK has no Java 8 API signatures and the Gradle
distribution download is blocked by network restrictions. CI is required
for full compile, API verification, game screenshots and packaging. Do not
claim certification or switch the default before those checks and acceptance.
