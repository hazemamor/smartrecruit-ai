package com.smartrecruit.ai.ml;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrecruit.ai.ml.MatchingDtos.CriterionDto;
import com.smartrecruit.ai.ml.MatchingDtos.JobMatchingDto;
import com.smartrecruit.ai.ml.MatchingDtos.MatchingResultDto;
import com.smartrecruit.ai.ml.MatchingDtos.MlStatusDto;
import com.smartrecruit.ai.ml.MatchingDtos.SkillSetDto;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.MatchingDetail;
import com.smartrecruit.entity.MatchingResult;
import com.smartrecruit.entity.MatchingSkill;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.JobRepository;
import com.smartrecruit.repository.MatchingResultRepository;
import com.smartrecruit.repository.UserRepository;
import com.smartrecruit.security.Access;
import com.smartrecruit.service.ResumeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Matching CV / offre via le microservice ML (Phase 8). Les droits sont vérifiés ici, côté serveur, comme partout
 * ailleurs : un recruteur ne calcule que sur les candidatures de SES offres. Le score est un indicateur d'aide à la
 * décision : il n'est jamais appliqué automatiquement (aucun changement de statut).
 * L'appel réseau au service ML se fait HORS transaction pour ne pas immobiliser une connexion à la base.
 */
@Service
public class MlMatchingService {

    private static final Logger log = LoggerFactory.getLogger(MlMatchingService.class);
    private static final int DESCRIPTION_CHARS = 10_000;
    private static final String UNAVAILABLE = "Le service de matching est momentanément indisponible. "
            + "Réessayez dans quelques instants ou contactez l'administrateur.";

    private record Prepared(Long applicationId, String candidateName, Long jobId, String jobTitle,
                            MlDtos.JobIn job, String resumeText) { }

    private record JobBatch(Long jobId, String jobTitle, MlDtos.JobIn job, int total, List<Prepared> items) { }

