# Shared core architecture

All classes in common/.../ui are platform-free and compiled as Java 8.
No new runtime dependencies. A scene owns a persistent root and routes input;
the tree is laid out only when bounds or layout-affecting properties change.
Flex is a deterministic proportional row/column. Children are clipped to their
ancestors; later siblings are topmost for hit tests. A detached, hidden or disabled
component loses capture/focus on the next scene preparation. Screen close only
clears local input state and does not send domain commands.

RenderBackend is an explicit port: logical coordinates, stacked transforms and clips,
rectangles, rounded rectangles, gradient, text measurement, and opaque prepared textures.
Backends must restore exact prior state in finally-safe pairs. Convert pointer coordinates
through Viewport, not through independent component offsets. The scene owns input
capture and triggers activation once on matching release; keyboard hosts must suppress
repeat activation and game hotkeys when the UI consumes input.

Future backends must translate clipping to the correct scaled framebuffer, account
for nested transforms, implement shared glyph metrics and test state restoration.
No renderer should load assets or send commands. The existing HudCanvas remains
untouched. New game hosts should be opt-in until verified.

Domain bindings are separate from components: future screen/controller code reads
immutable snapshots and delegates explicit user actions to existing public methods.
No domain imports in this first shared core.

Round 2 adds real platform hosts/backends, fixed-height VirtualList, bounded history, scroll dispatch and TextField clipboard/caret controls. Full layout measurement, modal and tab focus rules, shared preferences, animation integration, and domain view models remain work for subsequent migration. See RENDER-BACKENDS.md for the platform details. Production screens remain unchanged.

The shared `ReportScreen` holds presentation state only. Its client binding snapshots and sanitizes the diagnostic; only the explicit confirmation callback can initiate a network request. See [reporting](../ERROR-REPORTS.md).
