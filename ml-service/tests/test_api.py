import pytest
from fastapi.testclient import TestClient

from app.config import DEFAULT_WEIGHTS, Settings
from app.main import create_app
from tests.conftest import CV

JOB = {"title": "Développeur Java", "description": "API REST.", "requiredSkills": ["Java", "Spring Boot"],
       "niceToHaveSkills": ["Docker"], "experienceLevel": "1 à 2 ans", "educationLevel": "Bac+2/3"}


@pytest.fixture()
def client(tmp_path):
    return TestClient(create_app(Settings("", tmp_path, dict(DEFAULT_WEIGHTS))))


def test_health_is_public(client):
    assert client.get("/health").json()["status"] == "ok"


def test_predict_contract_is_camel_case(client):
    r = client.post("/predict/matching", json={"reference": "9", "job": JOB, "resumeText": CV})
    assert r.status_code == 200
    body = r.json()
    assert body["reference"] == "9" and isinstance(body["score"], int)
    assert {"modelVersion", "criteria", "skills", "textSimilarity", "limits", "parameters"} <= body.keys()
    assert body["skills"]["requiredMatched"] == ["Java", "Spring Boot"]


def test_batch_keeps_references_and_order(client):
    items = [{"reference": "a", "resumeText": CV}, {"reference": "b", "resumeText": ""}]
    r = client.post("/predict/batch", json={"job": JOB, "items": items})
    assert r.status_code == 200
    res = r.json()["results"]
    assert [x["reference"] for x in res] == ["a", "b"]
    assert res[0]["score"] is not None and res[1]["score"] is None


def test_validation_errors(client):
    assert client.post("/predict/matching", json={"resumeText": CV}).status_code == 422
    assert client.post("/predict/batch", json={"job": JOB, "items": []}).status_code == 422
    too_big = [{"reference": str(i), "resumeText": "x"} for i in range(51)]
    assert client.post("/predict/batch", json={"job": JOB, "items": too_big}).status_code == 422
    assert client.post("/predict/matching", json={"job": JOB, "resumeText": "x" * 60_001}).status_code == 422


def test_api_key_is_enforced_when_configured(tmp_path):
    c = TestClient(create_app(Settings("secret-key", tmp_path, dict(DEFAULT_WEIGHTS))))
    body = {"job": JOB, "resumeText": CV}
    assert c.get("/health").status_code == 200
    assert c.post("/predict/matching", json=body).status_code == 401
    assert c.post("/predict/matching", json=body, headers={"X-API-Key": "wrong"}).status_code == 401
    assert c.get("/model/info").status_code == 401
    assert c.post("/predict/matching", json=body, headers={"X-API-Key": "secret-key"}).status_code == 200


def test_model_info(client):
    info = client.get("/model/info").json()
    assert info["engine"] == "weighted-tfidf" and info["weights"]["SKILLS"] == 0.5
    assert any("décision" in n for n in info["notes"])


def test_resume_text_is_never_logged(client, caplog):
    secret = "MARQUEUR-CONFIDENTIEL-12345"
    with caplog.at_level("DEBUG"):
        client.post("/predict/matching", json={"job": JOB, "resumeText": CV + secret})
    assert secret not in caplog.text
