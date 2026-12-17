package com.smartrecruit.notification;

import com.smartrecruit.enums.ApplicationStatus;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Contenu des e-mails aux candidats (texte + HTML). Sans dépendance : testable seul.
 * Règles : on ne communique JAMAIS de score, d'analyse IA, de note ni de motif de décision ; tout texte venant
 * de la base (titre d'offre, lieu) est échappé en HTML et nettoyé des retours à la ligne dans les en-têtes.
 */
public final class EmailTemplates {
    private EmailTemplates() { }

    public record Message(String subject, String text, String html) { }

    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH:mm", Locale.FRENCH);

    // ------------------------------------------------------------------------------------------ messages

    public static Message applicationSubmitted(String fullName, String jobTitle, String url) {
        String job = oneLine(jobTitle);
        return build("Nous avons bien reçu votre candidature", "Candidature reçue",
                fullName,
                List.of("Merci pour votre candidature au poste « " + job + " ». Elle a bien été enregistrée.",
                        "L'équipe de recrutement l'examinera et vous serez informé(e) de chaque évolution par e-mail."),
                List.of(), "Suivre ma candidature", url);
    }

    /** Retourne null pour les statuts qui ne donnent pas lieu à un e-mail (SUBMITTED, WITHDRAWN). */
    public static Message statusChanged(String fullName, String jobTitle, ApplicationStatus status, String url) {
        String job = oneLine(jobTitle);
        return switch (status) {
            case UNDER_REVIEW -> build("Votre candidature est en cours d'examen", "Candidature en cours d'examen", fullName,
                    List.of("Votre candidature au poste « " + job + " » est en cours d'examen par l'équipe de recrutement.",
                            "Nous reviendrons vers vous dès que possible."), List.of(), "Suivre ma candidature", url);
            case SHORTLISTED -> build("Votre candidature a été retenue pour la suite", "Candidature retenue pour la suite", fullName,
                    List.of("Bonne nouvelle : votre candidature au poste « " + job + " » a été retenue pour la suite du processus.",
                            "Un membre de l'équipe vous contactera pour la prochaine étape."), List.of(), "Suivre ma candidature", url);
            case INTERVIEW -> build("Un entretien va vous être proposé", "Entretien à venir", fullName,
                    List.of("Votre candidature au poste « " + job + " » passe à l'étape de l'entretien.",
                            "Vous recevrez les modalités (date, heure, format) dans un prochain e-mail."), List.of(), "Suivre ma candidature", url);
            case ACCEPTED -> build("Votre candidature a été acceptée", "Candidature acceptée", fullName,
                    List.of("Félicitations : votre candidature au poste « " + job + " » a été acceptée.",
                            "Un membre de l'équipe vous contactera très prochainement pour les prochaines étapes."), List.of(), "Voir ma candidature", url);
            case REJECTED -> build("Suite donnée à votre candidature", "Suite donnée à votre candidature", fullName,
                    List.of("Nous vous remercions de l'intérêt porté au poste « " + job + " » et du temps consacré à votre candidature.",
                            "Après examen, votre candidature n'a malheureusement pas été retenue pour ce poste.",
                            "Nous vous encourageons à consulter nos autres offres et à postuler de nouveau."), List.of(), "Voir les offres", url);
            default -> null;
        };
    }

    public static Message interviewScheduled(String fullName, String jobTitle, ZonedDateTime when, String format, String location, String url) {
        String job = oneLine(jobTitle);
        List<String[]> details = new ArrayList<>();
        details.add(new String[]{"Poste", job});
        details.add(new String[]{"Date et heure", capitalize(when.format(WHEN))});
        if (format != null && !format.isBlank()) details.add(new String[]{"Format", oneLine(format)});
        if (location != null && !location.isBlank()) details.add(new String[]{"Lieu ou lien", oneLine(location)});
        return build("Votre entretien est planifié", "Entretien planifié", fullName,
                List.of("Un entretien est planifié pour votre candidature au poste « " + job + " ».",
                        "Merci de vous présenter quelques minutes en avance. En cas d'empêchement, répondez à l'équipe de recrutement dès que possible."),
                details, "Voir mes entretiens", url);
    }

    public static Message interviewCancelled(String fullName, String jobTitle, ZonedDateTime when, String url) {
        String job = oneLine(jobTitle);
        return build("Votre entretien a été annulé", "Entretien annulé", fullName,
                List.of("L'entretien prévu le " + when.format(WHEN) + " pour le poste « " + job + " » a été annulé.",
                        "L'équipe de recrutement reviendra vers vous si une nouvelle date est proposée."),
                List.of(), "Voir ma candidature", url);
    }

    // ------------------------------------------------------------------------------------------ mise en page

    private static Message build(String subject, String heading, String fullName, List<String> paragraphs,
                                 List<String[]> details, String ctaLabel, String ctaUrl) {
        String hello = "Bonjour " + firstName(fullName) + ",";

        StringBuilder text = new StringBuilder(hello).append("\n\n");
        for (String p : paragraphs) text.append(p).append("\n\n");
        for (String[] d : details) text.append(d[0]).append(" : ").append(d[1]).append('\n');
        if (!details.isEmpty()) text.append('\n');
        text.append(ctaLabel).append(" : ").append(ctaUrl).append("\n\n")
            .append("— L'équipe SmartRecruit\nMessage automatique, merci de ne pas y répondre. Les décisions de recrutement sont prises par l'équipe RH.\n");

        StringBuilder rows = new StringBuilder();
        for (String[] d : details) {
            rows.append("<tr><td style=\"padding:8px 0;color:#69808f;font-size:13px;width:120px;vertical-align:top\">").append(esc(d[0]))
                .append("</td><td style=\"padding:8px 0;color:#142735;font-size:14px;font-weight:600\">").append(esc(d[1])).append("</td></tr>");
        }
        StringBuilder body = new StringBuilder();
        for (String p : paragraphs) body.append("<p style=\"margin:0 0 14px;color:#334756;font-size:15px;line-height:1.6\">").append(esc(p)).append("</p>");

        String html = "<!doctype html><html lang=\"fr\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width\"><title>" + esc(subject) + "</title></head>"
                + "<body style=\"margin:0;background:#f4f6f5;font-family:Arial,Helvetica,sans-serif\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" style=\"background:#f4f6f5;padding:28px 12px\"><tr><td align=\"center\">"
                + "<table role=\"presentation\" width=\"560\" cellspacing=\"0\" cellpadding=\"0\" style=\"max-width:560px;width:100%;background:#ffffff;border-radius:16px;overflow:hidden;border:1px solid #dfe7e8\">"
                + "<tr><td style=\"background:#091c2c;padding:22px 28px\"><span style=\"color:#ffffff;font-size:20px;font-weight:700;letter-spacing:-0.5px\">Smart<span style=\"color:#5ed2c7\">Recruit</span></span></td></tr>"
                + "<tr><td style=\"padding:30px 28px 8px\"><p style=\"margin:0 0 6px;color:#0c8f91;font-size:11px;font-weight:700;letter-spacing:1.4px;text-transform:uppercase\">" + esc(heading) + "</p>"
                + "<h1 style=\"margin:0 0 18px;color:#091c2c;font-size:22px;line-height:1.3\">" + esc(hello) + "</h1>" + body
                + (rows.length() > 0 ? "<table role=\"presentation\" cellspacing=\"0\" cellpadding=\"0\" style=\"margin:6px 0 10px;border-top:1px solid #edf1f1;border-bottom:1px solid #edf1f1;width:100%\">" + rows + "</table>" : "")
                + "</td></tr>"
                + "<tr><td style=\"padding:10px 28px 30px\"><a href=\"" + escAttr(ctaUrl) + "\" style=\"display:inline-block;background:#0c8f91;color:#ffffff;text-decoration:none;font-weight:700;font-size:14px;padding:13px 22px;border-radius:10px\">" + esc(ctaLabel) + "</a></td></tr>"
                + "<tr><td style=\"padding:18px 28px;background:#f8faf9;border-top:1px solid #edf1f1;color:#8499a4;font-size:12px;line-height:1.5\">Message automatique envoyé par SmartRecruit AI, merci de ne pas y répondre.<br>Les décisions de recrutement sont prises par l'équipe RH.</td></tr>"
                + "</table></td></tr></table></body></html>";

        return new Message(oneLine(subject), text.toString(), html);
    }

    // ------------------------------------------------------------------------------------------ utilitaires

    static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) return "";
        return fullName.trim().split("\\s+")[0];
    }

    /** Supprime les retours à la ligne (injection d'en-têtes) et borne la longueur. */
    static String oneLine(String s) {
        if (s == null) return "";
        String t = s.replaceAll("[\\r\\n\\t]+", " ").trim();
        return t.length() > 140 ? t.substring(0, 140) + "…" : t;
    }

    static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    static String escAttr(String s) { return esc(s); }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
