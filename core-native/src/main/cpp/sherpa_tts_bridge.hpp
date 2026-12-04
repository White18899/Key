#pragma once

#include <mutex>
#include <string>
#include <vector>

namespace localkey {

struct SynthesizedAudio {
    std::vector<float> samples;
    int sampleRate = 24000;
};

/**
 * Thread-safe C++ wrapper around sherpa-onnx OfflineTts supporting
 * Kokoro-82M (English US/UK) and Piper VITS (Hindi).
 */
class SherpaTtsBridge {
public:
    ~SherpaTtsBridge();

    bool initKokoro(
        const std::string& modelPath,
        const std::string& voicesPath,
        const std::string& tokensPath,
        const std::string& dataDir,
        const std::string& lexiconPaths
    );

    bool initPiperVits(
        const std::string& modelPath,
        const std::string& tokensPath,
        const std::string& dataDir,
        const std::string& lexiconPath
    );

    SynthesizedAudio generate(const std::string& text, int speakerId, float speed);
    void unload();

private:
    mutable std::mutex mutex_;
    void* tts_ = nullptr;
    std::string activeKey_;
};

} // namespace localkey
