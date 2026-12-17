package com.smartrecruit.analytics;

import com.smartrecruit.analytics.AnalyticsCalculator.AppRow;
import com.smartrecruit.analytics.AnalyticsCalculator.InterviewRow;
import com.smartrecruit.analytics.AnalyticsCalculator.MatchRow;
import com.smartrecruit.analytics.AnalyticsCalculator.SkillRow;
import com.smartrecruit.analytics.AnalyticsDtos.AnalyticsDto;
import com.smartrecruit.analytics.AnalyticsDtos.LabelValue;
import com.smartrecruit.analytics.AnalyticsDtos.NotificationStats;
import com.smartrecruit.entity.NotificationLog;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.InterviewStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.notification.NotificationProperties;
import com.smartrecruit.repository.AnalyticsRepository;
import com.smartrecruit.repository.NotificationLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Tableau de bord avancé : un recruteur voit ses offres, un administrateur toute la plateforme, un candidat rien. */
@Service
public class AnalyticsService {

    private final AnalyticsRepository repo;
    private final NotificationLogRepository notifications;
    private final NotificationProperties props;

    public AnalyticsService(AnalyticsRepository repo, NotificationLogRepository notifications, NotificationProperties props) {
        this.repo = repo;
        this.notifications = notifications;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public AnalyticsDto analytics(User me, int requestedDays) {
        if (me.getRole() == Role.CANDIDATE) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès refusé.");
        int days = Math.max(7, Math.min(365, requestedDays));
        long rid = me.getRole() == Role.ADMIN ? 0L : me.getId();
        Instant now = Instant.now();

        List<AppRow> apps = new ArrayList<>();
        for (Object[] r : repo.applications(rid)) {
            apps.add(new AppRow((Long) r[0], (Instant) r[1], (ApplicationStatus) r[2], (Long) r[3], (String) r[4]));
        }
        List<InterviewRow> interviews = new ArrayList<>();
        for (Object[] r : repo.interviews(rid)) {
            interviews.add(new InterviewRow((Instant) r[0], (InterviewStatus) r[1], (Integer) r[2]));
        }
        List<MatchRow> matches = new ArrayList<>();
        for (Object[] r : repo.latestMatching(rid)) {
            matches.add(new MatchRow((Long) r[0], (Integer) r[1], (String) r[2], (Long) r[3], (String) r[4], (ApplicationStatus) r[5]));
        }
        List<SkillRow> skills = new ArrayList<>();
        for (Object[] r : repo.requiredSkillCounts(rid)) skills.add(new SkillRow((String) r[0], (Long) r[1]));

        NotificationStats stats = me.getRole() == Role.ADMIN ? notificationStats(now.minusSeconds(days * 86_400L)) : null;
        return AnalyticsCalculator.compute(apps, interviews, matches, skills, days, now, zone(), stats);
    }

    private NotificationStats notificationStats(Instant since) {
        List<LabelValue> byType = new ArrayList<>();
        for (Object[] r : notifications.countByType(since)) byType.add(new LabelValue((String) r[0], (Long) r[1]));
        return new NotificationStats(
                notifications.countByStatusAndCreatedAtAfter(NotificationLog.SENT, since),
                notifications.countByStatusAndCreatedAtAfter(NotificationLog.FAILED, since),
                notifications.countByStatusAndCreatedAtAfter(NotificationLog.SKIPPED, since), byType);
    }

    private ZoneId zone() {
        try { return ZoneId.of(props.getTimezone()); }
        catch (DateTimeException e) { return ZoneId.of("UTC"); }
    }
}
