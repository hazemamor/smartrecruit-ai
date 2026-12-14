"""API FastAPI du service de matching (cahier des charges 6.2).

GET /health · GET /model/info · POST /predict/matching · POST /predict/batch
Le service ne stocke rien, n'écrit aucun texte de CV dans ses journaux et n'est destiné qu'au backend Spring Boot
(réseau Docker interne ; clé d'API partagée optionnelle via ML_API_KEY).
"""
from __future__ import annotations

import hmac
import logging
import time

from fastapi import Depends, FastAPI, Header, HTTPException

from . import SERVICE_VERSION
from .config import Settings, load_settings
from .engine import ENGINE, MatchingEngine
from .model_store import load_meta
from .schemas import BatchRequest, BatchResponse, Health, MatchRequest, MatchResponse, ModelInfo
from .similarity import TextSimilarity

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
log = logging.getLogger("smartrecruit.ml")


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or load_settings()
    meta = load_meta(settings.model_dir)
    similarity = TextSimilarity.load(settings.model_dir)
    engine = MatchingEngine(settings, similarity, meta)
    log.info("Moteur %s prêt (modèle %s, TF-IDF %s).", ENGINE, engine.model_version,
             "chargé" if similarity.fitted else "indisponible")

    app = FastAPI(title="SmartRecruit AI - service de matching", version=SERVICE_VERSION,
                  description="Calcule un score INDICATIF de correspondance CV / offre, explicable et soumis à validation humaine.")

    def require_key(x_api_key: str | None = Header(default=None)) -> None:
        if settings.api_key and not (x_api_key and hmac.compare_digest(x_api_key, settings.api_key)):
            raise HTTPException(status_code=401, detail="Clé d'API invalide.")

    @app.get("/health", response_model=Health, response_model_by_alias=True)
    def health() -> Health:
        return Health(status="ok", model_loaded=similarity.fitted)

    @app.get("/model/info", response_model=ModelInfo, dependencies=[Depends(require_key)])
    def model_info() -> ModelInfo:
        notes = [
            "Score indicatif d'aide à l'analyse : jamais une décision ni une probabilité de réussite.",
            "Les pondérations sont des hypothèses de départ à ajuster par expérimentation et validation métier.",
        ]
        if (meta.get("dataset") or {}).get("synthetic"):
            notes.append("Les métriques proviennent d'un jeu de données SYNTHÉTIQUE : elles valident la chaîne d'évaluation, "
                         "pas la performance réelle. Réentraîner sur des données annotées par des recruteurs.")
        return ModelInfo(engine=ENGINE, service_version=SERVICE_VERSION, model_version=engine.model_version,
                         weights={k: round(v, 3) for k, v in engine.weights.items()},
                         similarity_reference=round(engine.tau, 3), tfidf_fitted=similarity.fitted,
                         trained_at=meta.get("trainedAt"), dataset=meta.get("dataset"), metrics=meta.get("metricsSummary"),
                         notes=notes)

    @app.post("/predict/matching", response_model=MatchResponse, dependencies=[Depends(require_key)])
    def predict(req: MatchRequest) -> MatchResponse:
        t0 = time.perf_counter()
        res = engine.match(req.job, req.resume_text, reference=req.reference)
        log.info("matching ref=%s score=%s ms=%d", req.reference, res.score, (time.perf_counter() - t0) * 1000)
        return res

    @app.post("/predict/batch", response_model=BatchResponse, dependencies=[Depends(require_key)])
    def predict_batch(req: BatchRequest) -> BatchResponse:
        t0 = time.perf_counter()
        results = engine.match_many(req.job, [(i.reference, i.resume_text) for i in req.items])
        log.info("batch n=%d ms=%d", len(results), (time.perf_counter() - t0) * 1000)
        return BatchResponse(model_version=engine.model_version, results=results)

    return app


app = create_app()
