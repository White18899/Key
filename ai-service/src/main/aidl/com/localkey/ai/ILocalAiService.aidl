package com.localkey.ai;

import com.localkey.ai.ITextAiCallback;
import com.localkey.ai.ISttCallback;
import com.localkey.ai.ITtsCallback;

interface ILocalAiService {
    void setLlmProfile(String profileId);
    String getActiveLlmProfile();
    void setAutoAdaptiveEnabled(boolean enabled);
    boolean isAutoAdaptiveEnabled();
    boolean isLlmModelInstalled(String profileId);
    String getLoadedModelsSummary();
    String getStatusSummary();

    void fixGrammar(String text, ITextAiCallback callback);
    void suggestReplies(String incomingMessage, String currentDraft, ITextAiCallback callback);
    void rewriteTone(String text, String tone, ITextAiCallback callback);
    void simplifyText(String text, ITextAiCallback callback);
    void answerAssistantQuery(String query, String subMode, ITextAiCallback callback);
    void cancelTextGeneration();

    void startListening(String sttMode, ISttCallback callback);
    void stopListening();
    boolean isSttPackInstalled(String packId);

    void speakText(String text, String voiceId, ITtsCallback callback);
    void speakTextAtSpeed(String text, String voiceId, float speed, ITtsCallback callback);
    void stopSpeaking();
    boolean isTtsPackInstalled(String packId);

    void unloadAllModels();
}
