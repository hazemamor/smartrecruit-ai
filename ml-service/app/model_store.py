"""Lecture des métadonnées du modèle produites par l'entraînement (model/meta.json)."""
from __future__ import annotations

import json
import logging
from pathlib import Path

log = logging.getLogger("smartrecruit.ml")


def load_meta(model_dir: Path) -> dict:
    path = model_dir / "meta.json"
    if not path.is_file():
        return {}
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        log.exception("meta.json illisible : métadonnées ignorées.")
        return {}
