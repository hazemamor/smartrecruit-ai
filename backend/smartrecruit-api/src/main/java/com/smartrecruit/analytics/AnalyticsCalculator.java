package com.smartrecruit.analytics;

import com.smartrecruit.analytics.AnalyticsDtos.AnalyticsDto;
import com.smartrecruit.analytics.AnalyticsDtos.Bucket;
import com.smartrecruit.analytics.AnalyticsDtos.Kpi;
import com.smartrecruit.analytics.AnalyticsDtos.Kpis;
import com.smartrecruit.analytics.AnalyticsDtos.LabelValue;
import com.smartrecruit.analytics.AnalyticsDtos.MlAnalytics;
import com.smartrecruit.analytics.AnalyticsDtos.NotificationStats;
import com.smartrecruit.analytics.AnalyticsDtos.TimePoint;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.InterviewStatus;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calculs du tableau de bord avancé, sans accès à la base ni à Spring : tout est testable avec des lignes en mémoire.
 * Toutes les valeurs sont dérivées des données réelles ; rien n'est simulé.
 */
public final class AnalyticsCalculator {
    private AnalyticsCalculator() { }

    public record AppRow(long id, Instant createdAt, ApplicationStatus status, long jobId, String jobTitle) { }
    public record InterviewRow(Instant scheduledAt, InterviewStatus status, Integer score) { }
    public record MatchRow(long applicationId, Integer score, String modelVersion, long jobId, String jobTitle, ApplicationStatus status) { }
    public record SkillRow(String skill, long count) { }

    private static final int TOP = 6;
    private static final String[] BUCKET_LABELS = {"0-19", "20-39", "40-59", "60-79", "80-100"};

    public static AnalyticsDto compute(List<AppRow> apps, List<InterviewRow> interviews, List<MatchRow> matches,
                                       List<SkillRow> skills, int days, Instant now, ZoneId zone, NotificationStats notifications) {
        LocalDate today = now.atZone(zone).toLocalDate();
        LocalDate firstDay = today.minusDays(days - 1L);
        Instant since = firstDay.atStartOfDay(zone).toInstant();
        Instant previousSince = today.minusDays(2L * days - 1).atStartOfDay(zone).toInstant();
        boolean daily = days <= 31;

        // ---- candidatures de la période (cohorte) et de la période précédente
        List<AppRow> cohort = apps.stream().filter(a -> !a.createdAt().isBefore(since)).toList();
        long previous = apps.stream().filter(a -> !a.createdAt().isBefore(previousSince) && a.createdAt().isBefore(since)).count();

        // ---- évolution
        List<LocalDate> starts = bucketStarts(firstDay, today, daily);
        long[] appCounts = new long[starts.size()];
        for (AppRow a : cohort) addToBucket(appCounts, starts, a.createdAt(), zone, daily);
        long[] ivCounts = new long[starts.size()];
        long completed = 0;
        double scoreSum = 0;
        int scored = 0;
        long planned = 0;
        for (InterviewRow i : interviews) {
            if (i.status() == InterviewStatus.SCHEDULED && i.scheduledAt().isAfter(now)) planned++;
            if (i.scheduledAt().isBefore(since) || i.status() == InterviewStatus.CANCELLED) continue;
            addToBucket(ivCounts, starts, i.scheduledAt(), zone, daily);
            if (i.status() == InterviewStatus.COMPLETED) {
                completed++;
                if (i.score() != null) { scoreSum += i.score(); scored++; }
            }
        }

        // ---- tunnel de conversion (statut actuel des candidatures de la période)
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus s : ApplicationStatus.values()) byStatus.put(s, 0L);
        for (AppRow a : cohort) byStatus.merge(a.status(), 1L, Long::sum);
        List<LabelValue> funnel = new ArrayList<>();
        byStatus.forEach((k, v) -> funnel.add(new LabelValue(k.name(), v)));

        long active = cohort.stream().filter(a -> a.status() != ApplicationStatus.WITHDRAWN).count();
        long progressed = cohort.stream().filter(a -> a.status() == ApplicationStatus.SHORTLISTED
                || a.status() == ApplicationStatus.INTERVIEW || a.status() == ApplicationStatus.ACCEPTED).count();
        long accepted = byStatus.get(ApplicationStatus.ACCEPTED);

        // ---- offres les plus demandées
        Map<Long, long[]> perJob = new HashMap<>();
        Map<Long, String> titles = new HashMap<>();
        for (AppRow a : cohort) {
            perJob.computeIfAbsent(a.jobId(), k -> new long[1])[0]++;
            titles.put(a.jobId(), a.jobTitle());
        }
        List<LabelValue> topJobs = perJob.entrySet().stream()
                .sorted(Map.Entry.<Long, long[]>comparingByValue(Comparator.comparingLong(v -> -v[0])).thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP).map(e -> new LabelValue(titles.get(e.getKey()), e.getValue()[0])).toList();

