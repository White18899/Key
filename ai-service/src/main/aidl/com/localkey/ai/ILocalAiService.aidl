package com.localkey.ai;

import com.localkey.ai.ITextAiCallback;
import com.localkey.ai.ISttCallback;
import com.localkey.ai.ITtsCallback;

interface ILocalAiService {
    void setLlmProfile(String profileId);
    String getActiveLlmProfile();
    String getStatusSummary();

    void fixGrammar(String text, ITextAiCallback callback);
    void suggestReplies(String incomingMessage, String currentDraft, ITextAiCallback callback);
    void rewriteTone(String text, String tone, ITextAiCallback callback);

    void startListening(String sttMode, ISttCallback callback);
    void stopListening();

    void speakText(String text, String voiceId, ITtsCallback callback);
    void stopSpeaking();

    void unloadAllModels();
}
