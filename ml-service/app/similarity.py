"""Similarité TF-IDF + cosinus (scikit-learn).

Le vectoriseur est ajusté à l'entraînement sur un corpus de référence (IDF représentatif du domaine) puis
chargé tel quel. Sans artefact, on se rabat sur un ajustement sur la paire de textes : moins fiable, signalé.
"""
from __future__ import annotations

import logging
from pathlib import Path

import joblib
from sklearn.feature_extraction.text import TfidfVectorizer

from .normalization import STOPWORDS, normalize

log = logging.getLogger("smartrecruit.ml")


def build_vectorizer() -> TfidfVectorizer:
    return TfidfVectorizer(
        lowercase=False, strip_accents=None, token_pattern=r"(?u)[\w+#]+", stop_words=STOPWORDS,
        ngram_range=(1, 2), min_df=2, max_df=0.9, sublinear_tf=True, max_features=30_000, norm="l2",
    )


def build_fallback_vectorizer() -> TfidfVectorizer:
    return TfidfVectorizer(lowercase=False, strip_accents=None, token_pattern=r"(?u)[\w+#]+",
                           stop_words=STOPWORDS, sublinear_tf=True, norm="l2")


class TextSimilarity:
    def __init__(self, vectorizer: TfidfVectorizer | None = None):
        self.vectorizer = vectorizer

    @property
    def fitted(self) -> bool:
        return self.vectorizer is not None

    @classmethod
    def load(cls, model_dir: Path) -> "TextSimilarity":
        path = model_dir / "tfidf.joblib"
        if path.is_file():
            try:
                # Artefact produit par notre propre entraînement (image Docker) : jamais un fichier utilisateur.
                return cls(joblib.load(path))
            except Exception:  # noqa: BLE001 - un artefact illisible ne doit pas empêcher le service de démarrer
                log.exception("Artefact TF-IDF illisible : repli sur le mode sans corpus de référence.")
        else:
            log.warning("Aucun artefact TF-IDF dans %s : repli sur le mode sans corpus de référence.", model_dir)
        return cls(None)

    def similarity(self, a: str, b: str) -> float:
        """Cosinus entre deux textes (0 à 1). Textes déjà normalisés ou non : on normalise ici."""
        na, nb = normalize(a), normalize(b)
        if not na or not nb:
            return 0.0
        if self.vectorizer is not None:
            m = self.vectorizer.transform([na, nb])
        else:
            try:
                m = build_fallback_vectorizer().fit_transform([na, nb])
            except ValueError:  # vocabulaire vide après mots vides
                return 0.0
        return float(max(0.0, min(1.0, (m[0] @ m[1].T).toarray()[0, 0])))
