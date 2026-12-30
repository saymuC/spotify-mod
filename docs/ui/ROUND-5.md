# Round 5 — granular HUD editing, native shortcuts and regression preparation

> Historical round record. For the current implementation and acceptance status, see [UI overview](README.md); for reporting, see [error reports](../ERROR-REPORTS.md).

This round continues steps 08–09 and prepares step 10; it is not the final
certification of steps 10–11.

## Shared granular editor

The HUD Studio's **Editar elementos** route uses the same retained screen on
Fabric and Forge. Select the panel or any element (including hidden ones)
with the previous/next buttons, or select an element directly in the preview.
All editable geometry remains normalized in the existing HudProfile schema.
The preview uses the common HudRenderer and PanelLayout; dragging selects
the topmost visible element and the bottom-right handle resizes it.
Pointer movement edits an immutable draft; release commits once, even outside
the preview. Resize or screen closure cancels the gesture, and a concurrent
profile change cannot be overwritten by a stale draft.

Keyboard controls provide the equivalent position and dimension increments,
visibility, text scale/alignment, shortcut labels, HEX colors, default colors,
transparency, custom canvas size and normalized panel position. Bounds and
collision handling are enforced by the existing domain models. The advanced
RGB/classic editor and the existing precise position screen remain accessible.
No credential, playback, Party, relay or config schema changes are included.

## Shared native shortcut editor

The settings route now opens a scrollable common shortcut editor with native
labels, conflicts, mouse bindings, Esc to unbind, individual and global reset.
The adapters use each loader's existing Minecraft key mappings and options
persistence rather than defining a second key map. Tab reveals clipped
controls at compact viewports. Captured keys do not fall through to normal
screen navigation or trigger a second assignment on keyboard repeat.

## Evidence and remaining acceptance

- The dependency-free UI suite exercises clipped shortcut capture and reset,
  keyboard access to hidden HUD controls, invalid HEX draft retention, pointer
  release outside the preview and cancellation on resize.
- A JUnit binding test exercises actual preference mutations, valid/invalid
  HEX, transparent/reset colors, alignment, cancelled and committed gestures
  and configuration round-trip.
- Both actual-client screenshot fixtures now include the element and shortcut
  editors, in addition to the existing catalogue/player/settings/HUD/Party
  fixtures. These checks need CI execution; screenshots are not claimed as
  reviewed locally.
- Local Gradle wrapper cannot download its distribution in the sandbox.
  Full compilation, strict Java 8 API checks, real-client fixtures and
  packaged JAR verification are pending CI. The shared player flag remains
  opt-in until acceptance; do not delete the classic routes yet.
- Remaining: integrate optional OAuth/advanced RGB and position workflows
  further if needed, audit visual parity across viewports, measure performance,
  complete player acceptance and certify both final JARs. No release or merge
  is performed by this round.
