# RAVYX Smart VR Android App

Native Android MVP scaffold for a privacy-first live camera object detector. The current app requests camera permission and displays a CameraX live preview. It makes no network requests and does not declare internet permission.

## Current status

- Android/Kotlin/Jetpack Compose project structure: created.
- Camera permission flow and rear-camera live preview: implemented.
- Offline object inference, labels and bounding boxes: planned; no model is included yet.
- APK build and physical-device validation: not completed.

The screen explicitly reports that the model is not installed. Detection must not be presented as working until a compatible model and its label map are added under `app/src/main/assets/` and the inference pipeline is connected.

## Build

Open this folder in Android Studio (JDK 17, Android SDK 36) and sync Gradle, then run the `app` configuration on an Android device. Camera permission is required. The LiteRT runtime dependency is included for the next implementation step; model execution is not wired yet.

## Roadmap

1. Add and document a redistributable quantized object detection model and label map.
2. Implement bounded CameraX frame analysis, preprocessing, LiteRT inference and postprocessing.
3. Draw tracked boxes and confidence labels over the preview; tune frame rate and battery use.
4. Build a release APK and check privacy/offline behavior and camera lifecycle on physical devices.
