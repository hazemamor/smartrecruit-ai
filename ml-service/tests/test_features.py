from datetime import date

from app.features import (analyze_resume, detect_education, detect_experience, required_education_rank,
                          required_experience_years, split_sections)

TODAY = date(2026, 6, 1)


def exp(text):
    return detect_experience(split_sections(text), TODAY)


def edu(text):
    return detect_education(split_sections(text))


def test_sections_are_detected():
    lines = split_sections("Profil\nBonjour\nExpérience professionnelle\nDev 2020 - 2022\nProjets\nAppli web")
    assert [s for s, _ in lines] == ["other", "experience", "projects"]


def test_experience_from_date_ranges_with_months():
    e = exp("Expérience\nDéveloppeur - X  Janvier 2020 - Décembre 2021\nDéveloppeur - Y  03/2022 - Présent")
    assert e.source == "plages de dates"
    assert 5.0 <= e.years <= 6.3          # 2 ans + 4 ans 3 mois au 06/2026


def test_overlapping_ranges_are_merged():
    e = exp("Expérience\nA 2020 - 2023\nB 2021 - 2022")
    assert e.years == 3.0


def test_education_dates_are_not_counted_as_experience():
    e = exp("Formation\nLicence en informatique 2015 - 2018\nExpérience\nDev 2020 - 2022")
    assert e.years == 2.0
    e2 = exp("Licence en informatique à l'université 2015 - 2018\nDéveloppeur Web 2019 - 2020")
    assert e2.years == 1.0


def test_declared_experience_used_when_no_dates():
    e = exp("Ingénieur avec 7 ans d'expérience en développement")
    assert (e.years, e.source) == (7.0, "déclaré dans le CV")


def test_no_experience_detected():
    assert exp("Étudiant motivé, curieux").years is None


def test_future_ranges_are_clamped_to_today():
    e = exp("Expérience\nStage 2026 - 2030")
    assert e.years is not None and e.years < 1.0


def test_education_levels():
    assert edu("Formation\nMaster en Génie Logiciel - ENIT 2019 - 2021")[0] == 5
    assert edu("Formation\nLicence appliquée en informatique")[0] == 3
    assert edu("Formation\nBac+4 en informatique")[0] == 4
    assert edu("Formation\nDiplôme d'ingénieur en informatique - ESPRIT")[0] == 5
    assert edu("Formation\nLicence 2018\nDoctorat en informatique")[0] == 8


def test_job_titles_are_not_degrees():
    assert edu("Expérience\nIngénieur logiciel chez X 2020 - 2022\nScrum Master certifié")[0] is None


def test_required_levels_from_application_options():
    assert [required_experience_years(x, None) for x in ["Aucune", "Débutant accepté", "1 à 2 ans", "2 à 4 ans", "5 ans et plus"]] == [0, 0, 1, 2, 5]
    assert [required_education_rank(x) for x in ["Bac+2/3", "Bac+4/5", "Bac+5", "Doctorat"]] == [2, 4, 5, 8]
    assert required_experience_years(None, "Minimum 3 ans d'expérience en Java") == 3
    assert required_experience_years("", "Rejoignez-nous") is None
    assert required_education_rank("") is None


def test_analyze_resume_exposes_projects():
    v = analyze_resume("Projets\nPlateforme de recrutement avec Angular\nLangues\nFrançais")
    assert "Angular" in v.projects_text and "Français" not in v.projects_text
