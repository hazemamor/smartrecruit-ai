package com.smartrecruit.config;

import com.smartrecruit.entity.Job;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.JobStatus;
import com.smartrecruit.enums.Role;
import com.smartrecruit.repository.JobRepository;
import com.smartrecruit.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Crée le compte administrateur initial et, si SEED_DEMO=true, un jeu de données de démonstration. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository users;
    private final JobRepository jobs;
    private final PasswordEncoder encoder;

    @Value("${app.admin.email}") private String adminEmail;
    @Value("${app.admin.password}") private String adminPassword;
    @Value("${app.seed-demo:false}") private boolean seedDemo;

    @Override
    @Transactional
    public void run(String... args) {
        if (!users.existsByEmailIgnoreCase(adminEmail)) {
            users.save(user("Administrateur", adminEmail, adminPassword, Role.ADMIN));
            log.info("Compte administrateur créé : {}", adminEmail);
        }
        if (seedDemo && !users.existsByEmailIgnoreCase("recruiter@smartrecruit.local")) {
            User rec = users.save(user("Salma Trabelsi", "recruiter@smartrecruit.local", "Recruiter#123", Role.RECRUITER));
            users.save(user("Yassine Ben Salah", "candidate@smartrecruit.local", "Candidate#123", Role.CANDIDATE));
            jobs.saveAll(List.of(
                job(rec, "Ingénieur Full-Stack Java / Angular", "Tunis", "CDI", "Débutant accepté", "Bac+5",
                        "Rejoignez l'équipe produit pour concevoir des API Spring Boot et des interfaces Angular.",
                        List.of("Java", "Spring Boot", "Angular", "PostgreSQL"), List.of("Docker", "Git")),
                job(rec, "Data Scientist - NLP", "Tunis (hybride)", "CDI", "2 à 4 ans", "Bac+5",
                        "Développez des modèles d'extraction d'information et de matching sur des CV.",
                        List.of("Python", "Scikit-learn", "NLP"), List.of("FastAPI", "Docker")),
                job(rec, "Stage PFE - DevOps", "Sfax", "Stage", "Aucune", "Bac+4/5",
                        "Industrialisez le déploiement de la plateforme : CI/CD, conteneurs, supervision.",
                        List.of("Docker", "Linux", "CI/CD"), List.of("Kubernetes"))));
            log.info("Données de démonstration créées (recruiter@/candidate@smartrecruit.local).");
        }
    }

    private User user(String name, String email, String pwd, Role role) {
        return User.builder().fullName(name).email(email.toLowerCase()).passwordHash(encoder.encode(pwd)).role(role).enabled(true).build();
    }

    private Job job(User owner, String title, String loc, String contract, String exp, String edu,
                    String desc, List<String> req, List<String> nice) {
        return Job.builder().title(title).description(desc).department("Ingénierie").location(loc)
                .contractType(contract).experienceLevel(exp).educationLevel(edu)
                .requiredSkills(new java.util.ArrayList<>(req)).niceToHaveSkills(new java.util.ArrayList<>(nice))
                .status(JobStatus.PUBLISHED).publicationDate(Instant.now()).deadline(LocalDate.now().plusMonths(2))
                .createdBy(owner).build();
    }
}
