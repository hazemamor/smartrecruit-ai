"""Générateur du jeu de données SYNTHÉTIQUE de matching (aucune donnée personnelle réelle).

Chaque ligne = une paire (offre, CV) avec un score « recruteur simulé » 0-100. Le texte du CV est écrit comme un vrai CV
(sections, plages de dates, variantes de noms de technologies, bruit) ; l'étiquette est calculée à partir de la
VÉRITÉ cachée du candidat (compétences réelles, années, diplôme) avec une structure différente de la formule déployée
(non-linéarités, bonus de domaine, pénalité « bourrage de mots-clés », bruit gaussien) pour que la comparaison des
approches ne soit pas circulaire. Cela reste un jeu de démonstration : il valide la chaîne d'évaluation, pas la
performance en conditions réelles. Pour de vraies données, voir datasets/README.md.

    python -m training.synthetic --out datasets/synthetic_matching.csv
"""
from __future__ import annotations

import argparse
import csv
import random
from datetime import date
from pathlib import Path

REF_DATE = date(2026, 6, 1)   # date de référence figée : métriques reproductibles quel que soit le jour d'exécution
EXPERIENCE_LEVELS = ["Aucune", "Débutant accepté", "1 à 2 ans", "2 à 4 ans", "5 ans et plus"]
EDUCATION_LEVELS = ["", "Bac+2/3", "Bac+4/5", "Bac+5", "Doctorat"]
REQ_YEARS = {"Aucune": 0, "Débutant accepté": 0, "1 à 2 ans": 1, "2 à 4 ans": 2, "5 ans et plus": 5}
REQ_RANK = {"": 0, "Bac+2/3": 2, "Bac+4/5": 4, "Bac+5": 5, "Doctorat": 8}

