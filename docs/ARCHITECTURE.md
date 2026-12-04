# System Architecture Specification

## 1. High-Level Multi-Module Layout

```text
a:\Key\
├── app/                     # Android Application shell: Onboarding, Settings, Model Manager, History Viewer
├── ime/                     # InputMethodService: Keyboard UI, layouts, SymSpell+KenLM, AI action toolbar
├── ai-service/              # Bound Service running in `:ai` process (LLM, STT, VAD, TTS lifecycle)
├── core-native/             # C++17 + CMake + Android NDK/JNI bridge
│   ├── llama_bridge/        # llama.cpp wrapper (Qwen 3 0.6B / 1.7B)
│   ├── sherpa_bridge/       # sherpa-onnx wrapper (VAD, Zipformer, Whisper, Kokoro, Piper/VITS)
│   ├── oboe_audio/          # Low-latency 16 kHz mic capture & PCM streaming playback
│   └── spell_engine/        # SymSpell + KenLM C++ fast keystroke engine
├── core-storage/            # Room DB, Zstd/GZIP compression, Android Keystore AES-256-GCM, CacheCleaner
└── docs/                    # Architecture, Model, Storage, and Implementation docs
```

---

## 2. Two-Process Isolation Model (`ime` vs. `:ai`)

Running an LLM or Whisper inside the `InputMethodService` process risks Android killing the keyboard via OOM (`LMKD`) or dropping UI frames during model loading. LocalKey strictly isolates them into two OS processes:

```text
┌──────────────────────────────────────────────────────────┐
│ Process 1: Main IME + App Process (< 50 MB RAM target)   │
│  • InputMethodService & Keyboard Canvas / Compose UI     │
│  • SymSpell + KenLM (< 5 ms autocorrect & predictions)   │
│  • Clipboard / Local History Reader                      │
│  • AI Toolbar (Grammar, Reply Chips, Rewrite, Mic, TTS)  │
└───────────────────────────┬──────────────────────────────┘
                            │ Binder AIDL (local IPC)
┌───────────────────────────▼──────────────────────────────┐
│ Process 2: `:ai` Service Process (Isolated Native Heap)  │
│  • ModelLifecycleManager (Single-Heavy-Model Lock)       │
│  • TextAiEngine (llama.cpp -> Qwen 3 0.6B / 1.7B)        │
│  • SttEngine (Oboe -> Silero VAD -> Zipformer / Whisper) │
│  • TtsEngine (sherpa-onnx -> Kokoro EN / Piper HI / JA)  │
│  • AudioTrack Streamer + TTS Cache Cleaner               │
└──────────────────────────────────────────────────────────┘
```

### Why Process Isolation Matters
* **Crash Resilience:** If `:ai` encounters an OOM on a heavy prompt, the keyboard UI stays alive, restarts `:ai` cleanly, and falls back to classic typing without dropping the user's cursor or input.
* **Fast Unloading:** Destroying/unloading native C++ contexts in `:ai` returns gigabytes of RSS memory to Android immediately without disturbing the keyboard window.

---

## 3. IPC Contract (AIDL Interface)

Communication between `:ime` and `:ai` uses asynchronous AIDL callbacks so the UI thread never blocks:

* `ITextAiCallback`: `onTokenChunk(String token)`, `onGrammarResult(GrammarDiff diff)`, `onReplySuggestions(List<String> replies)`, `onError(int code, String msg)`
* `ISttCallback`: `onSpeechStateChanged(boolean speaking)`, `onPartialText(String text)`, `onFinalText(String text)`, `onAudioLevel(float rms)`
* `ITtsCallback`: `onPlaybackStarted()`, `onPlaybackFinished()`, `onError(int code, String msg)`
* `IModelControl`: `switchLlmProfile(Profile.FAST_0_6B | Profile.QUALITY_1_7B)`, `unloadAll()`, `getMemoryStatus()`

---

## 4. Memory Budget & Single-Heavy-Model Lock (8 GB RAM Target)

On an 8 GB RAM Android device (e.g., iQOO Neo 10R), OS + foreground apps typically consume ~3.5–4.5 GB RAM. Keeping `Qwen 3 1.7B` and `Whisper small` loaded simultaneously can trigger aggressive background app kills.

