"""Contrats d'API (JSON en camelCase, comme l'API Spring Boot)."""
from __future__ import annotations

from pydantic import BaseModel, ConfigDict, Field, field_validator
from pydantic.alias_generators import to_camel

from .normalization import normalize

MAX_RESUME_CHARS = 60_000
MAX_BATCH = 50


class CamelModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True, extra="ignore",
                              protected_namespaces=())


def _clean_skills(values: list[str]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for v in values or []:
        s = (v or "").strip()
        key = normalize(s)
        if not s or len(s) > 80 or not key or key in seen:
            continue
        seen.add(key)
        out.append(s)
    return out


class JobIn(CamelModel):
    title: str = Field("", max_length=200)
    description: str = Field("", max_length=20_000)
    required_skills: list[str] = Field(default_factory=list, max_length=60)
    nice_to_have_skills: list[str] = Field(default_factory=list, max_length=60)
    experience_level: str | None = Field(None, max_length=60)
    education_level: str | None = Field(None, max_length=60)

    @field_validator("required_skills", "nice_to_have_skills")
    @classmethod
    def _skills(cls, v: list[str]) -> list[str]:
        return _clean_skills(v)


class MatchRequest(CamelModel):
    reference: str | None = Field(None, max_length=60, description="Identifiant opaque renvoyé tel quel (ex. n° de candidature).")
    job: JobIn
    resume_text: str = Field("", max_length=MAX_RESUME_CHARS)


class BatchItem(CamelModel):
    reference: str = Field(max_length=60)
    resume_text: str = Field("", max_length=MAX_RESUME_CHARS)


class BatchRequest(CamelModel):
    job: JobIn
    items: list[BatchItem] = Field(min_length=1, max_length=MAX_BATCH)


class Criterion(CamelModel):
    key: str
    label: str
    weight: float = Field(description="Pondération nominale.")
    effective_weight: float | None = Field(None, description="Pondération réellement appliquée (renormalisée sur les critères calculables).")
    value: float | None = Field(None, description="Valeur du critère entre 0 et 1.")
    contribution: float | None = Field(None, description="Points apportés au score (sur 100).")
    available: bool
    explanation: str


class SkillsOut(CamelModel):
    required_matched: list[str] = Field(default_factory=list)
    required_missing: list[str] = Field(default_factory=list)
    nice_matched: list[str] = Field(default_factory=list)
    nice_missing: list[str] = Field(default_factory=list)


class MatchResponse(CamelModel):
    reference: str | None = None
    score: int | None = Field(None, description="Score indicatif 0-100, jamais une probabilité de réussite ni une décision.")
    engine: str
    model_version: str
    criteria: list[Criterion]
    skills: SkillsOut
    text_similarity: float | None = None
    experience_years_detected: float | None = None
    required_experience_years: float | None = None
    education_detected: str | None = None
    required_education: str | None = None
    limits: list[str]
    parameters: dict[str, float | str]


class BatchResponse(CamelModel):
    model_version: str
    results: list[MatchResponse]


class ModelInfo(CamelModel):
    engine: str
    service_version: str
    model_version: str
    weights: dict[str, float]
    similarity_reference: float
    tfidf_fitted: bool
    trained_at: str | None = None
    dataset: dict[str, object] | None = None
    metrics: dict[str, object] | None = None
    notes: list[str]


class Health(CamelModel):
    status: str
    model_loaded: bool
