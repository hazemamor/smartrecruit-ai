package com.smartrecruit.ai.ml;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrecruit.ai.service.AiAuditService;
import com.smartrecruit.entity.Application;
import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.Resume;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.ApplicationStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.JobRepository;
import com.smartrecruit.repository.MatchingResultRepository;
import com.smartrecruit.repository.UserRepository;
import com.smartrecruit.service.ResumeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MlMatchingServiceTest {

    private ApplicationRepository applications;
    private JobRepository jobs;
    private UserRepository users;
    private MatchingResultRepository results;
    private ResumeService resumes;
    private MlClient ml;
    private AiAuditService audit;
    private MlMatchingService service;

    private User owner;
    private Application application;

    @BeforeEach
    void setUp() {
        applications = mock(ApplicationRepository.class);
        jobs = mock(JobRepository.class);
        users = mock(UserRepository.class);
        results = mock(MatchingResultRepository.class);
        resumes = mock(ResumeService.class);
        ml = mock(MlClient.class);
        audit = mock(AiAuditService.class);
        service = new MlMatchingService(applications, jobs, users, results, resumes, ml, new MlProperties(), audit,
                new ObjectMapper(), mock(PlatformTransactionManager.class));

        owner = User.builder().id(1L).fullName("Recruteur").email("rec@smartrecruit.local").role(Role.RECRUITER).build();
        User candidate = User.builder().id(2L).fullName("Ahmed Ben Ali").email("ahmed@mail.tn").role(Role.CANDIDATE).build();
        Job job = Job.builder().id(5L).title("Développeur Java").description("API REST").createdBy(owner)
                .requiredSkills(List.of("Java")).niceToHaveSkills(List.of("Docker")).experienceLevel("2 à 4 ans").build();
        Resume resume = Resume.builder().id(3L).build();
        application = Application.builder().id(7L).candidate(candidate).job(job).resume(resume)
                .status(ApplicationStatus.SUBMITTED).build();
        when(applications.findById(7L)).thenReturn(Optional.of(application));
        when(applications.getReferenceById(7L)).thenReturn(application);
        when(users.getReferenceById(1L)).thenReturn(owner);
        when(results.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static MlDtos.MatchResponse response(Integer score) {
        return new MlDtos.MatchResponse("7", score, "weighted-tfidf", "weighted-tfidf-1.0.0+abc",
                List.of(new MlDtos.Criterion("SKILLS", "Compétences", 0.5, 0.5, 0.8, 40.0, true, "1/1 trouvée")),
                new MlDtos.Skills(List.of("Java"), List.of(), List.of(), List.of("Docker")),
                0.2, null, 2.0, null, null, List.of("Score indicatif"), Map.of("weightSkills", 0.5));
    }

    @Test
    void candidateCannotUseMatching() {
        User candidate = User.builder().id(2L).role(Role.CANDIDATE).email("c@x.tn").build();
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.compute(candidate, 7L));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verify(ml, never()).match(any());
    }

    @Test
    void recruiterCannotComputeOnSomeoneElsesJob() {
        User other = User.builder().id(99L).role(Role.RECRUITER).email("other@x.tn").build();
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.compute(other, 7L));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verify(ml, never()).match(any());
    }

    @Test
    void personalDataNeverReachesTheMlService() {
        when(resumes.textOf(any(), anyInt())).thenReturn("Ahmed Ben Ali ahmed@mail.tn +216 20 123 456 Java Spring Boot 2019 - 2022");
        AtomicReference<MlDtos.MatchRequest> sent = new AtomicReference<>();
        when(ml.match(any())).thenAnswer(inv -> {
            sent.set(inv.getArgument(0));
            return response(80);
        });

        MatchingDtos.MatchingResultDto dto = service.compute(owner, 7L);

        String text = sent.get().resumeText();
        assertFalse(text.contains("Ahmed"));
        assertFalse(text.contains("@mail.tn"));
        assertFalse(text.contains("123 456"));
        assertTrue(text.contains("2019 - 2022"));
        assertEquals(List.of("Java"), sent.get().job().requiredSkills());
        assertEquals(80, dto.score());
        assertEquals("Ahmed Ben Ali", dto.candidateName());
        assertEquals(List.of("Docker"), dto.skills().niceMissing());
        assertEquals(1, dto.criteria().size());
        assertEquals(0.5, dto.parameters().get("weightSkills"));
        verify(audit).log(eq("rec@smartrecruit.local"), eq("ML_MATCH"), anyString(), eq(false));
    }

    @Test
    void scoreStaysNullWhenResumeHasNoText() {
        when(resumes.textOf(any(), anyInt())).thenReturn("");
        when(ml.match(any())).thenReturn(response(null));
        assertNull(service.compute(owner, 7L).score());
    }

    @Test
    void mlOutageIsReportedAsServiceUnavailableAndAudited() {
        when(resumes.textOf(any(), anyInt())).thenReturn("Java");
        when(ml.match(any())).thenThrow(new MlUnavailableException("Service ML injoignable"));

        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.compute(owner, 7L));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, e.getStatusCode());
        verify(audit).log(eq("rec@smartrecruit.local"), eq("ML_ERROR"), anyString(), eq(false));
        verify(results, never()).save(any());
    }
}
