package com.smartrecruit.ai.service;

import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Correspondance indicative CV / offre, volontairement simple et explicable : recouvrement des compétences
 * de l'offre dans le texte du CV. Elle prépare le futur service Machine Learning (TF-IDF, embeddings) sans
 * le remplacer. Score = 75 % compétences obligatoires + 25 % compétences souhaitées (100 % obligatoires
 * s'il n'y a pas de compétence souhaitée).
 */
@Service
public class MatchingService {

    public static final String VERSION = "skills-overlap-v1";

    public record Result(Integer score, List<String> requiredMatched, List<String> requiredMissing,
                         List<String> niceMatched, List<String> niceMissing, String version, List<String> limits) { }

    private static final Map<String, List<String>> SYNONYMS = Map.of(
            "javascript", List.of("js"),
            "postgresql", List.of("postgres"),
            "kubernetes", List.of("k8s"));

    public Result compute(List<String> required, List<String> nice, String resumeText) {
        List<String> limits = new ArrayList<>(List.of(
                "Score indicatif fondé uniquement sur la présence des compétences dans le texte du CV : "
                        + "il ne mesure ni le niveau de maîtrise ni la valeur d'une personne.",
                "Un CV peut citer des mots-clés sans preuve de maîtrise : vérifier le CV et en entretien."));
        boolean noText = resumeText == null || resumeText.isBlank();
        if (noText) limits.add("Aucun texte exploitable dans le CV (absent ou PDF scanné) : score non calculé.");

        String text = normalize(resumeText);
        List<String> reqOk = new ArrayList<>(), reqKo = new ArrayList<>(), niceOk = new ArrayList<>(), niceKo = new ArrayList<>();
        split(required, text, reqOk, reqKo);
        split(nice, text, niceOk, niceKo);

        Integer score = null;
        int reqTotal = reqOk.size() + reqKo.size();
        int niceTotal = niceOk.size() + niceKo.size();
        if (!noText && (reqTotal + niceTotal) > 0) {
            double req = reqTotal == 0 ? 0 : (double) reqOk.size() / reqTotal;
            double nic = niceTotal == 0 ? 0 : (double) niceOk.size() / niceTotal;
            double s;
            if (reqTotal == 0) s = nic;
            else if (niceTotal == 0) s = req;
            else s = 0.75 * req + 0.25 * nic;
            score = (int) Math.round(s * 100);
        }
        return new Result(score, reqOk, reqKo, niceOk, niceKo, VERSION, limits);
    }

    private void split(List<String> skills, String text, List<String> ok, List<String> ko) {
        if (skills == null) return;
        for (String skill : skills) {
            if (skill == null || skill.isBlank()) continue;
            (present(skill, text) ? ok : ko).add(skill.trim());
        }
    }

    private boolean present(String skill, String text) {
        String n = normalize(skill);
        if (find(n, text)) return true;
        for (String alt : SYNONYMS.getOrDefault(n, List.of())) if (find(alt, text)) return true;
        return false;
    }

    private static boolean find(String skill, String text) {
        if (skill.isEmpty()) return false;
        String body = String.join("\\s+", java.util.Arrays.stream(skill.split(" "))
                .map(Pattern::quote).toList());
        return Pattern.compile("(?<![a-z0-9+#])" + body + "(?![a-z0-9+#])").matcher(text).find();
    }

    static String normalize(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        t = t.toLowerCase(Locale.ROOT).replaceAll("[-_/.]", " ");
        return t.replaceAll("\\s+", " ").trim();
    }
}
