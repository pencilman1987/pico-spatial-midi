# PicoSpatialMidi

## Project purpose

Native PICO Spatial version of the existing Web MIDI keyboard simulator. It runs as a Shared Space volumetric app and provides an offline three-octave 3D keyboard, six synth presets, eight drum pads, metronome, transpose controls, local take recording/playback, and JSON take export.

## Structure

- `app/src/main/java/com/haisnap/spatialmidi/platform`: PICO Spatial activity and window-container bootstrap.
- `app/src/main/java/com/haisnap/spatialmidi/ui`: SpatialUI screens, components, state, and theme.
- `app/src/main/java/com/haisnap/spatialmidi/domain`: performance models and note-resolution logic.
- `app/src/main/java/com/haisnap/spatialmidi/data`: local instrument/drum repository.
- `app/src/main/java/com/haisnap/spatialmidi/audio`: offline Android `AudioTrack` synthesizer with one reusable stereo mixer session.
- `.scratch`: design-to-app evidence, decisions, and workflow verification artifacts.
- `artifacts`: emulator screenshots and runtime evidence.

## Spatial architecture

- PICO Spatial SDK `0.13.3`.
- Shared Space mode through `DefaultWindowContainer`.
- One uniformly resizable volumetric window (`ResonanceStage3DDeviceTest`) with a panel-local help overlay.
- System `Material.Regular` window glass plus an opaque inner studio surface.
- Spatial controller hover and haptic feedback are attached to the custom piano keys.

## UI rules

- Use PICO SpatialUI only for app UI.
- Keep the root wrapped in `PicoTheme` and route colors through the project `ColorScheme`.
- Do not add Android Material or Material3 components.
- Interactive spatial elements must retain hover, focus/press indication, and controller haptics.

## Commands

```bash
./gradlew testDebugUnitTest assembleDebug
./gradlew packageSpatialDeviceTest
./gradlew assembleDebugAndroidTest
adb install -r --no-streaming ./app/build/outputs/apk/deviceTest/PicoSpatialMidi-3D-v1.1.2-debug.apk
adb install -r --no-streaming ./app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class com.haisnap.spatialmidi.audio.NativeSynthEngineInstrumentedTest com.haisnap.resonancestage3d.test/com.haisnap.spatialmidi.audio.AudioTestRunner
pico-cli app install ./app/build/outputs/apk/deviceTest/PicoSpatialMidi-3D-v1.1.2-debug.apk
pico-cli app launch com.haisnap.resonancestage3d --activity com.haisnap.spatialmidi.platform.LaunchActivity
```

## Audio constraints

- Keep a reusable stereo `AudioTrack` mixer and queue the first PCM buffer before `play()`; creating a low-latency mono track for every key can be silent on PICO audio routes.
- Request game/music audio focus before queueing voices and surface initialization/write failures in the studio status.
- Preserve the device instrumentation test that verifies a note starts `AudioTrack` and writes non-silent PCM frames.

## Next evolution

- Validate controller feel and audio latency on a physical PICO device.
- Add release signing before store or production distribution.
- If multi-user synchronization is required later, add a separate shared-session transport without coupling it to the local audio engine.
