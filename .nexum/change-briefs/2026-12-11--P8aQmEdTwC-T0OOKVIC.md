# Change Brief: ok go do that man!!

Date: 2026-12-11T19:03:35.734Z  |  Workspace: kmpmedia  |  Task: -P8aQmEdTwC-T0OOKVIC

## Why

ok go do that man!!

## Outcome

Done. PR #22 open → https://github.com/SolidKeyAB/kmpmedia/pull/22

**What shipped:**
- `com.solidkey.painpoints.audio.synth` — new package with 5 types:
  - `OGSynthSpec` — SINE/SQUARE/SAW/NOISE, frequency, amplitude, full ADSR, duration; @Serializable + model-authorable
  - `OGSynth` — pure-Kotlin DSP, implements `OGAudioSource` (plug straight into the reactive pipeline — no mic, no hardware)
  - `OGSynths` — codec + 6 presets: **thud, blip, whoosh, ding, impact, hum** + synthPrompt()
  - `OGSynthPlayer` expect/actual — Android `AudioTrack` float PCM, iOS `AVAudioPlayer` from in-memory WAV,

## Code changes

_git changes tracked via the task diff viewer (⟨⟩ button in history)_