        List<LabelValue> topSkills = skills.stream()
                .sorted(Comparator.comparingLong(SkillRow::count).reversed().thenComparing(SkillRow::skill))
                .limit(8).map(s -> new LabelValue(s.skill(), s.count())).toList();

        Kpis kpis = new Kpis(new Kpi(cohort.size(), previous, delta(cohort.size(), previous)), apps.size(),
                active == 0 ? null : round1(100.0 * progressed / active),
                active == 0 ? null : round1(100.0 * accepted / active),
                planned, completed, scored == 0 ? null : round1(scoreSum / scored));

        return new AnalyticsDto(days, daily ? "DAY" : "WEEK", now, kpis, points(starts, appCounts), points(starts, ivCounts),
                funnel, topJobs, topSkills, ml(matches, apps), notifications);
    }

    // ------------------------------------------------------------------------------------------ résultats ML

    static MlAnalytics ml(List<MatchRow> matches, List<AppRow> apps) {
        long total = apps.stream().filter(a -> a.status() != ApplicationStatus.WITHDRAWN).count();
        List<MatchRow> scored = matches.stream().filter(m -> m.score() != null).toList();
        long notEvaluable = matches.size() - scored.size();

        long[] dist = new long[BUCKET_LABELS.length];
        for (MatchRow m : scored) dist[Math.min(BUCKET_LABELS.length - 1, m.score() / 20)]++;
        List<Bucket> distribution = new ArrayList<>();
        for (int i = 0; i < dist.length; i++) distribution.add(new Bucket(BUCKET_LABELS[i], dist[i]));

        Double average = scored.isEmpty() ? null : round1(scored.stream().mapToInt(MatchRow::score).average().orElse(0));
        Double median = scored.isEmpty() ? null : median(scored.stream().map(MatchRow::score).sorted().toList());

        Map<Long, List<MatchRow>> byJob = new LinkedHashMap<>();
        for (MatchRow m : scored) byJob.computeIfAbsent(m.jobId(), k -> new ArrayList<>()).add(m);
        List<LabelValue> avgByJob = byJob.values().stream()
                .sorted(Comparator.<List<MatchRow>>comparingInt(List::size).reversed())
                .limit(TOP)
                .map(l -> new LabelValue(l.get(0).jobTitle(), round1(l.stream().mapToInt(MatchRow::score).average().orElse(0)))).toList();

        // Score moyen selon le statut ACTUEL : une observation (les décisions humaines restent la référence), pas une validation du modèle.
        Map<ApplicationStatus, List<Integer>> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (MatchRow m : scored) byStatus.computeIfAbsent(m.status(), k -> new ArrayList<>()).add(m.score());
        List<LabelValue> avgByStatus = new ArrayList<>();
        for (ApplicationStatus s : ApplicationStatus.values()) {
            List<Integer> l = byStatus.get(s);
            if (s != ApplicationStatus.WITHDRAWN && l != null && !l.isEmpty()) {
                avgByStatus.add(new LabelValue(s.name(), round1(l.stream().mapToInt(Integer::intValue).average().orElse(0))));
            }
        }

        Map<String, Long> versions = new LinkedHashMap<>();
        for (MatchRow m : matches) versions.merge(m.modelVersion() == null ? "inconnue" : m.modelVersion(), 1L, Long::sum);
        List<LabelValue> modelVersions = versions.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new LabelValue(e.getKey(), e.getValue())).toList();

        return new MlAnalytics(matches.size(), total, total == 0 ? 0 : round1(100.0 * matches.size() / total), average, median,
                notEvaluable, distribution, avgByJob, avgByStatus, modelVersions);
    }

    // ------------------------------------------------------------------------------------------ utilitaires

    static List<LocalDate> bucketStarts(LocalDate firstDay, LocalDate today, boolean daily) {
        List<LocalDate> out = new ArrayList<>();
        if (daily) {
            for (LocalDate d = firstDay; !d.isAfter(today); d = d.plusDays(1)) out.add(d);
        } else {
            for (LocalDate d = firstDay.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); !d.isAfter(today); d = d.plusWeeks(1)) out.add(d);
        }
        return out;
    }

    private static void addToBucket(long[] counts, List<LocalDate> starts, Instant at, ZoneId zone, boolean daily) {
        LocalDate d = at.atZone(zone).toLocalDate();
        long idx = daily ? ChronoUnit.DAYS.between(starts.get(0), d) : ChronoUnit.DAYS.between(starts.get(0), d) / 7;
        if (idx >= 0 && idx < counts.length) counts[(int) idx]++;
    }

    private static List<TimePoint> points(List<LocalDate> starts, long[] counts) {
        List<TimePoint> out = new ArrayList<>();
        for (int i = 0; i < starts.size(); i++) out.add(new TimePoint(starts.get(i).toString(), counts[i]));
        return out;
    }

    private static Double delta(long current, long previous) {
        return previous == 0 ? null : round1(100.0 * (current - previous) / previous);
    }

    static double median(List<Integer> sorted) {
        int n = sorted.size();
        return n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2.0;
    }

    static double round1(double x) { return Math.round(x * 10.0) / 10.0; }
}