### Lifecycle Rules (`ModelLifecycleManager`)
1. **Lazy Load Only:** No LLM, Whisper, or TTS model loads on keyboard open (`onStartInputView`). Models load only when the user taps an AI button (Grammar, Reply, Rewrite, Mic, Speak).
2. **Single-Heavy-Model Lock:**
   * Heavy models are categorized as `HEAVY` (`Qwen 3 1.7B`, `Whisper small`) or `LIGHT` (`Qwen 3 0.6B`, `Zipformer`, `Kokoro-int8`, `Piper`).
   * Loading a `HEAVY` model **automatically unloads** any other active `HEAVY` model first.
   * On devices with `< 6 GB` total RAM, even `LIGHT` LLM + `Whisper` are mutually exclusive.
3. **Idle Auto-Unload Timer:**
   * LLM (`Qwen 3`): Unload after **60s** of AI inactivity (configurable: 30s / 60s / 120s).
   * STT (`Zipformer` / `Whisper`): Unload **30s** after mic stops.
   * TTS (`Kokoro` / `Piper`): Unload **45s** after playback completes.
4. **System Pressure Hooks:**
   * On `ComponentCallbacks2.onTrimMemory(TRIM_MEMORY_RUNNING_LOW | TRIM_MEMORY_UI_HIDDEN)` or `ACTION_SCREEN_OFF`, immediately cancel in-flight generation (or finish short TTS) and release unused native contexts.
5. **Thermal & Battery Guardrail:**
   * Query Android `PowerManager.getCurrentThermalStatus()` (`THERMAL_STATUS_SEVERE`+) and `isPowerSaveMode`. When throttling is active, auto-suggest switching from `Qwen 3 1.7B` → `Qwen 3 0.6B` and disable proactive background suggestion triggers.

---

## 5. Data Flows

### A. Typing & Classic Autocorrect (< 5 ms)
1. Key press hits `ime` → haptic + UI key popup rendered on `ime` main thread.
2. Current token sent to `SymSpell + KenLM` JNI worker (pinned thread) → top 3 candidate chips rendered above keyboard.
3. Word committed → if field is non-sensitive and personalization is enabled, word/bigram frequency counter increments in memory and flushes periodically to encrypted storage.

### B. Grammar Fix / Reply Suggestions / Rewrite
1. User taps **Fix Grammar**, **Reply**, or **Rewrite** on the AI toolbar.
2. `ime` reads local context via `InputConnection.getTextBeforeCursor(512, 0)` + `getTextAfterCursor(128, 0)` (or selected text / user-tapped clipboard snippet for Reply mode).
3. `ime` verifies field is **not** password/OTP/incognito → dispatches request to `:ai` via AIDL.
4. `:ai` ensures selected Qwen 3 model (`0.6B` or `1.7B`) is loaded with thinking mode disabled → streams structured result back to `ime`.
5. `ime` renders an inline diff preview (`Accept` / `Undo` / `Retry`) or 3 clickable reply chips.

### C. Voice-to-Text (VTT / STT)
1. User taps Mic → `ime` checks `RECORD_AUDIO` permission → `:ai` opens 16 kHz mono PCM stream via `Oboe`.
2. Frames pass through **Silero VAD** (`~2 MB`):
   * **Streaming Mode (Default):** Speech frames stream into **Zipformer**, returning live partial text into `InputConnection.setComposingText()` as the user speaks.
   * **Accuracy / Multilingual Mode:** Speech segments buffer in RAM (capped at e.g. 60s) and run through **Whisper `small` (quantized)** on VAD end-of-speech.
3. On auto-silence timeout (e.g., 2.0s after speech) or tap-to-stop, `Oboe` stream closes and composing text commits.

### D. Text-to-Speech (TTS)
1. User taps **Speak** on draft or selected text.
2. `ime` passes `(text, languageHint, selectedVoiceId)` to `:ai` `TtsEngine`.
3. `TtsEngine` routes to the active `sherpa-onnx` config:
   * English (`en-US` / `en-GB`) → **Kokoro-82M** (`af_heart`, `af_bella`, `bf_emma`, `bm_george`)
   * Hindi (`hi-IN`) → **Piper VITS** (`vits-piper-hi_IN-priyamvada-medium`)
   * Japanese (`ja-JP`) → **Japanese VITS pack** (or Android offline `TextToSpeech` fallback if no pack installed)
4. Synthesized PCM chunks stream straight to `AudioTrack` (`MODE_STREAM`). Optional short-lived replay file writes to `cacheDir/tts/` and is auto-cleared by `TtsCacheCleaner`.
