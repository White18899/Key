# Storage, Caching & Privacy Specification

This document defines LocalKey's **zero-network guarantee**, **TTS auto-clear cache**, **compressed + encrypted local history**, and **strict data-exclusion rules**.

---

## 1. Zero-Network Privacy Guarantee

* **No `INTERNET` Permission:** The keyboard APK (`app` + `ime` + `ai-service`) omits `android.permission.INTERNET` and `ACCESS_NETWORK_STATE` in `AndroidManifest.xml`. This is verifiable via `aapt dump permissions` and F-Droid scanners.
* **Model Acquisition Without Network Permissions in the Keyboard:**
  * **Method 1 (Primary):** User downloads verified `.gguf` / `.onnx` packs via browser or an optional separate FOSS downloader companion app, and imports them via Android's **Storage Access Framework (SAF)** (`ACTION_OPEN_DOCUMENT` / `ACTION_OPEN_DOCUMENT_TREE`).
  * **Method 2 (Starter Bundle):** Bundle tiny non-LLM assets (SymSpell dictionaries + Silero VAD, ~10–15 MB) so the keyboard works immediately on first install.
* **Minimal Runtime Permissions:**
  * `RECORD_AUDIO`: Requested strictly just-in-time when the user taps the Mic button.
  * `VIBRATE`: Optional haptic feedback.

---

## 2. Auto-Clear Cache for TTS (`TtsCacheCleaner`)

LocalKey prevents synthesized speech audio from accumulating on the device's 128 GB storage or leaking spoken drafts.

### Layer 1: Zero-Disk Streaming (Default Behavior)
* `sherpa-onnx` generates audio chunks directly into an in-memory ring buffer consumed by `android.media.AudioTrack` (`MODE_STREAM`).
* **No temporary `.wav` or `.pcm` files are written to flash storage** during normal playback.

### Layer 2: Short-Lived Replay Cache (Optional "Replay Last Spoken" Feature)
If the user enables **"Allow Replay Last TTS"**:
* Temporary audio files are stored **only** in `context.cacheDir/tts/` (never external storage or media store).
* **Automatic Purge Triggers:**
  1. **Immediate TTL Expiry:** Delete any cached TTS file older than **15 minutes** (configurable: *Immediate on hide / 15 min / 60 min*).
  2. **Screen Lock / Keyboard Hide:** Register `ACTION_SCREEN_OFF` and `onFinishInputView()` hooks to purge `cacheDir/tts/` automatically after a short grace period (e.g., 60s after keyboard closes).
  3. **LRU Size Cap:** Hard cap at **25 MB** max; oldest entries are evicted immediately before writing a new item.
  4. **Manual Purge:** One-tap **"Clear TTS Cache"** button in Settings.

---

## 3. Compressed & Encrypted Local History

### A. Supported History Types (Individually Toggleable)

| Type Key | What It Stores | Default State | Default TTL | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `CLIPBOARD` | Copied text snippets (pin supported) | Enabled | 24 hours (unpinned) | Multi-item clipboard & smart-reply context |
| `VTT` | Completed voice-to-text transcripts | Enabled | 7 days | Re-insert dictation if target app dropped focus |
| `AI_EDIT` | Before & after text from Grammar/Rewrite | Enabled | 7 days | "Undo AI Edit" across apps / reuse phrasing |
| `TYPED` | Completed non-sensitive message drafts | **Disabled** (opt-in) | 24 hours | Draft recovery if an app crashes while typing |
| `NGRAM_STATS` | Word & bigram frequency counts (no sentences) | Enabled | Rolling cap (max 25k terms) | Personalizes SymSpell + KenLM predictions |

### B. Mandatory Exclusion Rules (Never Stored, Never Sent to AI)
History recording, AI context reading, clipboard capture, and N-gram learning are **strictly bypassed** whenever any of the following is true:
1. `EditorInfo.inputType` contains any sensitive variation:
   * `TYPE_TEXT_VARIATION_PASSWORD`
   * `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`
   * `TYPE_TEXT_VARIATION_WEB_PASSWORD`
   * `TYPE_NUMBER_VARIATION_PASSWORD`
2. `EditorInfo.imeOptions` includes `IME_FLAG_NO_PERSONALIZED_LEARNING` (used by browser incognito/private tabs and privacy-focused apps).
3. User enables **Incognito Mode** directly from the keyboard toolbar.
4. Clipboard item is flagged by Android 13+ as sensitive (`ClipDescription.EXTRA_IS_SENSITIVE == true`, e.g., passwords copied from password managers) — auto-masked and never persisted to disk.

### C. Compression + Encryption Pipeline

> **Critical Rule:** Always **compress before encrypting**. Encrypted ciphertext has maximum entropy and cannot be compressed afterward.

```text
Plaintext UTF-8 Payload
   │
   ▼  1. Compress (Zstd level 3 via zstd-jni, or built-in Deflate/GZIP fallback)
      -> Typically reduces text payload size by 70%–85%
   │
   ▼  2. Encrypt (AES-256-GCM using Android Keystore hardware-backed SecretKey)
      -> Generates unique 12-byte IV + authentication tag per record
   │
   ▼  3. Persist to Room / SQLite BLOB column
```

### D. SQLite Schema & Auto-Pruning

```sql
CREATE TABLE local_history (
    id TEXT PRIMARY KEY NOT NULL,
    entry_type TEXT NOT NULL,         -- 'CLIPBOARD' | 'VTT' | 'AI_EDIT' | 'TYPED'
    created_at INTEGER NOT NULL,
    expires_at INTEGER NOT NULL,
    is_pinned INTEGER NOT NULL DEFAULT 0,
    content_hash TEXT NOT NULL,       -- SHA-256 of normalized text for deduplication
    compression_codec TEXT NOT NULL,  -- 'zstd' | 'gzip'
    iv BLOB NOT NULL,                 -- 12-byte AES-GCM IV
    payload_blob BLOB NOT NULL        -- AES-256-GCM(Compress(UTF-8 JSON/Text))
);

CREATE INDEX idx_history_type_created ON local_history(entry_type, created_at DESC);
CREATE INDEX idx_history_expires ON local_history(expires_at);
```

* **Row Caps & Pruning:**
  * Max rows per category (e.g., `CLIPBOARD`: 100, `VTT`: 200, `AI_EDIT`: 200, `TYPED`: 100).
  * Daily `WorkManager` job (plus lightweight check on keyboard close) deletes rows where `expires_at < now AND is_pinned = 0`.
  * Runs SQLite `PRAGMA incremental_vacuum` / `VACUUM` whenever deleted rows exceed a threshold so disk space is reclaimed.
* **One-Tap Wipe:** Settings provides **"Clear History by Type"** and **"Panic Wipe All Local Data"** (which also rotates/deletes the Android Keystore key).
