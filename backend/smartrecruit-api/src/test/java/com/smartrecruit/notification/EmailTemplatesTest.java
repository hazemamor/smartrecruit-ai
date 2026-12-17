package com.smartrecruit.notification;

import com.smartrecruit.enums.ApplicationStatus;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmailTemplatesTest {

    private static final String URL = "http://localhost:4200/applications";

    @Test
    void noEmailForStatusesInitiatedByTheCandidate() {
        assertNull(EmailTemplates.statusChanged("Ahmed Ben Ali", "Dev", ApplicationStatus.WITHDRAWN, URL));
        assertNull(EmailTemplates.statusChanged("Ahmed Ben Ali", "Dev", ApplicationStatus.SUBMITTED, URL));
    }

    @Test
    void everyNotifiedStatusProducesAGreetedMessageWithLink() {
        for (ApplicationStatus s : new ApplicationStatus[]{ApplicationStatus.UNDER_REVIEW, ApplicationStatus.SHORTLISTED,
                ApplicationStatus.INTERVIEW, ApplicationStatus.ACCEPTED, ApplicationStatus.REJECTED}) {
            EmailTemplates.Message m = EmailTemplates.statusChanged("Ahmed Ben Ali", "Stage PFE - DevOps", s, URL);
            assertTrue(m.text().startsWith("Bonjour Ahmed,"));
            assertTrue(m.text().contains("Stage PFE - DevOps"));
            assertTrue(m.text().contains(URL));
            assertTrue(m.html().contains("href=\"" + URL + "\""));
            assertFalse(m.subject().isBlank());
        }
    }

    @Test
    void rejectionIsRespectfulAndNeverMentionsScoresOrAi() {
        EmailTemplates.Message m = EmailTemplates.statusChanged("Ahmed", "Dev", ApplicationStatus.REJECTED, URL);
        String all = (m.subject() + m.text() + m.html()).toLowerCase();
        assertTrue(all.contains("n'a malheureusement pas été retenue"));
        assertFalse(all.contains("score"));
        assertFalse(all.contains("matching"));
        assertFalse(all.contains("intelligence artificielle"));
    }

    @Test
    void textFromTheDatabaseIsEscapedAndCannotInjectHeaders() {
        String evil = "Dev <script>alert(1)</script>\r\nBcc: attacker@evil.test";
        EmailTemplates.Message m = EmailTemplates.statusChanged("Ahmed", evil, ApplicationStatus.UNDER_REVIEW, URL);
        assertFalse(m.html().contains("<script>"));
        assertTrue(m.html().contains("&lt;script&gt;"));
        assertFalse(m.subject().contains("\n"));
        assertFalse(m.subject().contains("\r"));
        EmailTemplates.Message s = EmailTemplates.applicationSubmitted("Ahmed", evil, URL);
        assertFalse(s.subject().contains("\n"));
    }

    @Test
    void interviewMessageContainsFrenchDateFormatAndLocation() {
        ZonedDateTime when = ZonedDateTime.of(2026, 12, 18, 14, 30, 0, 0, ZoneId.of("Africa/Tunis"));
        EmailTemplates.Message m = EmailTemplates.interviewScheduled("Ahmed Ben Ali", "Dev Java", when, "Visioconférence",
                "https://meet.example.org/abc", "http://localhost:4200/interviews");
        assertTrue(m.text().contains("Vendredi 18 décembre 2026 à 14:30"));
        assertTrue(m.text().contains("Visioconférence"));
        assertTrue(m.text().contains("https://meet.example.org/abc"));
        assertEquals("Votre entretien est planifié", m.subject());
    }

    @Test
    void cancelledInterviewMentionsTheDate() {
        ZonedDateTime when = ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, ZoneId.of("Africa/Tunis"));
        EmailTemplates.Message m = EmailTemplates.interviewCancelled("Ahmed", "Dev", when, URL);
        assertTrue(m.text().contains("18 décembre 2026"));
        assertEquals("Votre entretien a été annulé", m.subject());
    }

    @Test
    void greetingHandlesMissingNames() {
        assertTrue(EmailTemplates.applicationSubmitted(null, "Dev", URL).text().startsWith("Bonjour ,"));
        assertEquals("Ahmed", EmailTemplates.firstName("  Ahmed   Ben Ali "));
    }
}
