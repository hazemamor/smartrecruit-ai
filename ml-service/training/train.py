"""Entraînement et évaluation du moteur de matching (cahier des charges 7.4 et 7.5).

    python -m training.train                              # jeu synthétique fourni
    python -m training.train --data mon_jeu.csv --real-data   # données annotées par des recruteurs

Ce script :
  1. ajuste le vocabulaire TF-IDF (IDF du domaine) et calibre la similarité de référence ;
  2. COMPARE les approches du cahier sur des offres jamais vues (découpage par offre, pas par paire) :
     TF-IDF + cosinus, recouvrement de compétences (Phase 7), formule pondérée déployée, Random Forest,
     Gradient Boosting (équivalent scikit-learn de XGBoost) ;
  3. mesure MAE, RMSE, corrélation de Spearman, précision / rappel / F1 (« pertinent » = étiquette >= 60) et NDCG@5 ;
  4. propose des pondérations par moindres carrés non négatifs (à valider avec les recruteurs, jamais appliquées seules) ;
  5. écrit model/tfidf.joblib, model/meta.json et model/metrics.json.

Seule la formule pondérée est déployée : explicable, robuste sans données annotées. Le Random Forest ne sert qu'à
l'évaluation (le cahier n'autorise un modèle supervisé que si le jeu annoté est suffisant et représentatif).
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

import joblib
import numpy as np
import sklearn
from scipy.optimize import nnls
from scipy.stats import spearmanr
from sklearn.ensemble import GradientBoostingRegressor, RandomForestRegressor
from sklearn.linear_model import LinearRegression
from sklearn.metrics import mean_absolute_error, mean_squared_error, ndcg_score, precision_recall_fscore_support
from sklearn.model_selection import GroupKFold, GroupShuffleSplit, cross_val_predict

from app import SERVICE_VERSION
from app.config import DEFAULT_WEIGHTS, Settings
from app.engine import ENGINE, MatchingEngine
from app.features import analyze_resume
from app.normalization import normalize
from app.schemas import JobIn
from app.similarity import TextSimilarity, build_vectorizer
from training.synthetic import REF_DATE, generate, write_csv

RELEVANT = 60          # étiquette >= 60 : profil « à examiner en priorité »
SEED = 42
ROOT = Path(__file__).resolve().parent.parent


def load_rows(path: Path) -> list[dict]:
    with path.open(encoding="utf-8", newline="") as fh:
        rows = list(csv.DictReader(fh))
    need = {"job_id", "job_title", "job_description", "required_skills", "nice_skills", "experience_level",
            "education_level", "resume_text", "label"}
    if not rows or not need.issubset(rows[0].keys()):
        sys.exit(f"CSV invalide : colonnes attendues {sorted(need)}")
    return rows


def to_job(r: dict) -> JobIn:
    split = lambda s: [x.strip() for x in (s or "").split(";") if x.strip()]
    return JobIn(title=r["job_title"], description=r["job_description"], required_skills=split(r["required_skills"]),
                 nice_to_have_skills=split(r["nice_skills"]), experience_level=r["experience_level"] or None,
                 education_level=r["education_level"] or None)


def job_text(j: JobIn) -> str:
    return "\n".join([j.title, j.description, " ".join(j.required_skills), " ".join(j.nice_to_have_skills)])


def vec_of(f) -> list[float]:
    n = lambda x: -1.0 if x is None else float(x)
    return [f.req_coverage, f.nice_coverage, n(f.skills_value), n(f.exp_years), n(f.exp_required), n(f.exp_value),
            n(f.edu_rank), n(f.edu_required), n(f.edu_value), f.similarity]


FEATURE_NAMES = ["req_coverage", "nice_coverage", "skills_value", "exp_years", "exp_required", "exp_value",
                 "edu_rank", "edu_required", "edu_value", "tfidf_similarity"]


def report(y, pred, thr) -> dict:
    y = np.asarray(y, float); pred = np.asarray(pred, float)
    p, r, f1, _ = precision_recall_fscore_support(y >= RELEVANT, pred >= thr, average="binary", zero_division=0)
    rho = spearmanr(y, pred).statistic
    return {"mae": round(float(mean_absolute_error(y, pred)), 2),
            "rmse": round(float(mean_squared_error(y, pred) ** 0.5), 2),
            "spearman": round(float(0 if np.isnan(rho) else rho), 3),
            "precision": round(float(p), 3), "recall": round(float(r), 3), "f1": round(float(f1), 3), "threshold": int(thr)}


def best_threshold(y, pred) -> int:
    y = np.asarray(y) >= RELEVANT
    best, best_f = 50, -1.0
    for t in range(0, 101):
        f = precision_recall_fscore_support(y, np.asarray(pred) >= t, average="binary", zero_division=0)[2]
        if f > best_f:
            best, best_f = t, f
    return best


def mean_ndcg(groups, y, pred, k=5) -> float:
    vals = []
    for g in sorted(set(groups)):
        idx = [i for i, x in enumerate(groups) if x == g]
        if len(idx) >= 2:
            vals.append(ndcg_score([np.asarray(y)[idx]], [np.asarray(pred)[idx]], k=k))
    return round(float(np.mean(vals)), 3) if vals else float("nan")


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default=str(ROOT / "datasets" / "synthetic_matching.csv"))
    ap.add_argument("--out", default=str(ROOT / "model"))
    ap.add_argument("--real-data", action="store_true", help="le jeu fourni contient des étiquettes de recruteurs réels")
    ap.add_argument("--seed", type=int, default=SEED)
    a = ap.parse_args()

    data_path, out = Path(a.data), Path(a.out)
    if not data_path.is_file():
        print(f"{data_path} absent : génération du jeu synthétique.")
        write_csv(generate(), data_path)
    rows = load_rows(data_path)
    dataset_hash = hashlib.sha256(data_path.read_bytes()).hexdigest()
    jobs = [to_job(r) for r in rows]
    y = np.array([float(r["label"]) for r in rows])
    groups = [r["job_id"] for r in rows]

    # ---- découpage par offre : aucune offre du test n'a été vue à l'entraînement
    tr, te = next(GroupShuffleSplit(n_splits=1, test_size=0.25, random_state=a.seed).split(rows, y, groups))
    print(f"{len(rows)} paires, {len(set(groups))} offres ; entraînement {len(tr)}, test {len(te)}")

    # ---- 1. TF-IDF ajusté sur le corpus d'entraînement uniquement (évaluation honnête)
    corpus = [normalize(rows[i]["resume_text"]) for i in tr] + [normalize(job_text(jobs[i])) for i in tr]
    vec = build_vectorizer().fit(corpus)
    sim = TextSimilarity(vec)
    settings = Settings(api_key="", model_dir=out, weights=dict(DEFAULT_WEIGHTS))
    engine = MatchingEngine(settings, sim, {})

    def feats(idx):
        return [engine.features(jobs[i], analyze_resume(rows[i]["resume_text"]), REF_DATE) for i in idx]

    ftr = feats(tr)
    tau = float(np.median([f.similarity for f, i in zip(ftr, tr) if y[i] >= 70])) or 0.3
    engine.tau = tau
    ftr, fte = feats(tr), feats(te)
    for f in ftr + fte:
        f.projects_value = min(1.0, f.similarity / tau)

    Xtr, Xte = np.array([vec_of(f) for f in ftr]), np.array([vec_of(f) for f in fte])
    ytr, yte = y[tr], y[te]
    gtr, gte = [groups[i] for i in tr], [groups[i] for i in te]

    preds_tr: dict[str, np.ndarray] = {}
    preds_te: dict[str, np.ndarray] = {}

    # a) TF-IDF + cosinus seul (CV complet vs offre), calibré linéairement sur l'entraînement
    full = lambda idx: np.array([[sim.similarity(rows[i]["resume_text"], job_text(jobs[i]))] for i in idx])
    lr = LinearRegression().fit(full(tr), ytr)
    preds_tr["tfidf_cosine"], preds_te["tfidf_cosine"] = np.clip(lr.predict(full(tr)), 0, 100), np.clip(lr.predict(full(te)), 0, 100)
    # b) recouvrement de compétences (version Phase 7), tel que déployé
    ov = lambda fs: np.array([100.0 * (f.skills_value or 0.0) for f in fs])
    preds_tr["skills_overlap_v1"], preds_te["skills_overlap_v1"] = ov(ftr), ov(fte)
    # c) formule pondérée déployée (chemin de production complet)
    sc = lambda eng, idx: np.array([float(eng.match(jobs[i], rows[i]["resume_text"], today=REF_DATE).score or 0) for i in idx])
    preds_tr["weighted_formula"], preds_te["weighted_formula"] = sc(engine, tr), sc(engine, te)
    # d) pondérations suggérées (moindres carrés non négatifs sur les lignes où les 4 critères existent)
    full_rows = [(f.skills_value, f.exp_value, f.edu_value, f.projects_value, y[i]) for f, i in zip(ftr, tr)
                 if None not in (f.skills_value, f.exp_value, f.edu_value, f.projects_value)]
    suggested = None
    if len(full_rows) >= 30:
        A = np.array([r[:4] for r in full_rows]); b = np.array([r[4] for r in full_rows]) / 100.0
        w, _ = nnls(A, b)
        if w.sum() > 0:
            w = w / w.sum()
            suggested = dict(zip(["SKILLS", "EXPERIENCE", "EDUCATION", "PROJECTS"], [round(float(x), 3) for x in w]))
            eng2 = MatchingEngine(Settings("", out, suggested), sim, {"similarityReference": tau})
            preds_tr["weighted_suggested_weights"], preds_te["weighted_suggested_weights"] = sc(eng2, tr), sc(eng2, te)
    # e) Random Forest et Gradient Boosting sur les indicateurs (validation croisée par offre pour le seuil)
    models = {
        "random_forest": RandomForestRegressor(n_estimators=300, min_samples_leaf=3, random_state=a.seed, n_jobs=-1),
        "gradient_boosting": GradientBoostingRegressor(random_state=a.seed),
    }
    importances = {}
    for name, model in models.items():
        preds_tr[name] = np.clip(cross_val_predict(model, Xtr, ytr, cv=GroupKFold(n_splits=5), groups=gtr), 0, 100)
        model.fit(Xtr, ytr)
        preds_te[name] = np.clip(model.predict(Xte), 0, 100)
        importances[name] = {n: round(float(v), 3) for n, v in zip(FEATURE_NAMES, model.feature_importances_)}

    results = {}
    for name in preds_te:
        thr = best_threshold(ytr, preds_tr[name])
        results[name] = {**report(yte, preds_te[name], thr), "ndcg_at_5": mean_ndcg(gte, yte, preds_te[name])}
        print(f"{name:28s} MAE {results[name]['mae']:6.2f}  RMSE {results[name]['rmse']:6.2f}  "
              f"rho {results[name]['spearman']:.3f}  F1 {results[name]['f1']:.3f}  NDCG@5 {results[name]['ndcg_at_5']:.3f}")

    # ---- artefact déployé : vocabulaire TF-IDF sur TOUT le corpus, similarité de référence recalculée
    vec_all = build_vectorizer().fit([normalize(r["resume_text"]) for r in rows] + [normalize(job_text(j)) for j in jobs])
    sim_all = TextSimilarity(vec_all)
    eng_all = MatchingEngine(settings, sim_all, {})
    tau_all = float(np.median([eng_all.features(jobs[i], analyze_resume(rows[i]["resume_text"]), REF_DATE).similarity
                               for i in range(len(rows)) if y[i] >= 70])) or 0.3
    out.mkdir(parents=True, exist_ok=True)
    joblib.dump(vec_all, out / "tfidf.joblib", compress=3)

    synthetic = not a.real_data
    meta = {
        "engine": ENGINE, "serviceVersion": SERVICE_VERSION, "datasetHash": dataset_hash,
        "trainedAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "similarityReference": round(tau_all, 4), "weights": DEFAULT_WEIGHTS, "suggestedWeights": suggested,
        "sklearnVersion": sklearn.__version__,
        "dataset": {"file": data_path.name, "rows": len(rows), "jobs": len(set(groups)), "synthetic": synthetic,
                    "relevantThreshold": RELEVANT, "evaluationSplit": "par offre (75 % / 25 %)"},
        "metricsSummary": results,
    }
    (out / "meta.json").write_text(json.dumps(meta, indent=2, ensure_ascii=False), encoding="utf-8")
    (out / "metrics.json").write_text(json.dumps({**meta, "featureImportances": importances, "features": FEATURE_NAMES,
                                                  "trainRows": len(tr), "testRows": len(te)}, indent=2, ensure_ascii=False), encoding="utf-8")
    print(f"Artefacts écrits dans {out} (τ={tau_all:.3f}, poids suggérés : {suggested}).")
    if synthetic:
        print("ATTENTION : jeu SYNTHÉTIQUE — ces métriques valident la chaîne d'évaluation, pas la performance réelle.")


if __name__ == "__main__":
    main()
