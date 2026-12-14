package com.smartrecruit.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Paramètres de l'IA et de ses garde-fous (préfixe app.ai dans application.yml). */
@Component
@ConfigurationProperties(prefix = "app.ai")
public class AiProperties {
    private int maxMessageChars = 2000;
    private int requestsPerMinute = 15;
    private int maxToolCalls = 8;
    private int timeoutSeconds = 60;
    private int historyMessages = 10;
    private int ragTopK = 5;
    private double ragMinScore = 0.40;
    private int chunkChars = 1000;
    private int chunkOverlap = 150;
    private int maxDocChars = 200_000;
    private int pendingActionMinutes = 30;

    public int getMaxMessageChars() { return maxMessageChars; }
    public void setMaxMessageChars(int v) { this.maxMessageChars = v; }
    public int getRequestsPerMinute() { return requestsPerMinute; }
    public void setRequestsPerMinute(int v) { this.requestsPerMinute = v; }
    public int getMaxToolCalls() { return maxToolCalls; }
    public void setMaxToolCalls(int v) { this.maxToolCalls = v; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int v) { this.timeoutSeconds = v; }
    public int getHistoryMessages() { return historyMessages; }
    public void setHistoryMessages(int v) { this.historyMessages = v; }
    public int getRagTopK() { return ragTopK; }
    public void setRagTopK(int v) { this.ragTopK = v; }
    public double getRagMinScore() { return ragMinScore; }
    public void setRagMinScore(double v) { this.ragMinScore = v; }
    public int getChunkChars() { return chunkChars; }
    public void setChunkChars(int v) { this.chunkChars = v; }
    public int getChunkOverlap() { return chunkOverlap; }
    public void setChunkOverlap(int v) { this.chunkOverlap = v; }
    public int getMaxDocChars() { return maxDocChars; }
    public void setMaxDocChars(int v) { this.maxDocChars = v; }
    public int getPendingActionMinutes() { return pendingActionMinutes; }
    public void setPendingActionMinutes(int v) { this.pendingActionMinutes = v; }
}
