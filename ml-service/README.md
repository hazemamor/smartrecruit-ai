# SmartRecruit AI - service de matching (Phase 8)

Microservice **Python / FastAPI / scikit-learn** appelé par le backend Spring Boot. Il calcule un score **indicatif**
de correspondance entre un CV et une offre, avec le détail des critères, les compétences trouvées / manquantes et les
limites de l'analyse (BF-09, BF-10). Il ne prend aucune décision : le recruteur reste décisionnaire.

## Méthode

`Score = 0,50·S + 0,25·E + 0,15·F + 0,10·P` (cahier des charges § 3.6, pondérations = hypothèses de départ)

| Critère | Calcul |
|---|---|
| **S** compétences | 75 % compétences obligatoires + 25 % souhaitées retrouvées dans le CV (mots entiers, accents/casse ignorés, synonymes : Postgres = PostgreSQL, K8s = Kubernetes, `Java` ≠ `JavaScript`) |
| **E** expérience | années détectées (plages de dates hors formation, fusion des chevauchements, ou « N ans d'expérience » déclaré) / années exigées par l'offre |
| **F** formation | plus haut diplôme repéré (Bac+N, Licence, Master, Ingénieur, Doctorat) / niveau exigé |
| **P** projets et contenu | similarité **TF-IDF + cosinus** (scikit-learn) entre la section « Projets » du CV (ou le CV entier) et l'offre, rapportée à une similarité de référence calibrée à l'entraînement |

Un critère impossible à évaluer (CV sans dates, offre sans niveau exigé, texte illisible) est **exclu** et les poids
restants sont renormalisés : on n'invente pas de valeur et on ne pénalise pas un format atypique. Un CV sans texte
exploitable (scanné) donne **pas de score** plutôt qu'un zéro trompeur. Le texte du CV est une donnée non fiable : il n'est
jamais interprété comme une instruction (aucun LLM dans ce service).

## API (OpenAPI : http://localhost:8000/docs)

| Méthode | Route | Rôle |
|---|---|---|
| GET | `/health` | disponibilité (publique) |
| GET | `/model/info` | version, pondérations, métriques d'évaluation, notes |
| POST | `/predict/matching` | une candidature |
| POST | `/predict/batch` | jusqu'à 50 CV pour une même offre |

Si `ML_API_KEY` est défini, l'en-tête `X-API-Key` est exigé (sauf `/health`). Le JSON est en camelCase.

```json
POST /predict/matching
{ "reference": "12",
  "job": { "title": "Développeur Java", "description": "...", "requiredSkills": ["Java", "Spring Boot"],
           "niceToHaveSkills": ["Docker"], "experienceLevel": "2 à 4 ans", "educationLevel": "Bac+2/3" },
  "resumeText": "texte brut du CV" }
```

## Lancer

```bash
python -m venv .venv && . .venv/bin/activate            # Windows : .venv\Scripts\activate
pip install -r requirements-dev.txt
python -m training.train                                 # produit model/ (TF-IDF, métriques) en ~10 s
uvicorn app.main:app --reload --port 8000
python -m pytest                                         # 39 tests
```

Variables : `ML_API_KEY`, `ML_MODEL_DIR`, `ML_WEIGHT_SKILLS|EXPERIENCE|EDUCATION|PROJECTS` (somme = 1).
Avec Docker, l'entraînement est fait au build (`docker compose up --build`).

## Évaluation (`python -m training.train`)

Comparaison, sur des offres **jamais vues** (découpage par offre), des approches du cahier § 7.4 : TF-IDF + cosinus,
recouvrement de compétences (Phase 7), formule pondérée (déployée), Random Forest et Gradient Boosting (équivalent
scikit-learn de XGBoost). Mesures : MAE, RMSE, Spearman, précision / rappel / F1, NDCG@5. Les résultats sont dans
`model/metrics.json` et `GET /model/info`.

**À lire avec prudence** : le jeu fourni est synthétique (voir `datasets/README.md`). Sur ce jeu, les modèles supervisés
font mieux que la formule fixe, ce qui est attendu quand on les entraîne sur des étiquettes de même nature. Le Random
Forest n'est volontairement **pas déployé** : le cahier réserve un modèle supervisé à un jeu annoté suffisant et
représentatif, et un score issu d'un modèle opaque est plus difficile à justifier à un recruteur. Étapes suivantes :
réentraîner sur des paires annotées par des recruteurs, ajuster les pondérations (le script suggère des valeurs par
moindres carrés non négatifs, à valider avec le métier), tester les biais.

## Limites connues

- Pas d'OCR : un PDF scanné n'a pas de score (message explicite).
- Compétences par mots-clés : un synonyme absent de `app/normalization.py` n'est pas reconnu, et un mot-clé cité n'est pas
  une preuve de maîtrise. Les noms très courts (`Go`, `C`, `R`) peuvent produire de faux positifs.
- Expérience : dates au format texte courant (« Janvier 2022 - Présent », `03/2021 - 08/2023`, `2019 - 2021`) ; stages comptés ;
  sur le jeu synthétique, 96 % des durées sont retrouvées à ± 1 an et 99 % des diplômes exactement (test `test_extraction_accuracy.py`).
- CV rédigés en alphabet non latin : détection limitée (signalée dans `limits`).
- L'artefact `model/tfidf.joblib` est chargé avec `joblib` (pickle) : il ne doit provenir que de votre propre entraînement.
