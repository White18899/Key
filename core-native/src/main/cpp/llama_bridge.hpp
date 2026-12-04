#pragma once

#include <atomic>
#include <functional>
#include <mutex>
#include <string>
#include <vector>

namespace localkey {

/**
 * Thread-safe wrapper around llama.cpp for Qwen 3 (0.6B / 1.7B GGUF).
 * Compiles with full llama.cpp support when LOCALKEY_HAS_LLAMA_CPP=1,
 * or cleanly reports unlinked runtime in Phase 0/NDK-pending builds.
 */
class LlamaBridge {
public:
    ~LlamaBridge();

    bool loadModel(const std::string& modelPath, int nCtx, int nThreads);
    void unloadModel();
    bool isLoaded() const;
    void cancelGeneration();

    std::string generate(
        const std::string& prompt,
        int maxTokens,
        float temperature,
        const std::vector<std::string>& stopSequences,
        const std::function<void(const std::string&)>& onToken
    );

private:
    mutable std::mutex mutex_;
    std::atomic<bool> cancelRequested_{false};
    void* model_ = nullptr;
    void* ctx_ = nullptr;
    std::string loadedPath_;
};

} // namespace localkey
