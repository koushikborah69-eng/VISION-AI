# VISION AI

Standalone, offline-first Android smart camera application (`com.visionai.smartcamera`) built with **Kotlin**, **Jetpack Compose**, **CameraX**, **LiteRT**, **ML Kit Text Recognition**, and **Android TextToSpeech**.

## Key Capabilities

- **Premium Futuristic Camera HUD**: Obsidian black & dark navy aesthetic with electric cyan accents, animated scanning reticle, bounding boxes, tap-to-focus, zoom, exposure EV, flash cycling, front/rear camera switching, photo capture, and video recording.
- **On-Device LiteRT Object Detection & Tracking**: Supports standard 4-tensor SSD MobileNet / EfficientDet-Lite `.tflite` models (`boxes`, `classes`, `scores`, `count`) via LiteRT `CompiledModel` (GPU with automatic CPU fallback) and multi-frame IoU tracking.
- **Truthful Scene Understanding**: Computes people count, vehicle count, indoor/outdoor/road classification, spatial relations, and activity context strictly from real detected objects.
- **Dashcam Mode**: Tracks vehicles, identifies center-lane & rapid-closing hazards, and computes geometric pinhole distance & km/h speed **only when camera calibration is configured** (clearly displaying `Unavailable` when uncalibrated).
- **Offline Hindi AI Voice Assistant**: `hi-IN` `TextToSpeech` announcements with duplicate suppression & cooldowns, plus optional `SpeechRecognizer` voice commands (`"Camera kholo"`, `"Photo kheecho"`, `"Video recording shuru karo"`, `"Samne kya hai?"`, `"Kitni gaadiyan hain?"`, `"Dashcam mode chalu karo"`, `"Scanning band karo"`).
- **Offline OCR Scanner**: Dual-script ML Kit Text Recognition for **English** and **Hindi (Devanagari)** from live camera frames or picked photos, with copy, share, and read-aloud actions.
- **Zero-Key Offline Operation**: Core camera, detection, tracking, OCR, and TTS require **no API key** or paid service. Optional Cloud AI is cleanly disabled when Firebase AI Logic is unconfigured.

## Installing an Object Detection Model (`.tflite`)

1. Obtain a standard 4-output COCO SSD MobileNet or EfficientDet-Lite `.tflite` model (e.g., `ssd_mobilenet_v1_coco.tflite` with input `[1, 300, 300, 3]`).
2. Either:
   - Place the `.tflite` file inside `app/src/main/assets/models/` before building, **or**
   - Import the `.tflite` file directly on your phone via **App Settings -> Model Management -> Import .tflite Model**.
3. Until a real `.tflite` model is installed, VISION AI explicitly reports that object detection is unavailable rather than showing simulated results.

## Features Requiring a Physical Device / Calibration

- **Physical Android Device**: CameraX live preview, flash/torch, optical zoom, video recording, microphone speech input, and GPU delegate acceleration require real device hardware.
- **Dashcam Calibration**: Distance (meters) and speed (km/h) estimates require measuring and entering your device's focal length (px), mount height, and reference ego speed inside **Dashcam Mode -> Calibration**.

## Build & Test Locally

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Push to GitHub

```bash
git init
git add .
git commit -m "Initial VISION AI Android application"
git branch -M main
git remote add origin https://github.com/<YOUR_USERNAME>/vision-ai-android.git
git push -u origin main
```

Once pushed, GitHub Actions (`.github/workflows/build-apk.yml`) automatically runs unit tests, builds `app-debug.apk`, and uploads it as a downloadable workflow artifact.
