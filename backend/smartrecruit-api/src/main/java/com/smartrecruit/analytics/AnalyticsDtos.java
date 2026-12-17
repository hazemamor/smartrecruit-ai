package com.smartrecruit.analytics;

import java.time.Instant;
import java.util.List;

/** Objets de transfert du tableau de bord avancé (GET /api/dashboard/analytics). */
public final class AnalyticsDtos {
    private AnalyticsDtos() { }

    public record LabelValue(String label, double value) { }

    /** label = date ISO du début de la période (jour ou semaine). */
    public record TimePoint(String label, long value) { }

    public record Bucket(String label, long count) { }

    /** deltaPct = évolution en % par rapport à la période précédente de même durée ; null si la période précédente est vide. */
    public record Kpi(long value, long previous, Double deltaPct) { }

    public record Kpis(Kpi newApplications, long totalApplications, Double progressRatePct, Double acceptanceRatePct,
                       long interviewsPlanned, long interviewsCompleted, Double averageInterviewScore) { }

    public record MlAnalytics(long analyzed, long totalApplications, double coveragePct, Double averageScore,
                              Double medianScore, long notEvaluable, List<Bucket> distribution,
                              List<LabelValue> averageByJob, List<LabelValue> averageByStatus,
                              List<LabelValue> modelVersions) { }

    public record NotificationStats(long sent, long failed, long skipped, List<LabelValue> byType) { }

    public record AnalyticsDto(int days, String bucket, Instant generatedAt, Kpis kpis,
                               List<TimePoint> applicationsOverTime, List<TimePoint> interviewsOverTime,
                               List<LabelValue> funnel, List<LabelValue> topJobs, List<LabelValue> topSkills,
                               MlAnalytics ml, NotificationStats notifications) { }
}
