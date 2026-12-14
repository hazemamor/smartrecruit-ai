"""Extraction des indicateurs d'un CV : sections, années d'expérience, niveau de formation, similarité TF-IDF.

Tout est déterministe et explicable : chaque valeur peut être justifiée au recruteur (plages de dates trouvées,
diplôme repéré, compétences trouvées). Aucun appel réseau, aucun LLM : le texte d'un CV (donnée non fiable)
n'est jamais interprété comme une instruction.
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field
from datetime import date

from .normalization import normalize, strip_accents

# --------------------------------------------------------------------------------------- sections

_HEADINGS: dict[str, set[str]] = {
    "experience": {
        "experience", "experiences", "experience professionnelle", "experiences professionnelles",
        "parcours professionnel", "parcours", "work experience", "professional experience",
        "employment history", "career history", "stages et experiences", "stages", "experience pratique",
    },
    "education": {
        "formation", "formations", "education", "diplomes", "diplome", "etudes", "parcours academique",
        "parcours universitaire", "academic background", "formation academique", "cursus",
        "etudes et formations", "education and training",
    },
    "skills": {
        "competences", "competences techniques", "skills", "technical skills", "technologies",
        "competences cles", "outils", "environnement technique", "hard skills", "soft skills",
    },
    "projects": {
        "projets", "projet", "projects", "projets personnels", "personal projects", "realisations",
        "projets academiques", "academic projects", "side projects", "projets realises", "projets pfe",
    },
    "languages": {"langues", "languages", "competences linguistiques"},
    "certifications": {"certifications", "certificats", "certificates", "certification"},
    "other": {
        "profil", "summary", "resume", "a propos", "about", "about me", "interets", "centres d interet",
        "hobbies", "loisirs", "references", "contact", "informations personnelles", "objectif",
    },
}
_HEADING_INDEX = {h: sec for sec, hs in _HEADINGS.items() for h in hs}


def _heading_of(line: str) -> str | None:
    """Retourne la section si la ligne est un titre (courte, sans chiffres, connue)."""
    stripped = line.strip()
    if not stripped or len(stripped) > 45:
        return None
    key = normalize(stripped)
    if not key or len(key.split()) > 5 or any(ch.isdigit() for ch in key):
        return None
    return _HEADING_INDEX.get(key)


def split_sections(text: str) -> list[tuple[str, str]]:
    """Liste de (section, ligne). Section « unknown » avant le premier titre reconnu."""
    current = "unknown"
    out: list[tuple[str, str]] = []
    for raw in (text or "").splitlines():
        line = raw.strip()
        if not line:
            continue
        sec = _heading_of(line)
        if sec is not None:
            current = sec
            continue
        out.append((current, line))
    return out


def section_text(lines: list[tuple[str, str]], section: str) -> str:
    return "\n".join(l for s, l in lines if s == section)


# --------------------------------------------------------------------------------------- expérience

_MONTHS = {
    "janvier": 1, "jan": 1, "january": 1, "fevrier": 2, "fev": 2, "feb": 2, "february": 2, "mars": 3, "mar": 3,
    "march": 3, "avril": 4, "avr": 4, "apr": 4, "april": 4, "mai": 5, "may": 5, "juin": 6, "jun": 6, "june": 6,
    "juillet": 7, "juil": 7, "jul": 7, "july": 7, "aout": 8, "aug": 8, "august": 8, "septembre": 9, "sept": 9,
    "sep": 9, "september": 9, "octobre": 10, "oct": 10, "october": 10, "novembre": 11, "nov": 11,
    "november": 11, "decembre": 12, "dec": 12, "december": 12,
}


def _mon(g: str) -> str:
    return rf"(?:(?P<{g}n>\d{{1,2}})\s*[/.]\s*|(?P<{g}w>[a-z]{{3,9}})\.?\s+)?"


_YEAR = r"(?P<{g}y>(?:19|20)\d{{2}})"
_PRESENT = r"(?P<now>present|actuel(?:lement)?|aujourd'?\s?hui|en cours|ce jour|current|now|today|ongoing)"
_RANGE = re.compile(
    _mon("a") + _YEAR.format(g="a") + r"\s*(?:-|to|a|au|jusqu'?a|until)\s*"
    + r"(?:" + _mon("b") + _YEAR.format(g="b") + r"|" + _PRESENT + r")"
)
_EXPLICIT = re.compile(
    r"(?<!\d)(\d{1,2})\s*\+?\s*(?:ans?|annees?|years?|yrs?)\s*(?:d'?\s*|of\s+)?(?:experience|exp\b)"
)
_EDU_LINE = re.compile(
    r"\b(licence|bachelor|master|mastere|msc|mba|doctorat|phd|diplome|ingenieur|universite|university|faculte|"
    r"ecole|school|institut|institute|college|baccalaureat|bts|dut|bac\s*\+|cycle|formation|degree|etudiant|student)\b"
)


@dataclass
class ExperienceInfo:
    years: float | None
    source: str  # "plages de dates", "déclaré dans le CV", "aucune"
    ranges_years: float | None = None
    declared_years: float | None = None


def _month_value(num: str | None, word: str | None) -> int | None:
    if num:
        n = int(num)
        return n if 1 <= n <= 12 else None
    if word:
        return _MONTHS.get(word)
    return None


def detect_experience(lines: list[tuple[str, str]], today: date | None = None) -> ExperienceInfo:
    today = today or date.today()
    now_t = today.year + (today.month - 0.5) / 12
    intervals: list[tuple[float, float]] = []
    declared: list[float] = []

    for section, line in lines:
        light = strip_accents(line)
        for m in _EXPLICIT.finditer(light):
            declared.append(min(float(m.group(1)), 45.0))
        if section not in ("experience", "unknown"):
            continue
        if section == "unknown" and _EDU_LINE.search(light):
            continue
        for m in _RANGE.finditer(light):
            y1 = int(m.group("ay"))
            m1 = _month_value(m.group("an"), m.group("aw"))
            start = y1 + (m1 - 0.5) / 12 if m1 else y1 + 0.5      # mois inconnu : milieu d'année (estimation non biaisée)
            if m.group("now"):
                end = now_t
            else:
                y2 = int(m.group("by"))
                m2 = _month_value(m.group("bn"), m.group("bw"))
                end = y2 + (m2 - 0.5) / 12 if m2 else y2 + 0.5
            start, end = min(start, now_t), min(end, now_t)       # une période ne peut pas se situer dans le futur
            if y1 < 1970 or end < start or end - start > 45:
                continue
            intervals.append((start, max(end, start + 0.04)))

    ranges_total = None
    if intervals:
        intervals.sort()
        merged = [list(intervals[0])]
        for s, e in intervals[1:]:
            if s <= merged[-1][1]:
                merged[-1][1] = max(merged[-1][1], e)
            else:
                merged.append([s, e])
        ranges_total = round(sum(e - s for s, e in merged), 1)

    declared_max = max(declared) if declared else None
    if ranges_total is None and declared_max is None:
        return ExperienceInfo(None, "aucune")
    if declared_max is not None and (ranges_total is None or declared_max > ranges_total):
        return ExperienceInfo(declared_max, "déclaré dans le CV", ranges_total, declared_max)
    return ExperienceInfo(ranges_total, "plages de dates", ranges_total, declared_max)


def required_experience_years(level: str | None, description: str | None) -> float | None:
    """Années exigées par l'offre. Lit le champ de l'application (« 1 à 2 ans », « 5 ans et plus », « Débutant accepté »)
    puis, à défaut, une mention explicite dans la description. None = non précisé."""
    if level and level.strip():
        n = strip_accents(level)
        if re.search(r"\b(aucune|debutant|junior|sans experience)\b", n):
            return 0.0
        m = re.search(r"(\d{1,2})", n)
        if m:
            return float(m.group(1))  # borne basse : « 1 à 2 ans » -> 1, « 5 ans et plus » -> 5
        if re.search(r"\b(senior|expert|confirme)\b", n):
            return 5.0 if "senior" in n or "expert" in n else 3.0
    if description:
        m = re.search(
            r"(?:minimum|au moins|plus de|min\.?)?\s*(\d{1,2})\s*\+?\s*(?:ans?|annees?|years?)\s*(?:d'?\s*|of\s+)?(?:experience|exp\b)",
            strip_accents(description),
        )
        if m:
            return min(float(m.group(1)), 20.0)
    return None


# --------------------------------------------------------------------------------------- formation

# Niveau = nombre d'années d'études après le baccalauréat (Bac+N). Doctorat = 8.
_EDU_CONTEXT = re.compile(
    r"\b(diplome|formation|universite|university|faculte|ecole|school|institut|institute|college|cycle|degree|"
    r"graduat\w*|obtenu|etudes)\b"
)
_BAC_PLUS = re.compile(r"\bbac\s*\+\s*(\d)")
_EDU_PATTERNS: list[tuple[int, str, re.Pattern[str]]] = [
    (8, "Doctorat", re.compile(r"\b(doctorat|ph\.?\s?d|doctorate)\b")),
    (5, "Master / Ingénieur", re.compile(
        r"(?<!scrum )(?<!web )\b(master(?!\s*(?:data|class|branch|node|page|slave|key))|mastere|msc|m\.sc|mba|"
        r"diplome d'?ingenieur|cycle ingenieur|cycle d'?ingenieur|engineering degree)\b")),
    (3, "Licence / Bachelor", re.compile(r"\b(licence|licentiate|bachelor|bsc|b\.sc)\b")),
    (2, "Bac+2", re.compile(r"\b(bts|dut|deug|associate degree|technicien superieur|cycle preparatoire)\b")),
    (0, "Baccalauréat", re.compile(r"\b(baccalaureat|high school diploma)\b")),
]
_INGENIEUR = re.compile(r"\bingenieur\b")


def detect_education(lines: list[tuple[str, str]]) -> tuple[int | None, str | None]:
    """Plus haut diplôme repéré (rang, libellé). Seules les lignes de la section formation ou celles qui
    contiennent un mot de contexte (université, diplôme...) comptent pour limiter les faux positifs
    (« Ingénieur logiciel » est un intitulé de poste, pas un diplôme)."""
    best: tuple[int, str] | None = None
    for section, line in lines:
        light = strip_accents(line)
        in_context = section == "education" or bool(_EDU_CONTEXT.search(light))
        if section == "experience" and not _EDU_CONTEXT.search(light):
            in_context = False
        cands: list[tuple[int, str]] = []
        for m in _BAC_PLUS.finditer(light):
            n = int(m.group(1))
            if 1 <= n <= 8:
                cands.append((n, f"Bac+{n}"))
        for rank, label, pat in _EDU_PATTERNS:
            if pat.search(light) and (in_context or rank >= 3):
                cands.append((rank, label))
        if in_context and _INGENIEUR.search(light):
            cands.append((5, "Master / Ingénieur"))
        for c in cands:
            if best is None or c[0] > best[0]:
                best = c
    return (best[0], best[1]) if best else (None, None)


def required_education_rank(level: str | None) -> int | None:
    """Niveau exigé par l'offre depuis le champ « niveau d'études » (« Bac+2/3 » -> 2, « Bac+4/5 » -> 4, « Bac+5 » -> 5,
    « Doctorat » -> 8). Borne basse quand une fourchette est donnée. None = non précisé."""
    if not level or not level.strip():
        return None
    n = strip_accents(level)
    m = _BAC_PLUS.search(n)
    if m:
        return int(m.group(1))
    if re.search(r"\b(doctorat|phd)\b", n):
        return 8
    for rank, _label, pat in _EDU_PATTERNS:
        if pat.search(n):
            return rank
    if _INGENIEUR.search(n):
        return 5
    return None


# --------------------------------------------------------------------------------------- langue

def latin_ratio(text: str) -> float:
    letters = [c for c in text if c.isalpha()]
    if not letters:
        return 1.0
    return sum(1 for c in letters if c.isascii() or "\u00c0" <= c <= "\u024f") / len(letters)


@dataclass
class ResumeView:
    """Représentation analysée d'un CV (calculée une seule fois par requête)."""
    text: str
    norm: str
    lines: list[tuple[str, str]]
    word_count: int
    projects_text: str
    notes: list[str] = field(default_factory=list)


def analyze_resume(text: str) -> ResumeView:
    text = text or ""
    norm = normalize(text)
    lines = split_sections(text)
    return ResumeView(text=text, norm=norm, lines=lines, word_count=len(norm.split()),
                      projects_text=section_text(lines, "projects"))
