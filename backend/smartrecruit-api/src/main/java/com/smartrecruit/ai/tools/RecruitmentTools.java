package com.smartrecruit.ai.tools;

import com.smartrecruit.ai.AiDtos.PendingActionDto;
import com.smartrecruit.ai.AiDtos.SourceDto;
import com.smartrecruit.ai.guard.PromptGuard;
import com.smartrecruit.ai.rag.RagService;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.ai.service.CandidateInsightService;
import com.smartrecruit.ai.service.CandidateInsightService.Insight;
import com.smartrecruit.ai.service.MatchingService;
import com.smartrecruit.ai.service.PendingActionService;
import com.smartrecruit.dto.Dtos.ApplicationDto;
import com.smartrecruit.dto.Dtos.JobDto;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.service.ApplicationService;
import com.smartrecruit.service.JobService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Liste blanche des outils de l'agent (cahier 3.7). Une instance est créée PAR REQUÊTE et liée à l'utilisateur
 * authentifié : l'identité n'est jamais un paramètre que le modèle pourrait choisir, et chaque outil passe par
 * les services métier qui appliquent les droits côté serveur. Aucun outil n'écrit directement en base :
 * proposeStatusChange crée seulement une proposition à confirmer par l'humain.
 * Les données retournées sont encadrées comme « non fiables » (cf. PromptGuard).
 */
public class RecruitmentTools {

    public record Deps(ApplicationService applications, JobService jobs, CandidateInsightService insights,
                       RagService rag, PendingActionService actions, AiAuditService audit, PromptGuard guard) { }

    private final User me;
    private final Deps d;
    private final Long sessionId;
    private final int maxCalls;
    private final AtomicInteger calls = new AtomicInteger();
    private final List<SourceDto> sources = new CopyOnWriteArrayList<>();
    private final List<PendingActionDto> proposals = new CopyOnWriteArrayList<>();

    public RecruitmentTools(User me, Deps deps, Long sessionId, int maxCalls) {
        this.me = me; this.d = deps; this.sessionId = sessionId; this.maxCalls = maxCalls;
    }

    public int callCount() { return calls.get(); }
    public List<SourceDto> sources() { return List.copyOf(sources); }
    public List<PendingActionDto> proposals() { return List.copyOf(proposals); }

    // ------------------------------------------------------------------------------------ outils

