package com.smartrecruit.ai.rag;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Découpe un texte en passages d'environ {@code size} caractères, par paragraphes, avec chevauchement. */
@Component
public class TextChunker {

    public List<String> split(String text, int size, int overlap) {
        if (text == null || text.isBlank()) return List.of();
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n').replaceAll("[ \\t]+", " ");
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String piece : pieces(normalized, size)) {
            if (cur.length() > 0 && cur.length() + piece.length() + 2 > size) {
                out.add(cur.toString().trim());
                cur = new StringBuilder(tail(cur, overlap));
            }
            if (cur.length() > 0) cur.append("\n\n");
            cur.append(piece);
        }
        if (!cur.toString().isBlank()) out.add(cur.toString().trim());
        return out;
    }

    private static List<String> pieces(String text, int size) {
        List<String> res = new ArrayList<>();
        for (String para : text.split("\\n\\s*\\n")) {
            String p = para.trim();
            if (p.isEmpty()) continue;
            if (p.length() <= size) { res.add(p); continue; }
            int start = 0;
            while (start < p.length()) {
                int end = Math.min(start + size, p.length());
                if (end < p.length()) {
                    int space = p.lastIndexOf(' ', end);
                    if (space > start + size / 2) end = space;
                }
                String part = p.substring(start, end).trim();
                if (!part.isEmpty()) res.add(part);
                start = end;
            }
        }
        return res;
    }

    private static String tail(StringBuilder cur, int overlap) {
        if (overlap <= 0 || cur.length() <= overlap) return "";
        String s = cur.substring(cur.length() - overlap);
        int idx = s.indexOf(' ');
        return idx >= 0 ? s.substring(idx + 1) : s;
    }
}
