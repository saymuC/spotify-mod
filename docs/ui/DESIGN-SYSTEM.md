# Design system v0.1

Original game overlay, not a copy of another app. The owner's design tokens are implemented
as an immutable Theme, with a second high-contrast palette. Surfaces are neutral,
with green for main actions and red for destructive actions. Use explicit labels
for status and permissions; color must not be the sole signal.

| Token | Default |
|---|---|
| background | #101214 |
| surface | #191C20 |
| elevated | #24282E |
| border | #353B43 |
| accent | #1ED760 |
| primary text | #F5F7FA |
| secondary text | #AAB2BF |
| warning | #F4B860 |
| danger | #F06470 |

Spacing: 4/8/12/16/24/32 logical units; default radius 8; button height target 28;
body 12 and heading 16. Typography contracts are ready, but the actual redistributable
font/atlas, Unicode fallback and icons are required in backend round. Do not claim
font parity using the two default Minecraft fonts.

Viewport: 75–150% independently from Minecraft GUI scale; compact <480, intermediate
480–759, wide >=760 logical pixels. Future screens must choose a compact flow when
space is limited, with scrolling rather than inaccessible controls.

Motion: use a monotonic clock; normal, reduced (quarter duration), off (instant).
A scalar smoothstep primitive is tested. Full color/opacity tracks and integration
are pending. Never block input for a transition.

## Screen structure (concept, not a screenshot)
- Discovery: header, server/friends tabs, room filter, create action, virtual cards,
  invitation entry and status.
- Create: name, capacity, permission, PIN option in separate labeled rows, submit/back.
- Active room: track and progress, members, queue, connection state and explicit leave.
  Compact layout reuses components in tabs instead of compressing the wide layout.
- Confirmation: clear consequence and cancel action for leave/end/kick/ban.
