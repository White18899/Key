#include "sherpa_stt_bridge.hpp"
#include <android/log.h>

#ifdef LOCALKEY_HAS_SHERPA_ONNX
#include "sherpa-onnx/c-api/c-api.h"
#include <cstring>
#endif

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "LocalKeyNativeStt", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "LocalKeyNativeStt", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "LocalKeyNativeStt", __VA_ARGS__)

namespace localkey {

SherpaSttBridge::~SherpaSttBridge() {
    unloadAll();
}

bool SherpaSttBridge::initVad(const std::string& vadModelPath) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (offlineRecognizer_) {
        SherpaOnnxDestroyOfflineRecognizer(
            reinterpret_cast<const SherpaOnnxOfflineRecognizer*>(offlineRecognizer_)
        );
        offlineRecognizer_ = nullptr;
        cachedWhisperKey_.clear();
    }
    if (vad_) {
        SherpaOnnxDestroyVoiceActivityDetector(
            reinterpret_cast<const SherpaOnnxVoiceActivityDetector*>(vad_)
        );
        vad_ = nullptr;
    }
    SherpaOnnxVadModelConfig cfg;
    std::memset(&cfg, 0, sizeof(cfg));
    cfg.silero_vad.model = vadModelPath.c_str();
    cfg.silero_vad.threshold = 0.35f;
    cfg.silero_vad.min_silence_duration = 0.5f;
    cfg.silero_vad.min_speech_duration = 0.10f;
    cfg.silero_vad.window_size = 512;
    cfg.sample_rate = 16000;
    cfg.num_threads = 1;
    cfg.provider = "cpu";
    vad_ = const_cast<SherpaOnnxVoiceActivityDetector*>(
        SherpaOnnxCreateVoiceActivityDetector(&cfg, 30.0f)
    );
    LOGI("initVad(%s) -> %s", vadModelPath.c_str(), vad_ ? "OK" : "FAILED");
    return vad_ != nullptr;
#else
    (void)vadModelPath;
    return false;
#endif
}

bool SherpaSttBridge::processVad(const float* samples, int numSamples) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (!vad_ || !samples || numSamples <= 0) return false;
    auto* detector = reinterpret_cast<const SherpaOnnxVoiceActivityDetector*>(vad_);
    SherpaOnnxVoiceActivityDetectorAcceptWaveform(detector, samples, numSamples);
    bool detected = SherpaOnnxVoiceActivityDetectorDetected(detector) != 0;
    while (!SherpaOnnxVoiceActivityDetectorEmpty(detector)) {
        SherpaOnnxVoiceActivityDetectorPop(detector);
    }
    return detected;
#else
    (void)samples;
    (void)numSamples;
    return false;
#endif
}

bool SherpaSttBridge::initZipformer(
    const std::string& encoderPath,
    const std::string& decoderPath,
    const std::string& joinerPath,
    const std::string& tokensPath
) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (onlineStream_) {
        SherpaOnnxDestroyOnlineStream(reinterpret_cast<const SherpaOnnxOnlineStream*>(onlineStream_));
        onlineStream_ = nullptr;
    }
    if (onlineRecognizer_) {
        SherpaOnnxDestroyOnlineRecognizer(
            reinterpret_cast<const SherpaOnnxOnlineRecognizer*>(onlineRecognizer_)
        );
        onlineRecognizer_ = nullptr;
    }

    SherpaOnnxOnlineRecognizerConfig cfg;
    std::memset(&cfg, 0, sizeof(cfg));
    cfg.feat_config.sample_rate = 16000;
    cfg.feat_config.feature_dim = 80;
    cfg.model_config.transducer.encoder = encoderPath.c_str();
    cfg.model_config.transducer.decoder = decoderPath.c_str();
    cfg.model_config.transducer.joiner = joinerPath.c_str();
    cfg.model_config.tokens = tokensPath.c_str();
    cfg.model_config.num_threads = 2;
    cfg.model_config.provider = "cpu";
    cfg.model_config.debug = 0;
    cfg.decoding_method = "greedy_search";
    cfg.enable_endpoint = 0;

    onlineRecognizer_ = const_cast<SherpaOnnxOnlineRecognizer*>(
        SherpaOnnxCreateOnlineRecognizer(&cfg)
    );
    if (!onlineRecognizer_) {
        LOGE("initZipformer FAILED (enc=%s)", encoderPath.c_str());
        return false;
    }
    onlineStream_ = const_cast<SherpaOnnxOnlineStream*>(
        SherpaOnnxCreateOnlineStream(reinterpret_cast<const SherpaOnnxOnlineRecognizer*>(onlineRecognizer_))
    );
    LOGI("initZipformer -> %s", onlineStream_ ? "OK" : "STREAM_FAILED");
    return onlineStream_ != nullptr;
#else
    (void)encoderPath;
    (void)decoderPath;
    (void)joinerPath;
    (void)tokensPath;
    return false;
#endif
}

std::string SherpaSttBridge::feedZipformer(const float* samples, int numSamples) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (!onlineRecognizer_ || !onlineStream_ || !samples || numSamples <= 0) return "";
    auto* rec = reinterpret_cast<const SherpaOnnxOnlineRecognizer*>(onlineRecognizer_);
    auto* stream = reinterpret_cast<const SherpaOnnxOnlineStream*>(onlineStream_);
    SherpaOnnxOnlineStreamAcceptWaveform(stream, 16000, samples, numSamples);
    while (SherpaOnnxIsOnlineStreamReady(rec, stream)) {
        SherpaOnnxDecodeOnlineStream(rec, stream);
    }
    const SherpaOnnxOnlineRecognizerResult* res = SherpaOnnxGetOnlineStreamResult(rec, stream);
    std::string text = (res && res->text) ? res->text : "";
    if (res) SherpaOnnxDestroyOnlineRecognizerResult(res);
    return text;
