# Round 1 evidence and gates

- Run `bash scripts/check-ui-core.sh` with a full JDK (uses javac --release 8).
- `bash scripts/check-core.sh` is the existing offline regression suite.
- `python scripts/check-ui-scope.py BASE HEAD` checks the UI PR diff and shared imports.
- Local environment has JDK 21 runtime/compiler module but no ct.sym; fallback
  `UI_CORE_SOURCE_TARGET_ONLY=1 bash scripts/check-ui-core.sh` exercises Java 8 syntax/target
  on JVM 21, not the Java 8 API surface. CI deliberately uses full JDK --release 8.
- CI must run existing builds, legacy Java 8 packaged fixture and graphical smoke.
  No screenshots or FPS measurements exist for this new core yet.
- Before screen migration: use deterministic fixtures, normalized screenshots on both
  clients, compare geometry within one logical pixel and SSIM >= 0.99; test
  854x480 through 4K at supported GUI scales, real host/guest pairs and UI reopening.
- Player acceptance (12–20 volunteers) and low-end benchmarks are future gates.

Current tests use a fake recording backend, checking clip/transform balance and
that render never triggers an action. This is not proof of graphics parity or FPS.
