"""Normalisation du texte et des compétences (accents, casse, ponctuation, synonymes).

Le même nettoyage est appliqué au texte du CV et aux compétences de l'offre : une compétence est
reconnue si elle apparaît comme mot entier (« Java » ne correspond pas à « JavaScript »).
"""
from __future__ import annotations

import re
import unicodedata
from functools import lru_cache

_COMBINING = re.compile(r"[\u0300-\u036f\u064b-\u065f]+")  # accents latins + signes diacritiques arabes
_NOT_WORD = re.compile(r"[^\w+#\s]", re.UNICODE)
_SPACES = re.compile(r"\s+")
_DOTNET = re.compile(r"\.net\b")


def strip_accents(text: str) -> str:
    """Minuscules sans accents, conserve la ponctuation (utile pour dates et titres de sections)."""
    t = unicodedata.normalize("NFD", text or "")
    t = _COMBINING.sub("", t)
    t = t.replace("’", "'").replace("‘", "'").replace("–", "-").replace("—", "-")
    return t.lower()


def normalize(text: str) -> str:
    """Forme canonique pour la recherche de compétences : « Node.js » -> « node js », « C++ » reste « c++ »."""
    t = strip_accents(text)
    t = _DOTNET.sub(" dotnet", t)
    t = t.replace("_", " ")
    t = _NOT_WORD.sub(" ", t)
    return _SPACES.sub(" ", t).strip()


# Groupes de synonymes (formes déjà normalisées). Une compétence de l'offre est retrouvée si l'une des
# formes du groupe figure dans le CV.
_GROUPS: list[list[str]] = [
    ["javascript", "js", "ecmascript"],
    ["typescript", "ts"],
    ["postgresql", "postgres", "psql"],
    ["kubernetes", "k8s"],
    ["node js", "nodejs", "node"],
    ["react", "reactjs", "react js"],
    ["vue", "vuejs", "vue js"],
    ["next js", "nextjs"],
    ["nest js", "nestjs"],
    ["express", "expressjs", "express js"],
    ["spring boot", "springboot"],
    ["machine learning", "ml", "apprentissage automatique"],
    ["deep learning", "apprentissage profond"],
    ["natural language processing", "nlp", "traitement du langage naturel"],
    ["ci cd", "cicd", "integration continue"],
    ["amazon web services", "aws"],
    ["google cloud", "gcp", "google cloud platform"],
    ["microsoft azure", "azure"],
    ["mongodb", "mongo"],
    ["elasticsearch", "elastic search"],
    ["power bi", "powerbi"],
    ["scikit learn", "sklearn"],
    ["c#", "csharp", "c sharp"],
    ["c++", "cpp"],
    ["dotnet", "dot net", "net core"],
    ["rest", "restful", "rest api", "api rest", "api restful", "apis rest"],
    ["html", "html5"],
    ["css", "css3"],
    ["sql server", "mssql", "microsoft sql server"],
    ["fastapi", "fast api"],
    ["rabbitmq", "rabbit mq"],
    ["devops", "dev ops"],
    ["data science", "science des donnees"],
    ["tests unitaires", "unit testing", "unit tests", "junit"],
    ["docker", "docker compose"],
    ["git", "github", "gitlab"],
]

_SYNONYMS: dict[str, set[str]] = {}
for _g in _GROUPS:
    for _form in _g:
        _SYNONYMS.setdefault(_form, set()).update(_g)
# « git » n'est pas équivalent à « github » pour un recruteur exigeant : le sens est volontairement
# unidirectionnel (exiger « Git » accepte « GitHub », mais exiger « GitHub » n'accepte pas « Git »).
_SYNONYMS["github"] = {"github"}
_SYNONYMS["gitlab"] = {"gitlab"}
_SYNONYMS["docker compose"] = {"docker compose"}
_SYNONYMS["junit"] = {"junit"}
_SYNONYMS["node"] = {"node"}
_SYNONYMS["ml"] = {"ml"}
_SYNONYMS["ts"] = {"ts"}
_SYNONYMS["js"] = {"js"}


def skill_forms(skill: str) -> set[str]:
    """Formes acceptées pour une compétence demandée (elle-même + synonymes)."""
    n = normalize(skill)
    if not n:
        return set()
    return {n} | _SYNONYMS.get(n, set())


@lru_cache(maxsize=4096)
def _pattern(term: str) -> re.Pattern[str]:
    body = re.escape(term).replace(r"\ ", r"\s+")
    return re.compile(rf"(?<![\w+#]){body}(?![\w+#])", re.UNICODE)


def contains_term(normalized_text: str, normalized_term: str) -> bool:
    return bool(normalized_term) and _pattern(normalized_term).search(normalized_text) is not None


def skill_present(normalized_text: str, skill: str) -> bool:
    return any(contains_term(normalized_text, form) for form in skill_forms(skill))


# Mots vides FR/EN (courts) pour la similarité TF-IDF.
STOPWORDS: list[str] = sorted(set("""
a au aux avec ce ces dans de des du elle en et eux il je la le les leur lui ma mais me meme mes moi mon ne nos notre nous on ou par pas pour qu que qui sa se ses son sur ta te tes toi ton tu un une vos votre vous
est sont etre avoir fait faire ete etait sera ont plus tres aussi comme donc ainsi entre chez sans sous vers
the and for with from that this are was were has have had not you your our their its into over under about than then them they who whom which what when where how
of to in on at by an as is it be or we he she his her but if so do does did can will would should may might
""".split()))
