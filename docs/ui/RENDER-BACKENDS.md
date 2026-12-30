# Game adapters (round 2)

FabricUiBackend submits rectangles, gradient, glyph quads and prepared images via the
Minecraft 1.21.11 GUI pipeline and uses the GUI scissor stack. ForgeUiBackend uses
the legacy matrix stack, framebuffer scissor intersection and a batched textured
quad per glyph inside a single tessellator submission per text call. It captures
and restores the relevant scissor, blend, color, texture and alpha state per host
render. The shared ClipTransform converts GUI coordinates to clipped framebuffer
coordinates, including fractional scale and bottom-left origin.

Both hosts create a scene and one atlas on initialization, reuse them on resize,
and dispose the atlas and input state when removed. They return to their parent
on ESC; neither calls any playback/Party method. Mouse release, scroll, key
modifiers and Unicode input are translated into the common scene. Physical
Enter/Tab repeat does not invoke actions. Native clipboard access is confined to
the host; masked PINs cannot be copied or cut.

Typography: DejaVu Sans-derived SUI Sans regular/bold, one 768×504 RGBA texture
(~1.48 MiB uncompressed). The PNG and glyph metrics are embedded in common Java
for identical packaging without adding a build/runtime dependency. The license is
in FONT-LICENSE.txt and in SharedFont.LICENSE. Latin-1, Latin Extended-A, common
punctuation, arrows and checkmark covered. Unsupported glyphs use the same square
fallback; full Unicode shaping, RTL and optional vanilla fonts are not yet supported.

Actual graphical fixtures use ComponentPreview with synthetic data. No production
screen links to it; the scope guard permits only the two exact client test harnesses
in addition to existing UI-only paths. Existing game surfaces remain unchanged.
No benchmark establishes real GPU/CPU performance yet. The adapter is new code
and needs full CI (including graphical launches) before migration.

Both hosts now map Up/Down to shared input for the focusable report preview; Home/End reach its edges.
