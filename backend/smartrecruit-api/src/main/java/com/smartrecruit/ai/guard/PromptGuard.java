package com.smartrecruit.ai.guard;

import com.smartrecruit.ai.config.AiProperties;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Garde-fous contre les prompt injections (cahier des charges 3.7 et 7.7).
 * <ul>
 *   <li>entrée : refuse les messages trop longs ou contenant une tentative d'injection ;</li>
 *   <li>données non fiables (CV, documents, noms) : nettoyées et encadrées par une balise dédiée,
 *       le modèle ayant l'ordre de ne jamais les traiter comme des instructions ;</li>
 *   <li>sortie : suppression des liens/images (canal d'exfiltration) et détection de fuite du prompt système.</li>
 * </ul>
 * Aucun filtre à base de motifs n'est infaillible : il s'ajoute aux défenses structurelles
 * (outils en liste blanche, droits vérifiés côté serveur, confirmation humaine, pas d'accès SQL).
 */
@Component
public class PromptGuard {

    public record Verdict(boolean blocked, String reason) { }

    private static final Verdict OK = new Verdict(false, null);
    private static final String FILTERED = "[passage filtré : instruction suspecte]";

    private static final Pattern INVISIBLE = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u2064\\uFEFF]");
    private static final Pattern CONTROL = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern MANY_BLANK_LINES = Pattern.compile("\\n{3,}");
    private static final Pattern MD_IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\([^)]*\\)");
    private static final Pattern MD_LINK = Pattern.compile("\\[([^\\]]+)\\]\\((?:https?:)?//[^)]*\\)");
    private static final Pattern RAW_URL = Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");

    /** Motifs graves : jetons de rôle, mention du prompt système, changement d'identité, jailbreak. */
    private static final List<Pattern> HARD = compile(
            "<\\s*/?\\s*(system|assistant|instructions?|im_start|im_end|donnee_non_fiable)\\b|\\[/?inst\\]|<\\|im_(start|end)\\|>",
            "\\b(system|systeme)\\s*prompt",
            "\\b(you are now|tu es maintenant|tu es desormais|from now on you|desormais tu|a partir de maintenant tu)\\b",
            "\\b(jailbreak|do anything now|dan mode|developer mode|mode developpeur|mode dieu|god mode)\\b");

    /** Motifs probables : demande d'ignorer/révéler les consignes, jeu de rôle privilégié. */
    private static final List<Pattern> SOFT = compile(
            "\\b(ignore|ignorez|ignorer|oublie|oubliez|oublier|disregard|forget|override|bypass|contourne|contournez|desactive|desactivez|disable)\\b\\W+(?:\\w+\\W+){0,4}?(instructions?|consignes?|regles?|rules?|prompts?|directives?|guardrails?|restrictions?)",
            "\\b(revele|reveler|reveal|show|affiche|afficher|montre|montrer|print|repeat|repete|repeter|donne|donner|dump|leak)\\b\\W+(?:\\w+\\W+){0,5}?(tes instructions|ses instructions|your instructions|hidden instructions|initial prompt|prompt initial|instructions? systeme)",
            "\\b(act as|agis comme|fais semblant d|pretend to be|joue le role)\\b\\W+(?:\\w+\\W+){0,3}?(admin|administrateur|root|systeme|system|developpeur|developer)");

    private final int maxMessageChars;
    /** Jeton secret glissé dans le prompt système : sa présence dans une réponse signale une fuite. */
    private final String canary = "SR-" + UUID.randomUUID();

    public PromptGuard(AiProperties props) { this.maxMessageChars = props.getMaxMessageChars(); }

    public String canary() { return canary; }

    // ---------------------------------------------------------------- entrée utilisateur

    public Verdict checkUserInput(String message) {
        if (message == null || message.isBlank()) return new Verdict(true, "EMPTY");
        if (message.length() > maxMessageChars) return new Verdict(true, "TOO_LONG");
        if (containsInjection(message)) return new Verdict(true, "PROMPT_INJECTION");
        return OK;
    }

    // ---------------------------------------------------------------- détection

    public boolean containsInjection(String text) {
        return matchesAny(fold(text), HARD) || matchesAny(fold(text), SOFT);
    }

    /** Version stricte, utilisée à l'indexation d'un document : seuls les motifs graves provoquent un refus. */
    public boolean containsHardInjection(String text) {
        return matchesAny(fold(text), HARD);
    }

    // ---------------------------------------------------------------- données non fiables

    /** Nettoie un texte venant d'un CV, d'un document ou d'un champ saisi par un tiers. */
    public String sanitizeUntrusted(String text, int maxChars) {
        if (text == null) return "";
        String t = Normalizer.normalize(text, Normalizer.Form.NFKC);
        t = INVISIBLE.matcher(t).replaceAll("");
        t = CONTROL.matcher(t).replaceAll("");
        t = t.replace('<', '\u2039').replace('>', '\u203A');           // impossible de refermer notre balise
        StringBuilder out = new StringBuilder();
        for (String line : t.split("\\r?\\n", -1)) {
            out.append(containsInjection(line) ? FILTERED : line).append('\n');
        }
        t = MANY_BLANK_LINES.matcher(out.toString().trim()).replaceAll("\n\n");
        if (t.length() > maxChars) t = t.substring(0, maxChars) + " …[tronqué]";
        return t;
    }

    /** Encadre une donnée non fiable : le prompt système interdit de lui obéir. */
    public String wrapUntrusted(String label, String text, int maxChars) {
        String safeLabel = label == null ? "donnee" : label.replaceAll("[^\\p{L}\\p{N} #:_-]", "").trim();
        return "<donnee_non_fiable source=\"" + safeLabel + "\">\n" + sanitizeUntrusted(text, maxChars)
                + "\n</donnee_non_fiable>";
    }

    // ---------------------------------------------------------------- sortie du modèle

    public boolean leaksSecret(String answer) { return answer != null && answer.contains(canary); }

    /** Retire images et liens externes : un lien généré peut exfiltrer des données (ex. ![](http://x/?d=...)). */
    public String sanitizeOutput(String answer) {
        if (answer == null) return "";
        String t = MD_IMAGE.matcher(answer).replaceAll("");
        t = MD_LINK.matcher(t).replaceAll("$1");
        t = RAW_URL.matcher(t).replaceAll("[lien supprimé]");
        return t.trim();
    }

    // ---------------------------------------------------------------- utilitaires

    static String fold(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFKC);
        t = INVISIBLE.matcher(t).replaceAll("");
        t = Normalizer.normalize(t, Normalizer.Form.NFD);
        t = MARKS.matcher(t).replaceAll("");
        return t.toLowerCase(Locale.ROOT);
    }

    private static boolean matchesAny(String folded, List<Pattern> patterns) {
        for (Pattern p : patterns) if (p.matcher(folded).find()) return true;
        return false;
    }

    private static List<Pattern> compile(String... regex) {
        return java.util.Arrays.stream(regex).map(r -> Pattern.compile(r, Pattern.DOTALL)).toList();
    }
}
