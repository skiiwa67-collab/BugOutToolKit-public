# PhotoShare face detection (tinkabot/photoshare-faces)

- Dependency: `com.google.mlkit:face-detection:16.1.7` (bundled model `assets/models_bundled/blazeface.tfl`; works offline, no Play services model download). It still pulls small `play-services-tasks/basement` client libs transitively; no Play services runtime is needed for the bundled model.
- Pipeline: `PhotoShare.detector` = `TimedFaceDetector(MlKitFaceDetector())` (set in MainActivity). No faces -> READY. Faces -> FaceBlurrer (still `Missing`, so HELD "faces found but not blurred"). Detector error, null, or timeout (`TimedFaceDetector.DEFAULT_TIMEOUT_MS` 3000, a warn-not-clamp Setting) -> HELD.
- `prepare()` is blocking: call it off the main thread (no live caller yet).
- Size (debug APK, arm64-v8a only): 41,948,818 -> 62,588,131 bytes (+20.6 MB; native `libface_detector_v2_jni.so` 8.5 MB uncompressed, model 0.35 MB, rest dex). Release/R8 not measured.
- License: ML Kit is closed-source, used under the Google ML Kit Terms (https://developers.google.com/ml-kit/terms) + Google APIs Terms. Free; needs a privacy disclosure for on-device processing. Not OSS-licensed like the rest of the stack; needs Chris's OK before release.
- Recall: ACCURATE mode, minFaceSize 0.05. Small/side-on faces can still be missed -> a missed face means an unblurred photo can be READY. Recommend a device test set before turning sharing on.
