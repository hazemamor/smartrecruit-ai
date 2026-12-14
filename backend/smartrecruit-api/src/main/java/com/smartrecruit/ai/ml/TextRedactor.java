package com.smartrecruit.ai.ml;

import java.util.regex.Pattern;

/**
 * Minimisation des données (cahier des charges 8.3) : avant tout envoi au service ML, le texte du CV est débarrassé
 * du nom du candidat, des e-mails, numéros de téléphone et liens personnels. Le score n'en a pas besoin, et les dates
 * (« 2019 - 2021 », « 03/2022 ») sont volontairement conservées.
 */
public final class TextRedactor {
    private TextRedactor() { }

    private static final Pattern EMAIL = Pattern.compile("[\\w.+\\-]+@[\\w\\-]+(?:\\.[\\w\\-]+)+");
    private static final Pattern URL = Pattern.compile(
            "(?i)\\b(?:https?://|www\\.)\\S+|\\b(?:[a-z0-9\\-]+\\.)?(?:linkedin|github|gitlab)\\.com/\\S+");
    private static final Pattern[] PHONES = {
            Pattern.compile("(?<![\\w+])(?:\\+|00)\\d{1,3}[ .\\-]?\\(?\\d{1,4}\\)?(?:[ .\\-]?\\d{2,4}){2,4}(?!\\d)"),
            Pattern.compile("(?<![\\w.\\-/])0?\\d{2}(?:[ .\\-]?\\d{3}){2}(?!\\w)"),
            Pattern.compile("(?<![\\w.\\-/])0\\d(?:[ .\\-]?\\d{2}){4}(?!\\w)")
    };

    public static String redact(String text, String personName) {
        if (text == null || text.isBlank()) return "";
        String t = text;
        if (personName != null && personName.trim().length() >= 3) {
            t = Pattern.compile(Pattern.quote(personName.trim()), Pattern.CASE_INSENSITIVE).matcher(t).replaceAll("[candidat]");
        }
        t = EMAIL.matcher(t).replaceAll("[e-mail]");
        t = URL.matcher(t).replaceAll("[lien]");
        for (Pattern p : PHONES) t = p.matcher(t).replaceAll("[téléphone]");
        return t;
    }
}
