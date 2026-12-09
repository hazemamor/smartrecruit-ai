package com.smartrecruit.service;

import com.smartrecruit.dto.Dtos.ResumeDto;
import com.smartrecruit.entity.Resume;
import com.smartrecruit.entity.User;
import com.smartrecruit.enums.Role;
import com.smartrecruit.mapper.Mappers;
import com.smartrecruit.repository.ApplicationRepository;
import com.smartrecruit.repository.ResumeRepository;
import com.smartrecruit.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.UUID;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Stockage privé des CV : type réel vérifié (signature %PDF-), nom de stockage aléatoire,
 * dossier hors web, autorisation vérifiée à chaque téléchargement (cf. cahier des charges 8.2).
 */
@Service
public class ResumeService {

    public record Download(Resource resource, String filename) { }

    private final Path root;
    private final long maxBytes;
    private final ResumeRepository resumes;
    private final ApplicationRepository applications;
    private final UserRepository users;
    private final AuditService audit;

    public ResumeService(@Value("${app.storage-dir}") String dir,
                         @Value("${app.max-file-size-bytes}") long maxBytes,
                         ResumeRepository resumes, ApplicationRepository applications,
                         UserRepository users, AuditService audit) throws IOException {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        Files.createDirectories(root);
        this.maxBytes = maxBytes;
        this.resumes = resumes;
        this.applications = applications;
        this.users = users;
        this.audit = audit;
    }

    @Transactional
    public ResumeDto upload(User me, MultipartFile file) {
        if (file == null || file.isEmpty()) throw bad("Le fichier est vide.");
        if (file.getSize() > maxBytes) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Le fichier dépasse 5 Mo.");

        String original = sanitize(file.getOriginalFilename());
        if (!original.toLowerCase().endsWith(".pdf")) throw bad("Seuls les fichiers PDF sont acceptés.");

        byte[] bytes;
        try { bytes = file.getBytes(); }
        catch (IOException e) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Lecture du fichier impossible."); }
        if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.ISO_8859_1).equals("%PDF-")) {
            throw bad("Le contenu du fichier n'est pas un PDF valide.");
        }

        String stored = UUID.randomUUID() + ".pdf";
        Path target = root.resolve(stored).normalize();
        if (!target.startsWith(root)) throw bad("Nom de fichier invalide.");
        try { Files.write(target, bytes); }
        catch (IOException e) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Enregistrement du fichier impossible."); }

        Resume r = resumes.save(Resume.builder()
                .owner(users.getReferenceById(me.getId()))
                .originalName(original).storedName(stored).contentType("application/pdf")
                .sizeBytes(bytes.length).version((int) resumes.countByOwnerId(me.getId()) + 1).build());
        audit.log(me.getEmail(), "RESUME_UPLOADED", "resume#" + r.getId());
        return Mappers.resume(r);
    }

    @Transactional(readOnly = true)
    public List<ResumeDto> mine(User me) {
        return resumes.findByOwnerIdOrderByUploadedAtDesc(me.getId()).stream().map(Mappers::resume).toList();
    }

    @Transactional(readOnly = true)
    public Download download(User me, Long id) {
        Resume r = resumes.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "CV introuvable."));
        boolean allowed = me.getRole() == Role.ADMIN
                || r.getOwner().getId().equals(me.getId())
                || (me.getRole() == Role.RECRUITER && applications.existsByResumeIdAndJobCreatedById(id, me.getId()));
        if (!allowed) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès à ce CV refusé.");

        Path p = root.resolve(r.getStoredName()).normalize();
        if (!p.startsWith(root) || !Files.isReadable(p)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Fichier introuvable.");
        audit.log(me.getEmail(), "RESUME_DOWNLOADED", "resume#" + id);
        return new Download(new FileSystemResource(p), r.getOriginalName());
    }

    /**
     * Texte brut d'un CV (PDFBox), limité à maxChars. Aucun contrôle d'accès ici : l'appelant a déjà vérifié
     * les droits sur la candidature. Retourne une chaîne vide pour un PDF scanné ou illisible (OCR non géré).
     */
    public String textOf(Resume r, int maxChars) {
        if (r == null) return "";
        Path p = root.resolve(r.getStoredName()).normalize();
        if (!p.startsWith(root) || !Files.isReadable(p)) return "";
        try (PDDocument doc = Loader.loadPDF(p.toFile())) {
            String t = new PDFTextStripper().getText(doc).replaceAll("[ \\t]+", " ").trim();
            return t.length() > maxChars ? t.substring(0, maxChars) : t;
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    private static String sanitize(String name) {
        String n = name == null ? "cv.pdf" : Paths.get(name.replace('\\', '/')).getFileName().toString();
        n = n.replaceAll("[\\p{Cntrl}]", "").trim();
        if (n.isEmpty()) n = "cv.pdf";
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
}
