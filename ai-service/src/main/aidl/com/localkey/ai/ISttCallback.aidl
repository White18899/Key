package com.localkey.ai;

interface ISttCallback {
    void onSpeechStateChanged(boolean speaking);
    void onPartialText(String text);
    void onFinalText(String text);
    void onError(int code, String message);
}
