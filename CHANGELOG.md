# Changelog

All notable changes to **KMPMedia** are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/), and the project aims for
[Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- `OGTextField` + `OGTextFieldSpec` (`@Serializable`) + `OGTextFields`: a **hand-inked text field**. Standard
  `BasicTextField` editing (keyboard options and actions, single or multi-line, selection, cursor,
  accessibility) inside a tail-less inked panel frame, with a placeholder. The whole look is a JSON skin:
  frame fill / rim / wobble / padding, a focused rim colour, text, placeholder, caret and selection
  colours, font size, minimum height. Every colour may be a theme role (`"@ink"`) resolved from
  `LocalOGColorRoles`. `OGTextFields` has the codec, `fieldPrompt` and presets `ink`, `clean`, `night` and
  `roles` (fully themed: expects roles `panel`, `ink`, `muted`, `accent`). Colours resolve once per spec /
  roles change; the frame outline is cached per size.
- `OGInkPenSpec` (`@Serializable`) + `OGInkGlyph.inkOutlines` / `toInkPath`: **inked icon weight**. An icon is
  drawn as filled outlines: each stroke a ribbon with round ends and joins. `body` (`0..1`) makes the
  width swell toward the middle, thin toward loose ends and breathe slowly along the line, so a stroke
  icon reaches the visual weight of filled, roughened lettering (`OGStyledText`). `width` / `roughness`
  are fractions of the icon size; `OGInkPenSpec.Bold` is a ready heavy pen. `OGInkStroke.fill` paints a
  closed stroke's interior solid. `OGInkGlyphs` reads and writes `"fill"` per stroke and the pen
  (`decodePen` / `encodePen`); `glyphPrompt` documents `fill`. The outline is built once per size.
- `OGColorRoles` + `LocalOGColorRoles`: **theme roles for JSON skins**. Any colour in an `OGControlSpec`,
  `OGSliderSpec` or `OGBalloonSpec` (including gradient stops and garnish colours) may be `"@role"`
  instead of a hex value. The app provides the role colours from its theme once, near the root, so one
  skin, written by hand or by a model, follows every theme the app has. Role names are case-insensitive.
  An unknown role is an error (`color` throws, naming the role and the known ones); check model-authored
  JSON first with `unknownRoles(json)`, and add `promptHint()` to any skin prompt so the model uses the
  app's roles. Colours resolve once per spec/size, never per frame. `Modifier.ogBalloon` takes `roles`;
  `OGPopover`, `OGSlider` and `OGControl` read `LocalOGColorRoles`.
- `OGControlSpec.background` / `content`: the face and label/ink colours can live in the skin (hex or a
  role); `null` (default) keeps the composable's `backgroundColor` / `contentColor` arguments.
- `OGControl(onClick, contentDescription, …, content)`: a **content-slot** overload with the same fill,
  ink outline, depth lip, garnish and `ogButton` press feedback, for icon buttons. The label overload is
  now built on it. A disabled control halves the content's opacity, as it did the label's.
- `OGControlSpec.round(diameter = 44f)`: any skin as a circle (width = height = diameter, corners = half),
  keeping its outline, fill, depth and press effect. `OGControlSpec.width` fixes the face width in `dp`
  (`null` = from the modifier, as before).
- `OGInkGlyph` + `OGInkStroke` + `OGInkIcon`: hand-inked icons as plain data. Strokes in a unit box,
  roughened per `seed` with `roughenVertices` and filled with an `OGInkPenSpec` (`pen` replaces a separate
  stroke width and roughness); the outline is cached per size.
  Standard set: `Back`, `Close`, `Menu`, `Chat`, `Speaker`, `SpeakerOff`, `SpeakerMuted`, `Replay`,
  `Info`. Build your own with `OGInkGlyph.fromGrid`; `inked` is pure and `toPath` gives a cacheable
  `Path`.
- `OGBalloonSpec` + `OGBalloonTail` + `Modifier.ogBalloon` / `ogBalloonPath`: a hand-inked
  balloon frame (cream fill, inked rim, a tail on any edge at any position). `tail = null` is a tail-less
  inked **panel**, so the one primitive skins speech bubbles, popovers and dialog containers. The outline
  is built once per size; `ogBalloonOutline` is the pure geometry.
- `OGBalloons`: JSON codec, model prompt (`balloonPrompt`) and presets `speech`, `panel`, `banner`,
  `tooltip`, `night`. `OGBalloonSpec` is `@Serializable` (colour strings, sizes in dp).
- `OGInkGlyphs`: a model or designer draws an icon as JSON strokes on a 24 grid; `decodeGlyph` turns it
  into an `OGInkGlyph` (points clamped to the grid, degenerate strokes dropped), `encode` writes one
  back, and `glyphPrompt` constrains a model to a clean line icon.
- `OGControls.controlPrompt` documents the new `width` (round icon buttons as JSON).
- `OGPopover`: content in a balloon whose tail points at its anchor, springing open from the tail tip with
  `OGSpringValue`. Built on the common `Popup`; anchors to its parent layout like a dropdown menu, opens
  `Below` or `Above`, flips when there is no room and stays inside the window. The spring runs only while
  it moves, and scale / fade are applied in the draw phase.
- `OGSlider`: a **skinnable slider**. All the behaviour (tap to jump, drag to slide, `steps` snapping like
  Material's slider, a press squash, at least 44dp tall, range and set-progress accessibility semantics)
  with the look supplied as data or code:
  - `OGSliderSpec` (`@Serializable`): track thickness, roundness, colours and an optional gradient; thumb
    shape `circle` / `pill` / `square` / `diamond` / `polygon` (any outline, e.g. a star) / `glyph` (an
    `OGInkGlyph`) / `none`; hand-drawn ink (or `null` for crisp); ticks at the steps; press scale.
  - `OGSliders`: JSON codec, model prompt (`sliderPrompt`) and presets `ink`, `plain`, `thin`, `chunky`,
    `star`, so an agent can author a slider look without code.
  - `track` / `thumb` draw slots (`DrawScope.(OGSliderFrame) -> Unit`) replace that part of the spec's
    drawing for a look the spec can't express.
  The value is read in the draw phase, so dragging never rebuilds the outlines. `ogSliderFraction`,
  `ogSliderSnap` and `ogSliderThumbOutline` are pure.
- `inkOutline`: ink any outline with a *smooth* wobble that follows arc length (resampled every quarter
  wavelength), so tight arcs and long straight edges get the same gentle hand, with no zigzag. Closed
  outlines wrap seamlessly.

### Changed (binary)
- `OGControlSpec` gained a last `width` parameter, so its JVM constructor and `copy` signatures changed.
  The change is source-compatible, but code compiled against 1.68.0 that builds an `OGControlSpec` must
  be recompiled.

## [1.68.0] — 2026-12-26

> **Clouds and a tornado.** Shaped side-view clouds with a view angle, an opt-in cloud look for the sky
> backdrops, a vortex-column particle field, and a tornado tile event.

### Added
- `OGCloudSpec` + `drawOGCloud` + `OGCloudView`: side-view clouds as plain data. 1 to 4 solid layers
  stacked back to front, each edge a union of round arcs in a few size levels over a flat base, so
  tops are rounded with sharp creases between them. Composable knobs instead of fixed forms: `anchor`
  (grow up from a base, or hang down from the top), `envelope` (edge-to-edge bank .. single dome),
  `layers`, `billow`, `lumps`, `detail`, colours, `churn`, `drift`, `opacity`, `seed`.
  `drawOGCloud` draws into any `Rect` of your own `Canvas` with a reused `OGCloudScratch`.
  Cost: at most 4 path fills per frame, no gradients, no paths or arrays allocated per frame; each
  arc is computed once per frame, so a field of 8 clouds costs about 0.2 ms on a desktop JVM. A cloud with no valid churn and no
  drift runs no frame loop.
- `drawOGCloud(pitchDeg)` / `OGCloudView(pitchDeg)`: view angle for clouds, +/-45 degrees (0 = side view,
  as before). Looking down, the far layers stand taller and the front layers lighten (sunlit tops);
  looking up, the near layers rise toward the far ones (the stack levels out) and every layer darkens
  toward `shadeColor`. The tallest layer fills the box at any pitch and for any layer count. Pass one value to every
  cloud in a scene. It shifts layer heights and tone only; it does not draw a visible base or top plane.
- `OGClouds`: JSON codec, model prompt and presets `CUMULUS`, `BANK`, `STORM_CANOPY`, `FOG_BANK`
  (data only; any knob combination is a valid cloud).
- Opt-in shaped clouds in the sky backdrops: `OGAtmosphereSpec.cloud` and `OGScrollLayer.cloud`
  (for a `CLOUDS` layer). `null` (default) keeps today's flat ovals with identical output. Set, the
  clouds sit at the same seeded spots, each with its own seed offset, using the spec's own colours
  (in `OGAtmosphere` they draw in front of the sun). `drawOGAtmosphereFrame` and
  `drawOGScrollDepthFrame` take an optional `timeSec` for cloud churn and drift; the views run a frame
  clock only when a set cloud actually moves.
- `drawOGCloud(seedOffset = …)` so a field of clouds can share one spec and one scratch while each
  looks different.
- `OGParticleColumn` + `OGParticleSpec.column`: a **vortex column**. Particles are sucked onto a vertical
  funnel and orbit it, seen side-on, with far-side particles shrunk and dimmed (`depth`). It is a force on
  the velocity (a spring toward the axis plus a limit-cycle pull onto the funnel wall), so gravity, wind,
  drag and turbulence still apply. The tornado / dust-devil / waterspout look. `null` (default) = off,
  output unchanged. Also accepted in AI-authored `.particles` JSON.
- `OGEvents.Tornado(...)`: a tile-anchored natural-disaster effect beside `Thunder` / `Earthquake` /
  `Flood` (same signature: `targetX/Y`, `tileWidth/Height`, `durationMs`, `seed`, `tileContent`, `onDone`).
  A storm canopy gathers, a tapered, swaying funnel descends out of it and touches down on the tile,
  a ground dust ring kicks up, debris is sucked in and orbits the funnel (`OGParticleColumn`), the tile
  is ripped off and spun up into the vortex, and the funnel ropes back up into the cloud.
  Not yet tuned on a device.

### Changed (binary)
- `OGAtmosphereSpec` and `OGScrollLayer` gained a `cloud` parameter and `OGParticleSpec` gained `column`,
  so their JVM constructor and `copy` signatures changed. `drawOGAtmosphereFrame` and
  `drawOGScrollDepthFrame` gained an optional `timeSec`, so their old signatures are gone. All of this is
  source-compatible, but code compiled against 1.67.0 that calls any of these must be recompiled.

### Internal
- Public-API guard. The binary-compatibility-validator records the whole public API (Android, plus
  the iOS and wasm klibs) in `library/api/`, and CI fails when it changes without a re-dump. A removed
  or changed signature now shows up in review as a diff instead of breaking users after a release.

## [1.67.0] — 2026-12-23

> **Stereo synth songs.** Each track of an `OGSynthSong` can sit at its own place in the stereo field.

### Added
- `OGSynthTrack.pan` (`-1` left .. `1` right) places each track of an `OGSynthSong` in the stereo
  field during live playback (`OGSynthPlayer.playSong`). Before this, a song played as one mono voice
  with a single pan. The voice's own `pan` now works as a master balance on top. The mono mixdown
  (`OGSynthSong.render()`, reactive meters) ignores track pan and is unchanged.
- `OGStereoSource`: an `OGAudioSource` that can also read itself as interleaved stereo (`readStereo`).
  `OGSynthSong.Player` implements it. Its reverb send uses the pre-pan mono sum, so a track's reverb
  doesn't change with its pan.

### Changed (binary)
- `OGSynthTrack` gained a constructor parameter, so its JVM constructor and `copy` signatures changed.
  The change is source-compatible, but code compiled against 1.66.0 that builds an `OGSynthTrack` must
  be recompiled. `OGSynthSong` now refuses a track `pan` outside `-1..1` (including NaN).

## [1.66.0] — 2026-12-20

> **Puppet parenting.** Cut-out puppet parts can hang off other parts (a hand on an arm, eyes on the head).

### Added
- `OGPuppetPart.parent` — attach a part to another part (a hand to an arm, eyes to the head): it moves
  with its parent's swing, head turn and mirror and adds its own motion. `OGPuppetRig.worldTransforms`
  + `OGAffine` give each part's transform. Gaze stays in screen space, so eyes on a flipped head still
  look at the target. A pack with an unknown, ambiguous or looping parent is refused with the reason.
  Packs without `parent` move exactly as before.

### Changed
- `OGPuppetView` draws the movers on one canvas through their rig transforms (needed for parent chains).

## [1.65.0] — 2026-12-20

> **Audio, stage + haptics fixes** (from a Fable review). Adds permission-free haptics, fixes the audio
> players on every platform and drops the unused Ktor/kotlinx-datetime dependencies — see *Removed*.

### Added
- `haptics.OGHaptics` + `rememberOGHaptics()` — `perform(OGHaptic.TICK | SUCCESS | THUD | REJECT)` through
  the system haptics, no permission needed (Android `View.performHapticFeedback`, no `VIBRATE`; iOS UIKit
  feedback generators; web `navigator.vibrate`). Android below 11 has no double click, so `REJECT` plays
  nothing there; `SUCCESS` uses the same click via `VIRTUAL_KEY`.
- `OGSynthPlayer.pause()` / `resume()` — freeze all sound in place (e.g. app to background) and let
  the audio thread sleep; voices keep their position.
- `OGAudioPlayer.setVolume(volume)`.
- Web: `OGAudioPlayer` (`HTMLAudioElement`) and `OGAudioSprite` (decoded Web Audio buffer, one
  `AudioBufferSourceNode` per clip) now play — both were stubs. URL sources only.
- `OGStageView(onFinished = …)` — with `loop = false` the clock stops at the end, `onFinished` fires
  once and the frame loop ends (it used to run forever). `OGStageView(synth = …)` plays cue sounds
  through the app's `OGSynthPlayer`, so they share its mix and mute.
- `OGParticleView(emitter = …)` + `rememberOGParticleEmitter()` / `OGParticleEmitter.burst(count, x, y)`
  and `OGParticleSystem.burst(...)` / `isSettled` — fire sparks where a game event happens.
- Keyframes (`compositor.OGEasing`) accept `OVERSHOOT`, `ANTICIPATE`, `ANTICIPATE_OVERSHOOT`; the
  stage prompt lists them.

### Changed
- `compositor.OGEasing` is now a typealias of `motion.OGEasing` (one enum, one `ease`). Source- and
  JSON-compatible; code compiled against the old enum class must be recompiled.
- `OGParticleView` stops its frame loop once nothing is alive and nothing more will spawn.

### Deprecated
- The `com.solidkey.painpoints.ui.test` screens (`TestMainUI`, `TestScreen`, `Test*UI`,
  `collectLayerItems`, `OGSource.displayName`) are demo code, not library API. They move to the
  demo app and will be removed in 2.0.

### Fixed
- `OGAudioPlayer.stop()` on Android left the player unprepared, so a later `play()` stayed silent;
  `stop()` now pauses and rewinds on every platform and keeps the file loaded.
- `OGAudioPlayer.create()` releases the native player when it leaves composition (Android
  `MediaPlayer` leaked); Android audio focus is now given back on pause/stop/reset; `pause()`/`stop()`
  cancel a play queued before loading finished.
- iOS `OGAudioPlayer` now honours `autoRepeat` and `volume`, removes its observers on `reset()`, and
  loads `OGSource.Resource` with its `extension` (was always `mp3`).
- Synth outputs (Android, iOS, web) no longer go quiet the moment the last voice ends: they keep
  running until the reverb tail and the limiter look-ahead are done. The reverb is cleared when its
  tail expires, so an old tail can no longer resurface under the next sound.
- `OGStageView` tap reactions and `onProgress` always use the latest callbacks (a tap handler
  captured on first composition was kept forever).

### Removed
- Unused dependencies Ktor 2.3.5 (was exported as `api` on Android/iOS) and `kotlinx-datetime`; the
  library makes no network calls. Apps that used Ktor through KMPMedia must declare it themselves.

## [1.64.0] — 2026-12-20

> **Graphics + sound batch** (from a Fable review). Everything is additive with defaults that keep the
> old look; the synth player changes how sound is mixed (stereo, one master limiter) — see *Changed*.

### Added
- **Particles** — `OGParticleSpec.blend` (`PLUS` = additive glow), `glow` (soft radial sprite),
  `stretch` (velocity streaks), `colorRamp` (multi-stop colour over life). Presets `fire`,
  `spark_streaks`, `magic_dust`. Live view and stage export share one renderer.
- **Synth voices** — stereo output; `OGSynthVoice.volume` / `.pan` / `.reverb` adjustable while
  playing (ramped, no clicks); `play`/`playScene` take `volume`, `pan`, `pitch`, `pitchVariation`
  (± semitones), `volumeVariation`, `reverb`, `bus`.
- **Mix** — `OGSynthBus` SFX/MUSIC; `masterVolume`, `sfxVolume`, `musicVolume`, `ducking` (loud SFX
  push music down), shared reverb (`reverbSize`, `reverbDamping`).
- **Music** — `OGSynthSong.loop`, `OGSynthTrack.ringOut` (release tails overlap the next note),
  `OGSynthTrack.intensity` + `OGSynthSong.Player.intensity` (adaptive stems fade in/out).
- **Recorded clips** — `OGPcm`, `OGPcmSource`, `OGSynthPlayer.playPcm`, `OGAudioDecoder.decode`
  (WAV in common code; MP3/AAC/… via MediaCodec / AVAudioFile / decodeAudioData).
- **Web audio** — the wasmJs synth plays through an `AudioWorklet` (was silent).
- **Stage cues** — `OGStageCue` / `OGStage.cues`: sound + haptic hits fired by `OGStageView`
  (`playSound = false` mutes). `OGEvents` thunder/quake/flood stages cue their sounds.
- **Motion** — `OGScreenTransition` (dissolve / wipe / diagonal wipe / iris);
  `OGTimeRamp.HIT_STOP` / `HEAVY_HIT`. `OGSynthPlayer.playNamed(name)`.

### Changed
- `OGSynthPlayer` is stereo and ends in one look-ahead limiter (ceiling 0.97, 1.5 ms look-ahead)
  instead of stacked soft clips; scene/song streaming no longer clips (offline `render()` still
  soft-limits once). Centre-panned sounds are unchanged apart from the 1.5 ms look-ahead delay.
- Android `OGSynthPlayer()` runs at the device's native output rate; specs/scenes/songs are
  re-targeted to the player rate (raw `OGAudioSource`s must still match it).
- `OGSynthEngine.render(out, frames)` now writes interleaved stereo.

### Performance
- Synth audio thread allocates nothing per block (fixed blocks + carry buffer, voices pruned on the
  caller's thread, song note engines built up front). Particle view and fog draw without
  per-frame Path/gradient allocation.

## [1.63.0] — 2026-12-12

> **Synth sound design.** Every new field is optional and defaults to the old sound; existing JSON
> keeps working. Sounds that used to hard-clip now soft-limit instead (cleaner, very slightly quieter).

### Added (`OGSynthSpec`, all optional)
- **Resonant filter** — `filter` (`NONE`/`LOWPASS`/`HIGHPASS`/`BANDPASS`), `cutoff`, `cutoffEnd` (sweep),
  `resonance` 0..1, `filterLfoRate` / `filterLfoDepth` (cutoff wobble). TPT state-variable filter on any
  waveform; on NOISE it replaces the colour filter and stays level-normalised.
- **Layer timing** — `delayMs`: a layer starts later, so scenes can tell a story (rumble → crack → rubble).
  `OGSynthScene.finiteDurationMs` / `render()` include the delay.
- **Curves** — `sweepCurve` (`LINEAR`/`EXP`) and `sweepMs` (sweep then hold) for pitch and cutoff;
  `envCurve` (`LINEAR`/`EXP`) for natural decay and release.
- **FM** — `fmRatio`, `fmIndex`, `fmIndexEnd` on SINE: bells, chimes, metal.
- **Drive** — `drive` 0..1 soft saturation; adds overtones so bass is audible on phone speakers.
- **Noise seeds** — `noiseSeed`; NOISE layers of one scene are now independent (layer index salts the seed).
- **Song instruments** — `OGSynthTrack.instrument`: a full `OGSynthSpec` played per note.
- Prompts (`synthPrompt` / `scenePrompt` / `songPrompt`) document every new field with recipes.

### Changed
- **Soft limiter** replaces every hard clamp (voice, mixer, scene render, engine master): identity
  below ±0.8, smooth tanh knee above, never past ±1.
- NOISE colour filter coefficients are cached (no per-sample `exp`/`sqrt` when the cutoff is constant).
- Presets: thunder crack less hiss and more body, powerup_full top tone softened, victory_fanfare on SINE.

## [1.62.0] — 2026-12-12

> **Synth quality + low end.** No API changes — a version bump is all a consumer needs.

### Changed
- **Band-limited SQUARE and SAW** (`OGSynth`): PolyBLEP edge correction removes most of the
  aliasing the naive oscillators produced at high pitches and through sweeps.
- **Bass / sub-bass in presets** (same names):
  - `thunder` — sine sub sagging 70 → 38 Hz plus a ~110 Hz saw growl (audible on phone speakers).
  - `powerup_full` — 55 → 110 Hz sine riser under the sweep; layer levels rebalanced to avoid clipping.
  - `victory_fanfare` — C2 sub track; `game_over` — G2–E2–C2–A1 sine bass line;
    `item_pickup` — short A2 body thump under the chime.

## [1.61.0] — 2026-12-11

> **Synth audio.** A new `audio/synth` package: parametric, asset-free sound effects and music,
> generated in pure Kotlin and played through a polyphonic streaming engine — plus an AI
> "describe → sound / song" seam. Reviewed by Fable; all must-fix findings addressed.

### Added
- **`OGSynthSpec` / `OGSynth`** — one synthesized layer: SINE / SQUARE / SAW / NOISE oscillator,
  ADSR envelope, linear pitch sweep (`frequencyEnd`), tremolo LFO. NOISE is low-pass filtered at
  `frequency` (60 Hz = rumble, 5 kHz = hiss) and loudness-normalised. `OGSynth` is an
  `OGAudioSource`, so it drives `rememberOGAudioReactive` with no hardware. `noteOff()` releases
  from the current level (ends infinite sounds cleanly).
- **`OGSynthScene`** — multi-layer sound events (rain, thunder, fire, hurricane, explosion, magic,
  powerup_full, glass_shatter); `render()` fades looping layers at the end.
- **`OGSynthNote` / `OGSynthTrack` / `OGSynthSong`** — a melodic sequencer. Notes by name
  (`"C#4"`, `"Db4"`, `"rest"`) or Hz; lengths in `beats` against the song's `bpm` or in ms. Tracks
  stream note by note on a shared sample grid. Presets: victory_fanfare, game_over, item_pickup,
  creepy_theme, boss_intro.
- **`OGSynthPlayer`** — polyphonic streaming playback (`OGSynthEngine`, 32 voices, oldest stolen).
  `play` / `playScene` / `playSong` return an **`OGSynthVoice`** immediately (`stop()` with a
  de-click fade, `release()` for a natural fade, `isPlaying`); DSP runs on the audio thread, never the
  caller's. Android: float `AudioTrack` stream on a thread that sleeps when idle. iOS:
  `AVAudioEngine` + `AVAudioSourceNode`. wasmJs: no output yet (returns finished voices).
- **`OGSynths`** — codec (`encode` / `decodeSpec` / `decodeScene` / `decodeSong`, fence- and
  prose-tolerant), presets, and `synthPrompt` / `scenePrompt` / `songPrompt` (song prompt asks for
  note names + beats with a worked example).
- **`OGSynthAuthoring`** + **`OGOfflineSynthAuthor`** — the describe→sound/song seam: bring your
  own `OGSynthModel`; `resilient` / `resilientSong` fall back to the network-free offline director
  (cancellation still propagates; unplayable replies are rejected).
- **`OGWav.encode`** — mono float PCM → 16-bit WAV bytes.

### Fixed
- `commonTest` now depends on `kotlinx-coroutines-test` (suspend tests use `runTest`, which also
  compiles for wasmJs).

## [1.60.0] — 2026-12-05

> **Audio fix · Motion sensing · Orb-web · Game primitives · Reflections.**
> Five additions across the library: a cross-platform audio player recomposition bug fix,
> richer motion-wind sensing (vertical + spread axes), a biologically-modelled spider web,
> two pure-Kotlin exergame primitives, and a full reflection/mirror rendering package.

### Fixed
- **`OGAudioPlayer.create()`** now wraps in `remember {}` on Android, iOS, and wasmJs.
  Previously a fresh instance was created each recomposition, so `load()` and `play()` acted
  on different objects — the player never started. Android also gains support for
  `file:///android_asset/…` URLs (Compose-resources `Res.getUri` paths) via `AssetFileDescriptor`.

### Added
- **`OGMotionWindSample`** gains two new fields (additive, backward-compatible defaults):
  - `directionY` — vertical motion centroid: `−1` = body rising / top of frame, `+1` = landing.
  - `spreadX` — lateral spread of motion: `0` = concentrated, `1` = arms full width.
  Both are computed from the weighted centroid + variance of the luma diff frame and smoothed
  through the existing `OGSpring` pipeline.
- **`OGSpiderWeb`** — full rewrite to a biologically-inspired orb-web model
  (Zschokke & Vollrath 1995):
  - Hub placed off-centre with downward bias (orb-weavers hang below their hub).
  - Each spoke has a distinct random length → irregular outer boundary, not a circle.
  - Capture rings follow per-spoke mesh-height jitter → no two rings are perfect circles.
  - 4 arc-sampled segments per inter-spoke span with parabolic inward bow (tension sag).
  - Defaults updated to `spokes = 12`, `rings = 6`.
- **`OGExergameRhythm`** (`com.solidkey.painpoints.game`) — state machine mapping continuous
  game state to `RhythmEvent` objects (`TICK`, `JUMP_LAUNCH`, `AIRBORNE`, `LAND`,
  `GLIDE_FLUTTER`, `OBSTACLE_WARN`, `OBSTACLE_JUMP`) for haptic / TTS / audio feedback.
  Pure Kotlin, no Android or Compose dependency.
- **`OGHillTone`** (`com.solidkey.painpoints.game`) — maps terrain slope fraction to a pitch
  multiplier (`0.75` steep downhill → `1.0` flat → `1.35` steep uphill) for a continuous audio
  hum giving auditory gradient cues. Pure Kotlin.
- **`OGReflectionSpec`** + **`OGReflection`** (`com.solidkey.painpoints.reflection`) — data-driven
  reflection/mirror rendering with four built-in modes:
  - `MIRROR` — sharp, near-perfect mirror; neutral tint, tight Fresnel band.
  - `WATER` — animated water surface; blue-green tint, strong Fresnel, sinusoidal ripple.
  - `GLASS` — partial glass-pane reflection; pale blue, edge-only Fresnel, no ripple.
  - `WET_PAVEMENT` — wet floor streaks; dark tint, medium Fresnel, slight ripple.
  Each mode drives sensible defaults for `intensity`, `fresnelEdge`, and `ripple`; callers
  override only what they need. 131 unit tests.

## [1.59.0] — 2026-12-02

> **Impact physics — `OGDebris` gravity-arc fragment burst.**
> New FX primitive: fragments ejected from a collision point follow parabolic arcs under
> configurable gravity. Set `gravity = 0` for zero-g (space), `980` for Earth, `162` for Moon.
> 7 built-in presets cover rock, glass, water, lava, and space impacts.

### Added
- **`OGDebris`** (`com.solidkey.painpoints.fx`) — gravity-arc debris burst.
  - `OGDebrisSpec`: `gravity` (dp/s²), `speed`, `spread`, `impactAngleDeg`, `fragmentCount`,
    `dustCount`, `fragmentShape` (`ROCK` / `SHARD` / `SPLINTER` / `CIRCLE`), `duration`, `seed`.
  - `debrisParticles()` — resolve fragment initial conditions once from spec + seed (deterministic,
    cross-platform identical); reuse every frame.
  - `drawOGDebrisFrame()` — parabolic physics: `y(t) = originY + vy·t + ½·(gravity/minSide)·t²`.
    `gravity = 0` gives straight-line zero-g trajectories.
  - `OGDebrisView` composable.
  - **7 presets:** `ROCK_EARTH` (980 dp/s²), `ROCK_SPACE` (zero-g omnidirectional),
    `GLASS` (SHARD fragments), `MOON` (162 dp/s², long arcs), `LAVA` (SPLINTER),
    `WATER_SOIL` (muddy drops, 980 dp/s²), `WATER_CONCRETE` (clean drops, 980 dp/s²).
  - Pairs with existing `OGShockwave` + `OGCrack` for a full collision scene.

## [1.58.0] — 2026-12-02

> **Web platform — Kotlin/Wasm target (experimental).**
> The full KMPMedia surface now compiles and runs in the browser via `wasmJs { browser() }` on
> Compose Multiplatform 1.7.3 / Skiko. All 19 platform entry points are implemented; a few degrade
> gracefully where the web has no direct equivalent (see notes below). Marked experimental — the
> API surface is identical to Android/iOS, but browser-specific behaviour has not been
> battle-tested in production.

### Added — Web / Kotlin/Wasm target (`wasmJsMain`)
- **`wasmJs { browser() }` target** added to the library Gradle build. The library is now a
  three-platform artifact: `androidMain`, `iosMain`, `wasmJsMain`.
- **Ktor API dependencies** moved from `commonMain` → `androidMain` + `iosMain`; the library
  stays network-free in `commonMain` (no Ktor in the wasmJs link path).

#### Platform implementations

| Feature | Implementation |
|---|---|
| `loadImageFromUrl` | JS `fetch` → `ArrayBuffer` → base64 → `Base64.decode` → Skiko `Image.makeFromEncoded` → `BitmapPainter`; 24-entry in-memory cache |
| `OGCameraPreview` | WebRTC `getUserMedia` → offscreen `<canvas>` RAF loop → JPEG base64 → Skiko decode → `BitmapPainter`; facing mode + shape clip; cleanup stops stream + cancels RAF. Requires HTTPS + browser permission |
| `ogVectorizeText` | Offscreen `<canvas>` at EM=1000px → `getImageData` alpha channel → marching-squares iso-contour extraction → endpoint-chain polygon linking → downsample to ~`quality` pts/em → `OGTextOutline`. Letters with holes (O, B, D) produce correct inner + outer contours. Polygonal outlines (browser-rendered pixel grid) rather than bezier-flattened; visually equivalent under roughen/boil/wave effects |
| Device tilt | `DeviceMotionEvent` → `atan2(z, y)`; fires on mobile browsers on HTTPS; desktop returns zeroes |
| Photo picker | `<input type="file">` → `File` API → `URL.createObjectURL` → `PhotoSource.Url` |
| GIF / MP4 save | `Base64.encode` → `atob` in JS → `Blob` → `<a download>` trigger; browser downloads the file |
| UUID, density, platform util | Trivial JS-bridge impls |
| Video playback (`OGAVPlayer`) | Stub — no `MediaCodec` / `AVAssetWriter` on web; use a native `<video>` element instead |
| Audio sprite, MP4 encoder | Stub — no equivalent web API in the current scope |

### Demo — web target
- `wasmJs { browser(); binaries.executable() }` added to `kmpmedia-demo/shared`.
- Entry point `MainWeb.kt` + `index.html` host page.
- **Run:** `./gradlew :shared:wasmJsBrowserDevelopmentRun` (in the demo repo) → opens at
  `http://localhost:8080`.

### Total tests
1000 JVM, iOS compile-verified. wasmJs: all 3 targets compile clean; browser behaviour
verified manually in the demo.

---

## [1.57.0] — 2026-11-29

> **Tap indicator overlay for demos and guided tutorials.**
> `OGTapRipple` — concentric expanding rings and a centre dot that pulse outward from any touch
> point, with preset styles for fingerprint demos, neon game UI, and ghost hints.

### Added — Tap indicator (`fx/`)
- **`OGTapRippleSpec`** — data-defined, `@Serializable` spec: `color`, `dotColor`, `ringCount`
  (1–4 rings per tap), `ringStagger` (time offset between rings), `maxRadius`, `decayLambda`,
  `lineWidth`, `dotRadius`, `peakAlpha`. Duration auto-derived from `decayLambda` (3 × time
  constant, clamped 400ms–4s).
- **`OGTapRippleEvent`** — a normalised tap position `(cx, cy)` with a millisecond timestamp.
- **`OGTapRippleState`** — `spawn(cx, cy, nowMs)` adds events; `cull()` removes expired ones
  automatically each frame. Caps at 32 live events.
- **`rememberOGTapRippleState()`** — Composable factory.
- **`OGTapRippleView(spec/state, modifier, playing)`** — standalone transparent `Canvas`
  composable. Place in a `Box` over any content to overlay the indicators. The convenience
  overload manages its own state and returns it.
- **`Modifier.ogTapRipple(state, spec)`** — draws rings on top of the modified composable's
  existing content (uses `composed {}` with its own frame loop). The natural fit for attaching
  demo-mode indicators to an existing interactive composable (e.g. a keyboard or game board).
- **`DrawScope.drawOGTapRippleFrame(...)`** — shared render function for custom canvases and
  future export/baking.
- **`OGTapRipple`** codec + 3 presets:
  - `FINGER` — soft white double-pulse with a centre dot; universal demo-mode fingerprint indicator.
  - `NEON` — bright cyan single ring, no dot; sharp game UI / keyboard highlight.
  - `GHOST` — near-invisible single wide ring; subtle guided-interaction hint.
- **Ring animation**: decelerated expansion (`p^0.55` for a fast burst that coasts outward),
  exponential alpha decay (`(1−p) · e^(−λ·p)`), dot fades in the first 35% of duration.
- **7 `commonTest` tests** — presets/codec round-trip, sanitize clamp, duration ordering,
  state spawn/cull, 32-event cap, position clamp.

### Total tests
1000 JVM, iOS compile-verified.

---

## [1.52.0] — 2026-11-17

> **Silhouette billboard characters + seeded procedural pattern primitives.**
> `SILHOUETTE_RUNNER` / `SILHOUETTE_CROWD` for perspective scenes; `OGPatternView` for snowflakes,
> spider webs, honeycombs and leaf veins that are always unique per seed.

### Added — Billboard characters (`depth/`)
- **`OGBillboardShape.SILHOUETTE_RUNNER`** — stick-figure runner rendered from behind. Head
  (circle) + torso + swinging arms and legs driven by a run-cycle derived from camera scroll ×
  world X, so each athlete is at a different point in their stride. Set `loopInterval > 0` to
  repeat across the road.
- **`OGBillboardShape.SILHOUETTE_CROWD`** — waving crowd member. Left arm raised overhead waves
  with `sin(scroll·0.08 + worldX·0.012)` so side-by-side crowd members desync naturally.
- **`OGBillboards.Runners`** preset — 3 coloured athletes (yellow, red, blue) spread across the
  road, looping every 500 world units.
- **`OGBillboards.Crowd`** preset — 6 figures (3 per side) at high ±worldX values, looping every
  180 world units. Compose: overlay on `OGInfinitePathView` + `OGAtmosphereView`.

### Added — Seeded pattern primitives (`shape/`)
- **`OGSpiderWeb`** — deterministic seeded spider web geometry generator. Same API as
  `OGSnowflake`: `OGSpiderWeb.generate(seed, spokes, rings) → List<OGSnowflakeSegment>`. Spokes
  fan out at slightly jittered angles; concentric ring segments bow inward with a seeded sag
  factor. Result fits a unit circle; render as stroked paths.
- **`OGLeafVeins`** — deterministic seeded leaf skeleton generator.
  `OGLeafVeins.generate(seed, veins, depth) → List<OGSnowflakeSegment>`. Central midrib with
  alternating side veins (and optional sub-veins per `depth`). Result fits a 1×2 unit box.
- **`OGPatternType`** enum — `SNOWFLAKE`, `SPIDER_WEB`, `HONEYCOMB`, `LEAF_VEINS`.
- **`OGPatternSpec`** — data-defined, `@Serializable` spec: `type`, `seed`, `color`,
  `strokeFraction`, `complexity`, `count`. All fields have sane defaults. AI-authorable.
- **`OGPatternView(spec, modifier)`** — static `Canvas` composable that renders one centred,
  scaled pattern instance. Change `seed` to cycle through unique variants.
- **`DrawScope.drawOGPattern(spec, color)`** — Canvas extension for inline scene use.
- **Honeycomb** rendering: regular hex grid that fills the available bounds, cell size from
  `count` (approximate cells across width), stroke width from `strokeFraction`.
- **`OGPatterns`** codec + 10 presets: `SnowCrystal`, `SuperCrystal`, `SimpleProng`,
  `OrbWeb`, `DenseWeb`, `SparseWeb`, `GoldenHive`, `CarbonGrid`, `TropicalLeaf`, `AutumnLeaf`.
- **9 `commonTest` tests** — determinism, different-seeds-differ, unit-circle bounds, segment
  count scaling, codec round-trip for all 4 types.

### Total tests
865 JVM, iOS unchanged.

---

## [1.51.0] — 2026-11-17

> **Full cinematic depth pack — 4 more perspective primitives sharing the same camera and path engine.**

### Added — `depth/` extension pack
- **`OGCorridorView` / `OGCorridorSpec`** — Temple Run–style perspective tunnel. Floor + ceiling +
  left/right wall quad strips (48 steps, painter's algorithm). Arch frames at configurable world-Z
  intervals; wall torches (radial-gradient point lights). Same sinusoidal bend as `OGInfinitePath`.
  Presets: `Temple`, `Cave`, `SciFi`, `Wide`.
- **`OGAtmosphereView` / `OGAtmosphereSpec`** — sky backdrop composable. Vertical gradient horizon,
  sun/moon disk with radial glow, procedural cloud wisps (seeded, deterministic), atmospheric fog
  band. Presets: `Dawn`, `Night`, `Alien`, `Overcast`.
- **`OGScrollDepthView` / `OGScrollDepthSpec`** — 2D multi-layer parallax scroller. Six enum-only
  layer styles (`SOLID`, `GRADIENT_VERTICAL`, `SILHOUETTE_HILLS`, `SILHOUETTE_TREES`, `CLOUDS`,
  `STARS`). Presets: `Jungle`, `Space`, `Cave`.
- **`drawOGBillboards(spec, cam, scroll, horizonY, vpX)`** — Canvas extension projecting world-space
  `OGBillboardItem` list through `OGPerspectiveCamera`: z-sorted, perspective-scaled, with optional
  `loopInterval` repetition. Shapes: `RECT`, `CIRCLE`, `DIAMOND`, `TRIANGLE`, `PILLAR`.
- **`OGDepthHaze`** — Lambert-Beer atmospheric haze used inside `OGCorridorSpec` and
  `OGInfinitePathSpec`.
- **`OGRoadSpec`** — road surface config (lane count, surface/marking/shoulder colours, dash style).
  Embeds in `OGInfinitePathSpec`.

### Composes
All four primitives share `OGPerspectiveCamera` + `OGPathDynamics`. Compose them freely:
`OGAtmosphereView` → `OGInfinitePathView` → `drawOGBillboards` builds a full OutRun scene.

---

## [1.50.0] — 2026-11-15

> **Cinematic infinite perspective path — pseudo-3D depth and vanishing-point rendering on pure 2D Canvas.**
> New `depth/` primitives; zero shaders, zero external deps.

### Added — `OGPerspectiveCamera` + `OGInfinitePath`
- **`OGPerspectiveCamera`** (new, `depth/`). Pinhole camera data class with `focalLength`,
  `cameraHeight`, `horizonFraction` and four pure math helpers: `perspectiveScale(z)`,
  `projectX(worldX, z, vpX)`, `groundZAt(screenY, horizonY)`, `screenYAt(z, horizonY)`.
  Zero runtime — all functions are testable, composable math.
- **`OGInfinitePathView` / `drawOGInfinitePathFrame`** (new, `depth/`). Continuously-scrolling
  pseudo-3D road scene rendered entirely with Canvas draw calls. Rendering layers:
  1. Sky + ground gradients.
  2. Road surface — 70-step scanline-sampled curved polygon (OutRun 1986 scanline technique:
     `z(y) = focalLength × cameraHeight / (screenY − horizonY)`) filled with one `drawPath`.
  3. Shoulders and dashed centre-line marks, phase-corrected to scroll continuously.
  4. Billboard tree silhouettes — painter's-algorithm z-sort, triangle crown + rect trunk.
  5. Lambert-Beer atmospheric haze — horizon gradient, `alpha ∝ depth`.
  6. Pulsing target beacon at the vanishing point.
- **`OGPathDynamics`** — dual-harmonic road bend: centre X =
  `A(0.6·sin(f₁·z) + 0.4·sin(f₂·z))`. Sinusoidal guarantees the path always returns to
  centre. The VP tracks the road's first derivative × `cameraFollowStrength`, leaning the
  camera into every curve naturally.
- **`OGTreeLineSpec`**, **`OGInfinitePathColors`** — tree billboard config and pre-resolved
  colour container (allocated once per spec change via `remember`).
- **13 `commonTest` tests** covering projection round-trips, amplitude bounds, heading
  as a numerical derivative, seed variation, and RNG range/determinism.

### Composes with existing primitives
`OGParticleSystem` (depth-scattered particles with `worldZ`), `OGFog` (place emitters near VP),
`OGSway` (apply after projection, scale amplitude by perspective factor), `Modifier.ogLook`
(whole-scene colour grade), `OGStage` (fits as a future `OGStageContent.PerspectiveScene`).

## [1.49.0] — 2026-11-14

> **Richer bubble physics + scroll-driven firefly mote field.**
> Two additive FX extensions — no existing API breaks.

### Changed — `drawOGBubbleFrame` iridescent deformation
- **`drawOGBubbleFrame` gains `scaleX`/`scaleY` and `ripplePhase`/`rippleAmp` params** (all defaulting
  to identity / off so every existing call site compiles unchanged). When `scaleX != 1 || scaleY != 1`,
  all draw calls are wrapped in a `withTransform { scale(…, pivot=center) }` block for volume-preserving
  squash-and-stretch. When `rippleAmp > 0`, three iridescent thin-film interference oval layers (cyan /
  magenta / gold Newton crescents) are composited before the rim and specular — their positions oscillate
  with `sin(ripplePhase)` for living shimmer. Alpha of each iridescent layer scales with `rippleAmp × alpha`
  for clean fade-in and bubble-pop animations.

### Changed — `OGFireflySpec` scroll velocity
- **`OGFireflySpec` gains `scrollVX`/`scrollVY: Float = 0f`** (serializable, defaults zero — fully
  back-compat). When non-zero, `OGFireflyState.update()` adds `scrollV{X,Y} × dt` to each firefly's
  normalised position in addition to Brownian drift; positions wrap toroidally via the existing `frac()`
  helper. Use `scrollVX = -gameSpeed * 0.001f` to drive the mote field with a horizontal scroller's speed.
  The codec prompt documents both fields.

## [1.47.0] — 2026-10-18

> **Living-vector honest motion — a described figure that *articulates* — plus five authoring packs.**
> The describe→movie figures stop faking their motion: idle life now hinges where a thing *really*
> hinges (a tail at its joint, an eyelid on the eye's mid-line, a breath from the seated base), a model
> can declare motion and bend-direction in the SVG itself, and a compiled illustration becomes
> **grabbable by part** — poke the arm, the head. Around the motion work sit a provider-agnostic
> **capability-manifest** contract, a serializable **rig codec**, and new **`OGSkin`**, **`OGControl`**,
> **`OGFog`** and **`OGLight`** packs. Everything is additive — a **minor**.

### Added — living-vector motion & articulation
- **Honest idle motion (`OGRegionMotion` + `OGSceneIdle`).** `OGRegionMotion` gains two back-compat
  channels — an `anchor` (the pivot for scale/rotate as a bbox fraction) and an independent `scaleY` — so
  a motion hinges where the thing really hinges. The presets stop lying: a blink is an eyelid squash onto
  the eye's **shared mid-line** (every part of one eye — white, pupil, catchlight — collapses
  concentrically, no pupil poking below a shut lid), a breathe swells **upward** from the seated base, and
  a tail/sway hinges at the **base**. The preset periods were retuned onto a `{2,3,4}s` grid so a 12s idle
  loop wraps **seamlessly** (no per-loop snap).
- **Model-declared motion (`OGSvgScene` `data-motion`).** `OGSvgScene` reads `data-motion`
  (`blink`|`breathe`|`sway`|`wave`|`bob`|`nod`|`pulse`) plus optional `data-anchor` / `data-dur` on any
  element or `<g>` (inherited down a group), compiling it straight onto the region. This lifts the
  English-keyword ceiling — a part tagged `data-motion="blink"` blinks whatever language its id is in
  (verified with Turkish ids) — while the auto-heuristic still animates untagged parts.
- **Poke-to-deform (`OGRig.sceneJoints` + `OGSceneRigView`).** `OGRig.sceneJoints(scene)` derives
  **semantic** control points (one pin per structural region's centroid, detail shapes filtered, capped +
  deduped) from a compiled scene, and `OGSceneRigView` is a reusable composable that binds an `OGRig`
  once, grabs the nearest pin under the finger, warps the mesh live (linear-blend skinning) and springs
  each pin home on release via the analytic `OGSpringValue` — the frame ticker runs only while something
  moves and parks otherwise.
- **Code-driven posing.** `OGSceneRigView(pose = …)` renders a caller-supplied `List<OGJoint>` each frame
  (your own animation owns the deform — a gaze that follows a target, a squash on a score) instead of the
  touch + spring path; `pose = null` keeps touch-to-poke. The rig still binds once; only the cheap
  re-tessellate runs per frame.
- **Grouped parts move as one rigid unit.** A multi-shape part wrapped in `<g data-motion=…>` now
  rotates/scales about **one shared pivot** (`OGRegionMotion.pivotAbs`, the group's combined-bbox anchor)
  so a limb swings rigidly from one shoulder instead of shearing apart. Non-breaking: `pivotAbs` defaults
  `null` (single shapes keep per-box pivoting, old scenes unchanged).
- **Label-free hinge/float safety-net.** A pure-rotation wag left on a default pivot is resolved by
  **geometry**, not labels: if its outline reaches a non-backdrop region it is re-rooted to hinge at the
  join; if it floats in empty space it is demoted to an honest gentle float rather than a wag on empty
  air. No "body" classifier, the drawing is never edited, and detection runs once at compile — the 60fps
  path is untouched.
- **Articulation ontology + a tighter authoring contract (`OGRigRecipe` / `OGStages.stagePrompt`).**
  `OGRigRecipe` / `OGRigRecipes.select()` is a data-defined, salience-scored parts ontology; `stagePrompt`
  now carries per-family named-joint skeletons (person / quadruped / bird / fish / insect / reptile /
  hand / plant), a one-camera **viewpoint** rule, a build-by-kind split, an **action**/gait rule, an
  **environment-independence** rule (the backdrop never inherits the subject's breathing), an explicit
  **bend-direction** rule (the far segment folds back, never hyperextends), ears/horns seated into the
  head, a raised/waving arm ordered front-most, and a pre-output anatomy self-check — each validated by a
  keyless before/after eval.

### Added — capability manifest
- **`OGAiCapability` / `OGAiManifest` / `OGAiGateway` — a provider-agnostic, network-free AI contract.** An
  app declares what it needs from a user's AI (`OGAiCapabilitySpec` + `OGAiAppInfo` → `OGAiManifest`, with
  the `OGAiManifests` JSON codec), carries a built request over *any* transport (`OGAiGateway` /
  `invokeVia`) and decodes the reply — with an on-device floor via `OGAiResilientGateway` (AI first,
  per-capability fallback). The describe→movie seam is simply the first capability
  (`OGAiCapability<String, OGStage>`, `id = "illustrate"`), reusing `stagePrompt` + the tolerant decode —
  nothing duplicated. The library owns only the contract and codec: no sockets, no AI SDK, no transport.

> **`OGSkin` — procedural, repeating creature/material skins.** A flat fill reads as plastic; a real hide
> has a *pattern*. `OGSkin` grows a seamless, repeating material — reptile scales, an animal/horse hide,
> or a woven fabric — described entirely as data, and fills any shape with it. A new
> `com.solidkey.painpoints.skin` package, purely additive, so this stays a **minor**.

### Added
- **`OGSkin` / `OGSkinSpec` — a data-defined repeating skin.** `ogSkinTile(spec, px)` renders ONE small,
  **seamless** tile (edge cells are hash-wrapped so it repeats with no seam) for one of three families —
  `reptile` (overlapping shaded scales), `hide` (a coat: soft noise mottle + fine directional hairs +
  optional dapple spots), `fabric` (plain weave: warp + weft threads crossing over/under with a
  cross-width sheen). `Modifier.ogSkin(spec, shape)` fills a shape, and `rememberOGSkinBrush(spec, px)`
  gives the repeating `ImageShader` `ShaderBrush` to `drawPath` yourself. One cached bitmap + a GPU tile —
  no per-pixel work and no runtime shader, so it clears the 60fps gate and is identical on Android & iOS.
  Every field — `kind`, `base` / `pattern` / `highlight` / `accent` colours, `cell` (pattern size),
  `roughness`, `contrast`, `relief`, `seed` — is a plain settable knob.
- **`OGSkins` — the codec + presets + prompt.** Mirrors `OGFog` / `OGLooks`: `decodeSpec` / `encode` over
  the shared lenient `OGAiVector.json`, six tuned presets (`REPTILE`, `SNAKE`, `HIDE`, `DAPPLE_GREY`,
  `DENIM`, `LINEN`) and `skinPrompt(instruction)` so a model can author a creature's hide like any pack.

### Notes
- Pure `commonMain`; no new dependency and no platform code. Covered by `OGSkinTest` (presets +
  case-insensitive lookup, codec round-trip over all presets, lenient/partial decode, `kind` synonym
  mapping, and `sanitized()` clamping).
- **Dogfooded in WordStorm:** the board watcher's head is now a silhouette filled with a **reptile-scale
  skin in its own lavender palette** (plus a dome highlight + base shadow for volume), eyes set into it —
  the flat gradient crown replaced by a real, patterned hide. One-line swap to hide or fabric.

> **`OGControl` — the whole hand-drawn button in one call.** Apps kept re-assembling the same button out of library pieces: a rounded fill, a `drawWithCache` roughened ink edge, an `ogButton` tap + press, a styled vector label, and a seasonal garnish Canvas. `OGControl` bundles all of it behind one composable + a serializable `OGControlSpec` skin, so a control is *configured*, not hand-built. Purely additive — a new `com.solidkey.painpoints.control` package — so this stays a **minor**.

### Added
- **`OGControl` — a one-call skinnable control.** A single `@Composable` that draws, in order: a flat or gradient **fill** (a `Brush` or an `OGFillSpec`), a cached hand-drawn **ink outline** (the library's own `roughenVertices` over a rounded-rect), a tap + **pressed-state** via `ogButton` (effect chosen by name), an optional seasonal **garnish**, and a centred **styled vector label** (`OGStyledText`). `enabled = false` dims the fill, halves the label, fades the ink, hides the garnish and makes the tap a consumed no-op. The vectorized label and the roughened edge are cached (parse-once), so only a moving garnish redraws — it clears the same 60fps gate as the rest of the library and is identical on Android & iOS.
- **`OGControlSpec` / `OGControlOutline` / `OGGarnishSpec` — the data-defined skin.** Corner radius, height, label size, press effect, the ink edge, an optional gradient and a garnish, all `@Serializable`. The *live* colours and the click stay runtime arguments; everything else can live in a `.control` JSON pack. `OGGarnishSpec` generalizes the "goo oozing off an edge" look (Halloween slime, winter snow, …) into one spec driven by the library's `waveVertices` — no hand-rolled Canvas per app.
- **`OGControls` — the codec + presets + prompt.** Mirrors `OGLooks` / `OGStyles`: `decodeSpec` / `encode` over the shared lenient `OGAiVector.json` (tolerant of code fences and unknown keys), named `presets` (plain / sketch / slime / snow) and reusable `garnishes` (slime / snow), and `controlPrompt(instruction)` so a model can author a control skin exactly like a look or a style.

### Notes
- Pure `commonMain`; no new dependency and no platform code. Covered by `OGControlTest` (codec round-trip incl. gradient + garnish, lenient decode, preset/garnish resolution, press-effect name mapping, and the pure outline / garnish-ring geometry).
- **Dogfooded in WordStorm:** its hand-assembled `GameButton` (a `Box` + `background` + a `drawWithCache` `roughRectPath` + `ogButton` + a bespoke `SlimeTrim` Canvas) collapsed to a thin adapter over `OGControl`, deleting ~90 lines of hand-rolled drawing — the library gap this feature was built to close.

> **`OGFog` — drifting fog / smoke / mist / steam.** The library had snow and rain particles but no volumetric haze. `OGFog` fills a composable's bounds with a soft, drifting weather haze described entirely as data — a new `com.solidkey.painpoints.fx` member alongside `OGSlash` / `OGLightning` / `OGSpeedLines`, so this stays a **minor**.

### Added
- **`OGFog` / `OGFogSpec` / `OGFogView` — a data-defined weather haze.** `OGFogView(spec)` fills its bounds with soft, overlapping radial-gradient **puffs** that drift (linear) and wander (fractal `OGFxNoise`), overlapping into a cloudy mass. No per-pixel noise and no runtime shader — the noise is sampled once per puff, the puffs wrap **toroidally** for a seamless endless drift, and the whole thing is deterministic from a seed, so it clears the 60fps gate and is frame-identical on Android & iOS. Every field — `color`, `density`, `opacity`, `scale`, `driftX` / `driftY`, `turbulence`, `wanderSpeed`, `octaves`, `softness`, `seed` — is a plain settable knob; `density` and `opacity` are the two dials for "how thick / how visible."
- **`OGFog` codec + presets + prompt.** `decodeSpec` / `encode` over the shared lenient `OGAiVector.json`, four tuned presets — `FOG`, `SMOKE` (rising, churny), `MIST` (a calm, low, *visible* cold bank), `STEAM` (fast wispy rising) — and `fogPrompt(instruction)` so a model can author a haze like any other pack.

### Notes
- Pure `commonMain`; no new dependency and no platform code. Covered by `OGFogTest` (presets + case-insensitive lookup, codec round-trip, lenient/partial decode, `sanitized()` clamping, and the deterministic/in-bounds/drifting puff geometry).
- **Dogfooded in WordStorm:** a themed haze sits behind the board tiles — dusk **smoke** on Halloween, a cold **mist** in Winter — tuned so the letters stay readable.

> **`OGLight` — data-defined light, shade, sheen & spot on any shape.** A flat fill reads as paper.
> `OGLight` adds cheap, shape-aware lighting — a directional form-shade, a drop/contact shadow, a glossy
> sheen sweep and a radial spotlight — each a serializable spec applied through a `Modifier`. A new
> `com.solidkey.painpoints.light` package, purely additive, so this stays a **minor**.

### Added
- **`Modifier.ogLight` / `ogShadow` / `ogSheen` / `ogSpot` + their specs.** `ogLight(OGLightSpec)`
  form-shades a shape from a light direction; `ogShadow(OGShadowSpec)` lays a soft drop / contact shadow;
  `ogSheen(OGSheenSpec)` sweeps a gloss highlight across it; `ogSpot(OGSpotSpec)` adds a radial spotlight.
  Each applies to **any** `Shape`, is pure `commonMain` with no runtime shader, and clears the 60fps gate.
  Every spec is `@Serializable` with a JSON codec (`decodeLight` / `decodeShadow` / `decodeSheen` /
  `decodeSpot` + `encode`) over the shared lenient `OGAiVector.json`, so a model can author lighting like
  any other pack. Covered by `OGLightTest`.

> **`OGRigSpec` — a serializable, authorable rig.** The clickable-joints rig (`OGRig`) owned the skinning
> maths but had no way to **author, save or model-describe** its control points — every other pack has a
> JSON codec; the rig did not. `OGRigSpec` is that codec: a list of named joints plus the bind/feel knobs,
> resolving once to plain `OGJoint`s (no new skinning math, no per-frame cost). Purely additive.

### Added
- **`OGRigJointSpec` / `OGRigSpec` / `OGRigs` codec.** A joint is a stable `id` (what a code-driven pose
  addresses today and a future `parent` hierarchy will reference tomorrow) with an explicit rest `(x, y)`
  in normalized `0..1` scene space **or** a `region` label that snaps the rest to a labelled scene part's
  centroid (so a rig can pin "the jaw" without a coordinate that drifts when the drawing changes).
  `restJoints(scene)` resolves a spec to `OGJoint`s and `bind(scene)` hands them to the shipped `OGRig`
  skinning engine; `OGRigs.decode` is tolerant of code fences / prose like the other codecs. Every field
  but `id` is defaulted and unknown keys are ignored (the forward-compatible wire rule), so a later
  hierarchy upgrade is purely additive and cannot break a rig authored today. Covered by `OGRigSpecTest`.

### Changed
- **`OGStageView` renders a scene region's glow & texture.** A region's `glow` (an additive halo, drawn
  **behind** the fill) and procedural `texture` (fur / grass / grain, drawn **over** the fill and clipped
  to the region) now paint in the stage scene renderer via the shipped `drawOGGlow` / `drawOGTexture`, so
  a described figure can carry a soft glow and a surface texture end to end.

### Notes
- Pure `commonMain`; no new dependency and no platform code anywhere in this release. iOS klib compiles
  and the full JVM suite is green, including the new `OGRigSpecTest`, `OGLightTest`, `OGSkinTest`,
  `OGControlTest` and `OGFogTest` and the rig / idle / SVG / group-pivot regression tests.

## [1.46.0] — 2026-10-13

> **Living-vector SVG, and a hardening pass.** Hand a model-drawn SVG to the stage and the figure starts *living* — no keyframes. `OGSvgScene` compiles a labelled SVG into the scene IR through the library's own SVG parser, and `OGSceneIdle` reads those labels to attach gentle idle motion: a body breathes, a tail sways, and the eyes blink — including the little white catchlight on the eye, which now closes *with* the eye instead of floating over a shut lid. Alongside the feature, this release is a focused quality pass (prompted by a full clean-code / performance / value review): the GIF exporter no longer risks an out-of-memory on a full-size movie, the stage player and the SVG colour path stop doing per-frame work they don't need, and several first-five-minutes API papercuts are gone. No public API is removed that was ever usable, so this stays a **minor**.

### Added
- **`OGSvgScene` — SVG → living scene.** Turns a labelled `<svg>` into an `OGSceneSpec` (reusing the shipped `OGSVGParser`, arc flattening and gradient parsing), so an LLM can author a figure as named parts and the engine animates exactly those. Front-facing, symmetric subjects and multi-subject scenes are the reliable zone; side / seated / three-quarter poses are not, and shaded-illustration realism (not photoreal) is the ceiling — stated plainly because the movable-vector result is the point.
- **`OGSceneIdle` — idle life by label.** `animate(scene)` attaches a breathe (body / belly / chest / torso), a blink (eyes / pupils / irises, never eyebrows) and a tail-sway, purely as data (`OGRegionMotion`), evaluated at 60fps by the existing live-scene machinery. A catchlight / glint drawn on the eyeball now blinks with the eye **two ways**: by name (`catchlight` / `glint` / `twinkle`) and, whatever it is called, by *position* — any small shape sitting inside an eye's bounds shares the blink, so the white dot can't float over a closed eye. `animate(scene, rules = …)` takes a caller `label → OGRegionMotion` map (matched case-insensitively by substring, winning over the built-ins) so non-English labels or a custom rig work without forking the heuristics, and the three ready motions are public (`OGSceneIdle.Blink` / `Breathe` / `TailSway`).
- SVG gradient parsing is more tolerant (decimal / omitted stop offsets, `style=` `stop-color` / `stop-opacity`, any attribute order), matching how real and model-authored SVG is actually written.

### Changed / hardened
- **GIF export streams its frames.** `OGComposition.exportGif` / `OGStage.exportGif` now render → sample → drop, then render → write → drop, via the new `OGGifEncoder.encodeStreaming`, instead of retaining every frame's pixels before encoding — a default 1080×1080 · 60fps · 4s stage would otherwise hold ~1.1GB of ARGB and OOM a phone. The output is **byte-for-byte identical** to the old path (pinned by a parity test).
- **No per-frame work for a static look.** The stage player reads a scene's live colour grade directly from its motion track, instead of re-sanitizing and re-expanding every region each frame just to pull the grade.
- **SVG colour path is quiet and cheaper.** Routine error-level logging in the colour parser and in the brush cache (which ran per frame for animated SVG, and per region per exported frame) is gone, the `rgb()` regex is compiled once, and the brush cache is now **bounded** (and keyed by value, not by a collision-prone hash) so an animated SVG can't grow it without limit.
- **API papercuts.** `OGImageView(source)` compiles without a handler (`onEventTriggered` is defaulted); `OGLooks.preset(…)` / `OGAudioReactives.preset(…)` are case-insensitive like every other pack; and the particle prompt + docs list the `petal` / `teardrop` shapes the engine (and its own presets) actually support.

### Removed
- The vestigial `animation/` package (an empty-bodied placeholder composable and its no-op platform actuals — it rendered nothing on either platform), a dead, mis-named `OGAudioFormat` enum in the `video` package, and the unused **ktor** client dependencies (the library makes no network calls; they only bloated every consumer's dependency tree). None were usable API.

### Notes
- Follow-ups intentionally deferred to a deprecation cycle (`@Deprecated` → remove at a future major), not forced into this minor: unifying the two `OGEasing` enums, the three media-source abstractions, the `OGImageView` editor-era parameters, and `OGAVPlayer`'s naming / dual control path. The GIF OOM is fixed; the export path's per-frame scene re-expand (one-shot slowness, not a crash) is queued with that polish.
- All JVM unit tests green (incl. a GIF streaming↔batch byte-parity test and idle catchlight / caller-rule tests) + iOS compile.

## [1.45.0] — 2026-10-12

> **Describe → movie, closed in the library.** `OGStage` was already a model-writable movie format; v1.45.0 ships the seam that turns a plain sentence into a playable one — and makes it work *without a model at all*. `OGOfflineStageAuthor` is a deterministic, **network-free** director: it reads a description (`"a stormy night over the sea"`) for mood, time-of-day and subject and assembles a real `OGStage` — a day→night backdrop scene, atmosphere particles, an optional action-FX beat and a styled title card — through the ordinary `OGStages` builders. Same words → same movie, no key, no call. That is the honest floor of the describe→movie loop: it always works, offline, in tests, in the demo. A real language model plugs into the *same* loop through `OGStageModel` / `OGStageAuthoring` (bring your own key — the network call stays in your app), producing richer movies in the identical `OGStage` format and player. The library remains free of any AI SDK or networking.

### Added
- **`OGStageAuthor` — the describe→movie seam.** A one-method `suspend fun author(instruction): OGStage`. The library owns the portable, hard half (the `OGStages.stagePrompt` contract and the tolerant `OGStages.decode`); an author is the pluggable other half that actually produces the stage. Mirrors the library's other provider seams (`OGAudioSource`, `OGSegmenter`): one interface, a zero-dependency default, a place to plug in the real thing.
- **`OGOfflineStageAuthor` — the no-key director.** Turns an instruction into a live, playable `OGStage` with no model, no key and no call. Palettes for a dozen moods (neon / storm / night / sunset / dawn / ocean / forest / fire / snow / calm), subject-aware atmosphere particles (rain, snow, petals, embers, stardust, …), an optional FX beat (a storm's bolt, a rush's radial speed-lines), and a short styled title derived from the words. Seeded by the text, so it is deterministic and identical on Android & iOS, and it is pure assembly done once at author time — it clears the same 60fps gate as a hand-authored stage. A synchronous `direct(instruction)` core is exposed for tests and non-suspend call sites.
- **`OGStageModel` + `OGStageAuthoring` — wire your own model in.** `OGStageModel` is the single raw text-completion seam an app implements once (the only place a network call lives — in *your* app). `OGStageAuthoring.modelAuthor(model)` builds the prompt, asks the model and tolerantly decodes the reply into a stage; `OGStageAuthoring.resilient(model, fallback = OGOfflineStageAuthor())` tries the model first and falls back to the offline director on any failure, so the user *always* gets a movie — rich with a key, still working without one. A reference Claude implementation (bring your own key) and the full loop are documented in [**docs/AI_AUTHORING.md**](docs/AI_AUTHORING.md).

### Notes
- **No decode = a fallback, not a blank screen.** `OGStageAuthoring.fromReply` treats a reply that yields zero layers as a failure (an empty `{}` triggers the fallback), so a model that returns junk never produces a blank movie.
- 584 JVM tests green (incl. 11 new `OGStageAuthoringTest` pinning that the offline director produces a live, multi-layer, fully-resolving stage and that `OGStageAuthoring` routes a model reply / falls back correctly) + iOS compile. Dogfooded on an Android emulator through a new demo **Describe** screen: type a sentence, get a real playable movie with no key and no network.

## [1.44.0] — 2026-10-12

> **Poke the movie.** `OGStage` layers can now carry an `onTap` trigger, turning a movie you watch into one you touch — the one capability the Compose-Multiplatform animation players (Lottie / Rive-CMP) led on and KMPMedia didn't. A tap springs the layer to life: `BOUNCE` / `SHAKE` / `SPIN` are transient, closed-form reactions that reuse the shipped dynamics spring (`OGSpring`) verbatim, and `SEEK` / `PLAY_PAUSE` drive the player's own clock. The trigger is plain serializable data on the layer, so it round-trips through the `OGStages` codec and a language model can author it alongside everything else — and it costs nothing until a finger lands.

### Added
- **`OGStageLayer.onTap` — data-authored interactivity.** An optional `OGStageTrigger` makes a layer tappable. `OGTapAction`: `BOUNCE` (a spring scale-pop that overshoots and settles), `SHAKE` (a damped horizontal wobble), `SPIN` (one eased 360° turn), `SEEK` (jump the stage clock to `seekMs`, a chapter jump), `PLAY_PAUSE` (toggle playback). `null` = an inert, watch-only layer (the default), so every existing stage is unchanged.
- **`reactionTransformAt(…)` — the pure reaction curve.** A closed-form, t-addressable function returning the transient transform (scale / rotation / translate) a reaction applies ON TOP of the layer's resolved transform. The bounce / shake feel is evaluated with the analytic `OGSpring.valueAt`, so a tap reacts with the same deterministic, platform-identical second-order motion the dynamics pack ships — no new physics. It returns identity once settled, so the player drops it cleanly.
- **Codec + prompt + builders.** The trigger serializes with the layer (lenient, case-insensitive enum decode — a model may write `"bounce"` or `"BOUNCE"`), `stagePrompt` teaches the `"onTap"` object, and `OGStages` gains `tap(action, …)` / `seekTo(ms)` / `playPause()` shorthands plus a generic `tappable(layer, trigger)`; `onTap` is also a parameter on the `solid` / `scene` / `particles` / `text` builders.

### Notes
- **Live-player only, zero idle cost.** `OGStageView` drives reactions off the frame clock, but ONLY while one is settling — a still, tappable stage adds no frame loop and reports `isLive = false` (it renders one frame and waits for a finger). The off-screen exporter is untouched: an exported GIF / MP4 bakes the base timeline (taps are a live-player concern). Hit-testing is the layer box, so taps fall through a non-interactive layer to an interactive one behind it.
- 573 JVM tests green (incl. 11 new `OGStageInteractionTest`) + iOS compile; all three visual reactions were verified on an Android emulator (bounce scales the word, spin rotates it, shake shifts it sideways).

## [1.43.0] — 2026-10-12

> **Titles on the movie, and a model that writes the whole thing.** `OGStage` grows a styled **text** layer — vector-glyph titles / captions / lower-thirds that bake into the exported GIF/MP4 like every other layer — and the describe → playable-movie path is hardened against real model output: a transform track may now be written as a bare number, and the AI codec decodes enums case-insensitively, so the lowercase `blend` / `easing` the prompt asks for actually decode. Three movies authored by a language model from a one-line prompt (nothing but `OGStages.stagePrompt`) are pinned as regression tests, and the capstone clip now has its **iOS** pair (rendered headless on the simulator through the same `exportGif()`).

### Added
- **`OGStageContent.Text` — a styled vector-text layer.** A title / caption / lower-third: the glyphs are vectorized to outlines (`ogVectorizeText`) and filled, centred in the layer box (position / scale / rotate it with the layer's transform tracks), with an optional `OGStyleSpec` run over every glyph outline — `roughen` for hand-drawn edges, `boil` / `wave` to keep the letters alive. `size` is the em height as a fraction of the stage height, so it is resolution-independent. The live player and the off-screen exporter draw it through one shared per-frame function (`drawOGStageTextFrame`), so the baked frame matches the preview — exactly how the action-FX layers share their draw. `OGStages.text(…)` assembles one in code, and `stagePrompt` teaches a model the `{"type":"text", …}` content object.
- **Model-authorability hardening (the describe → movie path).** A transform track (`OGKeyframedFloat`) now **decodes a bare JSON number** as a constant track — so a model that writes `"opacity": 0.8` instead of the verbose `{ "default": 0.8 }` object still produces a valid track. The AI JSON codec (`OGAiVector.json`) now **decodes enums case-insensitively**, so the lowercase `blend` (`"plus"`, `"screen"`) and `easing` names the prompts ask for decode. Encoding is unchanged (object form, canonical upper-case names), so the wire format and round-trips are untouched.

### Notes
- **Proven against real model output.** `OGStageShowcaseTest` pins three movies — STORM, HANAMI, RUSH — each authored by a language model from a single one-line description, handed only `OGStages.stagePrompt` plus the per-pack field lists (no tools, no hand-repair). The unmodified `OGStages.decode` turns each raw reply into a live `OGStage` with the right layer mix, a live timeline and a styled-text title; every sampled instant resolves. It was these real replies that surfaced the two decode gaps fixed above.
- The text layer re-vectorizes per rendered frame in export (cheaper than the particle re-sim the exporter already does, and export is a one-shot) — the live view caches it. A terminal `pixelate` style op fills the pre-pixelate outline, matching `OGStyledText`.
- 562 JVM tests green (incl. `OGStageTest` + `OGStageShowcaseTest`) + iOS compile, and the flagship movie was rendered headless on the iOS simulator (real Skiko) through `exportGif()` for the README pair — the iOS export path, end to end.

## [1.42.0] — 2026-10-11

> **One movie, authored as data: `OGStage`.** The unifying layer the library was missing. KMPMedia already had both halves of an animation engine — the compositor's keyframed layer timeline and the model-authorable, t-addressable AI scene — plus a dozen stand-alone packs (particles, fx, looks, dynamics, rig) that an app wired together by hand. `OGStage` ties them into **one serializable "movie"** a language model (or a person) can emit as a single JSON object: a timeline of layers, each a scene / particle emitter / action-FX / solid fill, transformed by the compositor's keyframe tracks and graded by a look. Play it live at 60fps with `OGStageView`, scrub any instant, or render it off-screen to a shareable **GIF / MP4** on device — **every layer kind baked in**. It is a thin orchestration over the shipped packs, so it adds no new per-frame cost and holds the parse-once / 60fps budget.

### Added
- **`OGStage` — a declarative, model-authorable animation.** A fixed `width × height` canvas, a `durationMs` timeline at `fps`, an optional `background` base coat, and a stack of `OGStageLayer`s drawn back-to-front. Each layer binds an `OGStageContent` (`solid` · `scene` · `particles` · `slash` · `lightning` · `speedlines`), is transformed by five compositor `OGKeyframedFloat` tracks (`x` / `y` / `scale` / `rotationDeg` / `opacity`), graded by an optional `OGLookSpec`, composited with an `OGBlendMode`, and gated by a `[startMs, endMs]` window. `resolveAt(t)` flattens the whole stage to plain values at any instant (closed-form for the scene + transform channels), so it is directly unit-testable and identical on Android & iOS. **Two clocks, deliberately:** transform tracks read absolute movie time (authoring a pan/zoom is identical to a composition), while a layer's content reads local time (`t − startMs`), so a scene's day→night begins when its layer enters.
- **`OGStageView` — the live player.** Runs the timeline on Compose's frame clock at 60fps, fits the canvas keeping its aspect, draws each visible layer transformed / graded / blended. Pass `positionMs` to turn it into a scrubber (the scene + transform channels are closed-form t-addressable); toggle `isPlaying` / `loop`.
- **`OGStages` — codec + prompt + builders.** `encode` / `decode` / `decodeOrNull` round-trip a whole movie as JSON (reusing `OGAiVector`'s lenient, markdown-fence-tolerant config), `stagePrompt(instruction)` hands a language model the exact contract to emit one, and `solid` / `scene` / `particles` / `slash` / `lightning` / `speedLines` + `track` / `eased` assemble a stage in code.
- **Off-screen export — `OGStage.exportGif()` / `exportMp4()` / `renderFrame(t)`.** Renders the movie frame-by-frame off-screen (the same `CanvasDrawScope` path as the player) and encodes it with the compositor's pure-Kotlin `OGGifEncoder` (identical bytes on Android & iOS) or the OS `OGMp4Encoder`. **Every layer kind bakes into the file:** solid, scene (fills / gradients / motion / grade), particles **in their real silhouette** (circle / square / triangle / star / petal / teardrop, spun), and the action-FX (slash / lightning / speed-lines) drawn through the **same** pure per-frame functions the live views use — so an exported frame matches the preview with no second code path to drift. An FX layer composites through an off-screen group so its additive bloom accumulates inside the layer before the layer's own opacity / look / blend apply.

### Notes
- A thin orchestration layer, not a new engine: it reuses the shipped primitives verbatim (`OGKeyframedFloat`, `OGLookSpec`, `OGBlendMode`, `OGSceneSpec.liveAt`, `OGParticleView`, the fx packs) and adds no new per-frame cost. `OGEasing` / `OGKeyframe` / `OGKeyframedFloat` are now `@Serializable` so a transform track round-trips inside the movie JSON. The action-FX per-frame drawing was refactored into shared `internal DrawScope` functions so the live view and the exporter are one code path.
- Export is a one-shot, allocation-heavy snapshot (a bitmap per frame; a particle layer re-simulated deterministically from its seed; an FX centreline re-sampled) — run it off the main thread and prefer a down-fps / down-sized `copy()` of the stage for a quick share. The live preview freezes a particle layer while scrubbing (it is not retro-addressable to an arbitrary t); the exporter re-sims instead.
- 557 JVM tests green (incl. `OGStageTest`) + iOS compile. The FX draw functions are the same code already proven on real devices since 1.30.0, now run through the compositor's proven off-screen export pipeline.

## [1.41.0] — 2026-10-11

> **Clickable joints: bend a dense mesh, live.** A deform *rig* for an `OGSceneSpec` mesh — the one case the rasterise-once/cache path can't cover. Bind a handful of joints to the mesh once, then drag any joint and the whole mesh warps around it, re-skinned every frame. Linear-blend skinning with pure-translation bones: robust, collapse-free, pure maths, zero dependency, frame-identical on Android & iOS.

### Added
- **`OGRig` — a linear-blend-skinning deform rig.** `OGRig.bind(scene, joints, nearest, falloff)` weights every mesh vertex to its `nearest` closest joints by a `1 / distance^falloff` falloff, normalised to a partition of unity (so a uniform joint shift translates the mesh rigidly — no shear, no collapse). `deformInto(joints, outX, outY)` is the zero-allocation 60fps path; `deform` / `deformScene` return the posed vertices / a posed `OGSceneSpec` (paint, labels, motion and ordering preserved). `nearestJoint(joints, at, grabRadius)` is the touch hit-test; `OGRig.gridJoints(cols, rows, margin)` lays out a generic pin board.
- **`OGJoint`** — one control pin: a `rest` position and a live `offset` (`pose = rest + offset`), with `draggedTo(target)` / `relaxed()`.

### Notes
- Pure data + math, no Compose, no clock, no per-frame allocation in `deformInto` — so it unit-tests headless and runs frame-identically on Android & iOS, like the rest of the scene codec. ~1.3 ms to skin 20k vertices; the real per-frame cost is the mesh **redraw**, which is exactly why a rig is the case caching can't cover (a region's scale/rotate moves it rigidly; a rig moves thousands of vertices independently). 10 new tests (`OGSceneRigTest`): identity, partition-of-unity rigid translation, on-joint follow, locality, hit-test, structure/paint-preserving `deformScene`, and a 20k-vertex deform-cost sanity. 541 JVM + iOS green.
- Bind once (heavy, O(vertices × joints)); a deform is O(vertices × k). For a live preview keep the rig and call `deformInto` each frame, then spring a released joint home with `OGSpring`.

## [1.40.0] — 2026-10-11

> **Make it live: a scene animates itself from its JSON.** Phase 3 of the AI scene format (`OGSceneSpec`) lets a still *move* — a region can declare an `OGRegionMotion` (translate / scale / rotate / fade over a looping timeline) and the scene an `OGSceneMotion` (a colour grade + base coat that swing over time — day→dusk→night). The evaluator is **pure and t-addressable**: `scene.liveAt(t)` / `shape.animatedAt(t)` give the exact state at any time with no clock and no per-frame allocation beyond the moved points, so a compositor can scrub/export it and a live preview holds 60fps by re-evaluating only the handful of regions that move. Every field is optional, so a 1.39 scene decodes and renders unchanged, and an older library ignores the new keys.

### Added
- **`OGRegionMotion` — per-region animation.** A looping `duration`-second timeline shaped by an `easing` curve (reusing `OGEasing`/`ogEasingOf`) and repeated per `mode` (`loop` | `reverse` | `once`), driving any of four optional `from → to` channels: `translate` (`OGMotionOffset`, scene-space offset), `scale` and `rotate` (`OGMotionScalar`, about the region's centroid), and `opacity`. `phase(t)` is the eased `0..1` position; `OGPlacedShapeSpec.animatedAt(t)` returns the region transformed for time `t` (identity when it carries no motion).
- **`OGSceneMotion` — scene-level timeline.** A whole-frame colour grade (`OGLookMotion`, two `OGLookSpec` ends, field-wise lerped) and/or base coat (`OGColorMotion`, two colour strings) that swing over a looping timeline — the one knob that turns a daylit still into a day→night cycle. `lookAt(t)` / `backgroundAt(t)` resolve the grade/colour at time `t` (apply the look via `Modifier.ogLook`, as a static `look` would be).
- **`OGSceneSpec.liveAt(t): OGLiveFrame`** — the whole scene frozen at an instant: scatter expanded, every region's motion applied, and the scene grade/base-coat resolved (falling back to the static `look` / `background` when there's no motion). Plus `OGSceneSpec.isLive`. Optional `motion` fields on `OGPlacedShapeSpec` and `OGSceneSpec`; `imageToVectorPrompt(SCENE)` now teaches the motion schema (a sun that rises/sets + a day→night swing).

### Notes
- Pure, deterministic and closed-form in `t` (the timeline maths handle `loop`/`reverse`/`once` + `delay`), so it stays off the 60fps path and is identical on Android & iOS. 531 JVM + 522 iOS tests green (15 new in `OGSceneLiveTest`).
- Backward compatible both directions (optional fields + `ignoreUnknownKeys` + `encodeDefaults = false`); `sanitized()` clamps the timing knobs. Still only polygons + fills under the hood — this animates *where/how* a region is painted over time, nothing new to render.
- For a 60fps live preview, expand once and call `animatedAt(t)` only on the moving regions (the convenience `liveAt` sanitizes + expands every call — fine for export/scrub). Richer channels (per-stop gradient animation, texture drift) remain additive later work.

## [1.39.0] — 2026-10-11

> **Richer stills: fur, bloom and fields.** Phase 2 of the AI scene format (`OGSceneSpec`) adds three optional, data-defined ways to paint a region beyond a flat/gradient fill — a procedural **texture**, an additive **glow** halo, and a seeded **scatter** — the biggest "flat cartoon → painterly" jump. Every generator is pure and deterministic (byte-for-byte identical on Android & iOS), computed once at decode/author time, never on the 60fps path. All three are optional fields, so a 1.38 scene decodes unchanged and an older library ignores the new keys.

### Added
- **`OGTextureSpec` — procedural fur / grass / grain.** A jittered `density × density` grid of short strokes laid over a region, each stroke's opacity modulated by `OGFxNoise` (simplex + fBm) so it reads organic. Knobs: `kind`, `density`, `length`, `angle` (90° = vertical blades), `jitter`, `weight`, `amount`, `octaves`, `seed`, `color`. `marks()` returns the pure stroke field (`List<OGTextureMark>`) in the region's own `0..1` box; `DrawScope.drawOGTexture(spec, left, top, w, h)` paints it (clip to the region first).
- **`OGGlowSpec` — a blur-free additive glow.** A sun's bloom or a backlit rim, done exactly like `Modifier.ogGlow`: a few outward-scaled, additive (`BlendMode.Plus`) copies of the region's own path. Knobs: `color`, `radius`, `intensity`, `passes`. `glowPasses()` is the pure `(scale, alpha)` fall-off plan; `DrawScope.drawOGGlow(path, spec)` draws it behind the fill. No platform blur, so it stays cross-platform-identical (unlike `ogBloom`).
- **`OGScatterSpec` — stamp one region as a whole field.** A tree-line, a bank of bushes, a meadow of tufts from a single template shape: `expand(template)` returns real `OGPlacedShapeSpec` copies (position + scale varied by a deterministic seed, sorted back-to-front), so they render through the exact same path as any other region — no new draw code. Capped at 400 copies. `OGSceneSpec.expanded()` resolves every scatter region in one call (plain regions pass through untouched, order preserved).
- **Per-shape `texture` / `glow` / `scatter` on `OGPlacedShapeSpec`**, and the `imageToVectorPrompt(SCENE)` prompt now teaches all three (grass angle 90, fur along the body, disc+halo light, `scatter` for repeated foliage).

### Notes
- A new deterministic `OGFxRandom` (xorshift32, pure integer maths) backs texture + scatter so their fields are identical on every platform (`kotlin.random` is not). 515 JVM tests + iOS green.
- Still only polygons + fills under the hood — these enrich *how* a region is painted/stamped, not what it is. Backward compatible both directions (optional fields + `ignoreUnknownKeys` + `encodeDefaults = false`); `sanitized()` clamps every new knob into range.
- The "make it live" layer (auto-animate a decoded scene) and the offline photo→mesh vectorizer tool remain later work.

## [1.38.0] — 2026-10-11

> **Painted vector: the AI scene format grows up.** The image→vector scene (`OGSceneSpec`) was one flat colour per polygon — which turns a photo into a banded, blocky cartoon. v2 lets each region carry a real **gradient** (linear/radial, OKLab-sampled so sunset ramps stop banding), plus per-shape **opacity / smoothing / feather / blend**, and the scene a **background** + a **look** grade. It also records **how** a scene was traced (`trace`). Still a pure, zero-dependency, network-free codec decoded once (never on the 60fps path); every field is optional, so a v1 scene decodes unchanged here and a v2 scene degrades to its solid `fill` on an older library.

### Added
- **`OGFillSpec` — gradient fills for a scene region.** A `linear` or `radial` gradient with colour `stops`, in the shape's own normalized `0..1` box (linear defaults top→bottom, radial centred). `toBrush(left, top, w, h)` builds the live Compose `Brush` once; `oklab = true` (default) resamples adjacent stops through OKLab (`OGFxColor`) so blue→orange ramps stay bright instead of dipping through grey. When present it wins over the flat `fill`, which stays as the fallback swatch.
- **Per-shape paint on `OGPlacedShapeSpec`:** optional `gradient`, `opacity` (`0..1`), `smoothing` (`0..1`, per-shape now — `toShape(default)` honours it), `feather` (`0..0.25` soft edge), and `blend` (`normal|multiply|screen|overlay|lighten|darken|plus`).
- **Scene-level on `OGSceneSpec`:** `version`, `background` (a base coat), and `look` (an embedded `OGLookSpec` grade for the whole scene).
- **`OGTraceSpec` + `OGTraceMethod` — a provenance record.** How the scene was traced (`semantic | lowpoly | voronoi | posterized | stipple` + `targetShapes` / `realism` / `seed` / `roi` / `source` / size). Pure metadata — the decoder never renders from it (shapes stay the single source of pixels); the method is a tolerant string (unknown → `null`, never fails a decode), and generation of dense meshes stays an offline tool, not in the codec.
- **Compact wire forms.** A vertex accepts the lean `[x, y]` pair (what a model emits — far fewer tokens) as well as the legacy `{x, y}`; gradient stops accept `[offset, "#colour"]`. Output still writes `{x, y}` so older readers keep working. The `imageToVectorPrompt(SCENE)` prompt now teaches the v2 schema + authoring rules (one-gradient sky, disc+halo light, smoothed tonal-stacked subjects).

### Notes
- Backward compatible both directions (optional fields + `ignoreUnknownKeys` + `encodeDefaults = false`). `OGSceneSpec.sanitized()` now preserves the new scene-level metadata and drops a gradient that has fewer than two usable stops.
- Shapes are still only polygons + fills — v2 enriches *how a region is painted*, not what a region is.

## [1.37.0] — 2026-10-10

> **Cloth, in two dimensions.** Extends `com.solidkey.painpoints.motion` with `OGCloth`: a 2-D (planar) Verlet cloth *sheet* — a tarp, curtain, banner or flag — that drapes over and **collides** with capsule "poles", the thing the 1-D `OGClothStrip` cannot do. Same fixed-substep determinism (byte-for-byte identical on Android & iOS), data-defined (`OGClothMeshSpec`) so a model can author one, and re-samplable by time for compositor scrub / export. Zero new dependency, 60fps.

### Added
- **`OGCloth` — a 2-D planar Verlet cloth sheet.** A `cols × rows` grid of point-masses held by **structural** (grid-edge) + **shear** (diagonal) springs — shear is what stops a flat grid collapsing to a line — kept inextensible by position-based distance constraints, under gravity and the same seeded wind as the strip (now varying across the sheet so it ripples rather than slides). It advances on the same **fixed `1/120s` internal substep** (stable, frame-rate-independent, deterministic). Drive it with `step(dt, x0, y0, x1, y1)` (the anchor segment) and read `x(col, row)` / `y(col, row)` / `point(col, row)`; the library exposes node positions and you draw them. Four pin modes (`OGClothPinMode`): `NONE` (thrown / draped), `TOP_EDGE` (curtain on a rod), `TOP_CORNERS` (banner between two poles), `LEFT_EDGE` (flag on a pole). Grid is capped at `24×24`.
- **`OGClothCollider` — capsule "poles" the sheet drapes over.** The one collider shape: a line segment inflated by a radius (a circle is a zero-length capsule, a floor a long flat one), resolved by positional projection + friction. Up to 8 per sheet, mutable so the app can move a pole between frames. This is the new capability over the strip: throw a sheet over a bar and it hangs down both sides.
- **`OGClothMeshSpec` + `OGCloths` mesh codec.** The sheet is plain `@Serializable` JSON (`cols` / `rows` / `width` / `height` / `gravity` / `damping` / `wind…` / `friction` / `pinMode`) with four ready fabrics (`tarp` / `curtain` / `banner-wall` / `sail`), AI-authorable via `clothMeshPrompt` — the same lenient pattern as the rest of the family (`decodeMeshSpec` / `decodeMeshSpecOrNull` / `encode` / `meshPreset`). `OGCloths.sampleAt(spec, t, colliders, anchorAt)` deterministically re-simulates to a time for compositor scrub + export (a Verlet sheet has no closed form).

### Notes
- **It is a *planar* (2-D, side-view) sheet** — 2-D node positions only, no normals, lighting, tessellation or 3-D cloth sim. **Still out of scope** (would make it a physics engine): 3-D cloth, self-collision, tearing, a public constraint/solver API, IK. **Which one:** `OGCloth` for a sheet that *drapes & wraps* over poles; `OGClothStrip` for a 1-D line that *hangs & flutters*; `OGFollowChain` for a 1-D chain that *stretches & trails* a leader.

## [1.36.0] — 2026-10-10

> **Cloth — a fabric primitive.** Extends `com.solidkey.painpoints.motion` with `OGClothStrip`: a one-dimensional Verlet cloth strip that hangs under gravity, holds its length (inextensible), and flutters in a prevailing wind plus seeded gusts — a scarf, a flag, a banner, a lock of hair. Deterministic and frame-identical on Android & iOS (fixed internal substep), data-defined (`OGClothSpec`) so a model can author one, and re-samplable by time for compositor scrub / export. Zero new dependency, 60fps.

### Added
- **`OGClothStrip` — a 1-D Verlet cloth strip.** A chain of nodes pinned at the head (optionally also the tail) that integrates under gravity and wind with a **fixed internal substep** (`1/120s`, accumulated) so the simulation is stable and byte-for-byte deterministic regardless of frame rate, then relaxes four position-based distance constraints per substep to keep the strip **inextensible** (it stretches and swings but never grows). `dt` is clamped so a stalled frame can't explode it. Drive it with `step(dt, anchorX, anchorY)` and read `x(i)` / `y(i)` / `point(i)` / `count`; `reset(ax, ay)` seeds it hanging straight down. Wind is a signed prevailing `wind` plus deterministic `OGFxNoise` (simplex + fBm) gusts — no caller randomness. Pure maths, unit-tested on JVM + iOS.
- **`OGClothSpec` + `OGCloths` codec.** The whole strip is plain `@Serializable` data (`nodes` / `length` / `gravity` / `damping` / `wind` / `windAmplitude` / `windFrequency` / `windSeed` / `pinTail`); decode/encode a pack and build a model prompt (`decodeSpec` / `decodeSpecOrNull` / `encode` / `clothPrompt`) with the same lenient, fence-tolerant JSON as `OGAiVector` / `OGDynamics` / `OGMotions`, plus four ready-made fabrics: `scarf` / `flag` / `banner` / `hair`. `OGCloths.sampleAt(spec, t, anchorAt)` deterministically re-simulates to time `t` so the compositor can scrub + export a cloth that has no closed form.

### Notes
- **Scope:** this is a **1-D strip**, not a 2-D mesh — no self-collision, tearing, collisions or a public solver API (a mesh would be a separate primitive). **Which one:** reach for `OGClothStrip` when something should *hang and flutter* (scarf, flag, hair); reach for `OGFollowChain` when something should *stretch and trail* a leader (a comet tail, whippy follow-through) — `OGFollowChain` has no length constraint or gravity, so it is not fabric. Unlike the closed-form `OGSpring`, a Verlet strip has no analytic form, so scrub/export go through `sampleAt` (a deterministic re-sim to `t`).

## [1.35.0] — 2026-10-10

> **Motion dynamics — the pure-maths "feel" layer.** Extends `com.solidkey.painpoints.motion` with the filters that make motion read as *alive* rather than robotic: an analytic second-order spring (lag / overshoot / settle), follow-through, squash & stretch, and idle sway. All closed-form and `t`-addressable, so the compositor can scrub + export them; data-defined (`OGDynamicsSpec`) so a model can author a feel. Zero new dependency, 60fps, frame-identical on Android & iOS.

### Added
- **`OGSpring` / `OGSpringValue` / `OGSpringSpec` — a second-order spring.** An exact, analytically-solved damped harmonic oscillator (not a Euler step), so it is unconditionally stable and deterministic, in two forms sharing one maths core: a **live** `OGSpringValue.update(target, dt, spec)` (mutates value + velocity in place, zero per-frame allocation — one per joint / particle / property at 60fps), and a **closed-form** `OGSpring.valueAt(spec, t, from, to)` / `velocityAt(…)` that is addressable by time `t`, so — unlike `androidx.compose.animation.core.spring()` — the compositor can **scrub** it (`positionMs`) and **sample it for GIF / MP4 export** deterministically. Feel is two numbers: `stiffness` and `dampingRatio` (`<1` bouncy / overshooting, `1` critically damped, `>1` sluggish). Unit-tested on JVM + iOS.
- **`OGFollowChain` — follow-through / secondary motion.** `count` springs in series (each link trails the one before) driven by `update(leaderX, leaderY, dt)` — hair, a tail, a cape or a trailing limb that lags the body and settles after it. State lives in preallocated `FloatArray`s (allocation-free per frame); it inherits the spring's feel, so a bouncier spec gives whippier follow.
- **`OGSquash` — squash & stretch.** `OGSquash.fromSpeed(speed, intensity)` turns a signed speed (e.g. a spring's `velocity`) into a **volume-preserving** `OGScale` (`scaleX * scaleY == 1`) to drop on a `graphicsLayer` — stretch along the motion when fast, squash when it stops, without changing the footprint.
- **`OGSway` — organic idle motion.** Samples the library's fractal noise (`OGFxNoise`, simplex + fBm) against time for smooth, non-repeating, seedable drift so an idle element never sits like a statue — a single wandering `value(t)` or a 2D `offset(t)`.
- **`OGDynamicsSpec` + `OGDynamics` codec.** The whole feel is plain `@Serializable` data (`spring` + `followLinks` + `squash` + `sway` + `easing`); decode/encode a pack and build a model prompt (`decodeSpec` / `encode` / `dynamicsPrompt`) with the same lenient, fence-tolerant JSON as `OGAiVector` / `OGLooks` / `OGMotions`, plus five ready-made feels: `bouncy` / `heavy` / `snappy` / `gentle` / `stiff`.

### Notes
- **Scope:** the library owns motion *feel* (closed-form, `t`-addressable dynamics filters); your app owns motion *intent* (poses / gait / choreography). Closed-form is the requirement that lets the compositor scrub and export deterministically. Non-finite inputs are guarded; `dt` is clamped so a stalled frame can't explode a spring.

## [1.34.0] — 2026-10-10

> **Motion design — draw-on, motion paths & stagger.** Adds `com.solidkey.painpoints.motion`: an arc-length `OGMotionPath` you reveal as a self-drawing stroke (`OGDrawOnStroke`), send an element gliding + turning along (`Modifier.ogMotionPath`), plus `OGStagger` for per-element offset timing. Pure-maths core, data-defined specs, zero new dependency, 60fps, same code on Android & iOS.

### Added
- **`OGMotionPath` — an arc-length path.** Build it once from normalized `0..1` vertices (`of` = polyline, `smoothOpen` = a cusp-free centripetal Catmull-Rom curve, `loop` = a closed/rounded loop) and read `pointAt(t)` / `tangentDegAt(t)` / `trimmed(start, end)` by a `progress` measured **by distance travelled**, not vertex index, so motion is constant-speed on unevenly-spaced points. Cumulative lengths are precomputed; every lookup is an O(log n) binary search with no per-frame allocation. Pure and platform-independent (unit-tested on JVM + iOS).
- **Draw-on — `OGDrawOnStroke` + `DrawScope.drawOGStroke`.** Reveal a path as a stroke from `start` to `progress` (`0..1`) — a line, logo outline or signature animating into existence. The progress is read inside the `Canvas` draw, so it repaints without recomposing; `trimmed` scans only the revealed window.
- **Motion path — `Modifier.ogMotionPath(path, progress, containerSize, orient, center)`.** Send any composable gliding along the path; `orient` turns it to face its travel direction (exact in non-square boxes). Progress is read inside a `graphicsLayer`, so it re-positions each frame without recomposition; it is a no-op until the container size is known.
- **Stagger — `OGStagger.progressFor` + `OGEasing`.** Turn one shared timeline into a per-element `0..1` progress so a group animates with offset timing (cascade / wave / pop); `stagger` `0..1` spreads the starts, `reverse` flips the lead, and five easings (`LINEAR` / `EASE_IN` / `EASE_OUT` / `EASE_IN_OUT` / `OVERSHOOT`) shape each curve. Stateless pure maths.
- **`OGMotionPathSpec` / `OGStaggerSpec` + `OGMotions` codec.** Both primitives are plain `@Serializable` data; decode/encode a pack and build a model prompt (`decodePath` / `decodeStaggerSpec` / `encode` / `motionPathPrompt` / `staggerPrompt`) with the same lenient, fence-tolerant JSON as `OGAiVector` / `OGLooks`, plus six stagger presets (`together` / `cascade` / `wave` / `sequential` / `pop` / `reverse`).

### Notes
- **All normalized `0..1`** over the target box (same convention as `OGPoint` / `OGPolygonShape`); smooth paths use the library's cusp-free centripetal Catmull-Rom. Non-finite inputs are treated as `0` (render-safe).

## [1.33.0] — 2026-10-09

> **Audio-reactive vectors — make any vector react to sound.** Adds `com.solidkey.painpoints.audio.reactive`: a pure-Kotlin FFT folds PCM into bass / mid / treble / level plus a beat flag, smoothed with attack/release, and `Modifier.ogAudioReactive` binds a band to any composable at 60fps. The capture stays app-side via a pluggable `OGAudioSource`, so no platform audio or permission enters the library. No new dependency.

### Added
- **`OGAudioAnalyzer` + `OGAudioBands` — PCM → reactive bands.** A dependency-free radix-2 FFT (`OGFft`) + Hann window turns a buffer of samples into four normalized `0..1` signals (`level`, `bass`, `mid`, `treble`) plus a `beat` flag (spectral-flux onset), with an attack/release envelope so the output moves musically. Buffers are preallocated (no per-frame allocation) and the maths is deterministic, unit-tested on JVM + iOS.
- **`Modifier.ogAudioReactive` + `rememberOGAudioReactive` — bind sound to any composable.** `rememberOGAudioReactive(source)` drives live `OGAudioBands` on the frame clock; `Modifier.ogAudioReactive({ bands.bass }, scale, alpha, rotationDeg)` maps a band through a `graphicsLayer` so the content re-renders without recomposing — cheap on an SVG, a particle view, a photo or text. Or read a band straight into a spec (`OGSlashes.WATER.copy(width = … * bands.treble)`), or fire on `bands.beat`.
- **`OGAudioSource` seam + `OGSyntheticAudioSource`.** The library ships the analysis, not a recorder: implement `OGAudioSource.read` over your mic/music tap (Android `Visualizer` / `AudioRecord`, iOS `AVAudioEngine`), so no platform audio or microphone permission is forced on consumers. A built-in deterministic `OGSyntheticAudioSource` (a BPM-driven kick + tone + hi-hat) makes the whole path run with no mic — ideal for previews, the demo and reproducible captures.
- **`OGAudioReactiveSpec` + `OGAudioReactives` codec.** The analyzer config is plain `@Serializable` data (`attack` / `release` / `gain` / `beatSensitivity` / band edges); decode/encode a `.reactive` pack with a `reactivePrompt(instruction)` builder (same lenient, fence-tolerant JSON as `OGAiVector` / `OGLooks`) and three ready-made response profiles: `snappy`, `smooth`, `beat`.

### Notes
- **You bring the audio capture.** The library has no bundled recorder and no microphone permission; it provides the analysis, the binding, a synthetic source, and the `OGAudioSource` seam.
- **Scope.** Beat detection is a lightweight spectral-flux onset detector (great for "pulse / fire on hits"), not a tempo tracker. The FFT is deterministic per platform, but unlike the compositor's GIF/MP4 export there is no cross-platform byte guarantee (the feature reacts to live input; there is nothing to export).

## [1.32.0] — 2026-10-08

> **Live looks — a data-defined colour grade.** Adds `com.solidkey.painpoints.look`: an `OGLookSpec` (brightness / contrast / saturation / temperature / tint / hue) compiles once into a single `ColorFilter` you drop on any graphic with `Modifier.ogLook`, plus a per-layer colour grade + blend modes on the compositor. One GPU colour op, zero per-frame allocation, 60fps, pixel-identical on Android & iOS. No new dependency.

### Added
- **`OGLookSpec` + `Modifier.ogLook(spec, blend)` — grade any graphic.** A look is plain data: six perceptual knobs (`brightness`, `contrast`, `saturation`, `temperature`, `tint`, `hue`, each neutral by default) compiled **once** into a 4×5 `ColorMatrix` → `ColorFilter`, cached per spec. `Modifier.ogLook` captures a composable into a `GraphicsLayer` and redraws it through that filter, so it grades photos, GIFs, SVGs, lasso-cut cut-outs and `Canvas` drawings with no per-content code — one GPU colour op, no per-frame allocation, 60fps, byte-identical across platforms (pure maths, no blur/shader).
- **`OGLooks` codec + presets.** Decode/encode a `.look` JSON pack (`decodeSpec` / `decode` / `encode`) with a `lookPrompt(instruction)` builder, mirroring `OGAiVector` / `OGStyles` (same lenient, fence-tolerant JSON) so a designer or a language model can author a look as data. Five ready-made presets: `warm`, `cool`, `noir`, `faded`, `vivid`.
- **Compositor grade + blend.** `OGCompositionLayer` gains `look: OGLookSpec?` and `blend: OGBlendMode` (`NORMAL` / `MULTIPLY` / `SCREEN` / `OVERLAY` / `LIGHTEN` / `DARKEN` / `PLUS`), applied in the shared render path so a layer is graded and composited identically in the live preview and the GIF/MP4 export.

### Notes
- **No breaking change.** The new `look` / `blend` fields default to neutral, so existing compositions render identically. `NORMAL` blend preserves the compositor's byte-identical export guarantee; the other blend modes composite through the platform's own Skia (visually consistent, not part of the byte-identical guarantee).
- **Scope.** Grades drawn graphics (photos / GIFs / shapes / `Canvas`); the live **video** surface is excluded (the same `ColorFilter`-over-surface limit as the soft-mask and blur modifiers). True per-pixel **vibrance** and **3-D LUTs** are intentionally out of this cut — neither is expressible as one linear colour matrix, so including them would break the single-op / frame-identical guarantee.

## [1.31.0] — 2026-10-07

> **True-gaussian bloom — and a fix that makes the FX composite modifiers actually composite.** Adds `Modifier.ogBloom`, an opt-in gaussian-blur bloom (the soft, cinematic cousin of `ogGlow`), and repairs a rendering bug that silently no-op'd `ogGlow` and `ogAfterImage` in 1.30.0. Still pure `commonMain` wiring, no new dependency.

### Added
- **`Modifier.ogBloom(radius, intensity, color?)` — true-gaussian bloom.** Captures the content into a `GraphicsLayer` and redraws it through a real platform gaussian blur (`BlurEffect` → Android `RenderEffect` / iOS Skia), additively (`BlendMode.Plus`) as a wide soft halo under a tighter bright core, for a smooth luminous glow. **Opt-in by design:** it leans on a platform blur, so the soft look needs **Android 31+** (below that the blur no-ops and it degrades to a crisp draw — use `ogGlow` there), and Android/iOS blurs are **not pixel-identical**, so bloomed content is excluded from the byte-identical export/test guarantee. The pure `bloomPasses` falloff is unit-tested. `ogGlow` remains the zero-dependency, frame-identical additive halo.

### Fixed
- **`ogGlow` and `ogAfterImage` were silent no-ops in 1.30.0 — now fixed.** Both reused a single `GraphicsLayer` and mutated its per-composite properties between repeated `drawLayer` calls (`ogGlow`: scale + alpha per pass → the halo; `ogAfterImage`: alpha per ghost → the fade). Those are `RenderNode` properties read at **rasterization** time, not at `drawLayer()` time, so every composite collapsed to the final (reset) state: no halo, no fade (only `translate`-based positions survived, which is why after-images still appeared but didn't fade). Fixed by giving each composite its **own pooled layer** (`ogGlow` up to 6 passes, `ogAfterImage` up to 16 ghosts, `ogBloom` 2), so each rasterizes with its distinct transform / alpha / effect. Verified on-device (Android API 35) and on iOS.

### Notes
- **No public API change.** `ogGlow` / `ogAfterImage` signatures are unchanged — they simply render correctly now. The same root cause is fixed uniformly across the three `com.solidkey.painpoints.fx` composite modifiers.
- **Perf.** Each modifier now records its content into a few pooled layers per frame (one per composite) instead of one; the composite count is unchanged and bounded, so it stays on the 60fps path.

## [1.30.0] — 2026-10-07

> **Action-FX pack — stylised motion effects.** A new `com.solidkey.painpoints.fx` family for composing dramatic, anime-style action scenes: a breathing-slash ribbon, forked lightning, manga speed/impact lines, elemental particle presets, and glow / after-image modifiers. Each effect is plain serializable data (the same codec style as `OGStyleSpec` / `OGParticleSpec` / `OGAiVector`), so a designer or a language model authors one as JSON and the library brings it to life. Everything is pure `commonMain` maths, parse-once / cheap-per-frame, GPU-composited, and frame-identical on Android & iOS — no new dependency, no shaders, no network. (Bundled as one cohesive release rather than drip-fed per effect.)

### Added
- **`OGSlashView` — breathing-slash ribbons.** `OGSlashSpec` (path, tapered width, flowing edge, breathing pulse, draw-on reveal) → a glowing tapered arc that draws on along a path and stays alive; three signature forms by data — **water** (ripple), **flame** (licking), **thunder** (jagged, forked) — via `OGSlashes` (codec + `WATER` / `FLAME` / `THUNDER` presets). Pure cores: `slashCenterline`, `slashRibbonOutline`, `slashBranches`, `slashFrameAt`.
- **`OGLightningView` — forked lightning.** `OGLightningSpec` → a recursive **midpoint-displacement** channel that strikes, flickers and decays, growing tapering sub-branches. `OGLightnings` codec + `BOLT` / `STORM` / `SPARK` presets. Pure cores: `lightningChannel`, `lightningBranches`, `lightningStrikeAt`.
- **`OGSpeedLinesView` — manga speed / impact lines.** `OGSpeedLinesSpec` (radial focus burst or linear motion streaks, breathing) → `OGSpeedLines` codec + `IMPACT` / `FOCUS` / `MOTION` presets. Pure core: `speedLineParams`.
- **Elemental particle presets** on `OGParticles` — `PETALS`, `EMBERS`, `DROPLETS`, `LEAVES` — plus two new particle shapes, **`petal`** (a lens) and **`teardrop`**, on `OGParticleShape`.
- **`Modifier.ogGlow`** (an additive, blur-free bloom halo around any content) and **`Modifier.ogAfterImage`** (a fading motion-smear trail) — both capture the content once per frame into a `GraphicsLayer` and re-draw it, so they work on any composable with no per-content code.
- **Perceptual colour + organic noise** backing the above: `OGFxColor` (OKLab gradient interpolation, so a ramp stays even) and `OGFxNoise` (2D simplex noise + fBm for the flowing water/flame edges). Both pure and deterministic.
- **Docs:** `docs/SLASH.md` and a new **`docs/ACADEMIC_FOUNDATIONS.md`** mapping every research-grounded technique in the library (centripetal Catmull-Rom, OKLab, simplex/fBm, fractal lightning, median-cut + Floyd–Steinberg + LZW, Moore-neighbour trace + Douglas–Peucker, xorshift, superellipse) to the API that uses it, with citations.

### Notes
- **Purely additive, zero new dependencies.** The new `OGParticleShape` values and `OGParticles` presets are additive; no existing public API changed.
- **60fps + cross-platform-deterministic.** Expensive geometry is generated once; per-frame work is a cheap sine / noise / lerp pass with no allocation on the hot path. Same results, and frame-identical motion, on Android and iOS.
- **Glow.** The shipped glow is a layered additive bloom (crisp, zero-dep, identical on both platforms). A true gaussian bloom needs a platform shader (API-floored, not frame-identical) and remains an opt-in direction, not a default.
- **Verification**: new tests on **JVM and iOS** for the slash geometry/lifecycle/codec, OKLab + simplex/fBm, lightning channel/branches/lifecycle/codec, speed-line params/codec, and the new particle shapes/presets.

## [1.29.0] — 2026-10-07

> **Hand-drawn vector text, four new style ops, and a smoothing knob for AI shapes.** Extends the data-defined drawing-style layer (`OGStyleSpec`, 1.23.0) with four more procedural ops and brings the same ops to *text* — each glyph's outline is vectorized once and run through a style every frame, so a word is hand-inked and alive (exactly what a hand-drawn word-game tile or a title card wants). The `OGAiVector` interop also gains a `smoothing` pass and input sanitizing, so a model's faceted polygon / multi-region cut-out comes out clean and robust. Pure commonMain, no new dependency, additive — it sits on top of 1.28.0 (`1.27.0` was skipped so the published versions stay monotonic).

### Added
- **Styled vector text — `com.solidkey.painpoints.text`.** `ogVectorizeText(text, font, quality)` (an `expect` using the platform text engine — CoreText on iOS, `android.graphics` on Android) flattens a string into `OGTextOutline` glyph contours in em space; `@Composable OGStyledText(text, style, …)` vectorizes once (cached) and runs the outline through any `OGStyle` per frame, drawing living, hand-drawn letters. `OGTextOutline.styled(style, timeMs)` is the pure, unit-testable core.
- **Four new style ops** (`com.solidkey.painpoints.style`, usable in an `OGStyleSpec` JSON pipeline and as standalone functions): `subdivide` / `resample` (`subdivideOutline` — insert points per edge so later ops have detail to work with), `smooth` / `round` (`smoothOutline` — resample through the centripetal spline, `strength` 0..1), `roughen` / `rough` / `sketch` (`roughenVertices` — a *static* hand-drawn sketch edge: subdivide + fixed seeded noise), and `wave` / `ripple` (`waveVertices` — a travelling sinusoidal ripple, params `amplitude` / `waves` / `speed`).
- **`smoothing` on the AI decode path** — `OGAiVector.decodePolygon(text, smoothing = 0f)` / `decodePolygonOrNull`, `decodeSceneShapes(text, smoothing = 0f)`, and `OGPolygonSpec` / `OGPlacedShapeSpec` / `OGSceneSpec.toShape(s) / toShapes(s)` now take the 1.28.0 centripetal-Catmull-Rom `smoothing` (`0f` = unchanged), so a model's faceted points round into a clean outline.

### Changed
- **AI interop docs reframed** as a *stable JSON wire format* (a codec, not an AI SDK) in `docs/AI_HOOKS.md` + README — clarifying that no AI SDK or network is pulled into the library; you bring any model.

### Notes
- **Robustness.** `OGSceneSpec` / the polygon specs gained `sanitized()` (clamp coordinates to `0..1`, drop non-renderable / degenerate regions) so a sloppy model reply yields only usable cut-outs.
- **Perf.** Style ops are the existing parse-once / apply-per-frame pipeline; `ogVectorizeText` is the one expensive step and is cached off the hot path (`OGStyledText` caches per text / font / quality), so animation stays on the 60fps path. Deterministic → same result on Android & iOS.
- **Verification**: new tests on **JVM and iOS** for each style op and the text-outline styling core, alongside the existing style/AI suites.

## [1.28.0] — 2026-10-07

> **Particles and parametric shapes — two data-defined generators.** A particle effect and a vector shape are each plain, serializable data, so a designer or a language model can author one as JSON and the library brings it to life — no code, no rebuild. This mirrors the existing `OGStyleSpec` (styles) and `OGAiVector` (describe → shape) data layers, reusing the same lenient JSON config and tolerant extraction. Everything is pure commonMain with no new dependency, and both generators clear the library's real-app 60fps perf gate. (Released on its own, ahead of the styled-text / style-ops work — which shipped right after as `1.29.0`; `1.27.0` was skipped to keep the published versions monotonic.)

### Added
- **`com.solidkey.painpoints.particle`** — `OGParticleSpec`: a serializable emitter (emission rate, one-shot burst, lifetime + jitter, origin + spawn radius, velocity cone, gravity, drag, size / colour / alpha over life, spin, shape, seed), compiled once into a live `OGParticleSystem` — a fixed-capacity struct-of-arrays with a deterministic xorshift RNG and a hard `maxParticles` cap, so a frame is a tight numeric loop with **no per-frame allocation**. `OGParticleView(spec, playing)` draws and runs it on the frame clock (circles via `drawCircle`, polygonal shapes via a reused path). `OGParticles` is the codec + preset library: `decodeSpec` / `decode` / `encode` / `particlePrompt`, plus six presets — `CONFETTI`, `SPARKS`, `SNOW`, `BOKEH`, `RAIN`, `FIREWORKS`.
- **`com.solidkey.painpoints.shape.OGParametric`** — pure, deterministic shape generators that turn a handful of numbers into a closed normalized outline: `regularPolygon`, `star`, `gear`, `flower`, `superellipse` (a squircle / Lamé curve), and an organic `blob` (seeded, so it is identical everywhere). `OGParametricSpec` is the serializable `{ kind, count, … }` form with `toPoints()` / `toShape(smoothing)`, and `OGParametrics` is its codec (`decodeSpec` / `decode` / `encode` / `shapePrompt`).
- **`OGPolygonShape(points, smoothing = 0f)`** — an optional **centripetal Catmull-Rom** rounding of the outline (interpolating spline drawn as cubic Béziers); `0f` keeps the straight-edged behaviour (unchanged), `1f` is full roundness. The centripetal parametrization avoids the overshoot / self-intersection that uniform smoothing produces on unevenly spaced points (e.g. an AI- or hand-drawn lasso). `smoothing` participates in value equality. This is the prerequisite for `OGParametricSpec.toShape(smoothing)` and drops into any existing `clipShape` slot.

### Notes
- **Purely additive, zero new dependencies.** No existing public API changed — the new `OGPolygonShape` parameter defaults to `0f`.
- **60fps and cross-platform-deterministic.** The particle simulation is allocation-free and seed-deterministic; parametric outlines are pure math generated once (never per frame). Same results, and frame-identical motion, on Android and iOS.
- **Verification**: new tests on **JVM and iOS** covering particle determinism / cap / lifetime compaction, every parametric generator, and the smoothing spline — alongside the existing shape suite.

## [1.26.0] — 2026-10-05

> **Animated GIFs now dither — smooth gradients instead of hard colour bands.** The pure-Kotlin `OGGifEncoder` has always built a shared ≤256-colour median-cut palette and mapped each pixel to its nearest entry, which bands smooth gradients and photos (exactly the content KMPMedia clips into shapes). `exportGif()` / `OGGifEncoder.encode()` now apply **Floyd–Steinberg error diffusion by default**, so the same 256-colour budget renders band-free. The diffusion is pure integer math, so the **bytes stay identical on Android and iOS**, and transparent pixels remain a hard boundary (colour never bleeds into the see-through holes). Purely additive, no new dependency, no API break — the new `dither` parameter defaults to on.

### Added
- `OGGifDither { NONE, FLOYD_STEINBERG }` (`com.solidkey.painpoints.compositor`) — selects how `OGGifEncoder` maps pixels to the palette.
- `dither: OGGifDither = OGGifDither.FLOYD_STEINBERG` parameter on `OGComposition.exportGif(...)` and `OGGifEncoder.encode(...)`. Pass `OGGifDither.NONE` for the old plain nearest-colour match (a touch faster, but gradients band).

### Changed
- **GIF export now dithers by default.** Output for gradient/photographic frames differs from 1.25.0 and earlier (it is smoother); flat-colour frames whose colours already fit the palette are byte-identical (zero quantization error → nothing to diffuse).

### Notes
- **Still deterministic + cross-platform.** Error diffusion uses two row-sized integer buffers in plain channel units; same input + same `dither` → identical bytes on both platforms, preserving the encoder's "exact same bytes on Android and iOS" guarantee.
- **Export-only, no perf regression on the hot path.** Dithering runs in the one-shot offscreen `exportGif` pass, never in the 60fps `OGCompositionView` preview.
- **Verification**: 3 new tests on **JVM and iOS** — determinism (same bytes twice), a block-averaged band-error metric proving the dithered result tracks the source far more closely than nearest-match, and transparent-boundary preservation — alongside the existing encode→decode roundtrips (22 tests green in `OGCompositionTest`).

## [1.25.0] — 2026-10-04

> **Image → vector: a vision model turns a photo into live, editable clip shapes.** Extends the provider-agnostic, network-free `OGAiVector` interop (1.11.0) from *describe → shape/patch* to *image → shape*. You build a prompt, hand it plus the image to any vision model you like, and decode the model's JSON into the library's live vector shapes — no AI SDK, no network code in the library. Purely additive; the library stays a **media** toolkit (no app-state/patch-bus machinery).

### Added
- `OGAiVector.imageToVectorPrompt(...)` — builds the prompt that asks a vision model to trace an image into either one silhouette polygon (`OGVectorTarget.POLYGON`) or up to N labelled, filled regions (`OGVectorTarget.SCENE`), with the image's pixel size + aspect baked in.
- `OGSceneSpec` + `OGAiVector.decodeScene(...)` — decode a multi-region reply into a list of labelled, filled `OGPolygonShape` clip regions (drops into `OGImageView(clipShape = …)` / `OGMultiRegionShape`). Tolerant of code fences / prose via the existing `extractJson`.
- `OGImageInfo` + `ImageBitmap.toBase64Png()` — a hand-rolled, dependency-free PNG + base64 helper so an app can attach the image to its own model request on either platform.

### Notes
- **Media-codec only.** The library only generates the prompt and decodes the reply; sending the request is the app's job, keeping the library network-free and provider-agnostic.
- **Approximate by nature.** A general vision model returns *semantic* vectors (a sane outline, not a pixel-perfect matte); pair with a segmentation model for a precise cut-out.
- **Verification**: 24 codec tests green on **JVM and iOS**; the demo's AI-vector screen dogfoods the image→vector path.

## [1.24.1] — 2026-10-04

> **`Modifier.ogButton` now reliably registers taps inside a scrolling screen.** A real finger is never perfectly still, and `ogButton` was handing its gesture to any ancestor scroll (`verticalScroll` / `LazyColumn`) the instant the touch drifted past the touch-slop threshold — so a slightly-moving tap was cancelled and the button felt dead (a perfectly still tap still worked, which is why it slipped through earlier testing). It now **owns its tap** the same principled way its drag twin `ogInteractive` owns a drag: by consuming in-bounds pointer movement. Taps that drift still fire; taps outside the silhouette still fall through; sliding off the button still cancels; and the page still scrolls from non-button areas.

### Fixed
- `Modifier.ogButton` — a tap with any finger drift was stolen by an ancestor scrollable. The press waited on `waitForUpOrCancellation`, which gives the gesture up the moment another node (the scroll) consumes a move, so once the finger crossed touch-slop the tap was cancelled. `ogButton` now consumes its in-bounds movement so the tap survives the drift and the scroll can't claim it — mirroring the gesture-ownership `ogInteractive` already uses for drag. Shape-aware fall-through, long-press, and parent scrolling (from non-button areas) are preserved.
- `OGHitArea` — added value equality (by kind + outline). An inline hit area such as `OGHitArea.polygon(lasso)` created a fresh instance on every recomposition, which changed the `ogButton` / `ogInteractive` `pointerInput` key and restarted the gesture mid-press; value equality keeps the key stable. (Committed on `main` after 1.24.0; released here.)

## [1.24.0] — 2026-10-03

> **Any graphic → a button.** KMPMedia ships no UI components or theme system — it ships the *bridge*: one modifier, `Modifier.ogButton`, turns any graphic (a photo, an SVG, a shape-clipped or lasso-cut cut-out, a raw `Canvas` drawing) into a real, accessible, shape-aware button. It is the **tap twin** of `Modifier.ogInteractive` (the drag half from 1.15.0) — both live in `com.solidkey.painpoints.gesture` and both reuse `OGHitArea`, so a tap only counts **inside the real silhouette** and the transparent corners of a triangle / circle / lasso fall through. Purely additive, no new dependency. This release also fixes a gesture bug in `ogInteractive`: dragging a **rotated or zoomed** layer now follows the finger instead of drifting off at an angle.

### Added
- `com.solidkey.painpoints.gesture.Modifier.ogButton(hitArea, enabled, pressEffect, onLongClick, contentDescription, onClick)` — make any composable a shape-aware button: a tap → `onClick`, an optional `onLongClick`, a pressed-state visual, and `Role.Button` accessibility, with no UI component.
- `OGPressEffect` sealed interface — the pressed-state feedback: `Scale(scale = 0.94f)` (a squeeze), `Dim(alpha = 0.6f)` (a fade), `Brutalist(offset, shadowColor)` (the flat/pop-art hard-shadow push-in — the modifier draws its own hard-offset silhouette shadow and the content slides onto it on press), and `None`.
- `OGHitArea.outlineNormalized(samples = 48)` — the normalized outline of a hit area (exact verts for a polygon, sampled for a circle), which feeds the `Brutalist` shadow path. Pure + unit-tested.

### Fixed
- `Modifier.ogInteractive` — a drag on a **rotated** (or zoomed) layer drifted off-finger because the gesture, which runs inside the transformed `graphicsLayer`, reported the pan delta in the content's own rotated/scaled frame but applied it as a screen-space translation. The pan delta and the fling velocity are now mapped back to parent space, so a drag follows the finger at any rotation / zoom.

### Notes
- **No double-tap**, by design — recognizing one would add the double-tap timeout (~300ms) of latency to *every* press. When `enabled` is `false` the touch inside the silhouette is still consumed (a no-op), so a disabled button never leaks taps to content behind it. Don't apply `ogButton` and `ogInteractive` to the same node — the press and the drag would fight.
- **Perf**: the hit-test is one pure ray-cast on the down event; the press visual rides one `graphicsLayer` (plus one cached-outline `drawBehind` for `Brutalist`), so there's nothing per frame but the short press/settle — the same 60fps gate as the rest of the library.
- **Verification**: 11 button unit tests (press-transform maths + `outlineNormalized`) plus the remapped-pan maths green on **JVM and iOS**; the demo's 🔘 *Any graphic → a button* screen dogfoods all three press effects + shape-aware fall-through, verified live on an API 35 emulator.

## [1.23.0] — 2026-10-03

> **Data-defined drawing styles.** A drawing style is now just data — an `OGStyleSpec` is a JSON **pipeline of `{op, params}`** that `OGStyles.decode()` compiles into a live `OGStyle`, applied to any outline every frame. A designer (or a language model) can author, tweak and share a `.style` pack with no code and no rebuild, mirroring how `OGAiVector` turns a model's JSON into shapes. The first procedural ops ship in the new zero-dependency `com.solidkey.painpoints.style` package: **boil** (the hand-drawn "living line" vertex jitter), **quantize** (snap vertices to a grid — the stepped, stop-motion line), and **pixelate** (a low-res pixel / mosaic fill). Purely additive; reuses the existing `kotlinx-serialization` dependency (no new deps).

### Added
- `com.solidkey.painpoints.style.OGStyleSpec(name, ops)` + `OGStyleOp(op, …)` — the serializable style-pack schema (a `{op, params}` pipeline).
- `OGStyle` + `OGStyle.apply(points | shape, timeMs): OGStyleFrame` — the live, compiled applier. `OGStyleFrame` carries the transformed `outline`, or `pixels` + `pixelSize` when the pipeline ends in `pixelate` (`isPixelated`).
- `OGStyles` — the JSON codec: `decode` / `decodeOrNull` / `decodeSpec` / `encode` + `stylePrompt(instruction)` (hands a model the contract). Tolerant of code fences / prose; unknown ops are dropped and unknown keys ignored.
- `OGBoil(amplitude, boilFps, smooth, seed)` + `displace(points, timeMs)`, and `OGPolygonShape.boiled(boil, timeMs)` — the boiling / wiggly "living line".
- `pixelateFill(polygon, resolution)` and `quantizeVertices(points, grid)` — the pixelate and quantize / step ops.

### Notes
- **60fps, zero-dep.** A spec is compiled to typed steps once (op names resolved, `OGBoil` instances built up front); per frame `apply` is pure integer-hash offset / round / lerp per vertex, allocating only each op's output list — the same perf gate the rest of the library clears. `boil` is deterministic (no RNG), so a live preview, an export, and Android vs iOS agree frame-for-frame.
- `pixelate` is a **terminal** op (any op placed after it is ignored). An `OGStyle` composes with any `clipShape` slot via `OGPolygonShape.boiled(...)`, so a photo / GIF / video / live-camera clip gets a living, hand-cut edge with no other change.
- **Verification**: 28 style unit tests green on **JVM and iOS**; the demo's 🖊️ *Boiling lines* screen (including a "Style from JSON" editor) dogfoods it, verified live on an API 35 emulator.

## [1.22.1] — 2026-10-03

> **Live-camera real-device fixes.** Patches to 1.22.0's `OGCameraPreview` found on a physical device, plus an SVG path fix.

### Fixed
- **Front/back switch in place** — toggling `facing` now restarts the camera (previously `start()` only fired on first surface creation, so switching to the front camera came up blank).
- **Preview orientation (Android)** — the back feed was double-rotated on-device; the auto path now compensates the display rotation only (`(360 - display) % 360`), which resolves to upright on a real device.
- **SVG** — a multi-subpath path with `Z` (e.g. a glyph with two closed loops) now closes each subpath independently instead of linking them.

### Added
- `OGCameraPreview(rotationOverride: Int?)` — force the preview rotation (`0` / `90` / `180` / `270`, clockwise); `null` (default) = auto. A per-device escape hatch (iOS ignores it; AVFoundation orients itself).

## [1.22.0] — 2026-10-03

> **Live camera in any shape.** `OGImageView` clips a photo to any shape and `OGAVPlayer` clips a video; 1.22.0 completes the set with the **live camera** — `OGCameraPreview(shape, facing)` masks the camera feed to any `Shape` (a built-in `OGShapeType`, an `OGPolygonShape` lasso, `CircleShape`, …): the AR-sticker primitive. Built on the **platform camera APIs with no third-party dependency** — Camera2 on Android, AVFoundation on iOS — keeping the zero-dependency promise. This completes **Bet 4 — Interactivity primitives** on the roadmap. Purely additive (a new, isolated `com.solidkey.painpoints.camera` package).

### Added
- `com.solidkey.painpoints.camera.OGCameraPreview(modifier, shape, facing, mirror, onError)` — a live camera preview clipped to any shape.
- `OGCameraFacing { BACK, FRONT }`.

### Notes
- **Permission is the app's job** (a library can't own that UX): `OGCameraPreview` only *opens* the camera and fires `onError` if permission isn't granted / no device. Declare `android.permission.CAMERA` / iOS `NSCameraUsageDescription` and request at runtime before showing it (the demo shows the full flow).
- **Android**: a `TextureView` fed by a Camera2 repeating-preview session on its own `HandlerThread`, rotated upright (sensor + display) and center-crop-filled into the shape, front camera mirrored, closed with the composition. **iOS**: an `AVCaptureSession` + `AVCaptureVideoPreviewLayer` (`resizeAspectFill`) in a `UIKitView`. Both wrap the feed in `Modifier.clip(shape)` — the same GPU mask `OGImageView`/`OGAVPlayer` use.
- **Verification**: compiles on both platforms; the Android pipeline is verified on the emulator via logcat (camera opens + a 1280×960 preview stream configures into the surface) with the permission flow + shape/facing controls working. Live frames don't render in a *headless* emulator (the `ranchu` camera HAL doesn't feed a GPU surface under software rendering); they render on a real device. iOS is compile-verified (the simulator has no camera). See `docs/CAMERA.md`.

## [1.21.0] — 2026-10-03

> **Depth parallax.** Where `Modifier.ogDepth` placed content on the front-to-back axis (z-order, depth-of-field blur, dim), 1.21.0 adds the **motion** half: `Modifier.ogParallax(depth, viewpoint)` slides layers by different amounts as a *viewpoint* moves — a scroll position, a device tilt, a drag, whatever the app feeds in — so a flat stack reads as a scene with real depth. Motion is relative to a focal plane (consistent with `ogDepth`): the focal layer is pinned, nearer layers move with the viewpoint, farther ones against it. Rides one `graphicsLayer` translation (a GPU transform — no recomposition), composes with `ogDepth`, and advances **Bet 4 — Interactivity primitives** on the roadmap. Purely additive, zero new dependency.

### Added
- `com.solidkey.painpoints.depth.ogParallax(depth, viewpoint, focalDepth = 0f, config): Modifier` — depth-proportional translation from a normalized `viewpoint` Offset (`-1..1`).
- `OGParallaxConfig(maxShift, horizontal, vertical)` — tuning (shift magnitude + which axes react).
- `parallaxShift(depth, focalDepth, viewpoint, maxShiftPx): Float` — the pure, testable shift math.

### Notes
- **60fps, zero-dep.** One `graphicsLayer` translation per layer (no recomposition, no layout pass); chain `.ogDepth(...).ogParallax(...)` for blur + dim + motion together. `parallaxShift` unit-tested on **JVM and iOS** (5 tests: focal plane pinned, near/far move opposite ways, magnitude scales with depth distance + viewpoint, inputs clamped). Verified on-device: a layered sky scene where dragging the viewpoint pins the far stars and moves the near fox most. See `docs/DEPTH_LAYER.md`.

## [1.20.0] — 2026-10-03

> **Compositor export → frame sequence.** The on-device compositor could export a whole-timeline GIF (1.13.0) and MP4 (1.14.0); 1.20.0 adds the planned follow-up — handing you the **individual frames**, so you can write a PNG sequence, feed a custom encoder, run per-frame analysis, or build a filmstrip. Each frame uses the same pure-Compose `renderFrame` the GIF/MP4 exporters use, so frames are identical on Android and iOS. Completes **Bet 3 — On-device mini-compositor + export** on the roadmap. Purely additive, zero new dependency.

### Added
- `com.solidkey.painpoints.compositor.OGComposition.exportFrames(): List<ImageBitmap>` — the whole timeline as one bitmap per frame.
- `OGComposition.exportFramesArgb(): List<IntArray>` — the same as raw, row-major `0xAARRGGBB` pixels (most portable, for custom encoders / analysis).
- `OGComposition.forEachFrame(action: (index, timeMs, frame) -> Unit)` — streams one frame at a time (lowest memory; prefer for long compositions).
- `OGComposition.renderFrameAt(index): ImageBitmap` — render a frame by index (clamped).
- `OGComposition.frameTimesMs(): List<Long>` — the pure, render-free frame plan.

### Notes
- Frame rendering is allocation-heavy (one bitmap per frame) — run off the main thread. The frame plan (`frameTimesMs`) is pure and unit-tested on **JVM and iOS** (4 tests); the rendering reuses the already-proven `renderFrame` and is verified on-device in the demo's new **frame-sequence filmstrip** (40 frames). See `docs/COMPOSITOR.md`.

## [1.19.0] — 2026-10-03

> **Auto-cutout — subject → live lasso.** "Drop a photo, get the subject clipped out." KMPMedia could already clip media to a free-form `OGPolygonShape`; 1.19.0 adds the piece that **generates** that lasso from a segmentation mask. True to the library's no-SDK philosophy, it does **not** bundle an ML model: it ships a pluggable `OGSegmenter` seam (hand it a mask from ML Kit / Vision / a cloud model for cluttered scenes), two zero-dependency built-in segmenters for plain backgrounds, and — the genuinely reusable, cross-platform part — the **mask → lasso tracer** (largest-component flood fill → Moore-neighbor boundary trace → Douglas-Peucker simplify → normalised polygon). The polygon drops straight into the existing `clipShape` slot. This completes **Bet 2 — Living shapes** on the roadmap. Purely additive, zero new dependency.

### Added
- `com.solidkey.painpoints.cutout` package:
  - `autoCutoutPolygon(image, segmenter, threshold, simplifyTolerance, maxVertices): OGPolygonShape?` — one-call segment → trace.
  - `OGMaskContour.maskToPolygon(mask, …)` — the mask → lasso tracer.
  - `OGSegmenter` (fun interface) + `OGSegmentationMask` — the pluggable seam (plug in ML Kit / Vision / cloud).
  - `OGChromaKeySegmenter(background, tolerance)` and `OGLumaKeySegmenter(minLuma, maxLuma)` — zero-dependency segmenters for plain-background / brightness-keyed photos (read pixels via `ImageBitmap.toPixelMap()`, pure `commonMain`).

### Notes
- **Compute once, clip forever.** The tracer runs once off the main thread (reads every pixel); the resulting lasso is then the same GPU clip as any shape, so there's no per-frame cost. Tracer unit-tested on **JVM and iOS** (6 tests: empty → null, square → bounding box, picks the larger of two blobs, vertex cap). Verified on-device: a synthetic subject on white is chroma-keyed and traced into a ~17-point lasso that removes the background. For real cluttered photos, supply an ML mask via `OGSegmenter` — the library's value is the mask → live-lasso tracing. See `docs/AUTO_CUTOUT.md`; the demo's **Auto-cutout** screen shows it.

## [1.18.0] — 2026-10-03

> **Persistent disk cache + GIF frame-memory cap.** Two transparent parity additions (no new API, nothing to opt into). (1) Remote images and GIFs were cached only **in memory** (dies with the process), so every cold start re-downloaded them; 1.18 adds a **disk cache** under the OS cache directory — lookup is in-memory → disk → network, a network fetch is written through to disk, and the next launch reads from disk. Keyed by a stable 128-bit content hash, bounded to 128 MB with LRU eviction, best-effort (any IO failure is a cache miss, writes are atomic). (2) A large/long animated GIF could blow up memory, especially on iOS where **every** frame is decoded into RAM; 1.18 caps GIF decode — a per-frame longest-edge cap on both platforms, plus a total-frames budget (≤ 64 MB) on iOS. Finishes the **memory/disk cache + large-GIF** line of table-stakes parity. Zero new dependency, purely additive.

### Added
- Internal: a persistent disk cache (`cacheDir/og_image_cache` on Android, `Caches/og_image_cache` on iOS) for remote image/GIF bytes, keyed by `OGStableHash` (128-bit FNV-1a hex). No public API — `OGImageView` and the GIF loader use it automatically.
- Internal: `OGGifDecodeBudget.frameScale(width, height, frameCount, allFramesInMemory)` — the shared, tested decision for how far to downscale GIF frames.

### Changed
- Remote images/GIFs now survive app restarts via the disk cache instead of re-downloading. Lookup order is in-memory → disk → network.
- GIF decode is memory-capped: Android caps each frame's edge via `ImageDecoder.setTargetSize` (frames already decode on demand); iOS caps edge **and** a 64 MB total-frames budget (all frames live in RAM there), downscaling at decode time.

### Notes
- Pure maths (`OGStableHash`, `OGGifDecodeBudget`) unit-tested on **JVM and iOS** (9 tests). Verified on Android: three remote GIFs populate the disk cache, and with **airplane mode + a cold restart** all three still render (loaded from disk); all GIFs still animate, so the frame cap doesn't break decoding. See `docs/CACHING.md`.

## [1.17.0] — 2026-10-03

> **EXIF orientation — automatic upright photos.** Phone cameras store raw sensor pixels and record how the phone was held in EXIF tag `0x0112`; platform decoders ignore it, so a portrait photo decodes **sideways**. 1.17.0 reads the tag and rotates, so any image `OGImageView` loads — from a file, URL, or bytes — now shows **upright automatically**. All eight orientation values are covered (the four rotations and four mirrored variants). No new API and nothing to opt into — it's a pure correctness fix, and already-upright images are untouched. Finishes the "large-image downsampling + EXIF" line of **table-stakes parity** on the roadmap (downsampling already shipped). Zero new dependency, purely additive.

### Added
- `com.solidkey.painpoints.image.loading.OGExifOrientation.transformFor(orientation): OGExifTransform` — the shared, tested mapping from an EXIF orientation value (1–8) to the *mirror-then-rotate-clockwise* correction that restores upright, plus the eight `OGExifOrientation` constants.

### Fixed
- Photos with a non-default EXIF orientation now decode upright on both platforms. Android reads the tag with the SDK's built-in `android.media.ExifInterface` (no new dependency) and applies a `Matrix` after downsampling; iOS normalises orientation inside the existing redraw pass, so even images that skip downsampling no longer lose orientation through the PNG → Skia round-trip.

### Notes
- **Zero new dependency, zero API change.** The transpose/transverse (5/7) cases most libraries get wrong are pinned by a geometry test (four corners vs. the canonical per-orientation mapping) green on **JVM and iOS**; verified visually on Android with the standard eight-orientation test set, all rendering upright. A missing/corrupt EXIF header degrades to `NORMAL`, never a crash. Bundled drawable resources carry no EXIF (re-encoded by the build tools), so only decoded photos (file/URL/bytes) are affected. See `docs/EXIF.md`; the demo's **EXIF auto-rotate** screen shows the test set upright.

## [1.16.0] — 2026-10-02

> **Placeholder / loading / error slots + accessibility on `OGImageView`.** The table-stakes parity an image view is expected to have: a **placeholder** composable shown while loading (a spinner, a brand colour) in place of the old grey box, an **error** composable shown on failure (the visual partner to `onError`, which still fires) in place of the old solid-colour box, and a **`contentDescription`** read aloud by TalkBack / VoiceOver (null = decorative). Both slots are drawn **inside the same shape clip / soft mask** as the image, so a placeholder fills the shape too. RTL is inherent — `alignment` resolves against `LayoutDirection`. Everything defaults to the previous behavior, so existing calls compile and render exactly as before.

### Added
- `OGImageView(placeholder: (@Composable () -> Unit)? = null, error: (@Composable () -> Unit)? = null, contentDescription: String? = null, …)` — custom loading / error composables (clipped to the image's shape) and an accessibility description. All null by default (old behavior).

### Notes
- The load state is a pure `ogImagePhase(hasPainter, failed)` state machine (4 commonTest green JVM + iOS); the error slot and `onError` are driven by one signal, so they can't disagree. Dogfooded in the demo's **Edge Cases** screen (spinner placeholder + ⚠️ error slot). See `docs/PLACEHOLDERS.md`.

## [1.15.0] — 2026-10-01

> **Gesture + physics interactivity primitives.** KMPMedia could clip media to any shape; now that shape can be **grabbed, dragged, pinch-zoomed and twist-rotated**, with a momentum fling and a spring settle — the interactivity half of **Bet 4** on the roadmap, productized out of the demo. One modifier, `Modifier.ogInteractive(state, hitArea)`, does both halves: it **applies** the pan / zoom / rotation through a single `graphicsLayer` (a GPU-layer transform, so motion never triggers recomposition and holds 60fps) and **drives** that transform from a custom `awaitEachGesture` loop — one- or two-finger drag pans, pinch zooms (clamped), twist rotates, and on release the pan carries on with an exponential-decay fling then springs back inside its bounds. Pass an `OGHitArea` to make the gesture **shape-aware**: a drag only starts if the finger lands inside the clip's silhouette, so the transparent corners of a triangle / circle / lasso no longer grab it (and touches there fall through to whatever is behind). Everything size-independent (pan limits are a *fraction* of the content size) and purely additive — a new `com.solidkey.painpoints.gesture` package, nothing existing changed. Zero new dependency; identical on Android & iOS.

### Added
- `com.solidkey.painpoints.gesture.ogInteractive(state: OGInteractionState, hitArea: OGHitArea? = null): Modifier` — make any composable grab-drag / pinch-zoom / twist-rotate interactive, with momentum fling + spring settle, on one `graphicsLayer`. A convenience overload `ogInteractive(config: OGInteractionConfig = OGInteractionConfig(), hitArea: OGHitArea? = null)` remembers its own state.
- `OGInteractionState` + `rememberOGInteractionState(config, initialOffset, initialScale, initialRotation)` — the live `offset` / `scale` / `rotation` transform, each an `Animatable` you can read (for a HUD, or to drive other effects) and `reset()` back to identity.
- `OGInteractionConfig(enablePan, enableZoom, enableRotate, minScale, maxScale, fling, flingFriction, maxPanFractionX, maxPanFractionY, settleDampingRatio, settleStiffness)` with presets `DragOnly` / `PanZoom` / `All`, plus `OGPanBounds`. Pan limits are a fraction of content size, so the same config works at any resolution.
- `OGHitArea` — a normalized `0..1` hit region (`RECT`, `CIRCLE`, `TRIANGLE_UP`, `TRIANGLE_DOWN`, `DIAMOND`, `polygon(points)` / `polygon(OGPolygonShape)`, and `of(OGShapeType)`) that ray-casts a touch against the clip silhouette so transparent corners are ignored.

### Notes
- **60fps, zero-dep, additive** — the transform rides one `graphicsLayer` (the same primitive the depth / animation code uses); the gesture loop is event-driven (nothing per frame); the hit-test is one pure ray-cast on the down event only; fling / settle are plain Compose `Animatable` animations. The pan / zoom / rotation accumulate **synchronously** inside the gesture loop and snap to **absolute** values, so concurrent snap coroutines under a fast fling can't lose deltas (a plain `snapTo(value + delta)` would). The hit-test and clamp maths are pure and **unit-tested on JVM and iOS** (16 tests); live-verified on Android (drag in all directions, pan bounds + spring settle, shape-aware grab/ignore). See `docs/INTERACTIVE.md`; the demo's **Interactive shapes** screen clips a photo to a shape and lets you drag / pinch / rotate / fling it with shape-aware touch.

## [1.14.0] — 2026-10-01

> **Compositor export → H.264 MP4.** The on-device compositor could already export a shareable animated GIF (1.13.0); now the same `OGComposition` renders to a **real H.264 MP4** with `OGComposition.exportMp4()`. Every frame is rendered offscreen at the composition's `fps`, flattened onto an opaque background (MP4/H.264 has no alpha), and handed to the **OS video encoder** — Android `MediaCodec` + `MediaMuxer`, iOS `AVAssetWriter` — so there is **no third-party dependency**: it uses the encoder that already ships on the device. The byte stream isn't identical across platforms (each OS has its own encoder), but the *input* is: compositing and the RGB→YUV / RGB→BGRA colour maths live in shared, tested `commonMain`, so both encoders compress the same rendered frames. Like `exportGif()`, it returns the encoded `ByteArray` and leaves saving/sharing to the app. H.264 needs **even** dimensions, so an odd canvas is cropped by its last row/column; pick even sizes to keep that edge. This completes **Bet 3 — On-device mini-compositor + export** on the roadmap beyond GIF ("author on device, get a shareable file"). Purely additive — one new extension, nothing existing changed.

### Added
- `com.solidkey.painpoints.compositor.OGComposition.exportMp4(bitRate = defaultMp4BitRate(width, height, fps), background = Color.Black): ByteArray` — render the whole timeline and encode a shareable H.264 MP4 with the platform video encoder. `background` is the opaque colour transparent pixels resolve to (its alpha is ignored).
- `com.solidkey.painpoints.compositor.defaultMp4BitRate(width, height, fps): Int` — a resolution- and fps-scaled default average bit rate, clamped to a 0.75–16 Mbps band.

### Notes
- **Uses the OS encoder, still zero third-party deps** — Android drives `MediaCodec` in flexible-YUV420 buffer mode (exact per-frame presentation timestamps, plane strides handled via the codec's input `Image`) muxed by `MediaMuxer`; iOS drives `AVAssetWriter` through an `AVAssetWriterInputPixelBufferAdaptor` fed 32-BGRA `CVPixelBuffer`s. Each writes to a temp file that the call reads back and deletes, so the library still returns bytes. **No alpha** — H.264 is opaque, so transparent pixels are composited onto `background` (default black). **Even dimensions required** — an odd width/height is cropped down by one pixel. `exportMp4()` blocks on the encoder; call it off the main thread (the demo runs it on `Dispatchers.Default`). Verified on Android (real `MediaCodec` → a valid 288×288 @ 20fps, 40-frame H.264 MP4, played back through `OGAVPlayer`); shared colour maths covered by unit tests on JVM and iOS. See `docs/COMPOSITOR.md`; the demo's **Compositor + export** screen now exports an MP4 and plays it back through the platform video player. Frame-sequence export remains the planned follow-up (a single frame is already available via `renderFrame`).

## [1.13.0] — 2026-09-30

> **On-device compositor + GIF export — the flagship "2.0."** KMPMedia could put one piece of media in one shape; now it can compose **several** layers on **one timeline**, animate them with **keyframes**, preview the result live at 60fps, and **export it to a shareable animated GIF** — all authored on device. `OGComposition` is a fixed-size canvas + a `durationMs`/`fps` timeline + a back-to-front stack of `OGCompositionLayer`s; each layer is a still image or a solid fill placed in a box whose **x / y / scale / rotation / opacity** are each an animatable `OGKeyframedFloat` track (LINEAR / EASE_IN / EASE_OUT / EASE_IN_OUT), optionally clipped to **any KMPMedia shape** (built-in, lasso, multi-region, `CircleShape`, …), and visible over `[startMs, endMs]`. `OGCompositionView` plays it on the Compose frame clock (holds 60fps, no intermediate bitmap) or acts as a scrubber via `positionMs`. `OGComposition.exportGif()` renders every frame offscreen and encodes one looping GIF with the built-in **pure-Kotlin `OGGifEncoder`** (median-cut palette + LZW) — **no dependency, no platform encoder, identical bytes on Android and iOS** — returning the `ByteArray` for the app to save or share. The whole feature is pure `commonMain` and purely additive: a new `com.solidkey.painpoints.compositor` package, nothing existing changed. This is **Bet 3 — On-device mini-compositor + export** on the roadmap ("author on device, get a shareable file — no KMP library does compose-and-export").

### Added
- `com.solidkey.painpoints.compositor.OGComposition(width, height, durationMs, layers, fps = 24, background = Transparent)` — the composition model, with `frameCount`, `frameTimeMs(i)`, `frameDelayCs` and `resolveAt(timeMs)`.
- `OGCompositionLayer(id, content, width, height, x, y, scale, rotationDeg, opacity, clip = null, contentScale = Crop, startMs = 0, endMs = null)` — one keyframe-animated layer; `endMs = null` runs to the composition end. `OGLayerContent.Image(bitmap)` / `OGLayerContent.Solid(color)`.
- `OGKeyframedFloat(default, keyframes)` + `OGKeyframe(timeMs, value, easing)` + `OGEasing` — an animatable float track, piecewise-eased, clamped-flat outside its stops. Factories `OGKeyframedFloat.const(v)` and `.of(time to value, …)`. Pure math (`ogEase`), evaluated once per frame.
- `OGCompositionView(composition, modifier, isPlaying = true, loop = true, positionMs = null, contentScale = Fit, onProgress = null)` — live 60fps preview / scrubber, drawn straight to the screen.
- `OGComposition.exportGif(loopCount = 0, alphaThreshold = 128): ByteArray` — render + encode a shareable animated GIF. `OGComposition.renderFrame(timeMs): ImageBitmap` grabs any single frame; `ImageBitmap.toArgbPixels(): IntArray` reads it to row-major `0xAARRGGBB`.
- `OGGifEncoder.encode(width, height, frames, loopCount = 0, alphaThreshold = 128): ByteArray` + `OGGifFrame(argb, delayCs)` — a standalone, dependency-free GIF89a encoder (shared median-cut palette, cached nearest-colour mapping, LZW with dictionary clear, single transparent index, disposal method 2), usable on its own for any frame list.

### Notes
- **v1 layers are still content** — a decoded `ImageBitmap` (including a frame grabbed from a video) or a colour fill, animated by the layer's transform; playing a *running* GIF/video *inside* a composition is out of scope for the first cut. **The library returns bytes, not a file** — saving/sharing is app- and platform-specific, so `exportGif()` stays platform-free. **GIF transparency is one colour** (no partial alpha): pixels below `alphaThreshold` become transparent (disposal method 2, so holes never accumulate); pass `alphaThreshold > 255` to force an opaque GIF. The shared ≤256-colour palette bands smooth gradients as any GIF does. Preview never allocates a bitmap; export is one-shot. See `docs/COMPOSITOR.md`; the demo's **Compositor + export** screen previews a keyframed multi-layer scene and exports a real GIF that is then played back through the platform decoder. MP4 / frame-sequence export are the planned follow-ups.

## [1.12.0] — 2026-09-30

> **Soft & gradient masks, multi-region clips.** A clip mask no longer has to be one shape with a hard edge. Two additions round out the shape system: (1) **soft masks** — `Modifier.ogSoftClip(shape, feather)` fades a photo/GIF out over a feathered band at the shape's edge (a vignette), and `Modifier.ogGradientMask(brush)` multiplies its alpha by any gradient (edge fade, spotlight); both are surfaced on `OGImageView` as `softEdge` / `maskBrush`. (2) **multi-region clips** — `OGMultiRegionShape` combines several placed sub-shapes with a path op (union / intersect / difference / xor), so one clip can show two portholes, or a diamond with a circular bite. `OGMultiRegionShape` is an ordinary Compose `Shape`, so it drops into the exact `clipShape` slot a single shape already uses — **no media-surface API changed** — and works for a photo, an animated GIF *and* a running video. Built for the 60fps bar: multi-region combines its outlines with `Path.op` **once per size** (never per frame), and soft masks are a single offscreen `BlendMode.DstIn` pass — **no blur, no `RenderEffect`, no Android API-level floor**. Purely additive: two new packages / two new optional `OGImageView` params, nothing existing changed. This is the "soft & gradient masks, multi-region clips" item of **Bet 2 — Living shapes** on the roadmap.

### Added
- `com.solidkey.painpoints.mask.ogSoftClip(shape: Shape, feather: Dp)` — a `Modifier` that clips to `shape` with a **feathered edge**: opaque through the interior, fading to transparent over the last `feather` near the boundary (`feather = 0.dp` = hard clip). The falloff is radial about the shape's bounds.
- `com.solidkey.painpoints.mask.ogGradientMask(brush: Brush)` — a `Modifier` that multiplies content alpha by an arbitrary `Brush` gradient (run it to `Color.Transparent` for a fade / spotlight / vignette).
- `OGImageView(softEdge: Dp = 0.dp, maskBrush: Brush? = null)` — soft-edge feather and/or a gradient mask on a photo or GIF, combined with the shape clip in one offscreen pass.
- `OGMultiRegionShape(regions: List<OGClipRegion>, op: OGClipOp = UNION)` — a clip `Shape` made of several placed regions, combined with a path op. Factories `OGMultiRegionShape.union(vararg shapes)` and `.of(vararg regions, op)`.
- `OGClipRegion(shape, left, top, right, bottom)` — one sub-shape placed in a normalized `0..1` sub-rectangle of the box (defaults to full box). `OGClipOp` = `UNION` / `INTERSECT` / `DIFFERENCE` / `XOR`. Value `equals`/`hashCode` on `OGMultiRegionShape` for cache / Compose-skip hits.

### Notes
- **Soft masks apply to Compose-drawn content** — photos and GIFs in `OGImageView`, or any composable — not to `OGAVPlayer` video, which renders through a native surface (Android `TextureView` / iOS `AVPlayerLayer`) outside the Compose compositing layer, so a DstIn mask over it is unreliable (the same reason blur over a video surface doesn't repaint). Video is clipped by a hard shape or an `OGMultiRegionShape`, both of which are GPU clips it honors. See `docs/SOFT_MASKS.md`; the demo's **Soft & multi-region masks** screen drives a feathered vignette, a gradient fade, and two-porthole / bite multi-region clips.

## [1.11.0] — 2026-09-30

> **AI hooks — "describe → shape / patch."** KMPMedia's vector primitives are just data — a free-form polygon [lasso](docs/POLYGON_SHAPE.md) and a runtime [SVG node patch](docs/RUNTIME_SVG.md) — so a language model can produce them. `OGAiVector` makes that first-class: a **stable, provider-agnostic JSON schema** for those primitives with parse/serialize both directions, plus prompt builders that hand a model the exact contract to fill in. Ask for *"a five-pointed star"* or *"point the gauge needle to 80% and make it red"* and the reply drops straight into a `clipShape` or an `overrides` map. The library makes **no network calls and bundles no AI SDK** — it defines the contract and does the JSON; you own the model and the call — so it stays zero-dependency and works with any model. Purely additive: a new `com.solidkey.painpoints.ai` package, nothing existing changed. This is the first shipped piece of **Bet 1 — Runtime & AI-editable vector**'s "AI hooks" item.

### Added
- `com.solidkey.painpoints.ai.OGAiVector` — the entry point. `polygonPrompt(instruction)` / `svgPatchPrompt(instruction, nodeIds)` build a ready-to-send prompt stating the JSON contract; `decodePolygon` / `decodeSvgPatch` (and `…OrNull` variants) turn a model's reply into a live `OGPolygonShape` / `Map<String, OGSvgNodeOverride>`; `encodePolygon` / `encodeSvgPatch` serialize the other way. Decoding tolerates the markdown code fences and surrounding prose models routinely add (`extractJson`).
- `OGPolygonSpec`, `OGNodeOverrideSpec`, `OGSvgPatchSpec`, `OGPointSpec` — `@Serializable` DTOs mirroring the Compose-facing primitives but with model-friendly plain values (colors as SVG strings, coordinates as floats). Each has `toShape()` / `toOverride()` / `toOverrides()` and a `from(...)` companion for the reverse.
- `kotlinx-serialization-json` is now a declared dependency (the same serialization family already in use) exposing the `Json` codec via `OGAiVector.json`.

### Notes
- Colors are parsed with the **same** parser the SVG renderer uses, so a model may emit `#RGB` / `#RRGGBB` / `#AARRGGBB` / `rgb(...)` / a name like `red`. All conversion runs at generate/patch time, never per frame, so it never touches the 60fps hot path. See `docs/AI_HOOKS.md`; the demo's **AI vector** screen drives a lasso clip and a live SVG patch from model / pasted JSON.

## [1.10.0] — 2026-09-27

> **Shape-morph clips.** The clip mask itself can now animate. `OGMorphShape(from, to, progress)` is a Compose `Shape` whose outline tweens from one shape to another as you drive `progress` `0f`→`1f`, so a **running video or animated GIF** can shift circle → diamond → triangle → [lasso](docs/POLYGON_SHAPE.md) *while it keeps playing*. It drops into the exact slot a static shape already uses — `OGImageView(clipShape = …)`, `OGPlayerConfig(clipShape = …)`, or any `Modifier.clip(…)` — so **no media-surface API changed**. Built for the 60fps bar: each endpoint outline is resampled to N perimeter points **once** (cached by shape + size) and only the point lists are lerped per frame — the same sample-once / lerp-per-frame budget as the 1.9.0 SVG path morph. Clipping *moving* media to a *morphing* outline, identical on Android and iOS, exists nowhere else in KMP. This is the first item of **Bet 2 — Living shapes** on the roadmap.

### Added
- `OGMorphShape(from: Shape, to: Shape, progress: Float, sampleCount: Int = OG_MORPH_SAMPLES)` — a clip `Shape` that morphs between any two shapes. `progress <= 0` / `>= 1` pass the raw endpoint outline straight through (zero resample cost).
- `ogMorphSequence(stops: List<Shape>, progress: Float, …)` — one `0f..1f` progress that walks a whole chain of stops (e.g. `circle → diamond → lasso`), returning the active adjacent-pair morph.
- `OG_MORPH_SAMPLES` — the default perimeter-sample count (96).
- Value `equals`/`hashCode` on `TriangleShape` / `DiamondShape` / `OGPolygonShape`, so a re-created endpoint is a resample-cache (and Compose-skip) hit.

### Notes
- Endpoints can be any `Shape` (built-ins, `RoundedCornerShape`, an `OGPolygonShape` lasso). Different vertex counts still tween — both are resampled to `sampleCount` points. The target samples are cyclically re-aligned (and reversed if it fits better) to the source once per resample, so outlines that start at different corners or wind opposite ways morph without swirling. A degenerate endpoint (empty outline) snaps to the start shape. See `docs/SHAPE_MORPH_CLIPS.md`; the demo's **Morph the clip itself** screen drives a video + GIF + gradient tile through one morphing mask.

## [1.9.0] — 2026-09-24

> **Path morphing.** A `<path>` can now tween smoothly between two shapes at runtime. Set `OGSvgNodeOverride.pathDataTo` to a target `d` and drive `morphProgress` `0f`→`1f` from any Compose animation, and the node interpolates from its current geometry (the original, or `pathData` if also set) to the target. Built for the "must run in a game at 60fps" bar: both endpoint `d` strings are parsed **once** (cached), so each frame only interpolates floats — no per-frame re-parse, no string work, no allocation churn. Purely additive: two new optional fields defaulting to no-morph, so every existing call is unchanged. Same code on Android and iOS.

### Added
- `OGSvgNodeOverride.pathDataTo: String?` — the morph *target* path `d`. When set on a node holding `<path>` geometry, the node tweens toward this shape.
- `OGSvgNodeOverride.morphProgress: Float` — the tween position in `0f..1f` (`0f` = start, `1f` = target). Ignored unless `pathDataTo` is set; clamped to range. Drive it from `animateFloatAsState` / `rememberInfiniteTransition` for a live morph.

### Notes
- Morphing is a coordinate tween, so the two paths must share the same command **structure** (identical count and command types, index for index). A structurally-mismatched pair snaps at the halfway point rather than crashing or drawing a garbled shape — the same constraint every SVG morph tool imposes.
- Internally `OGSVGView` keeps a per-SVG parse cache so the two endpoint `d` strings survive the per-frame recompositions a morph triggers; the cost profile matches the already-shipped animated rotation override. The parsed source tree is never mutated. See `docs/RUNTIME_SVG.md`; the demo's **Runtime-editable SVG** screen adds a live star⇄ring morph driven by an infinite transition.

## [1.8.0] — 2026-09-23

> **Runtime path geometry.** Runtime-editable SVG can now change a node's **shape**, not just its paint and transform: an `OGSvgNodeOverride` may carry a replacement path `d`, and the addressed `<path>` re-parses to the new geometry live — no new node, no re-parse of the whole SVG. This is the building block for path morphing (the next roadmap step). Purely additive: a new optional `pathData` field defaulting to `null`, so every existing call is unchanged. Same code on Android and iOS.

### Added
- `OGSvgNodeOverride.pathData: String?` — a replacement path `d`. When set on a node that holds `<path>` geometry, the node redraws with this geometry instead of its original; `null` (default) keeps the original. Ignored on non-path nodes.

### Notes
- The new `d` is re-parsed against the SVG's viewBox (same user-space as the source), so the viewport transform, any paint override and any transform override on the node still apply on top. Reuses the existing `parsePathCommands`; the resolve rebuilds a fresh shapes list and never mutates the parsed source tree, so switching `pathData` (or clearing it) always re-resolves from the original `d`.
- Because the geometry is fully runtime-supplied, callers can compute a `d` per frame (e.g. interpolate between two same-structure paths) as a stop-gap until the first-class path-morphing tween lands. See `docs/RUNTIME_SVG.md`; the demo's **Runtime-editable SVG** screen adds a live ▶/❚❚/■ icon whose one `<path>` swaps geometry from the override map.

## [1.7.0] — 2026-09-23

> **Runtime-editable SVG.** KMPMedia parses an SVG into a live node tree — now you can address any node by its `id` and change its attributes at runtime, bound to Compose state, turning a static `.svg` into a **live template**: gauges, charts, progress rings, status icons. The source is parsed **once**; only the overrides change and it redraws live. Purely additive — a new optional `overrides` param on `OGSVGView` defaulting to empty, so every existing call is unchanged. Same code on Android and iOS.

### Added
- `OGSvgNodeOverride` in `com.solidkey.painpoints.image.svg` — a per-node override (every field nullable, `null` = keep the original): `fill`, `stroke`, `strokeWidth`, `translateX` / `translateY`, `rotation` (with `rotationCx` / `rotationCy` pivot), `scaleX` / `scaleY`.
- `OGSVGView(overrides: Map<String, OGSvgNodeOverride> = emptyMap())` — map node `id` → override; change the map from Compose state and only the matched nodes re-resolve, **without re-parsing** the source.

### Notes
- Paint (`fill` / `stroke` / `strokeWidth`) folds into the node's style (reusing `OGSVGStyle.combine`); transforms (`translate` / `rotation` / `scale`) are applied uniformly at draw time, so they work on **any** shape type (path / circle / rect / line / polygon / ellipse) regardless of the renderer's per-shape transform handling.
- Reactive and cheap — resolving overrides walks the already-parsed tree and rebuilds the draw list; no re-parse or re-fetch. Backward-compatible (`overrides` defaults to empty). See `docs/RUNTIME_SVG.md`; the demo's **Runtime-editable SVG** screen is a live gauge driven by a slider.
- Roadmap follow-ups: overriding a node's path `d`, and animating between two paths (path morphing).

## [1.6.0] — 2026-09-23

> Makes **animated GIFs actually animate** on both Android and iOS. Until now the image path decoded only a GIF's *first frame* (a still picture); `OGImageView` now plays the frames — looping, with the same one-liner API as any other image, and the same shape clip that crops a still photo works on the moving frames too. Purely additive and dependency-free.

### Added
- `rememberOGAnimatedPainter(source, loop = true, speed = 1f, onError = null)` in `com.solidkey.painpoints.image.gif` (expect/actual `@Composable`) — returns a playing `Painter` that advances a multi-frame image's frames on the Compose clock (`null` while the first frame is still decoding). `loop` repeats forever (default); `speed > 1` plays faster.
- `OGImageView` now auto-detects a `.gif` source (by extension) and animates it — **no API change** to existing calls; a `.gif` URL, file path or iOS resource simply plays instead of showing one frame.

### Notes
- Native platform decoders, **no new dependencies**: Android uses `AnimatedImageDrawable` (API 28+, with a clean static-first-frame fallback on API 24–27, where `speed` is ignored); iOS decodes every frame with Skia's `Codec` and cycles them, driven by a small, pure, unit-tested frame clock (`OGGifClock`). This matches the library's existing `BitmapFactory` / `UIImage` / Skia style.
- **Not GIF-specific**: animated **WebP** and any other multi-frame format the platform decoder understands ride the same path.
- Backward-compatible: still images are unaffected; a GIF just animates where it used to render its first frame. See `docs/GIF.md`.

## [1.5.0] — 2026-09-19

> Adds **audio sprites** — trigger *slices* of a single audio file on demand. Pack many short sounds (a "collect" chime, a "hit" thud, a "powerup" sweep) into one asset and fire any of them by id on an event, with a small voice pool so they can overlap instead of cutting each other off. Purely additive: a brand-new primitive alongside the existing `OGAudioPlayer`, which is unchanged.

### Added
- `OGAudioClip(id, startMs, endMs = END)` in `com.solidkey.painpoints.audio.playing` — a named, time-bounded window inside one audio file (the audio equivalent of a texture atlas). `endMs = OGAudioClip.END` (the default) plays from `startMs` to the end of the file; otherwise `endMs` must be `> startMs`. Exposes `playsToEnd` / `durationMs`; validates its inputs.
- `OGAudioSprite` (expect/actual) — loads one `OGSource` plus a list of `OGAudioClip`s, then `play("hit")` fires a clip on the next free voice. Also `stop(clipId)`, `stopAll()`, `setVolume(0f..1f)`, `release()`, and `clipIds`. Created with `OGAudioSprite.create()` (Composable factory).
- `OGAudioSpriteConfig(voices = 4, volume = 1f)` — sizes the round-robin voice pool (how many clips may sound at once) and sets master volume.

### Notes
- Android plays each window via **media3/ExoPlayer** `MediaItem.ClippingConfiguration` (the same media3 stack the video player already uses); iOS via `AVPlayer` seek + `AVPlayerItem.forwardPlaybackEndTime`, one player per voice. Overlap is handled by a shared, unit-tested round-robin allocator (`OGVoiceRotor`) — the (voices+1)-th simultaneous trigger reuses the oldest voice.
- Short SFX deliberately do **not** grab Android audio focus (a per-trigger request/abandon would add latency and duck the user's music).
- Backward-compatible: `OGAudioPlayer` (whole-file playback) is untouched; `OGAudioSprite` is a separate, opt-in primitive. See `docs/AUDIO_SPRITE.md`. The demo's **UFO Dodge** game uses it for collect/hit SFX.

## [1.4.0] — 2026-09-18

> Brings the **free-form clip shape to video**: `OGAVPlayer` now clips to any `Shape` (e.g. an `OGPolygonShape` lasso), reaching full parity with `OGImageView`. Purely additive — `OGPlayerConfig` gains one optional field defaulting to `null`, so every existing player call compiles unchanged.

### Added
- `OGPlayerConfig(clipShape: Shape? = null)` — when non-null, the video is masked to that arbitrary outline (e.g. an `OGPolygonShape`), taking precedence over `displayShape`/`cornerRadius`. Backed by a new `OGPlayerConfig.effectiveShape` (= `clipShape ?: shape`) that both the Android (ExoPlayer) and iOS (AVPlayer) players clip to — the same GPU `Modifier.clip` mask, so there's no new runtime cost.

### Notes
- Backward-compatible: `clipShape` defaults to `null`, so `displayShape`/`cornerRadius` behave exactly as before. This promotes "clip a video to a hand-/AI-drawn region" from a manual `Modifier.clip` wrap to a first-class config option, matching `OGImageView(clipShape = …)`.

## [1.3.0] — 2026-09-16

> Adds a **free-form polygon lasso** clip shape — clip an image (or any composable) to an arbitrary outline of line segments, not just the built-in circle/triangle/…. Purely additive: `OGImageView` gains one optional trailing param, every existing call compiles unchanged.

### Added
- `OGPolygonShape(points: List<OGPoint>)` (+ `OGPolygonShape.of(vararg pairs)`) in `com.solidkey.painpoints.shape` — a Compose `Shape` built from an ordered list of vertices in **normalized `0..1`** space joined by straight line segments (auto-closed). It's the **AI-friendly** clip primitive: the outline is just data, so a segmentation model or an on-image finger-draw can produce it with no external editor. `<3` points → empty outline (never throws); out-of-range coords are clamped into the box.
- `OGPoint(x, y)` — a normalized vertex (top-left origin).
- `scalePolygonPoints(points, width, height)` — the pure, unit-tested helper the shape wraps (maps + clamps points to a box).
- `OGImageView(..., clipShape: Shape? = null)` — when non-null, clips to that arbitrary outline (e.g. an `OGPolygonShape`), taking precedence over `displayShape`/`cornerRadius`. Same GPU `Modifier.clip` mask = no runtime cost for a still image.

### Notes
- Backward-compatible: `clipShape` is an optional trailing param defaulting to `null`; `displayShape`/`cornerRadius` behave exactly as before. Because `OGPolygonShape` is an ordinary `Shape`, it also works with `Modifier.clip(...)` on any composable (including a video surface). See `docs/POLYGON_SHAPE.md`.
- The demo's **"Add Your Head to a Body"** screen uses it (the "Head lasso" chip) to cut out just the head from a photo.

## [1.2.0] — 2026-09-15

> Adds **interactive video** — a live, reactive playback timeline plus timed cue points, all in plain Compose. Purely additive: every existing `OGAVPlayer` call compiles unchanged (the two new params are optional and trailing).

### Added
- `OGPlaybackStatus(isPlaying, positionMs, durationMs, bufferedMs)` + `.progress` (`0f..1f`) — a live, reactive snapshot of the playback timeline, pushed continuously (~5 Hz) on **both** Android (ExoPlayer) and iOS (AVPlayer). Everything a scrubber, progress bar or time display needs, without touching the platform players.
- `OGAVPlayerController.status: State<OGPlaybackStatus>` — read the live status from any `@Composable` and it recomposes as the video plays. Plus `controller.seekTo(positionMs)` and `controller.seekBy(deltaMs)` (both clamped to `[0, durationMs]`) for scrub bars and skip/seek buttons.
- `OGAVPlayer(..., onProgress = { status -> … })` — an optional callback that receives the same `OGPlaybackStatus` stream, for callers not using a controller.
- `OGCue` + `OGCueEngine` — timed triggers fired off the playback position via `OGAVPlayer(..., cues = …)`. **Point cues** fire once as playback crosses a time (including a seek that jumps over it); **range cues** fire `onEnter`/`onExit` as playback enters/leaves `[atMs, untilMs)`. Chapter markers, captions, shoppable tags, "skip intro", analytics beacons — all plain callbacks, no manual position math.

### Notes
- Backward-compatible (new package symbols only): `onProgress` and `cues` are optional, defaulted, trailing params — no existing call site changes.
- The ~5 Hz sampling loop runs **only** while a controller is attached or `onProgress`/`cues` are supplied — negligible battery cost otherwise.
- `bufferedMs` is reported on Android; on iOS it is currently `0` (position/duration/isPlaying — everything a scrubber needs — are populated on both platforms). See `docs/INTERACTIVE_VIDEO.md`.

## [1.1.0] — 2026-09-14

> Adds **depth / layer management** — a small, purely additive `depth` package. No existing API changes; a drop-in for any composable.

### Added
- `Modifier.ogDepth(depth, focalDepth, config)` — place any composable on a `0f..1f` front-to-back axis relative to a focal plane. Derives three effects from that one value: **z-order** (`zIndex`, fly over/under), **depth-of-field** (`blur` + dim that grow with focal distance), and optional **parallax scale**.
- `OGDepthObject { }` (wrapper) and `OGDepthField { }` (+ `LocalOGFocalDepth`) — declare a field of layered content that shares one focal plane; children only state their own depth.
- `OGDepthConfig` (tuning: `maxBlur`, `minAlpha`, `dimFalloff`, `blurContent`, `depthScale`) with an `OGDepthConfig.Video` preset (dim + z-order, **no blur** — safe over `TextureView`/`AVPlayerLayer`) and `OGDepthScale` for parallax endpoints.

### Notes
- Backward-compatible (new package, new symbols only). Composes with `OGImageView`, `OGAVPlayer`, `OGAnimatedImage` and `OGAnimatedContainer` (validated in the demo). An in-focus object with the default config adds **only** `zIndex` — no extra compositing layer. See `docs/DEPTH_LAYER.md` for the perf + compatibility analysis.
- On Android < 31 `Modifier.blur` is a no-op (no crash) → depth-of-field degrades to z-order + dim; iOS blurs on every version.

## [1.0.3] — 2026-09-13

> First public release — live on Maven Central as `se.solidkey:kmpmedia-lib:1.0.3` (Android AAR + iOS `iosArm64`/`iosSimulatorArm64` klibs + KMP metadata).

### Added
- `OGAnimatedImage` — wrap any static image, or a plain SVG with no `<animate>` tags, and animate it at runtime (`SCALE` / `ROTATE` / `FADE` / `TRANSLATE`) without changing the source.
- Shape-crop for images (`OGImageView` gains `displayShape`, `cornerRadius`, `contentScale`, `alignment`) and for video (`OGPlayerConfig.displayShape`) — clip content to circle / triangle / diamond / … with a GPU clip.
- `onError` wired end-to-end through image, SVG, audio and Android video loaders.
- iOS video now honors `displayShape` and `displayMovable`.

### Fixed
- SVG path math: smooth-curve (`S`/`T`) reflected control points, arc start point, zero-radius arc crash, empty-polygon crash, and the offset rect stroke.
- SVG inline-style parsing no longer drops values containing `:` (e.g. `url(...)`).
- Animation player now renders each element's real fill/stroke instead of hardcoded values.

### Changed
- Publishing wired for Maven Central (vanniktech) and GitHub Packages; artifact signing is applied only when a signing key is present.
- Removed debug logging noise from the library's happy path.
