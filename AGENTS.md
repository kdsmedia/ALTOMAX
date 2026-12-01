# AGENTS.md — ALTOMAX

## Build & test

```bash
export ANDROID_HOME=/path/to/android-sdk
export JAVA_HOME=/path/to/jdk-21
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest
```

- Release signing reads `keystore.properties` + `keystore/ALTOMEDIA.jks`.
  Both are gitignored on purpose (public repo). Use `keystore.properties.example`.
- Unit tests include Robolectric native-graphics screenshots in `app/build/screens`.
- `DemoRenderTest` writes `app/build/dsp-demo.wav` (10 presets) at output 100%.
- Effects screen has a scrollable type-chip row plus **PEDAL LAIN** library for
  every EffectType, so no pedal is hidden when a slot is single-type.
- Low-latency path: block AUTO=64 / LOW=48 / SAFE=192 frames; AudioTrack buffer
  is set to 4 blocks, AudioRecord uses the device minimum, and the oversampler
  is 33-tap. Keep the DSP per block under the buffer time or raise buffer mode.

## Architecture

- `audio/AudioEngine.kt`: AudioRecord (mono, float/16-bit) → `EffectChain` per
  block → AudioTrack (stereo). Devices are pinned with `preferredDevice`;
  `AudioRoute` chooses WIRED_HEADSET / USB / built-in.
- `audio/AudioRoute.kt`: device detection + `ConnectionMonitor` (AudioDeviceCallback).
- `dsp/`: pure Kotlin, no Android imports, so it is unit-testable on the JVM.
  Chain order: input gain → hum notch → HPF → gate → comp → wah → drive →
  mod → EQ → delay → reverb → cab → master → limiter.
- `model/AppState.kt`: single source of truth, immutable `ChainConfig` snapshots
  pushed to the engine. Slot params are normalized 0..1.
- `ui/`: custom-drawn pedal, knobs, mini pedals, nav, three screens.

## Gotchas

- Custom views reuse `Paint`. Always set `paint.alpha = 255` before assigning a
  shader, otherwise alpha leaks from earlier shadow/text draws and the pedal
  renders semi-transparent.
- `PedalView` intercepts horizontal swipes to change pedal; knob drags are
  vertical, so keep the `abs(dx) > abs(dy) * 1.5` threshold. `ACTION_CANCEL`
  from the intercept is handled by `KnobView` so long-press reset does not fire.
- Audio routing is for a 4-pole (TRRS) headset: `TYPE_WIRED_HEADSET` = mic +
  stereo output; `TYPE_WIRED_HEADPHONES` = 3-pole output only and is warned about.
  Input/output default to AUTO (headset first, built-in fallback); the old
  HEADSET/HEADSET default is migrated once via `route_auto_v2`.
- Preset loudness is normalised with `Preset.trimDb` -> `AppState.presetTrimDb`
  -> `ChainConfig.presetTrimDb`, applied after cab and before master. Keep the
  factory trims balanced; do not replace them with a global boost.
- `NoiseGate` detects on a 120 Hz high-passed copy, so 50/100 Hz hum cannot open
  it. Preset THRESH is -50..-56 dB with 140–280 ms release; the gate learns a
  steady noise floor below -50 dBFS and raises its threshold on hiss. Hum
  notches are 16 harmonics at Q=16. Output has a fixed +6 dB boost and an
  8 kHz low-pass. The compressor does not lift below-threshold noise, and gate
  release is short (140–280 ms) so note tails do not expose hum.
- `DriveEffect` uses 4x oversampling (49-tap FIR), reduced max gain and a gentler
  output level. Raise these only if you verify headroom on the demo render.
- Local `dp()` helpers in custom views return `Float`; use `.toInt()` for
  `LayoutParams` / `MeasureSpec`.
- Do not commit `keystore.properties`, `keystore/`, `*.jks`, or `local.properties`.
- The audio loop must stop/unblock `AudioRecord` and `AudioTrack` before joining
  the thread, otherwise stop() waits for a blocking read.
- Preset edits call `AppState.markEdited()` so the header changes to `CUSTOM`.
