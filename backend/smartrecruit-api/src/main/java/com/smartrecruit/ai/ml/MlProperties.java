package com.smartrecruit.ai.ml;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Paramètres du service ML (préfixe app.ml). Valeurs par défaut adaptées au développement local ; en Docker,
 * docker-compose fournit APP_ML_BASE_URL=http://ml-service:8000 et APP_ML_API_KEY.
 */
@Component
@ConfigurationProperties(prefix = "app.ml")
public class MlProperties {
    private String baseUrl = "http://localhost:8000";
    private String apiKey = "";
    private int timeoutSeconds = 20;
    private int resumeChars = 30_000;
    private int batchSize = 50;
    private int maxJobApplications = 100;

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String v) { this.baseUrl = v; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String v) { this.apiKey = v; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int v) { this.timeoutSeconds = v; }
    public int getResumeChars() { return resumeChars; }
    public void setResumeChars(int v) { this.resumeChars = v; }
    public int getBatchSize() { return batchSize; }
    public void setBatchSize(int v) { this.batchSize = v; }
    public int getMaxJobApplications() { return maxJobApplications; }
    public void setMaxJobApplications(int v) { this.maxJobApplications = v; }
}
