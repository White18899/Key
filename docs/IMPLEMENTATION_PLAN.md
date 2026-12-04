# Phased Implementation Plan

This plan breaks **LocalKey** down into 7 incremental engineering phases so the keyboard is usable early and every AI subsystem is verified independently on-device (reference target: **iQOO Neo 10R — Snapdragon 8s Gen 3, 8 GB RAM, 128 GB**).

---

## Phase 0 — Project Bootstrap & Native Toolchain
**Goal:** Establish the multi-module Gradle + NDK CMake build with zero `INTERNET` permission.

* **Deliverables:**
  * Gradle multi-module setup: `:app`, `:ime`, `:ai-service`, `:core-native`, `:core-storage` (Kotlin + Android API 29 min / API 35 target, `abiFilters "arm64-v8a"`).
  * CMake configuration in `:core-native` pulling in `llama.cpp`, `sherpa-onnx` AAR/C++ libs, and `oboe`.
  * Manifest permission audit rule in CI/Gradle checking that `android.permission.INTERNET` is absent.
  * Empty-shell `InputMethodService` selectable in Android Settings → System → Languages & Input.
* **Acceptance Gate:** Debug APK compiles cleanly, installs via ADB, and renders a placeholder keyboard view with zero network permissions.

---

## Phase 1 — Core Keyboard UI & Fast Keystroke Engine (`SymSpell + KenLM`)
**Goal:** Make LocalKey a daily-driver offline keyboard *before* loading heavy AI models.

* **Deliverables:**
  * Custom low-latency keyboard canvas/views: QWERTY, Symbols/Numbers, Emoji sheet, spacebar cursor swipe, long-press accents, backspace word-delete, haptic feedback.
  * `EditorInfo` & Incognito detector (`InputSecurityGuard`) blocking learning/history in password, OTP, and `IME_FLAG_NO_PERSONALIZED_LEARNING` fields.
  * Native C++ `SymSpell + KenLM` JNI engine running on a dedicated thread with top-3 suggestion strip.
  * Local personal N-gram frequency overlay (respecting Incognito/SecurityGuard).
* **Acceptance Gate:**
  * Keypress-to-render latency `< 16 ms` (60/120 Hz smooth typing, no dropped frames in Perfetto).
  * Autocorrect + next-word lookup `< 5 ms` per keystroke.

---

## Phase 2 — Compressed Local History & Clipboard Manager (`core-storage`)
**Goal:** Persist clipboard, VTT/AI edit history, and draft recovery securely with minimal flash usage.

* **Deliverables:**
  * `PayloadCryptoCodec`: `Zstd` (or `GZIP`) compression followed by Android Keystore `AES-256-GCM` encryption.
  * Room database (`local_history` table) with per-type toggles (`CLIPBOARD`, `VTT`, `AI_EDIT`, `TYPED`) and pin/search/delete UI in `:ime` clipboard sheet and `:app` Settings.
  * Android 13+ `EXTRA_IS_SENSITIVE` clipboard filtering.
  * `WorkManager` retention pruner + `VACUUM` + "Panic Wipe" action.
* **Acceptance Gate:**
  * Unit tests verify compress-then-encrypt roundtrip, SHA-256 deduplication, and `> 70%` payload reduction on sample text logs.
  * Password fields and sensitive clipboard items never appear in SQLite.

---

## Phase 3 — `:ai` Service & `llama.cpp` (`Qwen 3 0.6B` / `1.7B`)
**Goal:** Isolated `:ai` service supporting Grammar Fix, 3 Reply Chips, and Tone Rewrite with user-switchable `0.6B` / `1.7B` models.

* **Deliverables:**
  * AIDL IPC bridge between `:ime` and `:ai` (`process=":ai"`).
  * `ModelLifecycleManager`: lazy load, single-heavy-model lock, idle timer unload, `onTrimMemory()`, thermal throttle fallback.
  * `llama_bridge` JNI wrapper with Qwen 3 `/no_think` template enforcement and token streaming.
  * AI Toolbar UI inside `:ime`:
    * **Fix Grammar** (inline word diff + Apply/Undo)
    * **Reply** (reads copied message/context -> 3 quick chips)
    * **Rewrite** (`Concise` / `Formal` / `Casual` / `Polite`)
    * Quick model switch pill (`Fast 0.6B` ↔ `Quality 1.7B`)
