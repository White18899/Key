package com.localkey.ai;

interface ITtsCallback {
    void onPlaybackStarted();
    void onPlaybackFinished();
    void onError(int code, String message);
}
