# Model & Inference Specifications

This document defines every on-device model, runtime configuration, prompt schema, and license classification used by **LocalKey**.

---

## 1. Complete Model Matrix

| Category | Model | Format / Quant | Est. Disk Size | Est. Peak RSS RAM | Runtime | License |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Text AI (Fast)** | **Qwen 3 `0.6B`** | GGUF `Q4_K_M` | ~420–480 MB | ~650–800 MB | `llama.cpp` | Apache-2.0 |
| **Text AI (Quality)** | **Qwen 3 `1.7B`** | GGUF `Q4_K_M` | ~1.1–1.2 GB | ~1.4–1.7 GB | `llama.cpp` | Apache-2.0 |
| **VAD** | **Silero VAD** | ONNX | ~2 MB | ~10 MB | `sherpa-onnx` | MIT |
| **VTT (Streaming)** | **Zipformer (Streaming)** | ONNX `int8` | ~40–90 MB / lang | ~120–180 MB | `sherpa-onnx` | Apache-2.0 |
| **VTT (High Accuracy)** | **Whisper `small`** | ONNX / GGML `int8` / `q5_0` | ~190–250 MB | ~450–600 MB | `sherpa-onnx` | MIT |
| **TTS (English US/UK)** | **Kokoro-82M** (`v1.0` / `en-v0_19`) | ONNX `int8` | ~110–150 MB | ~200–300 MB | `sherpa-onnx` | Apache-2.0 |
| **TTS (Hindi)** | **Piper VITS (`hi_IN`)** | ONNX `medium` | ~60–65 MB | ~90–140 MB | `sherpa-onnx` | MIT / FOSS |
| **TTS (Japanese)** | **VITS (`ja_JP`)** or OS Offline TTS | ONNX `int8` / OS API | ~40–80 MB / 0 MB | ~100 MB | `sherpa-onnx` / Android TTS | Check pack |
| **Keystroke Engine** | **SymSpell + KenLM** | Binary Trie + ARPA/KenLM | ~15–30 MB / lang | ~25–45 MB | Native C++ | MIT / LGPL-2.1 |

> **Total Disk Budget (All Packs Installed):** ~2.1–2.4 GB — comfortably fits within a 128 GB device while letting users keep only the packs they need.

---

## 2. Text AI (`llama.cpp` + Qwen 3 `0.6B` / `1.7B`)

### Model Switching Policy
Users choose their preferred mode in **Settings → AI Performance** or directly via a quick toggle on the AI toolbar:
* **Fast Mode (`Qwen 3 0.6B`)**: Recommended default for rapid grammar fixes, quick reply chips, and <6 GB RAM devices.
* **Quality Mode (`Qwen 3 1.7B`)**: Recommended on 8 GB+ RAM devices (such as Snapdragon 8s Gen 3) for higher-quality rewrites, complex grammar, and nuanced replies.
* **Auto-Adaptive Option (Optional):** Automatically falls back to `0.6B` when battery saver or thermal throttling is active.

### Runtime Configuration (`llama.cpp` C++ Parameters)
* **Backend:** `arm64-v8a` NEON + `dotprod` / `i8mm` CPU threads (`n_threads = 4` pinned to performance cores on SD 8s Gen 3; benchmark Vulkan GPU backend optionally behind a toggle).
* **Context Window:** `n_ctx = 1024` (keeps KV cache tiny in RAM; keyboard tasks only inspect ~512 chars of context).
* **Memory Mapping:** `use_mmap = true`, `use_mlock = false` (allows Android memory manager flexibility).
* **Critical Qwen 3 Rule — Disable Thinking Mode:**
  * Qwen 3 models emit `<think>...</think>` reasoning blocks by default unless disabled.
  * **Always inject `/no_think` (or set `enable_thinking = false` in the Qwen 3 chat template)** and set stop sequences (`<|im_end|>`, `<|endoftext|>`) so output starts directly with the answer.
* **Sampling:** `temperature = 0.2` (Grammar/Fix), `0.5` (Replies/Rewrite), `top_p = 0.9`, `max_tokens = 128`.

### Prompt Templates & Output Contracts

To keep parsing deterministic on small `0.6B` / `1.7B` models, prompts are short and strictly structured:

#### 1. Grammar & Spelling Fix
* **System:** `Fix grammar, spelling, and punctuation only. Preserve meaning, tone, and language. Output ONLY the corrected text, nothing else. /no_think`
* **User:** `<input_text>`
* **UI Behavior:** Compute word-level diff in Kotlin between `<input_text>` and model output; show inline accept/undo bar.

