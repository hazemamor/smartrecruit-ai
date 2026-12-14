from app.normalization import normalize, skill_present


def has(text, skill):
    return skill_present(normalize(text), skill)


def test_whole_word_only():
    assert not has("Développeur JavaScript confirmé", "Java")
    assert has("Java 21 et Spring", "Java")


def test_synonyms_and_variants():
    assert has("expérience avec Postgres", "PostgreSQL")
    assert has("SpringBoot, Maven", "Spring Boot")
    assert has("NodeJS et K8s", "Node.js") and has("NodeJS et K8s", "Kubernetes")
    assert has("pipelines CI-CD", "CI/CD")
    assert has("sklearn, pandas", "Scikit-learn")


def test_symbols_are_kept():
    assert has("C++, Python", "C++") and not has("C++, Python", "C")
    assert has("langage C#, ASP.NET", "C#")
    assert has("ASP.NET Core", "ASP.NET")


def test_synonyms_are_not_all_symmetric():
    assert has("utilise GitHub", "Git")
    assert not has("utilise Git", "GitHub")


def test_accents_and_case():
    assert has("CONCEPTION D'APPLICATIONS WEB", "Conception d'applications web")
    assert has("Développement RÉACTIF", "developpement reactif")