FAMILIES: dict[str, dict] = {
    "backend_java": {
        "core": ["Java", "Spring Boot", "PostgreSQL", "REST", "JPA", "Hibernate"],
        "nice": ["Docker", "Kafka", "Redis", "Maven", "Kubernetes", "Microservices", "JUnit"],
        "titles": ["Développeur Java", "Ingénieur backend Java", "Développeur Spring Boot"],
        "missions": ["concevoir et maintenir des API REST sécurisées", "développer des microservices métier robustes",
                     "optimiser les requêtes et le modèle de données", "écrire des tests automatisés et participer aux revues de code"],
        "projects": ["API REST de gestion de commandes avec {a}, {b} et {c}", "application de réservation en ligne : {a}, {b}, base {c}"],
    },
    "frontend": {
        "core": ["Angular", "TypeScript", "HTML", "CSS", "RxJS"],
        "nice": ["React", "Jest", "Sass", "Figma", "Webpack", "Angular Material"],
        "titles": ["Développeur Angular", "Développeur frontend", "Ingénieur frontend"],
        "missions": ["créer des interfaces web réactives et accessibles", "intégrer des maquettes Figma en composants réutilisables",
                     "consommer des API REST et gérer l'état de l'application", "améliorer les performances et l'ergonomie"],
        "projects": ["tableau de bord interactif réalisé avec {a}, {b} et {c}", "site e-commerce responsive en {a} et {b} avec {c}"],
    },
    "fullstack_js": {
        "core": ["JavaScript", "Node.js", "React", "MongoDB", "Express"],
        "nice": ["TypeScript", "Docker", "GraphQL", "AWS", "Jest"],
        "titles": ["Développeur Fullstack JavaScript", "Développeur Node.js", "Ingénieur fullstack"],
        "missions": ["développer des applications web complètes de la base de données à l'interface", "concevoir des API Node.js performantes",
                     "mettre en place l'authentification et la gestion des rôles", "livrer en continu avec des pipelines automatisés"],
        "projects": ["réseau social étudiant avec {a}, {b} et {c}", "application de chat temps réel : {a}, {b}, {c}"],
    },
    "data_ml": {
        "core": ["Python", "Machine Learning", "Scikit-learn", "Pandas", "SQL"],
        "nice": ["TensorFlow", "Spark", "Power BI", "NLP", "Docker", "FastAPI"],
        "titles": ["Data Scientist", "Ingénieur Machine Learning", "Analyste de données"],
        "missions": ["préparer et nettoyer les données pour l'analyse", "entraîner et évaluer des modèles de classification et de régression",
                     "mettre en production des modèles via des API", "construire des tableaux de bord pour les équipes métier"],
        "projects": ["modèle de prédiction de churn avec {a}, {b} et {c}", "analyse de données de ventes : {a}, {b}, {c}"],
    },
    "devops": {
        "core": ["Docker", "Kubernetes", "CI/CD", "Linux", "Terraform"],
        "nice": ["AWS", "Ansible", "Prometheus", "Grafana", "Python", "Git"],
        "titles": ["Ingénieur DevOps", "Administrateur systèmes et cloud", "Ingénieur cloud"],
        "missions": ["automatiser les déploiements et l'infrastructure", "superviser la disponibilité des services en production",
                     "sécuriser les pipelines d'intégration continue", "gérer des clusters et des conteneurs"],
        "projects": ["pipeline de déploiement automatisé avec {a}, {b} et {c}", "supervision d'une plateforme : {a}, {b}, {c}"],
    },
    "mobile": {
        "core": ["Flutter", "Dart", "Firebase", "Android", "REST"],
        "nice": ["Kotlin", "Swift", "Git", "Figma", "SQLite"],
        "titles": ["Développeur mobile Flutter", "Développeur Android", "Ingénieur mobile"],
        "missions": ["développer des applications mobiles multiplateformes", "intégrer des services de notification et d'authentification",
                     "publier et maintenir les applications sur les stores", "optimiser la fluidité et la consommation"],
        "projects": ["application mobile de livraison avec {a}, {b} et {c}", "application de suivi sportif : {a}, {b}, {c}"],
    },
    "dotnet": {
        "core": ["C#", ".NET", "SQL Server", "ASP.NET", "Entity Framework"],
        "nice": ["Azure", "Docker", "Angular", "RabbitMQ", "Git"],
        "titles": ["Développeur .NET", "Ingénieur C#", "Développeur backend .NET"],
        "missions": ["développer des applications métier en .NET", "concevoir des services web et des tâches planifiées",
                     "maintenir et faire évoluer des bases SQL Server", "documenter et tester les composants livrés"],
        "projects": ["application de gestion de stock avec {a}, {b} et {c}", "portail RH interne : {a}, {b}, {c}"],
    },
    "php": {
        "core": ["PHP", "Laravel", "MySQL", "JavaScript", "Git"],
        "nice": ["Vue.js", "Docker", "Redis", "Symfony", "Linux"],
        "titles": ["Développeur PHP Laravel", "Développeur web PHP", "Développeur backend PHP"],
        "missions": ["développer et maintenir des sites et applications web", "concevoir des API et des back-offices",
                     "optimiser les requêtes MySQL et le cache", "assurer la qualité par des tests et la revue de code"],
        "projects": ["plateforme de petites annonces avec {a}, {b} et {c}", "site de réservation : {a}, {b}, {c}"],
    },
}
VARIANTS = {
    "PostgreSQL": ["PostgreSQL", "Postgres"], "JavaScript": ["JavaScript", "JS"], "Node.js": ["Node.js", "NodeJS"],
    "Kubernetes": ["Kubernetes", "K8s"], "CI/CD": ["CI/CD", "CI-CD"], "Machine Learning": ["Machine Learning", "ML"],
    "REST": ["REST", "API REST", "RESTful"], "Scikit-learn": ["Scikit-learn", "sklearn"],
    "Spring Boot": ["Spring Boot", "SpringBoot"], "Vue.js": ["Vue.js", "VueJS"], "Express": ["Express", "Express.js"],
}
DEGREES = {
    2: ["DUT en Informatique", "BTS en Développement", "Cycle préparatoire intégré"],
    3: ["Licence en Informatique", "Licence appliquée en Développement des systèmes d'information", "Bachelor in Computer Science"],
    4: ["Bac+4 en Informatique (Maîtrise)"],
    5: ["Master en Génie Logiciel", "Diplôme d'ingénieur en Informatique", "Mastère professionnel en Data Science", "Cycle ingénieur en Informatique"],
    8: ["Doctorat en Informatique"],
}
SCHOOLS = ["Université de Tunis", "ENIT", "ESPRIT", "INSAT", "Université de Sfax", "Université de Carthage", "ISI Tunis", "ISSAT Sousse"]
COMPANIES = ["Société Alpha", "Tunisie Digital", "Nova Systems", "Datacraft", "Cloudia", "WebFactory", "InfoPlus", "Mediasoft"]
FR_MONTHS = ["Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"]
EN_MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"]


