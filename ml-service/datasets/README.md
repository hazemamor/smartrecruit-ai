# Jeu de données de matching

`synthetic_matching.csv` est **synthétique** : aucune donnée personnelle réelle, généré par
`python -m training.synthetic` (graine fixe 2026, 120 offres × 8 CV = 960 paires). Les CV sont écrits comme de vrais CV
(sections, plages de dates, variantes « Postgres / PostgreSQL », CV sans titres de sections, listes de mots-clés sans
expérience). L'étiquette est un score « recruteur simulé » de 0 à 100 calculé sur la vérité cachée du candidat, avec bruit.

> Il sert à valider la **chaîne** (extraction, scoring, métriques, comparaison des approches), pas à prouver la qualité du
> matching en conditions réelles. Ne présentez jamais ces métriques comme la performance du système.

## Colonnes

| Colonne | Contenu |
|---|---|
| `job_id` | identifiant de l'offre (le découpage entraînement/test se fait par offre) |
| `pair_id` | identifiant de la paire |
| `job_title`, `job_description` | texte de l'offre |
| `required_skills`, `nice_skills` | compétences séparées par `;` |
| `experience_level` | valeurs de l'application : `Aucune`, `Débutant accepté`, `1 à 2 ans`, `2 à 4 ans`, `5 ans et plus` |
| `education_level` | `Bac+2/3`, `Bac+4/5`, `Bac+5`, `Doctorat` ou vide |
| `resume_text` | texte brut du CV |
| `label` | score de pertinence 0-100 (>= 60 : « à examiner en priorité ») |

## Passer à de vraies données (recommandé avant toute utilisation sérieuse)

1. Constituer des paires offre / CV **anonymisées** (retirer noms, e-mails, téléphones, adresses) avec l'accord de l'organisme
   d'accueil et conformément à la politique de confidentialité du cahier des charges (§ 8.3).
2. Faire noter chaque paire par 2 recruteurs avec une grille explicite, mesurer leur accord, garder la moyenne.
3. Enregistrer le CSV hors Git (les CV réels ne sont jamais commités) puis :
   `python -m training.train --data /chemin/vers/jeu_reel.csv --real-data`
4. Contrôler les biais : métriques par sous-groupes, supervision humaine (cahier § 12).

Sources d'étiquettes possibles dans l'application : les notes d'entretien (`interviews.score`) et les décisions des
recruteurs, à utiliser avec prudence (biais de sélection : on n'interviewe que les profils déjà retenus).
