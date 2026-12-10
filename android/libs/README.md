# Vendored sherpa-onnx binaries (AI 字幕 / ASR)

These files are the Android runtime for the on-device **FunASR Nano** speech
recognizer ported from FluxPlayer 2. They are **not** built from source here.

## Contents

| File | Purpose |
| --- | --- |
| `sherpa-onnx-classes.jar` | `com.k2fsa.sherpa.onnx.*` Kotlin/Java API (extracted verbatim from the official AAR `classes.jar`). |
| `../src/main/jniLibs/arm64-v8a/libonnxruntime.so` | ONNX Runtime native library (arm64-v8a). |
| `../src/main/jniLibs/arm64-v8a/libsherpa-onnx-jni.so` | sherpa-onnx JNI bindings (arm64-v8a). |
| `SHERPA-ONNX-LICENSE-README.md` | Upstream native-library note. |

## Provenance

* Upstream release asset: <https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.8/sherpa-onnx-1.13.8.aar>
* The AAR contains `classes.jar` plus `jni/{arm64-v8a,armeabi-v7a,x86,x86_64}`.
  Only `classes.jar` and the **arm64-v8a** `libonnxruntime.so` +
  `libsherpa-onnx-jni.so` are kept, matching the ABI used by the Oculus Go
  (Snapdragon 821, aarch64) and by FluxPlayer 2's own vendored set.
* `libsherpa-onnx-c-api.so` / `libsherpa-onnx-cxx-api.so` are intentionally
  omitted: they are only needed for the C API, while the Kotlin API uses JNI
  (`libsherpa-onnx-jni.so`), which depends solely on `libonnxruntime.so`.

## License

sherpa-onnx is **Apache-2.0**. The FunASR Nano model weights
(`sherpa-onnx-funasr-nano-int8-2025-12-30`) are also Apache-2.0 and are
**downloaded at runtime** into the app's private storage; they are never
bundled in the APK. See `SHERPA-ONNX-LICENSE-README.md` and the upstream
license at <https://github.com/k2-fsa/sherpa-onnx/blob/master/LICENSE>.

FluxPlayer 2 is MIT licensed; the recognizer/VAD implementation ported here is
derived from `native/android/src/main/java/com/fluxplayer/two/asr/` in that
project (MIT, Copyright (c) 2026 FluxPlayer 2 contributors).
