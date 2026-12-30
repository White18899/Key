#include "llama_bridge.hpp"

#ifdef LOCALKEY_HAS_LLAMA_CPP
#include "llama.h"
#include <algorithm>
#endif

namespace localkey {

LlamaBridge::~LlamaBridge() {
    unloadModel();
}

bool LlamaBridge::loadModel(const std::string& modelPath, int nCtx, int nThreads) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (model_ && loadedPath_ == modelPath) {
        return true;
    }

#ifdef LOCALKEY_HAS_LLAMA_CPP
    if (ctx_) {
        llama_free(reinterpret_cast<llama_context*>(ctx_));
        ctx_ = nullptr;
    }
    if (model_) {
        llama_model_free(reinterpret_cast<llama_model*>(model_));
        model_ = nullptr;
    }

    llama_backend_init();
    llama_model_params mparams = llama_model_default_params();

    llama_model* model = llama_model_load_from_file(modelPath.c_str(), mparams);
    if (!model) {
        loadedPath_.clear();
        return false;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(nCtx > 0 ? nCtx : 1024);
    cparams.n_threads = nThreads > 0 ? nThreads : 4;
    cparams.n_threads_batch = cparams.n_threads;

    llama_context* ctx = llama_init_from_model(model, cparams);
    if (!ctx) {
        llama_model_free(model);
        loadedPath_.clear();
        return false;
    }

    model_ = model;
    ctx_ = ctx;
    loadedPath_ = modelPath;
    return true;
#else
    (void)modelPath;
    (void)nCtx;
    (void)nThreads;
    return false;
#endif
}

void LlamaBridge::unloadModel() {
    std::lock_guard<std::mutex> lock(mutex_);
    cancelRequested_.store(true);
#ifdef LOCALKEY_HAS_LLAMA_CPP
    if (ctx_) {
        llama_free(reinterpret_cast<llama_context*>(ctx_));
        ctx_ = nullptr;
    }
    if (model_) {
        llama_model_free(reinterpret_cast<llama_model*>(model_));
        model_ = nullptr;
    }
#endif
    loadedPath_.clear();
}

bool LlamaBridge::isLoaded() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return model_ != nullptr && ctx_ != nullptr;
}

void LlamaBridge::cancelGeneration() {
    cancelRequested_.store(true);
}

std::string LlamaBridge::generate(
    const std::string& prompt,
    int maxTokens,
    float temperature,
    const std::vector<std::string>& stopSequences,
    const std::function<void(const std::string&)>& onToken
) {
    std::lock_guard<std::mutex> lock(mutex_);
    cancelRequested_.store(false);

#ifdef LOCALKEY_HAS_LLAMA_CPP
    auto* model = reinterpret_cast<llama_model*>(model_);
    auto* ctx = reinterpret_cast<llama_context*>(ctx_);
    if (!model || !ctx) {
        return "";
    }

    const llama_vocab* vocab = llama_model_get_vocab(model);
    std::vector<llama_token> tokens(prompt.size() + 32);
    const int nTokens = llama_tokenize(
        vocab,
        prompt.c_str(),
        static_cast<int32_t>(prompt.size()),
        tokens.data(),
        static_cast<int32_t>(tokens.size()),
        true,
        true
    );
    if (nTokens <= 0) {
        return "";
    }
    tokens.resize(nTokens);

    llama_memory_clear(llama_get_memory(ctx), true);
    llama_batch batch = llama_batch_get_one(tokens.data(), static_cast<int32_t>(tokens.size()));
    if (llama_decode(ctx, batch) != 0) {
        return "";
    }

    llama_sampler* sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(
        sampler,
        llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.05f, 0.0f, 0.0f)
    );
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(50));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string output;
    char pieceBuf[256];
    const int limit = maxTokens > 0 ? maxTokens : 128;

    for (int step = 0; step < limit; ++step) {
        if (cancelRequested_.load()) break;
        const llama_token nextId = llama_sampler_sample(sampler, ctx, -1);
        if (llama_vocab_is_eog(vocab, nextId)) break;

        const int len = llama_token_to_piece(vocab, nextId, pieceBuf, sizeof(pieceBuf), 0, true);
        if (len > 0) {
            std::string piece(pieceBuf, len);
            output.append(piece);
            bool hitStop = false;
            for (const auto& stop : stopSequences) {
                if (!stop.empty()) {
                    size_t pos = output.find(stop);
                    if (pos != std::string::npos) {
                        output.resize(pos);
                        hitStop = true;
                        break;
                    }
                }
            }
            if (hitStop) break;
            if (onToken) onToken(piece);
        }

        llama_token nextToken = nextId;
        llama_batch nextBatch = llama_batch_get_one(&nextToken, 1);
        if (llama_decode(ctx, nextBatch) != 0) break;
    }

    llama_sampler_free(sampler);
    return output;
#else
    (void)prompt;
    (void)maxTokens;
    (void)temperature;
    (void)stopSequences;
    (void)onToken;
    return "";
#endif
}

} // namespace localkey
