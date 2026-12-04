package com.localkey.ai;

interface ISttCallback {
    void onAudioLevel(float rms);
    void onSpeechStateChanged(boolean speaking);
    void onPartialText(String text);
    void onFinalText(String text);
    void onError(int code, String message);
}
