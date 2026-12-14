"""Exactitude de l'extraction sur des CV synthétiques dont la vérité est connue (cahier 7.6)."""
from app.features import analyze_resume, detect_education, detect_experience
from training.synthetic import REF_DATE, generate


def test_extraction_accuracy_on_synthetic_resumes():
    rows = generate(n_jobs=40, per_job=8, seed=7)
    exp_n = exp_ok = edu_ok = 0
    for r in rows:
        v = analyze_resume(r["resume_text"])
        if r["_years"] >= 1.0:
            exp_n += 1
            e = detect_experience(v.lines, REF_DATE).years
            exp_ok += e is not None and abs(e - r["_years"]) <= 1.0
        edu_ok += detect_education(v.lines)[0] == r["_edu_rank"]
    assert exp_ok / exp_n >= 0.90, f"expérience : {exp_ok}/{exp_n}"
    assert edu_ok / len(rows) >= 0.95, f"formation : {edu_ok}/{len(rows)}"
