"""Configuration par variables d'environnement (aucun secret en dur)."""
from __future__ import annotations

import logging
import os
from dataclasses import dataclass
from pathlib import Path

log = logging.getLogger("smartrecruit.ml")

DEFAULT_WEIGHTS = {"SKILLS": 0.50, "EXPERIENCE": 0.25, "EDUCATION": 0.15, "PROJECTS": 0.10}
ENV_WEIGHTS = {
    "SKILLS": "ML_WEIGHT_SKILLS", "EXPERIENCE": "ML_WEIGHT_EXPERIENCE",
    "EDUCATION": "ML_WEIGHT_EDUCATION", "PROJECTS": "ML_WEIGHT_PROJECTS",
}


@dataclass(frozen=True)
class Settings:
    api_key: str
    model_dir: Path
    weights: dict[str, float]
    max_resume_chars: int = 60_000


def _weights_from_env() -> dict[str, float]:
    weights: dict[str, float] = {}
    for key, env in ENV_WEIGHTS.items():
        raw = os.getenv(env)
        weights[key] = float(raw) if raw not in (None, "") else DEFAULT_WEIGHTS[key]
    total = sum(weights.values())
    if any(w < 0 for w in weights.values()) or abs(total - 1.0) > 0.01:
        log.warning("Pondérations invalides (somme=%s) : valeurs par défaut utilisées.", total)
        return dict(DEFAULT_WEIGHTS)
    return weights


def load_settings() -> Settings:
    default_dir = Path(__file__).resolve().parent.parent / "model"
    return Settings(
        api_key=os.getenv("ML_API_KEY", ""),
        model_dir=Path(os.getenv("ML_MODEL_DIR", str(default_dir))),
        weights=_weights_from_env(),
    )
