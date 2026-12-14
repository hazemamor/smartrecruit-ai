import json

from training import train
from training.synthetic import generate, write_csv


def test_training_pipeline_writes_artifacts(tmp_path, monkeypatch):
    data = tmp_path / "mini.csv"
    write_csv(generate(n_jobs=24, per_job=6, seed=3), data)
    out = tmp_path / "model"
    monkeypatch.setattr("sys.argv", ["train", "--data", str(data), "--out", str(out)])
    train.main()
    assert (out / "tfidf.joblib").is_file()
    meta = json.loads((out / "meta.json").read_text(encoding="utf-8"))
    assert meta["dataset"]["synthetic"] is True and meta["dataset"]["rows"] == 144
    assert {"tfidf_cosine", "skills_overlap_v1", "weighted_formula", "random_forest"} <= meta["metricsSummary"].keys()
    assert 0 < meta["similarityReference"] <= 1


def test_csv_never_contains_hidden_truth(tmp_path):
    p = tmp_path / "d.csv"
    write_csv(generate(n_jobs=2, per_job=2, seed=1), p)
    header = p.read_text(encoding="utf-8").splitlines()[0]
    assert "_years" not in header and "_edu_rank" not in header and "label" in header