def _surface(rng: random.Random, skill: str) -> str:
    return rng.choice(VARIANTS.get(skill, [skill]))


def _fmt_date(rng_style: int, t: float, lang: str) -> str:
    y = int(t)
    m = min(12, max(1, int((t - y) * 12) + 1))
    if rng_style == 0:
        return str(y)
    if rng_style == 1:
        return f"{m:02d}/{y}"
    return f"{(FR_MONTHS if lang == 'fr' else EN_MONTHS)[m - 1]} {y}"


def _bullet(rng: random.Random, s: str) -> str:
    return rng.choice(["", "- ", "• "]) + s


def _write_cv(rng, fam, skills, years, edu_rank, lang, stuffed, headers, extra_skills):
    ref_t = REF_DATE.year + (REF_DATE.month - 0.5) / 12
    style = rng.choice([0, 1, 2])
    fr = lang == "fr"
    H = ({"profile": "Profil", "exp": "Expérience professionnelle", "edu": "Formation", "skills": "Compétences",
          "proj": "Projets", "lang": "Langues"} if fr else
         {"profile": "Summary", "exp": "Work Experience", "edu": "Education", "skills": "Skills",
          "proj": "Projects", "lang": "Languages"})
    out: list[str] = [f"Candidat {rng.randint(1000, 9999)}"]
    sl = list(skills)
    rng.shuffle(sl)

    if rng.random() < 0.5 and years >= 1:
        n = round(years)
        out += ([H["profile"]] if headers else []) + [
            (f"Développeur passionné avec {n} ans d'expérience dans le développement logiciel." if fr else
             f"Software developer with {n} years of experience.")]

    if years >= 0.3:
        out.append(H["exp"] if headers else "")
        k = 1 if years < 1.5 else rng.choice([1, 2, 2, 3])
        end_t = ref_t if rng.random() < 0.6 else ref_t - rng.uniform(0.2, 1.5)
        remaining = years
        for j in range(k):
            dur = remaining if j == k - 1 else remaining * rng.uniform(0.35, 0.65)
            start_t = end_t - dur
            end_txt = ((("Présent" if fr else "Present") if (j == 0 and end_t == ref_t) else _fmt_date(style, end_t, lang)))
            out.append(f"{rng.choice(['Développeur', 'Ingénieur', 'Stagiaire'])} - {rng.choice(COMPANIES)}  {_fmt_date(style, start_t, lang)} - {end_txt}")
            used = rng.sample(sl, min(len(sl), rng.randint(2, 4))) if sl else []
            mission = rng.choice(fam["missions"])
            surf = ", ".join(_surface(rng, s) for s in used)
            out.append(_bullet(rng, (f"Mission : {mission} ({surf})." if fr else f"Responsibilities: {mission} ({surf}).")) if used else _bullet(rng, mission))
            end_t = start_t - rng.uniform(0.0, 0.3)
            remaining -= dur
    out.append(H["edu"] if headers else "")
    if edu_rank:
        y2 = int(ref_t - years - rng.uniform(0, 1))
        span = {2: 2, 3: 3, 4: 4, 5: 5, 8: 8}[edu_rank]
        out.append(f"{rng.choice(DEGREES[edu_rank])} - {rng.choice(SCHOOLS)}  {y2 - span} - {y2}")
    else:
        out.append("Baccalauréat scientifique")

    out.append(H["skills"] if headers else "")
    shown = sl + extra_skills
    rng.shuffle(shown)
    out.append(", ".join(_surface(rng, s) for s in shown) if shown else "Bureautique")

    if not stuffed:
        out.append(H["proj"] if headers else "")
        for _ in range(rng.randint(1, 3)):
            tri = rng.sample(sl, min(3, len(sl))) + ["Git"] * 3
            tmpl = rng.choice(fam["projects"])
            out.append(_bullet(rng, ("Projet : " if fr else "Project: ") + tmpl.format(a=_surface(rng, tri[0]), b=_surface(rng, tri[1]), c=_surface(rng, tri[2]))))
    out.append(H["lang"] if headers else "")
    out.append("Arabe (natif), Français (courant), Anglais (B2)" if fr else "Arabic (native), French, English (B2)")
    return "\n".join(l for l in out if l != "")


