# Round 3 — shared music rooms (steps 06–07)

> Historical round record. For the current implementation and acceptance status, see [UI overview](README.md); for reporting, see [error reports](../ERROR-REPORTS.md).

The production entrypoints on Fabric and Forge now host the same retained
`PartyScreen` and presentation-only `PartyView`. `PartyUiBinding` translates
existing snapshots and intents; the original PartyClient, protocol, server,
transport, playback and authentication remain unchanged.

## Implemented
- Server/friends directory, room/host search, occupancy, PIN and full-room
  indicators, virtual rows, scroll retention and invitation count.
- Separate create, join, settings, player/friend, invitation, submission and
  participant views. Forms scroll independently of actions; PIN is masked.
- Active room with existing track metadata, cached cover, progress/time,
  connection vs local audio states, queue, members, requests and management.
  A wider layout displays members alongside queue/requests; compact layouts
  switch tabs.
- Existing permissions, command IDs and response correlation; duplicate
  submissions are blocked until response or timeout. Destructive actions
  require an explicit confirmation; closing the UI does not leave the room.
- Both game hosts retain the previous screen as an explicit troubleshooting
  fallback: JVM property `-Dspotify.ui.classicRooms=true`. No new config files.

## Verification and boundaries
The deterministic UI checks exercise real shared nodes and input dispatch
with synthetic snapshots: directory filters, PIN, unrelated responses,
double submits, join/create, queue action, host-only controls, confirmation,
guest audio state, navigation and compact viewport layout. Existing Fabric
room transport fixtures now click shared nodes rather than vanilla widgets.
Existing Forge smoke tests continue opening the actual production screen.

The protocol exposes invitation acceptance but no explicit decline command;
this UI does not invent one or change server rules. Covers use existing cached
textures only, with a neutral placeholder when missing. Authentic player
avatars are not in the supplied snapshots; names and roles are displayed.
Track suggestions and automatic playback remain handled by the existing
domain. UI-only progress is not a playback or synchronization guarantee.

Local checks: Java 8 source/target and classfile 52 (the local JDK is missing
the release API signatures); core behavior, distribution tests and scope guard.
The Gradle distribution download is blocked in this workspace. Full compile,
real-client graphics, cross-client parity and performance evidence remain CI
and round-5 acceptance items, not claimed as passed locally.
