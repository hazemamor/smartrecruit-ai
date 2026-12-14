import sys
from datetime import date
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from app.config import DEFAULT_WEIGHTS, Settings  # noqa: E402
from app.engine import MatchingEngine  # noqa: E402
from app.similarity import TextSimilarity  # noqa: E402

TODAY = date(2026, 6, 1)

CV = """Ahmed Ben Ali
Profil
Développeur Java avec 3 ans d'expérience.

Expérience professionnelle
Développeur Java - Société X  Janvier 2022 - Présent
Développement d'API REST avec Spring Boot et PostgreSQL, déploiement avec Docker.

Formation
Licence en informatique 2018 - 2021 Université de Tunis

Compétences
Java, Spring Boot, Postgres, Docker, Git, JavaScript

Projets
Plateforme de gestion de recrutement : Angular, Spring Boot, PostgreSQL, JWT, Docker compose. Application web complète avec authentification et API REST.
"""


@pytest.fixture()
def engine(tmp_path):
    """Moteur sans artefact (repli TF-IDF sur la paire) : les tests ne dépendent pas d'un entraînement préalable."""
    return MatchingEngine(Settings("", tmp_path, dict(DEFAULT_WEIGHTS)), TextSimilarity(None), {})
