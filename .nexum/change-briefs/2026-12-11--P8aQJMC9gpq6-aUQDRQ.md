# Change Brief: is there a value to have dynamic sound generator feature in

Date: 2026-12-11T18:46:39.229Z  |  Workspace: kmpmedia  |  Task: -P8aQJMC9gpq6-aUQDRQ

## Why

is there a value to have dynamic sound generator feature in kmpmedia? or is it also possible?

## Outcome

Both — yes it's possible, and there's real value here. Here's the full picture:

**What already exists as a seam:**
`OGSyntheticAudioSource` is already in the audio-reactive package — it's a deterministic fake source for testing. That seam is exactly where a real synth engine would plug in.

**Is it possible (KMP)?**
Yes. Platform-specific output:
- Android: `AudioTrack` — write raw PCM float samples to hardware
- iOS: `AVAudioEngine` + `AVAudioSourceNode` callback — same pattern
- wasmJs: Web Audio API `AudioWorkletNode` or `ScriptProcessorNode`

You'd author the DSP in commonMain (oscillator

## Code changes

_git changes tracked via the task diff viewer (⟨⟩ button in history)_
