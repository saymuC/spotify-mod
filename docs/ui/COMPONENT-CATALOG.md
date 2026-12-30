# Implemented foundation

| Class | API / use | States / checks |
|---|---|---|
| Flex | row/column, padding/gap, child weights | deterministic geometry, hidden children, tiny viewport |
| Label | body/muted/heading, setText | semantic typography, clipped overflow |
| Button | kind, label, loading, selected, action | hover, pressed, visible focus, disabled/loading, release activation |
| TextField | limit, mask, code-point predicate, changed callback | Unicode scalar editing, selection, PIN masking, caret |
| VirtualRange | count, row height, viewport, scroll | bounded visible indexes incl. partial rows |
| Transition | target, monotonic timestamp, duration, motion | interruption, reduced and off |

Components have no Minecraft dependencies. Add via UiNode.add; detach via remove.
Set enabled/visible through the common API; only the scene owns focus/capture.
No game actions on draw. TextField.setValue is a silent programmatic update, whereas
typing invokes changed; do not put credentials or PIN in logs.

The remaining component catalogue in the master plan is not implemented yet.
