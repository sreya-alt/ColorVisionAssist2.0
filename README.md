# ColorVisionAssist 2.0

An Android-based real-time colour vision assistance application designed to improve colour distinguishability for individuals with protanopia (red-blind colour vision deficiency).

## Project Overview

ColorVisionAssist combines deep learning-based object detection, selective colour enhancement, colour vision deficiency simulation and accessibility features to assist users in distinguishing colours.

Instead of modifying the entire camera frame, the application selectively enhances regions of interest while preserving the surrounding visual environment.

## Features

- Real-time camera-based colour enhancement
- YOLO-based automatic object detection
- Selective region-of-interest enhancement
- GPU-accelerated model inference
- Adaptive enhancement strength
- Manual region selection and enhancement
- Adjustable detection confidence and enhancement strength
- Protanopia simulation
- Original and enhanced image comparison
- Gallery-based image analysis
- Quantitative colour difference evaluation using CIE76 Delta E
- Touch-based colour identification
- RGB and HEX colour information
- Text-to-speech colour assistance
- Persistent user preferences
- On-device processing

## Supported Object Classes

The current trained detection model supports:

- Ishihara colour vision test plates
- Laptop screens

Manual region selection allows users to enhance other regions beyond the automatically supported object classes.

## Technology Stack

| Component | Technology |
|---|---|
| Programming language | Kotlin |
| User interface | Jetpack Compose |
| Camera integration | CameraX |
| Object detection | YOLOv8n |
| Model format | TensorFlow Lite |
| Inference runtime | LiteRT |
| Hardware acceleration | GPU Delegate |
| Colour enhancement | LMS-based daltonization |
| Protanopia simulation | Machado-based simulation |
| Colour difference evaluation | CIE76 Delta E |
| Voice assistance | Android TextToSpeech |
| Settings storage | Jetpack DataStore |
| Development environment | Android Studio |

## System Workflow

1. Capture live camera frames.
2. Detect supported objects using the trained YOLO model.
3. Identify the region of interest automatically or through manual selection.
4. Estimate the required enhancement strength when adaptive enhancement is enabled.
5. Apply protanopia-oriented colour correction.
6. Display the enhanced region while preserving the surrounding frame.

Colour identification, voice assistance and image-based vision comparison are available as additional accessibility features.

## Project Structure

```text
app/src/main/
├── assets/
│   └── best.tflite
├── ml/
│   └── 1.tflite
├── java/com/buggy/colorvisionassist/
│   ├── camera/
│   ├── data/
│   ├── detector/
│   ├── processing/
│   ├── ui/
│   ├── utils/
│   └── MainActivity.kt
├── res/
└── AndroidManifest.xml
```

## Installation and Setup

### Requirements

- Android Studio
- Android SDK 36
- Android device with camera support
- Internet connection for initial Gradle dependency downloads

The project is configured with a minimum SDK version of 26. Compatibility across all supported Android versions has not yet been fully validated.

### Clone the Repository

```bash
git clone https://github.com/sreya-alt/ColorVisionAssist2.0.git
cd ColorVisionAssist2.0
git checkout main
```

Open the cloned project in Android Studio, synchronize Gradle dependencies and run the application on a physical Android device.

Grant camera permission when requested.

### Build APK

On Windows:

```powershell
.\gradlew.bat :app:assembleDebug
```

Generated APK location:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Current Development Status

The application is a working final-year project prototype with the planned core features implemented.

The latest development version completed 36 functional integration checks covering navigation, automatic enhancement, manual enhancement, colour identification, voice assistance, simulation, settings and application lifecycle behaviour.

## Current Limitations

- Automatic detection is limited to the two trained object classes.
- Detection accuracy may vary with lighting, distance and camera angle.
- Colour identification depends on captured image quality and lighting conditions.
- Performance may vary across Android devices.
- Cross-device compatibility requires further evaluation.
- Quantitative enhancement results require broader experimental validation.
- Clinical effectiveness has not been established.

## Future Scope

- Expand the object detection dataset and supported classes.
- Conduct comprehensive quantitative performance evaluation.
- Perform usability studies with individuals with colour vision deficiency.
- Evaluate compatibility across different Android devices.
- Extend support to other types of colour vision deficiency.
- Improve enhancement accuracy and computational efficiency.

## Disclaimer

ColorVisionAssist is an academic assistive technology prototype. It is not a medical diagnostic tool or a clinically validated treatment for colour vision deficiency.

## Project Type

Final Year Engineering Project

Version: 1.0 — Working Prototype