#else
    (void)samples;
    (void)numSamples;
    return "";
#endif
}

std::string SherpaSttBridge::finishZipformer() {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (!onlineRecognizer_ || !onlineStream_) return "";
    auto* rec = reinterpret_cast<const SherpaOnnxOnlineRecognizer*>(onlineRecognizer_);
    auto* stream = reinterpret_cast<const SherpaOnnxOnlineStream*>(onlineStream_);
    SherpaOnnxOnlineStreamInputFinished(stream);
    while (SherpaOnnxIsOnlineStreamReady(rec, stream)) {
        SherpaOnnxDecodeOnlineStream(rec, stream);
    }
    const SherpaOnnxOnlineRecognizerResult* res = SherpaOnnxGetOnlineStreamResult(rec, stream);
    std::string text = (res && res->text) ? res->text : "";
    if (res) SherpaOnnxDestroyOnlineRecognizerResult(res);
    SherpaOnnxDestroyOnlineStream(stream);
    onlineStream_ = const_cast<SherpaOnnxOnlineStream*>(SherpaOnnxCreateOnlineStream(rec));
    return text;
#else
    return "";
#endif
}

std::string SherpaSttBridge::transcribeWhisper(
    const std::string& encoderPath,
    const std::string& decoderPath,
    const std::string& tokensPath,
    const float* samples,
    int numSamples,
    const std::string& language
) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (!samples || numSamples <= 0) return "";
    const std::string key = encoderPath + "|" + decoderPath + "|" + tokensPath + "|" + language;
    if (!offlineRecognizer_ || cachedWhisperKey_ != key) {
        if (offlineRecognizer_) {
            SherpaOnnxDestroyOfflineRecognizer(
                reinterpret_cast<const SherpaOnnxOfflineRecognizer*>(offlineRecognizer_)
            );
            offlineRecognizer_ = nullptr;
            cachedWhisperKey_.clear();
        }
        SherpaOnnxOfflineRecognizerConfig cfg;
        std::memset(&cfg, 0, sizeof(cfg));
        cfg.feat_config.sample_rate = 16000;
        cfg.feat_config.feature_dim = 80;
        cfg.model_config.whisper.encoder = encoderPath.c_str();
        cfg.model_config.whisper.decoder = decoderPath.c_str();
        cfg.model_config.whisper.language = language.c_str();
        cfg.model_config.whisper.task = "transcribe";
        cfg.model_config.tokens = tokensPath.c_str();
        cfg.model_config.num_threads = 4;
        cfg.model_config.provider = "cpu";
        cfg.decoding_method = "greedy_search";

        offlineRecognizer_ = const_cast<SherpaOnnxOfflineRecognizer*>(
            SherpaOnnxCreateOfflineRecognizer(&cfg)
        );
        if (!offlineRecognizer_) {
            LOGE("transcribeWhisper create recognizer FAILED (enc=%s)", encoderPath.c_str());
            return "";
        }
        cachedWhisperKey_ = key;
        LOGW("transcribeWhisper cached recognizer (%s)", encoderPath.c_str());
    }

    float peakAbs = 0.0f;
    for (int i = 0; i < numSamples; ++i) {
        float a = samples[i] < 0.0f ? -samples[i] : samples[i];
        if (a > peakAbs) peakAbs = a;
    }

    auto* rec = reinterpret_cast<const SherpaOnnxOfflineRecognizer*>(offlineRecognizer_);
    const SherpaOnnxOfflineStream* stream = SherpaOnnxCreateOfflineStream(rec);
    SherpaOnnxAcceptWaveformOffline(stream, 16000, samples, numSamples);
    SherpaOnnxDecodeOfflineStream(rec, stream);
    const SherpaOnnxOfflineRecognizerResult* res = SherpaOnnxGetOfflineStreamResult(stream);
    std::string text = (res && res->text) ? res->text : "";
    if (res) SherpaOnnxDestroyOfflineRecognizerResult(res);
    SherpaOnnxDestroyOfflineStream(stream);
    LOGW("transcribeWhisper samples=%d peak=%.4f text='%s'", numSamples, peakAbs, text.c_str());
    return text;
#else
    (void)encoderPath;
    (void)decoderPath;
    (void)tokensPath;
    (void)samples;
    (void)numSamples;
    (void)language;
    return "";
#endif
}

void SherpaSttBridge::unloadAll() {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_SHERPA_ONNX
    if (onlineStream_) {
        SherpaOnnxDestroyOnlineStream(reinterpret_cast<const SherpaOnnxOnlineStream*>(onlineStream_));
        onlineStream_ = nullptr;
    }
    if (onlineRecognizer_) {
        SherpaOnnxDestroyOnlineRecognizer(
            reinterpret_cast<const SherpaOnnxOnlineRecognizer*>(onlineRecognizer_)
        );
        onlineRecognizer_ = nullptr;
    }
    if (offlineRecognizer_) {
        SherpaOnnxDestroyOfflineRecognizer(
            reinterpret_cast<const SherpaOnnxOfflineRecognizer*>(offlineRecognizer_)
        );
        offlineRecognizer_ = nullptr;
        cachedWhisperKey_.clear();
    }
    if (vad_) {
        SherpaOnnxDestroyVoiceActivityDetector(
            reinterpret_cast<const SherpaOnnxVoiceActivityDetector*>(vad_)
        );
        vad_ = nullptr;
    }
#endif
}

} // namespace localkey
