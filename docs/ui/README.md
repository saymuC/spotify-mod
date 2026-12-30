# Spotify UI Core (SUI)

The master plan is the owner's supplied brief. Rounds 1–2 establish a Java 8-compatible retained UI foundation, shared typography, and optional game hosts without replacing any production screen or changing audio/Party behavior.
Round 3 migrates music rooms to the shared UI by default, retaining the classic screens as an explicit fallback. Round 4 corrects keyboard access for scroll forms and adds opt-in shared player, settings and HUD appearance workbench. Round 5 continues granular HUD/native shortcut migration. Round 6 addresses real screenshot defects, shared authorization/RGB and certification evidence; final acceptance remains pending. The reporting round adds a shared, consent-based report screen and an independent server endpoint; it does not change Party or audio protocol. The next round aligns shared rooms with the classic player palette and compact layout by default, retains the modern theme when the shared player is selected, and adds version notifications on both loaders. The follow-up uses native Minecraft fonts, button skins and game backgrounds for the classic room presentation, preserving shared retained input and keyboard forms. Reports can include a reviewed recent log, and preview notification testing is available. No release workflow is introduced.

| Round | Scope | Acceptance |
|---|---|---|
| 1 | 00–02: audit, tokens, core; initial controls and motion primitives | Offline checks, isolation guard, baseline fixtures inventoried |
| 2 | 03–05: game backends, common glyph assets, remaining controls and accessibility | Real both-client graphical tests, geometry and pixel comparisons |
| 3 | 06–07: room discovery and active room | Existing commands only; all Party flows and offline visual fixtures |
| 4 | 08–09: music navigation and HUD/settings | Preserve all existing capabilities and preference schema |
| 5 | 08–10: granular HUD, native shortcuts and regression preparation | Shared controls, draft gestures and additional actual-client fixtures |
| 6 | 09–11: remaining shared workflows and certification evidence | Actual screenshot fixes, render probes and packaged UI checks |
| Reporting | Shared error-report form; review, confirmation, keyboard preview | No automatic upload; mock delivery and privacy checks |
| Update and room alignment | Classic/shared theme selection, room layout and notification entry point | Compact/wide viewports, keyboard forms, exact-target release catalog tests |
| Final acceptance | 10–11: certification and cleanup | Visual targets, real hardware and player acceptance, classic removal only after approval |

Each round uses a separate reviewed PR, with small logical commits where practical.
No merge, deployment, or release is performed by the UI developer. Do not call a stage
certified if its real-client checks are missing.

- [Owner's master plan](MASTER-PLAN.md)
- [Current audit](CURRENT-UI-AUDIT.md)
- [Design system](DESIGN-SYSTEM.md)
- [Architecture](UI-ARCHITECTURE.md)
- [Component catalogue](COMPONENT-CATALOG.md)
- [Music rooms migration](PARTY-UX.md)
- [Player and HUD migration](PLAYER-HUD-UX.md)
- [Granular HUD and shortcut migration](ROUND-5.md)
- [Round 6 certification evidence](ROUND-6.md)
- [Testing and evidence](TESTING.md)
- [Domain isolation](adr/004-domain-isolation.md)

- [Error reporting and privacy](../ERROR-REPORTS.md)
