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

## Round 2 additions
- Surface: background/panel/elevated with shared spacing.
- Toggle: checked state, explicit tick, focus and callback.
- ProgressBar: clamped finite state, semantic accent.
- VirtualList: visible rows only, retained overlapping rows, scroll and numeric
  position preserved after data refresh; index order used for keyboard navigation.
- Navigation: bounded history with safe back behavior.
- TextField: pointer caret positioning, select/copy/cut/paste, filtered paste,
  protected PIN clipboard output. Host owns actual clipboard.
- ComponentPreview: local visual fixture for both hosts; not a production route.

Remaining: modal, tabs, dropdowns, tooltips, richer flex sizing, sliders, keybind
capture and animation integration across all controls. Reduced motion primitive
exists but preference saving, scaling and theme controls are not exposed yet.

## Report review

`ScrollColumn.enableKeyboardScroll()` opts a read-only preview into the focus order; Up/Down scroll and Home/End reach its boundaries. `ReportScreen` uses presentation callbacks only, and sends only after a separate confirm action.