def generate(n_jobs: int = 120, per_job: int = 8, seed: int = 2026) -> list[dict]:
    rng = random.Random(seed)
    fam_names = list(FAMILIES)
    rows: list[dict] = []
    for j in range(n_jobs):
        fam_name = rng.choice(fam_names)
        fam = FAMILIES[fam_name]
        req = rng.sample(fam["core"], rng.randint(3, min(5, len(fam["core"]))))
        nice = rng.sample(fam["nice"], rng.randint(1, 3))
        nice = [s for s in nice if s not in req]
        exp_level = rng.choice(EXPERIENCE_LEVELS)
        edu_level = rng.choice(EDUCATION_LEVELS)
        title = rng.choice(fam["titles"])
        desc = (f"Nous recherchons un(e) {title.lower()} pour {rng.choice(fam['missions'])}. "
                f"Vous participerez à {rng.choice(fam['missions'])}. "
                f"Vous maîtrisez {', '.join(req[:2])} et savez travailler en équipe agile.")
        for c in range(per_job):
            same = rng.random() < 0.7
            cfam_name = fam_name if same else rng.choice([f for f in fam_names if f != fam_name])
            cfam = FAMILIES[cfam_name]
            p_core, p_nice = rng.uniform(0.45, 1.0), 0.35
            true = {s for s in cfam["core"] if rng.random() < p_core} | {s for s in cfam["nice"] if rng.random() < p_nice}
            if not same:
                true |= {s for s in req if rng.random() < 0.25}          # compétences transverses réellement possédées
            if not true:
                true = {rng.choice(cfam["core"])}
            years = max(0.0, min(12.0, rng.choice([0, 0.5, 1, 1.5, 2, 3, 4, 5, 6, 8, 10]) + rng.uniform(-0.4, 0.4)))
            edu_rank = rng.choices([2, 3, 4, 5, 8], weights=[18, 38, 8, 33, 3])[0]
            stuffed = rng.random() < 0.08
            extra: list[str] = []
            if stuffed:
                years = min(years, 0.5)
                extra = rng.sample([s for f in FAMILIES.values() for s in f["core"]], 10)
                true_listed = set(true) | set(extra)
            else:
                true_listed = set(true)
            cv = _write_cv(rng, cfam, sorted(true), years, edu_rank, "fr" if rng.random() < 0.85 else "en",
                           stuffed, rng.random() < 0.85, extra)

            claimed_req = sum(1 for s in req if s in true_listed) / len(req)
            claimed_nice = (sum(1 for s in nice if s in true_listed) / len(nice)) if nice else 0.0
            eff = 0.5 if stuffed else 1.0   # le recruteur simulé ne croit qu'à moitié les listes sans expérience
            rq, nc = claimed_req * eff, claimed_nice * eff
            exp_fit = 1.0 if REQ_YEARS[exp_level] == 0 else min(1.0, years / REQ_YEARS[exp_level])
            edu_fit = 1.0 if REQ_RANK[edu_level] == 0 else min(1.0, edu_rank / REQ_RANK[edu_level])
            raw = 0.55 * rq + 0.12 * nc + 0.15 * exp_fit + 0.08 * edu_fit + 0.10 * (1.0 if same else 0.0)
            if rq < 0.5:
                raw *= 0.8
            label = max(0, min(100, round(100 * raw + rng.gauss(0, 5))))
            rows.append({
                "job_id": j, "pair_id": f"{j}-{c}", "job_title": title, "job_description": desc,
                "required_skills": ";".join(req), "nice_skills": ";".join(nice),
                "experience_level": exp_level, "education_level": edu_level, "resume_text": cv, "label": label,
                # vérité cachée (préfixe « _ ») : jamais écrite dans le CSV, utilisée par les tests d'extraction
                "_years": round(years, 2), "_edu_rank": edu_rank, "_stuffed": stuffed,
            })
    return rows


def write_csv(rows: list[dict], path: Path) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fields = [k for k in rows[0].keys() if not k.startswith("_")]
    with path.open("w", encoding="utf-8", newline="") as fh:
        w = csv.DictWriter(fh, fieldnames=fields, extrasaction="ignore")
        w.writeheader()
        w.writerows(rows)


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default="datasets/synthetic_matching.csv")
    ap.add_argument("--jobs", type=int, default=120)
    ap.add_argument("--per-job", type=int, default=8)
    ap.add_argument("--seed", type=int, default=2026)
    a = ap.parse_args()
    data = generate(a.jobs, a.per_job, a.seed)
    write_csv(data, Path(a.out))
    print(f"{len(data)} paires écrites dans {a.out}")
