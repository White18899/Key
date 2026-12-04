package com.localkey.ai;

interface ITtsCallback {
    void onProgress(String phase, int currentSegment, int totalSegments, String segmentText);
    void onPlaybackStarted();
    void onPlaybackFinished();
    void onError(int code, String message);
}
