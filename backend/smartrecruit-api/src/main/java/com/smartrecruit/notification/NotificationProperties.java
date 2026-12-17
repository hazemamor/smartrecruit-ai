package com.smartrecruit.notification;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Paramètres des notifications (préfixe app.notifications). L'SMTP lui-même se règle avec spring.mail.* (voir docker-compose). */
@Component
@ConfigurationProperties(prefix = "app.notifications")
public class NotificationProperties {
    private boolean enabled = true;
    private String from = "SmartRecruit <no-reply@smartrecruit.local>";
    private String frontendUrl = "http://localhost:4200";
    /** Fuseau d'affichage des dates (e-mails et statistiques). */
    private String timezone = "Africa/Tunis";
    /** Mettre à false pour ne pas envoyer automatiquement les refus (le recruteur les annonce lui-même). */
    private boolean notifyRejection = true;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean v) { this.enabled = v; }
    public String getFrom() { return from; }
    public void setFrom(String v) { this.from = v; }
    public String getFrontendUrl() { return frontendUrl; }
    public void setFrontendUrl(String v) { this.frontendUrl = v; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String v) { this.timezone = v; }
    public boolean isNotifyRejection() { return notifyRejection; }
    public void setNotifyRejection(boolean v) { this.notifyRejection = v; }
}
