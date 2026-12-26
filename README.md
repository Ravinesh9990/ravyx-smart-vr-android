# RAVYX Smart VR Android App

Privacy-first live object detection for Android. Camera frames are processed locally and are not uploaded. The app has no internet permission or cloud inference path.

## Offline object detection

- CameraX rear-camera preview and ImageAnalysis with latest-frame backpressure.
- Standard mode uses bundled EfficientDet Lite2 (80 COCO categories) for faster live detection.
- Advanced mode uses the bundled Open Images V7 detector (601 categories) for broader object coverage.
- The settings screen saves the selected model and minimum confidence threshold on the device.
- The default is Standard mode at 45% confidence. The threshold slider ranges from 20% to 80%.
- Analysis checks at most 10 frames per second in Standard mode and about 3 in Advanced mode, keeping the UI responsive on slower devices.
- Camera startup and model inference failures are shown on screen.

A higher threshold hides less certain detections but does not substantially reduce the neural network inference cost. Advanced mode is intentionally slower because it uses a 640 x 640 model with 601 categories. Switch back to Standard for the smoothest live preview. The Open Images publisher reports 0.459 mAP50-95 on that dataset's validation split; it is not directly comparable with COCO metrics.

Attribution and license details for the bundled models are in app/src/main/assets/ATTRIBUTION.txt, NOTICE-OPENIMAGES.txt, LICENSE-EASYDETECT.txt, and LICENSE-EFFICIENTDET.txt. Open Images class labels are in openimages_ed_s_640.names.json.

## Phone VR viewer

Tap **Enter VR** to rotate to landscape and show a full-screen side-by-side view for a two-lens phone headset. The same live camera image and its detection boxes are shown in both eye panes. Use **Exit VR** or Android Back to return to the normal view. The feed is captured from the phone’s rear camera and processed on-device.

This is a duplicated monoscopic camera image for a basic phone headset. It does not create stereo depth, head tracking, or a 3D reconstruction. Compatibility with the exact headset model has not been confirmed.

## Gesture-controlled spaces

Open **3D World** to choose a space:

| Space | Experience | Controls |
| --- | --- | --- |
| Orbital Observatory | Explore planets and stars | Turn the phone or drag to look; point and pinch to select. The hand outline displays 21 tracked joints and pinch feedback. |
| Sentinel Range | Shoot approaching training bots with travelling light pulses | Index fingertip to aim; pinch to fire; open palm to reload; hold a fist to pause/resume. Touch controls are also available. |
| The Hollow House | Survive a first-person haunted-house journey | Pinch to take a key, look away from the apparition, hold a fist to hide, alternate palm/fist to escape, then hold a palm to seal the door. |

The in-app guides show hand illustrations and task timing. Hand tracking uses the rear camera and stays on-device. The Hollow House includes sudden ghost scares and original sound effects, plus mute, pause, touch assistance and a split VR view. Movement follows the journey; physical walking is not tracked. Journey state survives rotation.

## Build and install

Install Android SDK 36 and point your local `local.properties` to it. Set `JAVA_HOME` to an installed JDK so the Gradle wrapper can start. The checked-in daemon criteria select JetBrains JDK 21; Java/Kotlin source targets remain 17. Gradle may download the selected toolchain and build dependencies during setup.

Open the project in Android Studio, sync Gradle, and run the app configuration on a physical Android device. Grant camera permission when asked. The detectors, hand model and horror sounds are bundled in the APK; runtime features need no network access.

On Windows, build and run the deterministic simulation checks with:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\check-simulations.ps1
```

The execution-policy flag applies only to this PowerShell process. The script builds the debug APK and runs Java source-launch checks against the compiled range and horror simulation classes. It does not replace camera, sensor, audio or headset testing on a device.

## Change history

See [the development changelog](docs/CHANGELOG.md) for the feature breakdown and validation limits. GitHub pull requests and their commits record the published changes.
