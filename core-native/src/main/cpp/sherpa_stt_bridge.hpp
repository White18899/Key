#pragma once

#include <mutex>
#include <string>
#include <vector>

namespace localkey {

/**
 * Thread-safe C++ wrapper around sherpa-onnx for Silero VAD,
 * streaming Zipformer OnlineRecognizer, and batch Whisper OfflineRecognizer.
 */
class SherpaSttBridge {
public:
    ~SherpaSttBridge();

    bool initVad(const std::string& vadModelPath);
    bool processVad(const float* samples, int numSamples);

    bool initZipformer(
        const std::string& encoderPath,
        const std::string& decoderPath,
        const std::string& joinerPath,
        const std::string& tokensPath
    );
    std::string feedZipformer(const float* samples, int numSamples);
    std::string finishZipformer();

    std::string transcribeWhisper(
        const std::string& encoderPath,
        const std::string& decoderPath,
        const std::string& tokensPath,
        const float* samples,
        int numSamples,
        const std::string& language
    );

    std::string transcribeOfflineTransducer(
        const std::string& encoderPath,
        const std::string& decoderPath,
        const std::string& joinerPath,
        const std::string& tokensPath,
        const std::string& modelType,
        const float* samples,
        int numSamples
    );

    void unloadAll();

private:
    std::string runOfflineLocked(const void* recPtr, const float* samples, int numSamples, const char* tag);
    mutable std::mutex mutex_;
    void* vad_ = nullptr;
    void* onlineRecognizer_ = nullptr;
    void* onlineStream_ = nullptr;
    void* offlineRecognizer_ = nullptr;
    std::string cachedOfflineKey_;
};

} // namespace localkey
