#pragma once

#include <mutex>
#include <string>

namespace localkey {

/**
 * Thread-safe C++ wrapper around Telegram's Rust TinyASR library (`libtinyasr.a`).
 * Streams 16 kHz mono float audio through `tinyasr_session`, pinning execution to the
 * device's high-capacity CPU cores and returning UTF-8 JSON event arrays.
 */
class TinyAsrBridge {
public:
    ~TinyAsrBridge();

    bool startSession(
        const std::string& tzfPath,
        const std::string& vadPath,
        const std::string& lang
    );

    std::string pushAudio(const float* samples, int numSamples);
    std::string finishSession();
    void unload();

private:
    bool ensureModelsLocked(const std::string& tzfPath, const std::string& vadPath);
    void freeSessionLocked();

    mutable std::mutex mutex_;
    void* models_ = nullptr;
    void* session_ = nullptr;
    std::string cachedModelKey_;
};

} // namespace localkey
