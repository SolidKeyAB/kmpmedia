# Developing the library

Gradle only builds the tasks you name, so ask for one target instead of running `./gradlew build`.
`build` compiles every target, links 4 iOS frameworks and runs every test suite.

| What | Command |
|------|---------|
| Android compile only (fastest) | `./gradlew :library:compileDebugKotlinAndroid` |
| Android JVM unit tests | `./gradlew :library:testDebugUnitTest` |
| One test class | `./gradlew :library:testDebugUnitTest --tests "*OGSynthTest"` |
| iOS simulator tests (macOS) | `./gradlew :library:iosSimulatorArm64Test` |
| Web (wasm) compile | `./gradlew :library:compileKotlinWasmJs` |
| Regenerate the `llms.txt` package map (CI fails when it is stale) | `./gradlew :library:updateLlmsTxt` |

CI (`.github/workflows/build.yml`) runs two jobs in parallel. `android` runs on Ubuntu and returns the quick result. `apple-web` runs on macOS and covers iOS and wasm. A PR needs both to pass.

## Performance gates

Every lib feature has to hold ~60 fps in a real game. CI can't measure fps honestly (shared runners
are noisy), so two exact, machine-independent checks catch the regressions that would cost it:

| Gate | What it checks | Command |
|------|----------------|---------|
| Frame cost (`quality/OGFrameCostTest`, wasm) | Each built-in preset of fog, flame, aurora, vortex, lightning and particles is drawn into a counting canvas at fixed times. Its worst frame (draw calls, `drawPath`s, `saveLayer`s, clips) must stay within the budget in the test. | `./gradlew :library:wasmJsBrowserTest --tests "*OGFrameCostTest"` |
| Golden signature (`quality/OGGoldenSignatureTest`, wasm) | The same presets are rasterized by Skia at 0.05 s and 1 s. Each frame is reduced to an 8×8 grid of average coverage, which must match the committed signature within 6/255 per cell. That catches an effect that vanished, moved, doubled or went solid, and ignores anti-aliasing noise. | `./gradlew :library:wasmJsBrowserTest --tests "*OGGoldenSignatureTest"` |
| Allocation (`quality/OGFrameAllocationTest`, Android JVM) | `OGParticleSystem.update` (every preset) and `OGCloth.step` allocate 0 bytes per frame once warm. | `./gradlew :library:testDebugUnitTest --tests "*OGFrameAllocationTest"` |

The presets both wasm gates cover are listed once, in `quality/OGPresetFrames.kt`. A new preset,
or a change that moves a cost or a look, fails the gate, and the failure message prints the measured
lines to paste into `BUDGETS` or `GOLDENS`. Raising a budget or re-recording a golden is a deliberate
edit, so give the reason in the PR. Real-device fps is still checked by hand in a game.