* **Acceptance Gate:**
  * Switching `0.6B` ↔ `1.7B` unloads the previous context cleanly with zero memory leak across 20 switches.
  * Grammar fix outputs clean text without `<think>` leakage.
  * `:ime` stays responsive even if `:ai` is forcefully killed mid-generation.

---

## Phase 4 — Voice-to-Text (`Silero VAD` + `Zipformer` + `Whisper small`)
**Goal:** Real-time streaming dictation and high-accuracy multilingual transcription.

* **Deliverables:**
  * `oboe_audio` 16 kHz mono recorder with runtime `RECORD_AUDIO` prompt flow.
  * `Silero VAD` gate driving live mic waveform and 2.0s auto-stop silence timeout.
  * **Streaming mode (`Zipformer`):** live composing text updates via `InputConnection.setComposingText()`.
  * **Accuracy mode (`Whisper small` quantized):** VAD-segmented transcription with punctuation & multilingual support.
  * Completed VTT outputs saved to `local_history` (`VTT` type, if enabled).
* **Acceptance Gate:**
  * Single-heavy-model lock automatically unloads `Qwen 3 1.7B` before loading `Whisper small` on 8 GB devices.
  * Live streaming dictation updates smoothly without cutting off initial syllables.

---

## Phase 5 — Unified TTS Router (`Kokoro-82M` + `Piper HI` + `JA` Fallback) & Auto-Clear Cache
**Goal:** Natural offline read-back of typed or selected text with zero storage bloat.

* **Deliverables:**
  * `TtsEngine` in `:ai` routing by language/voice ID:
    * `en-US` / `en-GB` → **Kokoro-82M** (`af_heart`, `af_bella`, `bf_emma`, `bm_george`)
    * `hi-IN` → **Piper VITS** (`vits-piper-hi_IN-priyamvada-medium`)
    * `ja-JP` → Optional imported Japanese VITS pack, or Android offline `TextToSpeech` fallback
  * In-memory `AudioTrack` (`MODE_STREAM`) zero-disk playback.
  * `TtsCacheCleaner` for optional short-lived replay cache (`cacheDir/tts/`, 25 MB LRU cap, 15 min TTL, clear on `ACTION_SCREEN_OFF` / keyboard hide).
* **Acceptance Gate:**
  * Playback starts promptly on draft/selected text; switching between `af_heart` (EN) and Hindi Piper works seamlessly.
  * `cacheDir/tts/` remains `0 bytes` in streaming mode and auto-empties on screen lock / TTL expiry in replay mode.

---

## Phase 6 — Model Manager, Benchmarking & Release Readiness
**Goal:** Smooth user setup, SAF local pack import, and verified performance on Snapdragon 8s Gen 3.

* **Deliverables:**
  * `:app` Model Manager UI: import `.gguf` / `.onnx` packs via SAF, verify SHA-256 + `model_manifest.json`, show disk/RAM usage, delete packs.
  * On-device benchmark harness on **iQOO Neo 10R (SD 8s Gen 3 / 8 GB RAM)** measuring:
    * `Qwen 3 0.6B` & `1.7B` time-to-first-token (TTFT) and tokens/sec
    * `Zipformer` & `Whisper small` real-time factor (RTF)
    * `Kokoro-82M` & `Piper` synthesis RTF and peak RSS memory
  * Reproducible release build + FOSS license/NOTICE audit (`Apache-2.0` / `MIT`) for GitHub / F-Droid distribution.
* **Acceptance Gate:**
  * All packs import, verify, and run end-to-end in Airplane Mode.
  * Peak combined RSS stays safely within Android 8 GB device thresholds without triggering foreground app kills.
