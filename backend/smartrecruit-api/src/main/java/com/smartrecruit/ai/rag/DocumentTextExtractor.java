package com.smartrecruit.ai.rag;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.file.Paths;
import java.util.Locale;

/** Extrait le texte d'un document RH (PDF, TXT ou Markdown) après contrôle du type réel et de la taille. */
@Component
public class DocumentTextExtractor {

    private final long maxBytes;

    public DocumentTextExtractor(@Value("${app.max-file-size-bytes}") long maxBytes) { this.maxBytes = maxBytes; }

    public record Extracted(String text, String safeName, long size) { }

    public Extracted extract(MultipartFile file, int maxChars) {
        if (file == null || file.isEmpty()) throw bad(HttpStatus.BAD_REQUEST, "Le fichier est vide.");
        if (file.getSize() > maxBytes) throw bad(HttpStatus.PAYLOAD_TOO_LARGE, "Le fichier dépasse 5 Mo.");
        String name = safeName(file.getOriginalFilename());
        String ext = name.contains(".") ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT) : "";
        byte[] bytes;
        try { bytes = file.getBytes(); } catch (IOException e) { throw bad(HttpStatus.BAD_REQUEST, "Lecture du fichier impossible."); }

        String text = switch (ext) {
            case "pdf" -> pdf(bytes);
            case "txt", "md" -> plain(bytes);
            default -> throw bad(HttpStatus.BAD_REQUEST, "Formats acceptés : PDF, TXT, MD.");
        };
        text = text.replace("\u0000", "").trim();
        if (text.isEmpty()) throw bad(HttpStatus.UNPROCESSABLE_ENTITY,
                "Aucun texte exploitable (PDF scanné ?). L'OCR n'est pas encore pris en charge.");
        if (text.length() > maxChars) throw bad(HttpStatus.PAYLOAD_TOO_LARGE, "Document trop long (maximum " + maxChars + " caractères).");
        return new Extracted(text, name, bytes.length);
    }

    private String pdf(byte[] bytes) {
        if (bytes.length < 5 || !new String(bytes, 0, 5, StandardCharsets.ISO_8859_1).equals("%PDF-")) {
            throw bad(HttpStatus.BAD_REQUEST, "Le contenu du fichier n'est pas un PDF valide.");
        }
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(doc);
        } catch (IOException | RuntimeException e) {
            throw bad(HttpStatus.UNPROCESSABLE_ENTITY, "PDF illisible ou protégé.");
        }
    }

    private String plain(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw bad(HttpStatus.BAD_REQUEST, "Le fichier texte doit être encodé en UTF-8.");
        }
    }

    private static String safeName(String name) {
        String n = name == null ? "document" : Paths.get(name.replace('\\', '/')).getFileName().toString();
        n = n.replaceAll("[\\p{Cntrl}]", "").trim();
        if (n.isEmpty()) n = "document";
        return n.length() > 200 ? n.substring(n.length() - 200) : n;
    }

    private static ResponseStatusException bad(HttpStatus s, String m) { return new ResponseStatusException(s, m); }
}