#### 2. Reply Suggestions (3 Short Chips)
* **System:** `Given the incoming message, generate 3 natural short reply options (under 10 words each), separated by newlines. No numbering, no quotes, no explanation. /no_think`
* **User:** `Message: <copied_or_context_message>\nDraft (optional): <current_draft>`
* **UI Behavior:** Split by newline, trim/deduplicate, cap at 3 clickable chips above the keyboard.

#### 3. Tone Rewrite (`Concise` | `Formal` | `Casual` | `Polite`)
* **System:** `Rewrite the text in a <tone> tone. Keep original language and meaning. Output ONLY the rewritten text. /no_think`
* **User:** `<input_text>`

---

## 3. Voice-to-Text (`sherpa-onnx` + `Oboe`)

### Audio Capture Specs
* Sample rate: **16,000 Hz**, 16-bit PCM mono (normalized to `[-1.0, 1.0]` float32 for `sherpa-onnx`).
* Captured via Google **Oboe** C++ library (`PerformanceMode::LowLatency`, `InputPreset::VoiceRecognition`).

### Dual-Mode Pipeline
1. **Silero VAD (`silero_vad.onnx`):**
   * Always active during mic capture; filters silence, triggers UI waveform pulse, and auto-stops mic after configurable silence timeout (default `2.0s`).
2. **Live Streaming Mode (`Zipformer` via `OnlineRecognizer`):**
   * Default mode for instant dictation. Streams partial transcripts directly into `InputConnection.setComposingText()` as the user speaks.
3. **High-Accuracy / Multilingual Mode (`Whisper small` via `OfflineRecognizer`):**
   * User-selectable toggle on the mic overlay (or auto-selected for languages without a Zipformer pack).
   * Buffers VAD-gated speech segments in RAM (max 60s per utterance) and transcribes on stop/pause with full punctuation and multilingual support.

---

## 4. Text-to-Speech (`sherpa-onnx` Unified Router — Option A)

One `TtsEngine` routes synthesis requests by language/voice ID:

### A. English (US & UK) — Kokoro-82M (`kokoro-int8-multi-lang-v1_0` / `kokoro-en-v0_19`)
Selected curated voice profiles:
* **`af_heart`** — US English, Female *(Default flagship warm expressive voice, Grade A)*
* **`af_bella`** — US English, Female *(Smooth natural alternative, Grade A-)*
* **`bf_emma`** — UK English, Female *(British female, Grade B-)*
* **`bm_george`** — UK English, Male *(British male, Grade C)*

**Configuration Requirements:**
* Bundle/load `model.int8.onnx`, `voices.bin`, `tokens.txt`, `espeak-ng-data/`, and `lexicon-us-en.txt` / `lexicon-gb-en.txt`.
* Map each voice ID cleanly to its exact `SpeakerId` (`sid`) matching the installed `voices.bin` version manifest (`manifest.json` inside the downloaded pack).

### B. Hindi (`hi_IN`) — Piper VITS (`sherpa-onnx`)
* **Recommended Voice Pack:** `vits-piper-hi_IN-priyamvada-medium` (with `pratham` / `rohan` available as male alternatives).
* Runs inside the same `sherpa-onnx` `OfflineTts` API using `espeak-ng-data` for Hindi Devanagari phonemization.

### C. Japanese (`ja_JP`)
* **Primary:** Optional user-imported Japanese VITS + lexicon pack compatible with `sherpa-onnx`.
* **Built-in Fallback:** Android offline `android.speech.tts.TextToSpeech` (if the user has a local OS Japanese voice installed and no ONNX Japanese pack is imported).

---

## 5. Keystroke Autocorrect & Next-Word (`SymSpell + KenLM`)

* **SymSpell:** Edit distance `<= 2`, frequency dictionary (~50k–100k words per language) for <1 ms typo correction and prefix completion.
* **KenLM (3-gram / 4-gram quantized binary `.klm`):** Scores candidate corrections and predicts the next word given the last 2–3 typed words in <3 ms.
* **Local Personalization Overlay:** User-typed non-sensitive words/bigrams stored in a lightweight local frequency table overlay on top of the static dictionary (instant adaptation without retraining).

---

## 6. Model Pack Manifest Format (`model_manifest.json`)

Every downloadable or SAF-imported pack must include a verified manifest so `app` and `:ai` never mismatch `voices.bin` speaker IDs or incompatible architectures:

```json
{
  "id": "qwen3-0.6b-q4km",
  "category": "llm",
  "displayName": "Qwen 3 0.6B (Fast)",
  "version": "1.0.0",
  "license": "Apache-2.0",
  "sha256": "<hex>",
  "minRamMb": 4096,
  "estimatedRamMb": 750,
  "files": [
    { "path": "qwen3-0.6b-q4_k_m.gguf", "sizeBytes": 450000000 }
  ],
  "config": {
    "chatTemplate": "qwen3_no_think",
    "recommendedCtx": 1024
  }
}
```