    private final ApplicationRepository applications;
    private final JobRepository jobs;
    private final UserRepository users;
    private final MatchingResultRepository results;
    private final ResumeService resumes;
    private final MlClient ml;
    private final MlProperties props;
    private final AiAuditService audit;
    private final ObjectMapper json;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public MlMatchingService(ApplicationRepository applications, JobRepository jobs, UserRepository users,
                             MatchingResultRepository results, ResumeService resumes, MlClient ml,
                             MlProperties props, AiAuditService audit, ObjectMapper json,
                             PlatformTransactionManager transactionManager) {
        this.applications = applications;
        this.jobs = jobs;
        this.users = users;
        this.results = results;
        this.resumes = resumes;
        this.ml = ml;
        this.props = props;
        this.audit = audit;
        this.json = json;
        this.readTx = new TransactionTemplate(transactionManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(transactionManager);
    }

    // ------------------------------------------------------------------------------------------ calcul

    public MatchingResultDto compute(User me, Long applicationId) {
        Prepared p = readTx.execute(s -> prepare(me, applicationId));
        MlDtos.MatchResponse r = callMl(me, "application#" + applicationId,
                () -> ml.match(new MlDtos.MatchRequest(String.valueOf(applicationId), p.job(), p.resumeText())));
        MatchingResultDto dto = writeTx.execute(s -> saveOne(me, p, r));
        audit.log(me.getEmail(), "ML_MATCH", "application#" + applicationId + " score="
                + (dto.score() == null ? "n/a" : dto.score()) + " model=" + dto.modelVersion(), false);
        return dto;
    }

    public JobMatchingDto computeForJob(User me, Long jobId) {
        JobBatch b = readTx.execute(s -> prepareJob(me, jobId));
        if (b.items().isEmpty()) return new JobMatchingDto(jobId, b.jobTitle(), b.total(), 0, List.of());

        List<MlDtos.MatchResponse> all = new ArrayList<>();
        int size = Math.max(1, Math.min(50, props.getBatchSize()));
        for (int from = 0; from < b.items().size(); from += size) {
            List<Prepared> chunk = b.items().subList(from, Math.min(b.items().size(), from + size));
            List<MlDtos.BatchItem> items = new ArrayList<>();
            for (Prepared p : chunk) items.add(new MlDtos.BatchItem(String.valueOf(p.applicationId()), p.resumeText()));
            MlDtos.BatchResponse resp = callMl(me, "job#" + jobId, () -> ml.batch(new MlDtos.BatchRequest(b.job(), items)));
            all.addAll(resp.results());
        }
        List<MatchingResultDto> saved = writeTx.execute(s -> saveBatch(me, b, all));
        audit.log(me.getEmail(), "ML_MATCH_BATCH", "job#" + jobId + " analysées=" + saved.size() + "/" + b.total(), false);
        return new JobMatchingDto(jobId, b.jobTitle(), b.total(), saved.size(), sorted(saved));
    }

    // ------------------------------------------------------------------------------------------ lecture

    public MatchingResultDto latest(User me, Long applicationId) {
        return readTx.execute(s -> {
            requireAccessibleApplication(me, applicationId);
            MatchingResult r = results.findFirstByApplicationIdOrderByIdDesc(applicationId).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucun résultat de matching pour cette candidature."));
            return toDto(r);
        });
    }

    public List<MatchingResultDto> history(User me, Long applicationId) {
        return readTx.execute(s -> {
            requireAccessibleApplication(me, applicationId);
            return results.findByApplicationId(applicationId, PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id")))
                    .map(this::toDto).getContent();
        });
    }

    /** Classement des derniers résultats enregistrés pour une offre (sans rappeler le service ML). */
    public JobMatchingDto ranking(User me, Long jobId) {
        return readTx.execute(s -> {
            Job job = requireAccessibleJob(me, jobId);
            List<MatchingResultDto> list = new ArrayList<>();
            for (MatchingResult r : results.findLatestByJob(jobId)) {
                if (r.getApplication().getStatus() != ApplicationStatus.WITHDRAWN) list.add(toDto(r));
            }
            return new JobMatchingDto(jobId, job.getTitle(), (int) applications.count(activeApplications(jobId)),
                    list.size(), sorted(list));
        });
    }

    public MlStatusDto status() {
        try {
            MlDtos.ModelInfo i = ml.info();
            return new MlStatusDto(true, i.engine(), i.modelVersion(), i.similarityReference(), i.tfidfFitted(),
                    i.weights(), i.metrics(), i.notes());
        } catch (MlUnavailableException e) {
            return new MlStatusDto(false, null, null, null, false, Map.of(), Map.of(), List.of());
        }
    }

    // ------------------------------------------------------------------------------------------ préparation

    private Prepared prepare(User me, Long applicationId) {
        Application a = requireAccessibleApplication(me, applicationId);
        return toPrepared(a, jobIn(a.getJob()));
    }

    private JobBatch prepareJob(User me, Long jobId) {
        Job job = requireAccessibleJob(me, jobId);
        Specification<Application> spec = activeApplications(jobId);
        int total = (int) applications.count(spec);
        MlDtos.JobIn jobIn = jobIn(job);
        List<Prepared> items = new ArrayList<>();
        var page = applications.findAll(spec, PageRequest.of(0, Math.max(1, props.getMaxJobApplications()),
                Sort.by(Sort.Direction.DESC, "createdAt")));
        for (Application a : page.getContent()) items.add(toPrepared(a, jobIn));
        return new JobBatch(jobId, job.getTitle(), jobIn, total, items);
    }

    private Prepared toPrepared(Application a, MlDtos.JobIn jobIn) {
        String name = a.getCandidate().getFullName();
        String text = a.getResume() == null ? ""
                : TextRedactor.redact(resumes.textOf(a.getResume(), props.getResumeChars()), name);
        return new Prepared(a.getId(), name, a.getJob().getId(), a.getJob().getTitle(), jobIn, text);
    }

    private static MlDtos.JobIn jobIn(Job j) {
        String description = j.getDescription() == null ? "" : cut(j.getDescription(), DESCRIPTION_CHARS);
        return new MlDtos.JobIn(j.getTitle() == null ? "" : j.getTitle(), description,
                new ArrayList<>(j.getRequiredSkills()), new ArrayList<>(j.getNiceToHaveSkills()),
                j.getExperienceLevel(), j.getEducationLevel());
    }

    private static Specification<Application> activeApplications(Long jobId) {
        return (root, cq, cb) -> cb.and(cb.equal(root.get("job").get("id"), jobId),
                cb.notEqual(root.get("status"), ApplicationStatus.WITHDRAWN));
    }

    private Application requireAccessibleApplication(User me, Long applicationId) {
        requireStaff(me);
        Application a = applications.findById(applicationId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidature introuvable."));
        Access.requireOwnerOrAdmin(a.getJob().getCreatedBy().getId(), me);
        return a;
    }

    private Job requireAccessibleJob(User me, Long jobId) {
        requireStaff(me);
        Job job = jobs.findById(jobId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offre introuvable."));
        Access.requireOwnerOrAdmin(job.getCreatedBy().getId(), me);
        return job;
    }

    private static void requireStaff(User me) {
        if (me.getRole() == Role.CANDIDATE) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé.");
    }

    // ------------------------------------------------------------------------------------------ appel ML

    private <T> T callMl(User me, String target, Supplier<T> call) {
        try {
            return call.get();
        } catch (MlUnavailableException e) {
            audit.log(me.getEmail(), "ML_ERROR", target + " : " + e.getMessage(), false);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
        }
    }

    // ------------------------------------------------------------------------------------------ persistance

    private MatchingResultDto saveOne(User me, Prepared p, MlDtos.MatchResponse r) {
        MatchingResult e = toEntity(me, p.applicationId(), r);
        results.save(e);
        return toDto(e, p.candidateName(), p.jobId(), p.jobTitle());
    }

    private List<MatchingResultDto> saveBatch(User me, JobBatch b, List<MlDtos.MatchResponse> all) {
        Map<String, Prepared> byRef = new HashMap<>();
        for (Prepared p : b.items()) byRef.put(String.valueOf(p.applicationId()), p);
        List<MatchingResultDto> out = new ArrayList<>();
        for (MlDtos.MatchResponse r : all) {
            Prepared p = r.reference() == null ? null : byRef.get(r.reference());
            if (p == null) {
                log.warn("Résultat ML ignoré : référence inconnue pour job#{}", b.jobId());
                continue;
            }
            out.add(saveOne(me, p, r));
        }
        return out;
    }

    private MatchingResult toEntity(User me, Long applicationId, MlDtos.MatchResponse r) {
        MatchingResult e = new MatchingResult();
        e.setApplication(applications.getReferenceById(applicationId));
        e.setScore(r.score());
        e.setEngine(cut(r.engine(), 40));
        e.setModelVersion(cut(r.modelVersion(), 80));
        e.setParameters(write(r.parameters() == null ? Map.of() : r.parameters()));
        e.setTextSimilarity(r.textSimilarity());
        e.setExperienceYears(r.experienceYearsDetected());
        e.setRequiredExperienceYears(r.requiredExperienceYears());
        e.setEducationDetected(cut(r.educationDetected(), 60));
        e.setRequiredEducation(cut(r.requiredEducation(), 40));
        e.setLimits(write(r.limits()));
        e.setComputedBy(users.getReferenceById(me.getId()));
        e.setComputedAt(Instant.now());

        for (MlDtos.Criterion c : r.criteria()) {
            MatchingDetail d = new MatchingDetail();
            d.setResult(e);
            d.setCriterion(cut(c.key(), 20));
            d.setLabel(cut(c.label(), 60));
            d.setWeight(c.weight());
            d.setEffectiveWeight(c.effectiveWeight());
            d.setValue(c.value());
            d.setContribution(c.contribution());
            d.setAvailable(c.available());
            d.setExplanation(cut(c.explanation() == null ? "" : c.explanation(), 500));
            e.getDetails().add(d);
        }
        MlDtos.Skills s = r.skills();
        addSkills(e, s.requiredMatched(), MatchingSkill.REQUIRED, true);
        addSkills(e, s.requiredMissing(), MatchingSkill.REQUIRED, false);
        addSkills(e, s.niceMatched(), MatchingSkill.NICE, true);
        addSkills(e, s.niceMissing(), MatchingSkill.NICE, false);
        return e;
    }

    private static void addSkills(MatchingResult e, List<String> names, String kind, boolean matched) {
        if (names == null) return;
        for (String n : names) e.getSkills().add(new MatchingSkill(e, cut(n, 80), kind, matched));
    }

    // ------------------------------------------------------------------------------------------ conversion

    private MatchingResultDto toDto(MatchingResult r) {
        Application a = r.getApplication();
        return toDto(r, a.getCandidate().getFullName(), a.getJob().getId(), a.getJob().getTitle());
    }

    private MatchingResultDto toDto(MatchingResult r, String candidateName, Long jobId, String jobTitle) {
        List<CriterionDto> criteria = new ArrayList<>();
        for (MatchingDetail d : r.getDetails()) {
            criteria.add(new CriterionDto(d.getCriterion(), d.getLabel(), d.getWeight(), d.getEffectiveWeight(),
                    d.getValue(), d.getContribution(), d.isAvailable(), d.getExplanation()));
        }
        List<String> reqOk = new ArrayList<>(), reqKo = new ArrayList<>(), niceOk = new ArrayList<>(), niceKo = new ArrayList<>();
        for (MatchingSkill s : r.getSkills()) {
            boolean required = MatchingSkill.REQUIRED.equals(s.getKind());
            (required ? (s.isMatched() ? reqOk : reqKo) : (s.isMatched() ? niceOk : niceKo)).add(s.getSkill());
        }
        Map<String, Object> params = read(r.getParameters(), new TypeReference<Map<String, Object>>() { }, Map.of());
        List<String> limits = read(r.getLimits(), new TypeReference<List<String>>() { }, List.of());
        return new MatchingResultDto(r.getId(), r.getApplication().getId(), candidateName, jobId, jobTitle, r.getScore(),
                r.getEngine(), r.getModelVersion(), r.getComputedAt(), criteria,
                new SkillSetDto(reqOk, reqKo, niceOk, niceKo), r.getTextSimilarity(), r.getExperienceYears(),
                r.getRequiredExperienceYears(), r.getEducationDetected(), r.getRequiredEducation(), limits, params);
    }

    /** Score décroissant ; les candidatures sans score (CV illisible) à la fin. */
    private static List<MatchingResultDto> sorted(List<MatchingResultDto> list) {
        List<MatchingResultDto> out = new ArrayList<>(list);
        out.sort(Comparator.comparing((MatchingResultDto d) -> d.score() == null ? -1 : d.score()).reversed()
                .thenComparing(MatchingResultDto::candidateName, Comparator.nullsLast(Comparator.naturalOrder())));
        return out;
    }

    private String write(Object value) {
        try { return json.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Sérialisation impossible", e); }
    }

    private <T> T read(String value, TypeReference<T> type, T fallback) {
        if (value == null || value.isBlank()) return fallback;
        try { return json.readValue(value, type); }
        catch (JsonProcessingException e) { return fallback; }
    }

    private static String cut(String s, int max) {
        return s == null ? null : (s.length() <= max ? s : s.substring(0, max));
    }
}
