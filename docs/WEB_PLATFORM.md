# Web Platform (wasmJs) — Spec

## Goal

Add `wasmJs` as a third target alongside Android and iOS. The core visual library
(all FX, particles, motion, dynamics, OGStage, shapes, looks, audio reactive, SVG
drawing, etc.) lives entirely in `commonMain` and renders via Skiko on web — it
requires **zero changes**. The work is entirely about fulfilling the `expect/actual`
platform contract for the web source set.

## Target

`wasmJs { browser() }` — Compose Multiplatform 1.7.3 (current) supports wasmJs via
Skiko. This is the future-facing web target; `jsLegacy` is not pursued.

## Build config changes (`library/build.gradle.kts`)

1. Add target:
   ```kotlin
   wasmJs { browser() }
   ```

2. Add `wasmJsMain` and `wasmJsTest` source sets, parented to `commonMain`/`commonTest`.

3. Move Ktor `api` deps out of `commonMain` into `androidMain` + `iosMain` only.
   The lib is **network-free** internally (zero Ktor imports in source). These are
   convenience re-exports for consumers. wasmJs consumers bring their own HTTP client
   (the `OGStageModel` AI seam is BYO-call by design — web consumers implement it
   with `window.fetch`).

4. Add `ktor-client-js` only if needed for a future wasmJs engine — not required for
   this initial pass.

## expect/actual surface — 19 files

### Trivial (web-native, 1-liners)

| commonMain expect | wasmJs impl | Web API |
|---|---|---|
| `PlatformUtil` | `PlatformUtil.wasmJs.kt` | hardcoded platform name string |
| `OGUUIDGenerator` | `OGUUIDGenerator.wasmJs.kt` | `js("crypto.randomUUID()")` |
| `ScreenDensity.getScreenDensity()` | `ScreenDensity.wasmJs.kt` | `window.devicePixelRatio` |

### Moderate (browser APIs, real implementations)

| expect | wasmJs impl | Web API |
|---|---|---|
| `loadImageFromUrl` / `loadImageFromPath` | `OGImageLoading.wasmJs.kt` | `Image()` element + `BitmapPainter` |
| `OGImageFileType` / `OGImageResourceFileType` | `OGImageSourceType.wasmJs.kt` | URL-only; path/resource = stub |
| `loadSVGFromUrl` / `loadSVGFromPath` / `loadSVGFromResource` | `OGSVGLoading.wasmJs.kt` | `fetch()` for URL; path/resource stub |
| `OGSVGDocument` / `OGSVGElement` / `parseSVGDocument` | `OGSVGParser.wasmJs.kt` | `DOMParser().parseFromString()` |
| `OGPlatformBitmap` / `OGImageProcessor` / `extractBitmap` | `OGImageProcessor.wasmJs.kt` | Canvas 2D `drawImage` + `getImageData` |
| `ImageBitmap.toPngBytes()` | `OGImageVector.wasmJs.kt` | Canvas 2D `toBlob`/`toDataURL` |
| `OGAudioPlayer` | `OGAudioPlayer.wasmJs.kt` | `HTMLAudioElement` (URL sources only) |
| `OGAudioSprite` | `OGAudioSprite.wasmJs.kt` | Web Audio `AudioBuffer` + `AudioBufferSourceNode` per clip (URL sources only) |
| `ogVectorizeText()` | `OGTextVector.wasmJs.kt` | Canvas 2D `measureText` + path approximation |

### Stub / NotImplementedError (device hardware, complex encoding)

| expect | wasmJs impl | Reason |
|---|---|---|
| `OGCameraPreview` | stub `NotImplementedError` | getUserMedia interop is complex; deferred |
| `OGMotionWind` | stub `NotImplementedError` | requires camera; deferred |
| `OGAVPlayer` | stub `NotImplementedError` | HTML5 video interop deferred |
| `OGVideoFileType` / `OGIVideoResourceFileType` | stub | no file system on web |
| `OGMp4Encoder` (internal) | stub `NotImplementedError` | WebCodecs API; deferred |
| `rememberOGAnimatedPainter` (GIF) | stub `NotImplementedError` | GIF decode on web deferred |
| `seedSvgFile` | stub no-op | no file system on web |

Stubs throw `NotImplementedError("not supported on web")` so callers get a clear
message rather than silent failure.

## What works on web (day 1)

Everything in `commonMain`:
- All FX: slash, lightning, speed lines, glow, after-image, fog, noir
- Particles + parametric shapes
- Motion, spring dynamics, follow chain, squash/sway
- OGStage (all layer types: solid, scene, particles, FX, text)
- OGStageAuthor / OGOfflineStageAuthor (describe→movie offline, no network needed)
- Audio reactive (FFT math is pure Kotlin)
- Looks / colour grade / blend
- SVG drawing (all commonMain drawing is Skiko-backed)
- Skin, cloth, depth primitives, corridor, atmosphere
- OGSway, OGSpring, OGStyledText, OGVectorizeText (via web Canvas impl above)
- OGCameraPreview → shows "not supported" composable

What **does not** work (stubs):
- Live camera feed, motion wind
- Video player
- GIF animated painter
- MP4 export

## Validation

After adding the target:
```
./gradlew :library:compileKotlinWasmJs
./gradlew :library:wasmJsBrowserTest
```

No existing tests need changing — `commonTest` already runs against all targets.

## Branch

`feat/wasmjs-web-target`

## Open questions (before merging)

- Demo app: add `wasmJs { browser() }` to the demo's build too, so we can run a
  live browser demo? (Probably yes — good marketing.)
- Ktor consumer warning: should the `api` re-export of Ktor be replaced with a note
  in the README telling web consumers which Ktor version to use themselves?
