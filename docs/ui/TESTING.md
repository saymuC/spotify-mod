# UI evidence and gates

- Run `bash scripts/check-ui-core.sh` with a full JDK (uses javac --release 8).
- `bash scripts/check-core.sh` is the existing offline regression suite.
- `python scripts/check-ui-scope.py BASE HEAD` checks the UI PR diff and shared imports.
- Local environment has JDK 21 runtime/compiler module but no ct.sym; fallback
  `UI_CORE_SOURCE_TARGET_ONLY=1 bash scripts/check-ui-core.sh` exercises Java 8 syntax/target
  on JVM 21, not the Java 8 API surface. CI deliberately uses full JDK --release 8.
- CI must run existing builds, legacy Java 8 packaged fixture and graphical smoke.
  Actual-client screenshots and render submission probes exist from rounds 5–6; see [round 6](ROUND-6.md). Hardware FPS and visual acceptance remain pending.
- Before screen migration: use deterministic fixtures, normalized screenshots on both
  clients, compare geometry within one logical pixel and SSIM >= 0.99; test
  854x480 through 4K at supported GUI scales, real host/guest pairs and UI reopening.
- Player acceptance (12–20 volunteers) and low-end benchmarks are future gates.

Current tests use a fake recording backend, checking clip/transform balance and
that render never triggers an action. This is not proof of graphics parity or FPS.

## Round 2
Both existing client smoke harnesses open the same ComponentPreview, capture
`spotify-sui-catalogue.png`, and exercise host click routing. Fabric uses its real
GLFW fixture; Forge dispatches mouse methods in the actual client. Offline checks
cover glyph advances/fallback, atlas header, scissor math, virtual item reuse,
mask/clipboard, navigation and component fixture sizes. The real-client screenshots
must be inspected and compared; no claim of SSIM >=0.99 or target frame budgets yet.

The new catalogue parity job downloads both real-client screenshot artifacts,
verifies the known panel proportions and accent pixel presence, saves normalized
crops, and reports global RGB SSIM against the 0.99 target. SSIM is initially
diagnostic while GPU rasterization is calibrated; run the comparator with
`--minimum .99` to enforce the strict threshold. The full matrix and local
performance evidence are still pending.

## Round 6
See [ROUND-6.md](ROUND-6.md) for the verified prior CI artifact score,
visual corrections, expanded evidence checks, CPU-only benchmark and actual
client submission timing. SSIM below target is reported explicitly and
remains a blocker for final visual certification.

Reporting adds a 320×240 consent/keyboard test and opens the report screen in both offline graphical fixtures. No fixture contacts Discord.
