#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif

#include "tinyasr_bridge.hpp"
#include <android/log.h>
#include <algorithm>
#include <cstdio>
#include <cstring>

#ifdef __ANDROID__
#include <sched.h>
#endif

#ifdef LOCALKEY_HAS_TINYASR
#include "tinyasr.h"
#endif

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "LocalKeyTinyAsr", __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, "LocalKeyTinyAsr", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "LocalKeyTinyAsr", __VA_ARGS__)

namespace {

int pinThreadToBigCores() {
#ifdef __ANDROID__
    int cap[CPU_SETSIZE] = {0};
    int n = 0;
    int maxCap = 0;
    for (; n < CPU_SETSIZE; ++n) {
        char path[64];
        std::snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE* f = std::fopen(path, "r");
        if (!f) break;
        if (std::fscanf(f, "%d", &cap[n]) != 1) {
            cap[n] = 0;
        }
        std::fclose(f);
        if (cap[n] > maxCap) maxCap = cap[n];
    }
    if (maxCap <= 0 || n <= 0) return 0;

    cpu_set_t set;
    CPU_ZERO(&set);
    int bigCount = 0;
    for (int i = 0; i < n; ++i) {
        if (cap[i] * 10 >= maxCap * 9) {
            CPU_SET(i, &set);
            ++bigCount;
        }
    }
    if (bigCount > 0) {
        sched_setaffinity(0, sizeof(set), &set);
    }
    return bigCount;
#else
    return 0;
#endif
}

} // namespace

namespace localkey {

TinyAsrBridge::~TinyAsrBridge() {
    unload();
}

void TinyAsrBridge::freeSessionLocked() {
#ifdef LOCALKEY_HAS_TINYASR
    if (session_) {
        tinyasr_session_free(reinterpret_cast<tinyasr_session*>(session_));
        session_ = nullptr;
    }
#endif
}

bool TinyAsrBridge::ensureModelsLocked(const std::string& tzfPath, const std::string& vadPath) {
#ifdef LOCALKEY_HAS_TINYASR
    const std::string key = tzfPath + "|" + vadPath;
    if (models_ && cachedModelKey_ == key) {
        return true;
    }
    freeSessionLocked();
    if (models_) {
        tinyasr_free(reinterpret_cast<tinyasr_models*>(models_));
        models_ = nullptr;
        cachedModelKey_.clear();
    }
    char err[512] = {0};
    tinyasr_models* loaded = tinyasr_load_file(tzfPath.c_str(), vadPath.c_str(), err, sizeof(err));
    if (!loaded) {
        LOGE("tinyasr_load_file FAILED (tzf=%s, vad=%s): %s", tzfPath.c_str(), vadPath.c_str(), err);
        return false;
    }
    int bigCores = pinThreadToBigCores();
    uint32_t threads = static_cast<uint32_t>(std::clamp(bigCores > 0 ? bigCores : 2, 1, 4));
    tinyasr_set_threads(loaded, threads);
    models_ = loaded;
    cachedModelKey_ = key;
    LOGI("tinyasr loaded v%u (langs=%u, bigCores=%d, threads=%u): %s",
         tinyasr_version(), tinyasr_lang_count(loaded), bigCores, threads, tzfPath.c_str());
    return true;
#else
    (void)tzfPath;
    (void)vadPath;
    return false;
#endif
}

bool TinyAsrBridge::startSession(
    const std::string& tzfPath,
    const std::string& vadPath,
    const std::string& lang
) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_TINYASR
    pinThreadToBigCores();
    if (!ensureModelsLocked(tzfPath, vadPath)) {
        return false;
    }
    freeSessionLocked();
    auto* m = reinterpret_cast<tinyasr_models*>(models_);

    const char* reqLang = lang.empty() ? tinyasr_lang(m, 0) : lang.c_str();
    char err[512] = {0};
    tinyasr_session* s = tinyasr_session_new(m, reqLang, nullptr, 0, 0, err, sizeof(err));
    if (!s && tinyasr_lang_count(m) > 0) {
        const char* fallback = tinyasr_lang(m, 0);
        if (fallback && (!reqLang || std::strcmp(fallback, reqLang) != 0)) {
            LOGW("tinyasr_session_new fallback '%s' -> '%s' (%s)",
                 reqLang ? reqLang : "", fallback, err);
            std::memset(err, 0, sizeof(err));
            s = tinyasr_session_new(m, fallback, nullptr, 0, 0, err, sizeof(err));
        }
    }
    if (!s) {
        LOGE("tinyasr_session_new FAILED (lang=%s): %s", reqLang ? reqLang : "", err);
        return false;
    }
    session_ = s;
    LOGI("tinyasr session started lang=%s chunkMs=%u",
         tinyasr_session_lang(s) ? tinyasr_session_lang(s) : "",
         tinyasr_chunk_ms(m));
    return true;
#else
    (void)tzfPath;
    (void)vadPath;
    (void)lang;
    return false;
#endif
}

std::string TinyAsrBridge::pushAudio(const float* samples, int numSamples) {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_TINYASR
    if (!session_ || !samples || numSamples <= 0) return "";
    auto* s = reinterpret_cast<tinyasr_session*>(session_);
    const char* json = tinyasr_session_push(s, samples, static_cast<size_t>(numSamples));
    return json ? std::string(json) : "";
#else
    (void)samples;
    (void)numSamples;
    return "";
#endif
}

std::string TinyAsrBridge::finishSession() {
    std::lock_guard<std::mutex> lock(mutex_);
#ifdef LOCALKEY_HAS_TINYASR
    if (!session_) return "";
    auto* s = reinterpret_cast<tinyasr_session*>(session_);
    const char* json = tinyasr_session_finish(s);
    std::string out = json ? std::string(json) : "";
    freeSessionLocked();
    return out;
#else
    return "";
#endif
}

void TinyAsrBridge::unload() {
    std::lock_guard<std::mutex> lock(mutex_);
    freeSessionLocked();
#ifdef LOCALKEY_HAS_TINYASR
    if (models_) {
        tinyasr_free(reinterpret_cast<tinyasr_models*>(models_));
        models_ = nullptr;
        cachedModelKey_.clear();
    }
#endif
}

} // namespace localkey
