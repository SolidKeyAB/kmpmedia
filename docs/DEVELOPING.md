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
| Check the public API against `library/api/` (CI fails on an unrecorded change) | `./gradlew :library:apiCheck` |
| Record an intended public-API change (commit the `library/api/` diff with it) | `./gradlew :library:apiDump` |
| Regenerate the `llms.txt` package map (CI fails when it is stale) | `./gradlew :library:updateLlmsTxt` |

CI (`.github/workflows/build.yml`) runs two jobs in parallel. `android` runs on Ubuntu and returns the quick result. `apple-web` runs on macOS and covers iOS and wasm. A PR needs both to pass.
