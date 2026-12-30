# Round 6 — remaining shared workflows and certification gates

> Historical round record. For the current implementation and acceptance status, see [UI overview](README.md); for reporting, see [error reports](../ERROR-REPORTS.md).

This round continues steps 09–11. It is not a declaration that the master
plan's acceptance checklist has passed.

## Actual evidence from the merged PR #31

The GitHub Actions runs for head c355e0f both completed successfully:
Unified UI core (52677415265) and Build and tests (52677415268).
The latter produced both distributable kinds, actual-client screenshots
and the catalogue comparison (artifact 18211226101). The actual prior
catalogue normalized global RGB SSIM was **0.901931**, not the required 0.99.
Panel extents were 720x464 physical pixels on both clients. We inspected
the PNGs, not just the green status of the workflow.

Observed issues:
- Forge's vanilla inventory tutorial toast obscured the catalogue and other
  screenshots; the catalogue button was also hovered on Forge only.
- Both clients clipped text in short text fields because a symmetric 8px
  inset also reduced the vertical text viewport.
- Unsupported constant navigation symbols rendered as empty boxes; the
  numpad Enter label was also ambiguous in the shared key editor.
- The wide player spaced the song title and artist much too far apart.

The fixes disable the fixture-only inventory hint, move the fixture cursor
to a neutral position, separate field text padding axes, use supported
navigation symbols, fit overflowing button labels and place the wide player
metadata in bounded rows. A smaller compact HUD preview leaves more space
for scrolling its editor.

## Remaining workflows

- Shared authorization screen with native browser and clipboard callbacks;
  the URL is never drawn or placed in the scene. Existing Spotify login and
  reconnect lifecycle is unchanged. Test screenshots use an inert fake URL,
  never contact Spotify, and never open the browser or clipboard.
- RGB controls for foreground and background in the shared element editor,
  keyboard fine steps, large steps with Shift, Home/End, pointer release
  commit and exact HEX values. The existing profile schema handles colors
  and transparency. The prior advanced square/hue editor is still reachable
  through the classic route; the legacy precise world-position editor also
  remains accessible, since it previews the actual game environment.

## Regression and evidence gates

- Java 8-compatible UI tests include field clipping, supported controls, RGB
  events/cancellation, authorization callbacks, several logical viewport
  sizes, and a bounded frame-probe ring.
- A CPU-only benchmark covers catalogue and active Party with 1,000 queue
  entries, checking finite draw submissions and no domain actions. It is
  diagnostic: it does not measure Minecraft rendering, FPS, GPU, or memory.
- Both actual-client fixtures record bounded render submission p50/p95 on
  the catalogue and player. These are runner/software-renderer timings, not
  a low-end hardware certification or whole-frame FPS measurement.
- The CI comparison inventories seven production/fixture screen pairs and
  compares equivalent fixed regions of the catalogue and authorization
  screen. Different viewport dimensions and player states are reported,
  not disguised as equivalent images. SSIM and per-region target_met are
  recorded. The CLI supports a strict --minimum .99 gate; CI remains diagnostic
  during calibration because the prior real evidence did not meet the target.
- Actual built JARs are checked for the required common screens and native
  hosts, Java 21/Java 8 project bytecode and absence of fixture mod classes.
  Existing distribution and Java 8 full-archive checks still run.
- The verification tools are tested against synthetic images/ZIPs, including
  mismatched geometry, missing evidence and invalid class versions.

Local Gradle remains unable to download its distribution. Full builds,
packaged JAR checks, real screenshots and actual render timings for this
round are pending CI. The shared player remains opt-in; Party remains
shared by default. No audio, Party protocol, config schema, release or
deployment changes.

## Acceptance still outstanding

Before enabling the shared player by default or deleting classic paths,
review this round's real PNGs, meet the 0.99 visual threshold or have the
owner explicitly approve a justified revised rasterization criterion,
validate the full viewport/scale matrix and actual HUD/Party frame cost,
memory, FPS, and confirm real two-client player acceptance on hardware.
Do not infer those outcomes from the CPU-only benchmark or green CI status.
