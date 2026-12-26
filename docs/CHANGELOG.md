# Development changelog

## Gesture-controlled worlds and haunted-house journey

This records the pending development work published together in the feature pull request. It is grouped by feature, rather than claiming each feature was previously committed separately.

### Camera and build setup

- Added selectable Standard EfficientDet Lite2 and Advanced Open Images detection with saved confidence settings.
- Throttled analysis by model and queued detector cleanup behind inference work.
- Added an app icon and the dark application theme.
- Added MediaPipe hand tracking, bundled model assets and attribution.
- Added portable Gradle daemon JDK 21 criteria and the Foojay toolchain resolver. Local SDK and Java installation paths remain outside Git.

### Orbital Observatory

- Added a separate planet exploration space with device orientation and drag controls.
- Added point-and-pinch planet selection and a live hand outline with 21 joints.
- Added pinch feedback and an illustrated gesture guide.

### Sentinel Range

- Added the indoor range, approaching humanoid training bots, score and ammo.
- Replaced the static weapon model with a shaded pistol illustration and animated recoil, magazine movement and slide action.
- Added travelling light pulses with collision on arrival, hit effects and falling bots.
- Added an open-palm reload countdown, fist pause/resume and touch controls.
- Retained the supplied weapon reference asset and notice in source control; both are excluded from the APK.

### The Hollow House

- Added a third space with a projected 3D house, head/device look, drag controls and optional stereo eye views.
- Added a first-person journey through key collection, apparition avoidance, hiding, a chase and sealing the exit.
- Added timed hand-gesture tasks, escape and death outcomes, retry, touch assistance and illustrated instructions.
- Preserved journey state across recreation; pause, guide and backgrounding stop active progression.
- Added original Sound-generated ambience, chase and scare effects with mute, audio focus and lifecycle cleanup.
- Kept the screen awake during active play.

### Verification and limits

- Debug builds and deployment succeeded on Samsung SM-A276B.
- The house, gallery, range and illustrated guide were inspected on-device. Range hits and scoring were observed.
- The checked-in Java source-launch checks cover delayed hits, reload timing, pause, ammo, reset, escape, all five horror task timeouts, interrupted holds, chase alternation, state restoration and retry.
- Audio files were decoded and checked for duration and levels; audio focus acquisition/release was observed. Headset alignment, physical gesture sensitivity and subjective audio balance still need user testing.
- Native-library 16 KB compatibility remains a dependency verification task. Removing SceneView also removed its Filament libraries from the APK.
