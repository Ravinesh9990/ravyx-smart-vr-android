# RAVYX Smart VR Android App

Privacy-first live object detection for Android. Camera frames are processed locally and are not uploaded. The app has no internet permission or cloud inference path.

## Offline object detection

- CameraX rear-camera preview and ImageAnalysis with latest-frame backpressure.
- Bundled Open Images V7 detector (openimages_ed_s_640.onnx) and 601 class names.
- ONNX Runtime for Android runs 640 x 640 RGB inference on-device.
- Multiple confidence-filtered detections render over the live preview.
- Camera startup and model inference failures are shown on screen.

The Open Images vocabulary adds many household categories beyond COCO, including appliances, kitchenware, furniture, and small everyday objects. The publisher reports 0.459 mAP50-95 on the Open Images validation split; that dataset metric is not directly comparable with the previous COCO model’s score. The ONNX weights are about 42.3 MB, and the Android runtime increases the installed app size further. CPU speed and heat vary by phone and have not yet been measured on your device.

Model and dataset attribution and license details are in app/src/main/assets/ATTRIBUTION.txt, NOTICE-OPENIMAGES.txt, and LICENSE-EASYDETECT.txt. Class labels are in openimages_ed_s_640.names.json.

## Phone VR viewer

Tap **Enter VR** to rotate to landscape and show a full-screen side-by-side view for a two-lens phone headset. The same live camera image and its detection boxes are shown in both eye panes. Use **Exit VR** or Android Back to return to the normal view. The feed is captured from the phone’s rear camera and processed on-device.

This is a duplicated monoscopic camera image for a basic phone headset. It does not create stereo depth, head tracking, or a 3D reconstruction. Compatibility with the exact headset model has not been confirmed.

## Build and install

Open the project in Android Studio with JDK 17 and Android SDK 36, sync Gradle, and run the app configuration on a physical Android device. Grant camera permission when asked. The detector and labels are bundled in the APK and need no network access.
