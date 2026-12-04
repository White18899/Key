package com.localkey.ai;

interface ITextAiCallback {
    void onTokenChunk(String token);
    void onCompleted(String fullText);
    void onError(int code, String message);
}
