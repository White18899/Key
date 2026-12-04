#include "sherpa_tts_bridge.hpp"

#ifdef LOCALKEY_HAS_SHERPA_ONNX
#include "sherpa-onnx/c-api/c-api.h"
#include <cstring>
#endif

namespace localkey {

SherpaTtsBridge::~SherpaTtsBridge() {
    unload();
}

bool SherpaTtsBridge::initKokoro(
    const std::string& modelPath,
    const std::string& voicesPath,
    const std::string& tokensPath,
    const std::string& dataDir,
    const std::string& lexiconPaths
) {
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string key = "kokoro:" + modelPath + "|" + voicesPath + "|" + lexiconPaths;
    if (tts_ && activeKey_ == key) {
        return true;
    }

#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (tts_) {
        SherpaOnnxDestroyOfflineTts(reinterpret_cast<const SherpaOnnxOfflineTts*>(tts_));
        tts_ = nullptr;
    }

    SherpaOnnxOfflineTtsConfig cfg;
    std::memset(&cfg, 0, sizeof(cfg));
    cfg.model.kokoro.model = modelPath.c_str();
    cfg.model.kokoro.voices = voicesPath.c_str();
    cfg.model.kokoro.tokens = tokensPath.c_str();
    cfg.model.kokoro.data_dir = dataDir.c_str();
    cfg.model.kokoro.lexicon = lexiconPaths.c_str();
    cfg.model.kokoro.length_scale = 1.0f;
    cfg.model.num_threads = 2;
    cfg.model.provider = "cpu";
    cfg.max_num_sentences = 1;

    tts_ = const_cast<SherpaOnnxOfflineTts*>(SherpaOnnxCreateOfflineTts(&cfg));
    if (!tts_) {
        activeKey_.clear();
        return false;
    }
    activeKey_ = key;
    return true;
#else
    (void)modelPath;
    (void)voicesPath;
    (void)tokensPath;
    (void)dataDir;
    (void)lexiconPaths;
    return false;
#endif
}

bool SherpaTtsBridge::initPiperVits(
    const std::string& modelPath,
    const std::string& tokensPath,
    const std::string& dataDir,
    const std::string& lexiconPath
) {
    std::lock_guard<std::mutex> lock(mutex_);
    const std::string key = "vits:" + modelPath;
    if (tts_ && activeKey_ == key) {
        return true;
    }

#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (tts_) {
        SherpaOnnxDestroyOfflineTts(reinterpret_cast<const SherpaOnnxOfflineTts*>(tts_));
        tts_ = nullptr;
    }

    SherpaOnnxOfflineTtsConfig cfg;
    std::memset(&cfg, 0, sizeof(cfg));
    cfg.model.vits.model = modelPath.c_str();
    cfg.model.vits.tokens = tokensPath.c_str();
    cfg.model.vits.data_dir = dataDir.c_str();
    cfg.model.vits.lexicon = lexiconPath.c_str();
    cfg.model.vits.length_scale = 1.0f;
    cfg.model.num_threads = 2;
    cfg.model.provider = "cpu";
    cfg.max_num_sentences = 1;

    tts_ = const_cast<SherpaOnnxOfflineTts*>(SherpaOnnxCreateOfflineTts(&cfg));
    if (!tts_) {
        activeKey_.clear();
        return false;
    }
    activeKey_ = key;
    return true;
#else
    (void)modelPath;
    (void)tokensPath;
    (void)dataDir;
    (void)lexiconPath;
    return false;
#endif
}

SynthesizedAudio SherpaTtsBridge::generate(const std::string& text, int speakerId, float speed) {
    std::lock_guard<std::mutex> lock(mutex_);
    SynthesizedAudio out;
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (!tts_ || text.empty()) return out;
    auto* engine = reinterpret_cast<const SherpaOnnxOfflineTts*>(tts_);
    const SherpaOnnxGeneratedAudio* audio = SherpaOnnxOfflineTtsGenerate(
        engine,
        text.c_str(),
        speakerId,
        speed > 0.0f ? speed : 1.0f
    );
    if (!audio) return out;
    out.sampleRate = audio->sample_rate > 0 ? audio->sample_rate : 24000;
    if (audio->samples && audio->n > 0) {
        out.samples.assign(audio->samples, audio->samples + audio->n);
    }
    SherpaOnnxDestroyOfflineTtsGeneratedAudio(audio);
#else
    (void)text;
    (void)speakerId;
    (void)speed;
#endif
    return out;
}

void SherpaTtsBridge::unload() {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (tts_) {
        SherpaOnnxDestroyOfflineTts(reinterpret_cast<const SherpaOnnxOfflineTts*>(tts_));
        tts_ = nullptr;
    }
#endif
    activeKey_.clear();
}

} // namespace localkey
