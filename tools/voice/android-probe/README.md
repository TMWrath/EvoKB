# Local voice WebView probe

This independent, temporary Android app tests the precise WebView/worker bridge with a prerecorded public PCM fixture. It declares neither INTERNET nor RECORD_AUDIO. It never logs the fixture transcript, microphone audio, or user text. It is not part of EvoKB or a distributed application.

Stage `app/src/main/assets/old/voice/` from the old APK and `app/src/main/assets/new/voice/` from the candidate; stage a 16 kHz, mono PCM16 public speech fixture as `app/src/main/assets/fixture.pcm`. Set `sdk.dir` in `local.properties`, then build using a compatible Gradle wrapper: `gradlew :app:assembleDebug`. Install this separate package with the device owner's permission and launch `test.local.voiceprobe/.MainActivity` with `--es variant old` and then `--es variant new`. Observe only `adb logcat -s VoiceProbe:I '*:S'`. Remove the probe after testing. The expected regression is old `FAIL category=WORKER_ERROR`, new `RESULT nonempty=true`, with the new request sequence including the bundled inference worker, model and WASM.

This test establishes Android WebView fixture inference without network or microphone permission. It does not establish live capture, editor ownership, or text insertion.
