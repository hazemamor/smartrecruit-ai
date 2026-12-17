package com.smartrecruit.notification;

import com.smartrecruit.enums.ApplicationStatus;

/**
 * Événements métier publiés par les services. Ils ne portent que des identifiants : l'envoi des e-mails se fait
 * après validation de la transaction, de façon asynchrone, et ne peut donc jamais faire échouer l'action du recruteur.
 */
public final class NotificationEvents {
    private NotificationEvents() { }

    public record ApplicationSubmitted(Long applicationId) { }

    public record ApplicationStatusChanged(Long applicationId, ApplicationStatus previous, ApplicationStatus current) { }

    public record InterviewScheduled(Long interviewId) { }

    public record InterviewCancelled(Long interviewId) { }
}
