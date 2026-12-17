package com.smartrecruit.analytics;

import com.smartrecruit.analytics.AnalyticsCalculator.AppRow;
import com.smartrecruit.analytics.AnalyticsCalculator.InterviewRow;
import com.smartrecruit.analytics.AnalyticsCalculator.MatchRow;
import com.smartrecruit.analytics.AnalyticsCalculator.SkillRow;
import com.smartrecruit.analytics.AnalyticsDtos.AnalyticsDto;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.InterviewStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalyticsCalculatorTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");   // mercredi
    private static final ZoneId UTC = ZoneId.of("UTC");

    private static Instant daysAgo(int d) { return NOW.minusSeconds(d * 86_400L); }

    private static AppRow app(long id, int daysAgo, ApplicationStatus st) { return new AppRow(id, daysAgo(daysAgo), st, 1L, "Stage PFE - DevOps"); }

    private static AnalyticsDto compute(List<AppRow> apps, List<InterviewRow> iv, List<MatchRow> ml, int days) {
        return AnalyticsCalculator.compute(apps, iv, ml, List.of(new SkillRow("Docker", 3), new SkillRow("Java", 5)), days, NOW, UTC, null);
    }

    @Test
    void dailyBucketsCoverEveryDayOfThePeriodAndComparePreviousPeriod() {
        AnalyticsDto d = compute(List.of(app(1, 0, ApplicationStatus.SUBMITTED), app(2, 5, ApplicationStatus.SUBMITTED), app(3, 12, ApplicationStatus.SHORTLISTED),
                app(4, 40, ApplicationStatus.SUBMITTED), app(5, 90, ApplicationStatus.SUBMITTED)), List.of(), List.of(), 30);
        assertEquals("DAY", d.bucket());
        assertEquals(30, d.applicationsOverTime().size());
        assertEquals("2026-12-16", d.applicationsOverTime().get(29).label());
        assertEquals(3L, d.kpis().newApplications().value());
        assertEquals(1L, d.kpis().newApplications().previous());
        assertEquals(Double.valueOf(200.0), d.kpis().newApplications().deltaPct());
        assertEquals(3L, d.applicationsOverTime().stream().mapToLong(p -> p.value()).sum());
        assertEquals(5L, d.kpis().totalApplications());
    }

    @Test
    void weeklyBucketsStartOnMondays() {
        AnalyticsDto d = compute(List.of(app(1, 1, ApplicationStatus.SUBMITTED)), List.of(), List.of(), 90);
        assertEquals("WEEK", d.bucket());
        assertEquals("2026-09-14", d.applicationsOverTime().get(0).label());
        assertEquals("2026-12-14", d.applicationsOverTime().get(d.applicationsOverTime().size() - 1).label());
        assertEquals(14, d.applicationsOverTime().size());
        assertEquals(1L, d.applicationsOverTime().get(13).value());
    }

    @Test
    void ratesAreComputedOnNonWithdrawnApplications() {
        AnalyticsDto d = compute(List.of(app(1, 2, ApplicationStatus.SHORTLISTED), app(2, 3, ApplicationStatus.SHORTLISTED), app(3, 4, ApplicationStatus.ACCEPTED),
                app(4, 5, ApplicationStatus.SUBMITTED), app(5, 6, ApplicationStatus.WITHDRAWN)), List.of(), List.of(), 30);
        assertEquals(Double.valueOf(75.0), d.kpis().progressRatePct());
        assertEquals(Double.valueOf(25.0), d.kpis().acceptanceRatePct());
        assertEquals(1.0, d.funnel().stream().filter(f -> f.label().equals("WITHDRAWN")).findFirst().get().value());
        assertEquals("Docker", d.topSkills().get(1).label());
        assertEquals("Java", d.topSkills().get(0).label());
    }

    @Test
    void interviewsIgnoreCancelledOnesAndAverageScores() {
        List<InterviewRow> iv = List.of(
                new InterviewRow(daysAgo(3), InterviewStatus.COMPLETED, 8),
                new InterviewRow(daysAgo(5), InterviewStatus.COMPLETED, 6),
                new InterviewRow(daysAgo(4), InterviewStatus.CANCELLED, null),
                new InterviewRow(NOW.plusSeconds(86_400L * 2), InterviewStatus.SCHEDULED, null));
        AnalyticsDto d = compute(List.of(), iv, List.of(), 30);
        assertEquals(2L, d.kpis().interviewsCompleted());
        assertEquals(1L, d.kpis().interviewsPlanned());
        assertEquals(Double.valueOf(7.0), d.kpis().averageInterviewScore());
        assertEquals(2L, d.interviewsOverTime().stream().mapToLong(p -> p.value()).sum());
    }

    @Test
    void mlAnalyticsSummarisesDistributionCoverageAndStatuses() {
        List<AppRow> apps = List.of(app(1, 1, ApplicationStatus.ACCEPTED), app(2, 1, ApplicationStatus.REJECTED), app(3, 1, ApplicationStatus.SUBMITTED),
                app(4, 1, ApplicationStatus.SUBMITTED), app(5, 1, ApplicationStatus.SUBMITTED), app(6, 1, ApplicationStatus.WITHDRAWN));
        List<MatchRow> ml = List.of(
                new MatchRow(1, 100, "weighted-tfidf-1.0.0+abc", 1, "Stage PFE - DevOps", ApplicationStatus.ACCEPTED),
                new MatchRow(2, 10, "weighted-tfidf-1.0.0+abc", 1, "Stage PFE - DevOps", ApplicationStatus.REJECTED),
                new MatchRow(3, 55, "weighted-tfidf-1.0.0+abc", 1, "Stage PFE - DevOps", ApplicationStatus.SUBMITTED),
                new MatchRow(4, 85, "weighted-tfidf-1.0.0+abc", 1, "Stage PFE - DevOps", ApplicationStatus.SUBMITTED),
                new MatchRow(5, null, "weighted-tfidf-1.0.0+abc", 1, "Stage PFE - DevOps", ApplicationStatus.SUBMITTED));
        AnalyticsDtos.MlAnalytics m = compute(apps, List.of(), ml, 30).ml();
        assertEquals(5L, m.analyzed());
        assertEquals(5L, m.totalApplications());                     // la candidature retirée n'est pas comptée
        assertEquals(100.0, m.coveragePct());
        assertEquals(1L, m.notEvaluable());
        assertEquals(Double.valueOf(62.5), m.averageScore());
        assertEquals(Double.valueOf(70.0), m.medianScore());
        assertEquals(List.of(1L, 0L, 1L, 0L, 2L), m.distribution().stream().map(b -> b.count()).toList());
        assertEquals(100.0, m.averageByStatus().stream().filter(x -> x.label().equals("ACCEPTED")).findFirst().get().value());
        assertEquals(70.0, m.averageByStatus().stream().filter(x -> x.label().equals("SUBMITTED")).findFirst().get().value());
        assertEquals(10.0, m.averageByStatus().stream().filter(x -> x.label().equals("REJECTED")).findFirst().get().value());
        assertEquals(1, m.modelVersions().size());
    }

    @Test
    void emptyDataGivesZeroesAndNulls() {
        AnalyticsDto d = compute(List.of(), List.of(), List.of(), 30);
        assertEquals(0L, d.kpis().newApplications().value());
        assertNull(d.kpis().newApplications().deltaPct());
        assertNull(d.kpis().progressRatePct());
        assertNull(d.kpis().averageInterviewScore());
        assertNull(d.ml().averageScore());
        assertEquals(0.0, d.ml().coveragePct());
        assertTrue(d.topJobs().isEmpty());
        assertEquals(5, d.ml().distribution().size());
    }
}
