# King One Studio

Android app foundation built from the uploaded `KingOneStudio-Android-foundation.zip`.
The APK reference requested for verifying the newest interface was not included, so this build
keeps and updates the interface contained in that source archive.

## What currently works

- The idea-to-storyboard flow uses a fixed local four-scene template. It is not AI text generation.
- The storyboard is rendered as a real WebM video with text panels and burned-in scene captions.
- A user-selected local image can be animated with basic pan/zoom and exported as WebM. This is
  image motion, not AI video generation.
- First launch lets the user create a local password; only a salted PBKDF2 hash is stored in
  app-private preferences. The requested value can be entered by the user but is not embedded in
  source or the APK. This is an app lock, not a replacement for Android's device lock.
- Android Text-to-Speech can synthesize narration locally when the selected system voice exists.
- Android 10+ can save WebM files to `Movies/KingOneStudio` through MediaStore.
- The app has no Internet permission and makes no service or model downloads.

## Not implemented

- There is no llama.cpp inference engine or GGUF model. The native AI engine reports unavailable.
- There is no local image-generation model.
- Export is WebM, not the requested MP4/H.264/AAC.
- A device resource dashboard, model manager, cancellation, and recovery/resume are not implemented.
- The OPPO A6 device, Android Text-to-Speech voices, and generated video playback have not been
  tested on a physical phone in this environment.

No API keys, paid APIs, or cloud inference are included. RAM expansion is not treated as physical
memory; the current renderer uses a fixed 720p canvas and does not yet adapt its workload to live
memory or thermal readings.

## Build and install

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.11.1.
There is no Gradle wrapper in the uploaded source.

```sh
gradle --version
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Release signing is not
configured and no signing credentials belong in the repository.

GitHub Actions runs the debug build and Gradle unit-test task, then publishes the APK as an artifact.
