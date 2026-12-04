# LocalKey — Fully Local, Open-Source AI Keyboard for Android

**LocalKey** is an open-source, 100% offline Android keyboard (`InputMethodService`) powered by on-device AI for grammar correction, smart reply suggestions, tone rewriting, streaming voice-to-text (VTT), and neural text-to-speech (TTS) — with **zero network access** (`android.permission.INTERNET` omitted).

---

## Core Design Principles

1. **Verifiably Offline:** No `INTERNET` permission in the keyboard app. Models are imported locally via Android's Storage Access Framework (SAF) or installed via an optional, separate model-pack companion.
2. **Zero Keystroke Lag:** Classic typing, swipe/cursor control, and **SymSpell + KenLM** autocorrect/next-word prediction run in the main IME process under a `<16 ms` frame budget. Heavy AI models never block keypresses.
3. **Isolated Memory Lifecycle:** All neural models run in a dedicated `:ai` service process with a **single-heavy-model lock**, lazy loading, and automatic idle unloading to keep an 8 GB RAM phone smooth.
4. **Pure FOSS Core:** Codebase and default models (`Qwen 3`, `Whisper`, `Zipformer`, `Silero VAD`, `Kokoro-82M`, `Piper`, `SymSpell`, `KenLM`, `llama.cpp`, `sherpa-onnx`) use OSI-approved open licenses (`Apache-2.0` / `MIT` / `BSD`).
5. **Privacy-First Local Storage:** Optional local history is **compressed first (`Zstd` / `GZIP`) and encrypted (`AES-256-GCM` via Android Keystore)**, while passwords, OTPs, and incognito fields are strictly excluded.

---

## Target Hardware Baseline

* **Primary Reference Device:** iQOO Neo 10R (Snapdragon 8s Gen 3, 8 GB RAM, 128 GB UFS storage, `arm64-v8a`)
* **Minimum Supported Tier:** Android 10+ (API 29+), `arm64-v8a`, 4–6 GB RAM (using `Qwen 3 0.6B` + `Zipformer` + `Piper`)
* **Recommended Tier:** 8 GB+ RAM (supports switching between `Qwen 3 0.6B` Fast Mode and `Qwen 3 1.7B` Quality Mode, plus `Whisper small`)

---

## Documentation Index

| Document | Scope |
| :--- | :--- |
| [ARCHITECTURE.md](docs/ARCHITECTURE.md) | Multi-module structure, `:ime` vs. `:ai` process isolation, IPC, memory/thermal guardrails, audio pipeline |
| [MODELS.md](docs/MODELS.md) | Model lineup (`Qwen 3`, `Zipformer`, `Whisper small`, `Silero VAD`, `Kokoro-82M`, `Piper`, `SymSpell+KenLM`), TTS routing, prompt & JSON specs |
| [STORAGE_PRIVACY.md](docs/STORAGE_PRIVACY.md) | TTS auto-clear cache, compressed + encrypted local history types, exclusion rules, pruning, SAF model import |
| [IMPLEMENTATION_PLAN.md](docs/IMPLEMENTATION_PLAN.md) | Phased roadmap (Phases 0–6), deliverables, on-device benchmarks, and acceptance criteria |
| [THIRD_PARTY_BUILD.md](docs/THIRD_PARTY_BUILD.md) | Steps to link `llama.cpp`, `sherpa-onnx`, Android NDK, and CMake for native `arm64-v8a` builds |

## License

Apache-2.0 — see [LICENSE](LICENSE) and [NOTICE](NOTICE).
