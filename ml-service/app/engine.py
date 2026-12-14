"""Moteur de matching CV / offre : score = 0,50·S + 0,25·E + 0,15·F + 0,10·P (cahier des charges 3.6).

S compétences, E expérience, F formation, P projets/contenu (similarité TF-IDF). Les coefficients sont des
hypothèses de départ, configurables (ML_WEIGHT_*). Un critère impossible à évaluer (CV sans dates, offre sans
niveau exigé...) est EXCLU et les poids restants sont renormalisés : on n'invente pas une valeur et on ne
pénalise pas un CV au format atypique. Le résultat est un indicateur d'aide à l'analyse, pas une décision.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from datetime import date

from . import SERVICE_VERSION
from .config import Settings
from .features import (ResumeView, analyze_resume, detect_education, detect_experience, latin_ratio,
                       required_education_rank, required_experience_years)
from .normalization import normalize, skill_present
from .schemas import Criterion, JobIn, MatchResponse, SkillsOut
from .similarity import TextSimilarity

ENGINE = "weighted-tfidf"
LABELS = {"SKILLS": "Compétences", "EXPERIENCE": "Expérience", "EDUCATION": "Formation", "PROJECTS": "Projets et contenu"}
MIN_WORDS = 30        # en dessous : CV vide, scanné ou illisible -> pas de score
REQ_SHARE = 0.75      # part des compétences obligatoires dans le critère S (comme la version Phase 7)
DEFAULT_TAU = 0.30    # similarité TF-IDF jugée « pleinement pertinente » (recalibrée à l'entraînement)


@dataclass
class Features:
    """Indicateurs bruts d'une paire (CV, offre). Réutilisés tels quels par l'entraînement."""
    usable: bool = True
    req_matched: list[str] = field(default_factory=list)
    req_missing: list[str] = field(default_factory=list)
    nice_matched: list[str] = field(default_factory=list)
    nice_missing: list[str] = field(default_factory=list)
    skills_value: float | None = None
    exp_years: float | None = None
    exp_source: str = "aucune"
    exp_required: float | None = None
    exp_value: float | None = None
    edu_rank: int | None = None
    edu_label: str | None = None
    edu_required: int | None = None
    edu_value: float | None = None
    similarity: float = 0.0
    similarity_basis: str = "CV complet"
    projects_value: float | None = None
    notes: list[str] = field(default_factory=list)

    @property
    def req_coverage(self) -> float:
        n = len(self.req_matched) + len(self.req_missing)
        return len(self.req_matched) / n if n else 0.0

    @property
    def nice_coverage(self) -> float:
        n = len(self.nice_matched) + len(self.nice_missing)
        return len(self.nice_matched) / n if n else 0.0


def _round_half_up(x: float) -> int:
    return int(math.floor(x + 0.5))


def _fr(x: float, digits: int = 1) -> str:
    return f"{x:.{digits}f}".replace(".", ",")


def _edu_name(rank: int | None) -> str | None:
    if rank is None:
        return None
    return "Doctorat" if rank >= 8 else ("Baccalauréat" if rank == 0 else f"Bac+{rank}")


class MatchingEngine:
    def __init__(self, settings: Settings, similarity: TextSimilarity, meta: dict | None = None):
        self.settings = settings
        self.weights = dict(settings.weights)
        self.similarity = similarity
        self.meta = meta or {}
        self.tau = float(self.meta.get("similarityReference") or DEFAULT_TAU)

    # ---------------------------------------------------------------- identité du modèle
    @property
    def model_version(self) -> str:
        h = self.meta.get("datasetHash")
        return f"{ENGINE}-{SERVICE_VERSION}+{str(h)[:8] if h else 'nofit'}"

    def parameters(self) -> dict[str, float | str]:
        p: dict[str, float | str] = {f"weight{k.title()}": round(v, 3) for k, v in self.weights.items()}
        p["similarityReference"] = round(self.tau, 3)
        p["tfidf"] = "corpus de référence" if self.similarity.fitted else "paire de textes (repli)"
        return p

    # ---------------------------------------------------------------- indicateurs
    def features(self, job: JobIn, resume: ResumeView, today: date | None = None) -> Features:
        f = Features()
        if resume.word_count < MIN_WORDS:
            f.usable = False
            return f

        for skill in job.required_skills:
            (f.req_matched if skill_present(resume.norm, skill) else f.req_missing).append(skill)
        for skill in job.nice_to_have_skills:
            (f.nice_matched if skill_present(resume.norm, skill) else f.nice_missing).append(skill)
        rt, nt = len(job.required_skills), len(job.nice_to_have_skills)
        if rt + nt > 0:
            req = len(f.req_matched) / rt if rt else 0.0
            nic = len(f.nice_matched) / nt if nt else 0.0
            f.skills_value = req if nt == 0 else (nic if rt == 0 else REQ_SHARE * req + (1 - REQ_SHARE) * nic)

        exp = detect_experience(resume.lines, today)
        f.exp_years, f.exp_source = exp.years, exp.source
        f.exp_required = required_experience_years(job.experience_level, job.description)
        if f.exp_years is not None and f.exp_required is not None and f.exp_required > 0:
            f.exp_value = min(1.0, f.exp_years / f.exp_required)

        f.edu_rank, f.edu_label = detect_education(resume.lines)
        f.edu_required = required_education_rank(job.education_level)
        if f.edu_rank is not None and f.edu_required is not None and f.edu_required > 0:
            f.edu_value = min(1.0, f.edu_rank / f.edu_required)

        job_text = "\n".join([job.title, job.description, " ".join(job.required_skills), " ".join(job.nice_to_have_skills)])
        if len(normalize(resume.projects_text).split()) >= 15:
            f.similarity = self.similarity.similarity(resume.projects_text, job_text)
            f.similarity_basis = "section projets du CV"
        else:
            f.similarity = self.similarity.similarity(resume.text, job_text)
            f.similarity_basis = "CV complet (section projets non détectée)"
        f.projects_value = min(1.0, f.similarity / self.tau) if self.tau > 0 else None
        return f

    # ---------------------------------------------------------------- score et explications
    def match(self, job: JobIn, resume_text: str, reference: str | None = None, today: date | None = None) -> MatchResponse:
        resume = analyze_resume((resume_text or "")[: self.settings.max_resume_chars])
        f = self.features(job, resume, today)
        limits = [
            "Score indicatif fondé sur des règles explicites (compétences, expérience, formation, similarité du contenu) : "
            "il ne mesure ni le niveau de maîtrise, ni la valeur d'une personne, et n'est pas une probabilité de réussite.",
            "Un CV peut citer des mots-clés sans preuve de maîtrise, et un profil pertinent peut employer d'autres termes : "
            "vérifier le CV et en entretien. La décision appartient au recruteur.",
            "Les pondérations (50/25/15/10 par défaut) sont des hypothèses de départ à valider avec les recruteurs.",
        ]
        if not f.usable:
            limits.append("Texte du CV insuffisant (CV absent, PDF scanné ou illisible) : score non calculé. "
                          "Un OCR ou une relecture manuelle est nécessaire.")
            return self._response(reference, None, [self._criterion(k, False, None, None,
                                  "Non évalué : texte du CV insuffisant.") for k in LABELS], f, limits)

        crit: dict[str, tuple[bool, float | None, str]] = {}
        # S : compétences
        if f.skills_value is None:
            crit["SKILLS"] = (False, None, "Non évalué : l'offre ne définit aucune compétence.")
        else:
            rt, nt = len(f.req_matched) + len(f.req_missing), len(f.nice_matched) + len(f.nice_missing)
            parts = []
            if rt: parts.append(f"{len(f.req_matched)}/{rt} compétences obligatoires")
            if nt: parts.append(f"{len(f.nice_matched)}/{nt} souhaitées")
            crit["SKILLS"] = (True, f.skills_value, " et ".join(parts) + " retrouvées dans le CV.")
        # E : expérience
        if f.exp_required is None or f.exp_required <= 0:
            crit["EXPERIENCE"] = (False, None, "Non évalué : l'offre n'exige pas d'expérience précise.")
        elif f.exp_years is None:
            crit["EXPERIENCE"] = (False, None, "Non évalué : aucune durée d'expérience détectée dans le CV (dates absentes ou format atypique).")
            limits.append("Expérience non détectée : critère exclu du calcul, à vérifier manuellement.")
        else:
            crit["EXPERIENCE"] = (True, f.exp_value, f"{_fr(f.exp_years)} an(s) détecté(s) ({f.exp_source}) pour {_fr(f.exp_required, 0)} an(s) exigé(s).")
        # F : formation
        if f.edu_required is None or f.edu_required <= 0:
            crit["EDUCATION"] = (False, None, "Non évalué : l'offre n'exige pas de niveau d'études précis.")
        elif f.edu_rank is None:
            crit["EDUCATION"] = (False, None, "Non évalué : aucun diplôme repéré dans le CV.")
            limits.append("Diplôme non repéré : critère formation exclu du calcul, à vérifier manuellement.")
        else:
            crit["EDUCATION"] = (True, f.edu_value, f"Niveau repéré : {_edu_name(f.edu_rank)} ({f.edu_label}) pour {_edu_name(f.edu_required)} exigé.")
        # P : projets / contenu
        if f.projects_value is None:
            crit["PROJECTS"] = (False, None, "Non évalué : similarité indisponible.")
        else:
            crit["PROJECTS"] = (True, f.projects_value,
                                f"Similarité TF-IDF {_fr(f.similarity, 2)} entre la {f.similarity_basis} et l'offre (référence {_fr(self.tau, 2)}).")
            if "non détectée" in f.similarity_basis:
                limits.append("Section « projets » non détectée : la similarité porte sur l'ensemble du CV.")

        if latin_ratio(resume.text) < 0.6:
            limits.append("CV majoritairement dans un alphabet non latin : la détection des compétences est limitée.")
        if not self.similarity.fitted:
            limits.append("Vocabulaire de référence indisponible : la similarité est calculée sur la seule paire de textes.")

        total_w = sum(self.weights[k] for k, (ok, _, _) in crit.items() if ok)
        criteria: list[Criterion] = []
        score_raw = 0.0
        for k in LABELS:
            ok, value, why = crit[k]
            if ok and total_w > 0 and value is not None:
                eff = self.weights[k] / total_w
                contrib = 100.0 * eff * value
                score_raw += contrib
                criteria.append(self._criterion(k, True, value, (eff, contrib), why))
            else:
                criteria.append(self._criterion(k, False, None, None, why))
        score = _round_half_up(score_raw) if total_w > 0 else None
        if score is None:
            limits.append("Aucun critère évaluable : score non calculé.")
        return self._response(reference, score, criteria, f, limits)

    def match_many(self, job: JobIn, items: list[tuple[str, str]]) -> list[MatchResponse]:
        return [self.match(job, text, reference=ref) for ref, text in items]

    # ---------------------------------------------------------------- utilitaires
    def _criterion(self, key: str, ok: bool, value: float | None, eff_contrib: tuple[float, float] | None, why: str) -> Criterion:
        return Criterion(key=key, label=LABELS[key], weight=round(self.weights[key], 3),
                         effective_weight=round(eff_contrib[0], 3) if eff_contrib else None,
                         value=round(value, 3) if value is not None else None,
                         contribution=round(eff_contrib[1], 1) if eff_contrib else None,
                         available=ok, explanation=why)

    def _response(self, reference, score, criteria, f: Features, limits) -> MatchResponse:
        return MatchResponse(
            reference=reference, score=score, engine=ENGINE, model_version=self.model_version, criteria=criteria,
            skills=SkillsOut(required_matched=f.req_matched, required_missing=f.req_missing,
                             nice_matched=f.nice_matched, nice_missing=f.nice_missing),
            text_similarity=round(f.similarity, 3) if f.usable else None,
            experience_years_detected=f.exp_years, required_experience_years=f.exp_required,
            education_detected=f.edu_label if f.edu_rank is not None else None,
            required_education=_edu_name(f.edu_required), limits=limits, parameters=self.parameters())