    @Tool(name = "searchCandidates", description = "Recherche parmi les candidatures auxquelles l'utilisateur a accès (10 résultats maximum). "
            + "Retourne l'identifiant de candidature, le nom du candidat, l'offre et le statut. Tous les filtres sont facultatifs.")
    public String searchCandidates(
            @ToolParam(description = "Mot-clé : partie du nom du candidat ou du titre de l'offre", required = false) String keyword,
            @ToolParam(description = "Identifiant numérique de l'offre", required = false) Long jobId,
            @ToolParam(description = "Statut : SUBMITTED, UNDER_REVIEW, SHORTLISTED, INTERVIEW, ACCEPTED, REJECTED ou WITHDRAWN", required = false) String status) {
        tick("searchCandidates");
        ApplicationStatus st = parseStatus(status);
        var page = d.applications().list(me, st, jobId, PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "createdAt")));
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        List<String> lines = new ArrayList<>();
        for (ApplicationDto a : page.getContent()) {
            if (!kw.isEmpty() && !(a.candidateName().toLowerCase().contains(kw) || a.jobTitle().toLowerCase().contains(kw))) continue;
            lines.add("candidature #" + a.id() + " | " + a.candidateName() + " | offre #" + a.jobId() + " " + a.jobTitle()
                    + " | statut " + a.status() + " | déposée le " + a.createdAt().toString().substring(0, 10));
            if (lines.size() == 10) break;
        }
        if (lines.isEmpty()) return "Aucune candidature trouvée dans votre périmètre pour ces critères.";
        return wrap("candidatures", String.join("\n", lines), 3000);
    }

    @Tool(name = "getJobDetails", description = "Retourne le détail d'une offre d'emploi accessible : intitulé, lieu, contrat, niveaux, compétences, statut et description.")
    public String getJobDetails(@ToolParam(description = "Identifiant numérique de l'offre") Long jobId) {
        tick("getJobDetails");
        JobDto j = d.jobs().get(me, positive(jobId));
        String text = "offre #" + j.id() + " : " + j.title() + "\nstatut : " + j.status() + "\ndépartement : " + nz(j.department())
                + " | lieu : " + nz(j.location()) + " | contrat : " + nz(j.contractType())
                + "\nexpérience : " + nz(j.experienceLevel()) + " | études : " + nz(j.educationLevel())
                + "\ncompétences obligatoires : " + String.join(", ", j.requiredSkills())
                + "\ncompétences souhaitées : " + String.join(", ", j.niceToHaveSkills())
                + "\nlimite : " + (j.deadline() == null ? "—" : j.deadline().toString())
                + "\ndescription :\n" + j.description();
        return wrap("offre #" + j.id(), text, 4000);
    }

    @Tool(name = "getCandidateProfile", description = "Retourne le profil d'une candidature : nom, offre visée, statut, extrait de la lettre de motivation "
            + "et extrait du texte du CV. Les coordonnées personnelles ne sont jamais retournées.")
    public String getCandidateProfile(@ToolParam(description = "Identifiant numérique de la candidature") Long applicationId) {
        tick("getCandidateProfile");
        Insight i = d.insights().analyze(me, positive(applicationId));
        String cv = i.resumeText().isBlank() ? "(aucun texte exploitable : CV absent ou PDF scanné)" : cut(i.resumeText(), 2500);
        String text = "candidature #" + i.applicationId() + " | candidat : " + i.candidateName() + " | offre #" + i.jobId() + " " + i.jobTitle()
                + " | statut " + i.status()
                + "\nlettre de motivation : " + (i.coverLetter() == null ? "(aucune)" : cut(i.coverLetter(), 1200))
                + "\nextrait du CV :\n" + cv;
        return wrap("profil candidature #" + i.applicationId(), text, 5000);
    }

    @Tool(name = "calculateMatching", description = "Calcule la correspondance indicative entre le CV d'une candidature et les compétences de l'offre : "
            + "score, compétences trouvées, compétences manquantes et limites de l'analyse. Le score n'est pas une décision.")
    public String calculateMatching(@ToolParam(description = "Identifiant numérique de la candidature") Long applicationId) {
        tick("calculateMatching");
        Insight i = d.insights().analyze(me, positive(applicationId));
        return wrap("matching candidature #" + i.applicationId(), describe(i), 3000);
    }

    @Tool(name = "generateInterview", description = "Prépare une trame de questions d'entretien pour une candidature, fondée sur les compétences de l'offre "
            + "(à confirmer ou à creuser). Le recruteur pourra les modifier librement.")
    public String generateInterview(
            @ToolParam(description = "Identifiant numérique de la candidature") Long applicationId,
            @ToolParam(description = "Nombre de questions souhaité, entre 3 et 10 (8 par défaut)", required = false) Integer questionCount) {
        tick("generateInterview");
        Insight i = d.insights().analyze(me, positive(applicationId));
        int n = questionCount == null ? 8 : Math.max(3, Math.min(10, questionCount));
        MatchingService.Result m = i.matching();
        List<String> qs = new ArrayList<>();
        for (String s : m.requiredMatched()) if (qs.size() < 3) qs.add("Décrivez un projet concret où vous avez utilisé " + s + " : votre rôle, les difficultés rencontrées, les résultats.");
        for (String s : m.requiredMissing()) if (qs.size() < 6) qs.add("Le poste demande " + s + ", que nous n'avons pas repéré dans votre CV. Quelle est votre expérience, ou comment l'aborderiez-vous ?");
        for (String s : m.niceMatched()) if (qs.size() < 6) qs.add("Vous mentionnez " + s + " : dans quel contexte l'avez-vous mis en pratique ?");
        qs.add("Qu'est-ce qui vous attire dans le poste « " + i.jobTitle() + " » ?");
        qs.add("Racontez une situation où vous avez dû résoudre un désaccord au sein d'une équipe.");
        qs.add("Comment organisez-vous votre travail quand plusieurs priorités arrivent en même temps ?");
        qs.add("Décrivez une erreur que vous avez commise et ce que vous en avez retiré.");
        StringBuilder sb = new StringBuilder("Trame de " + Math.min(n, qs.size()) + " questions pour la candidature #" + i.applicationId()
                + " (poste : " + i.jobTitle() + "). À adapter par le recruteur.\n");
        for (int k = 0; k < Math.min(n, qs.size()); k++) sb.append(k + 1).append(". ").append(qs.get(k)).append('\n');
        return wrap("questions candidature #" + i.applicationId(), sb.toString(), 3500);
    }

    @Tool(name = "createReport", description = "Prépare un brouillon de rapport de synthèse (Markdown) pour une offre : une ligne par candidature "
            + "avec statut, score indicatif et compétences manquantes (15 candidatures maximum). Rien n'est enregistré ni envoyé.")
    public String createReport(@ToolParam(description = "Identifiant numérique de l'offre") Long jobId) {
        tick("createReport");
        JobDto j = d.jobs().get(me, positive(jobId));
        var page = d.applications().list(me, null, jobId, PageRequest.of(0, 15, Sort.by(Sort.Direction.DESC, "createdAt")));
        StringBuilder sb = new StringBuilder("Brouillon de rapport — offre #" + j.id() + " « " + j.title() + " » (" + page.getTotalElements()
                + " candidature(s), 15 affichées au maximum)\n| Candidature | Candidat | Statut | Score indicatif | Compétences obligatoires manquantes |\n|---|---|---|---|---|\n");
        for (ApplicationDto a : page.getContent()) {
            Insight i = d.insights().analyze(me, a.id());
            MatchingService.Result m = i.matching();
            sb.append("| #").append(a.id()).append(" | ").append(i.candidateName()).append(" | ").append(a.status()).append(" | ")
                    .append(m.score() == null ? "n/a" : m.score() + " %").append(" | ")
                    .append(m.requiredMissing().isEmpty() ? "—" : String.join(", ", m.requiredMissing())).append(" |\n");
        }
        sb.append("\nLes scores sont indicatifs (compétences détectées dans le CV) et doivent être vérifiés par un recruteur.");
        return wrap("rapport offre #" + j.id(), sb.toString(), 5000);
    }

    @Tool(name = "searchHrDocuments", description = "Recherche dans les documents RH autorisés (politiques de recrutement, guides d'entretien, procédures, "
            + "référentiels de compétences). Retourne les passages pertinents avec le titre du document source.")
    public String searchHrDocuments(@ToolParam(description = "Question ou mots-clés à rechercher") String query) {
        tick("searchHrDocuments");
        var chunks = d.rag().retrieve(me, cut(query == null ? "" : query, 500));
        if (chunks.isEmpty()) return "Aucun passage pertinent dans les documents RH autorisés. N'invente pas de réponse.";
        sources.addAll(RagService.toSources(chunks));
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < chunks.size(); k++) {
            sb.append("[").append(k + 1).append("] ")
                    .append(d.guard().wrapUntrusted("document : " + chunks.get(k).title(), chunks.get(k).text(), 1500)).append("\n");
        }
        return sb.toString();
    }

    @Tool(name = "proposeStatusChange", description = "PROPOSE de passer une candidature au statut UNDER_REVIEW ou SHORTLISTED. La proposition n'est PAS appliquée : "
            + "le recruteur doit la confirmer dans l'interface. Refuser ou accepter une candidature est impossible avec cet outil.")
    public String proposeStatusChange(
            @ToolParam(description = "Identifiant numérique de la candidature") Long applicationId,
            @ToolParam(description = "Nouveau statut proposé : UNDER_REVIEW ou SHORTLISTED") String newStatus,
            @ToolParam(description = "Justification factuelle courte (500 caractères max)", required = false) String reason) {
        tick("proposeStatusChange");
        PendingActionDto p = d.actions().propose(me, sessionId, positive(applicationId), newStatus, reason);
        proposals.add(p);
        return "Proposition n°" + p.id() + " enregistrée (candidature #" + p.applicationId() + " → " + p.targetStatus()
                + "). Elle n'est PAS appliquée : elle attend la confirmation du recruteur dans l'interface. Dis-le clairement à l'utilisateur.";
    }

    // ------------------------------------------------------------------------------------ utilitaires

    private String describe(Insight i) {
        MatchingService.Result m = i.matching();
        return "candidature #" + i.applicationId() + " | candidat : " + i.candidateName() + " | offre : " + i.jobTitle()
                + "\nscore indicatif : " + (m.score() == null ? "non calculé" : m.score() + " / 100")
                + "\ncompétences obligatoires trouvées : " + list(m.requiredMatched())
                + "\ncompétences obligatoires manquantes : " + list(m.requiredMissing())
                + "\ncompétences souhaitées trouvées : " + list(m.niceMatched())
                + "\ncompétences souhaitées manquantes : " + list(m.niceMissing())
                + "\nversion de l'algorithme : " + m.version()
                + "\nlimites : " + String.join(" ", m.limits());
    }

    private void tick(String tool) {
        if (calls.incrementAndGet() > maxCalls) {
            throw new IllegalStateException("Limite d'appels d'outils atteinte pour cette requête. Réponds avec les informations déjà obtenues.");
        }
        d.audit().log(me.getEmail(), "TOOL_CALL", tool, false);
    }

    private String wrap(String label, String text, int max) { return d.guard().wrapUntrusted(label, text, max); }

    private static Long positive(Long id) {
        if (id == null || id <= 0) throw new IllegalArgumentException("Identifiant invalide.");
        return id;
    }

    private static ApplicationStatus parseStatus(String s) {
        if (s == null || s.isBlank()) return null;
        try { return ApplicationStatus.valueOf(s.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Statut invalide."); }
    }

    private static String list(List<String> l) { return l.isEmpty() ? "aucune" : String.join(", ", l); }
    private static String nz(String s) { return s == null || s.isBlank() ? "—" : s; }
    private static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max) + "…"; }
}
