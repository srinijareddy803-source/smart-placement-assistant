import asyncio
import json
import logging
from pathlib import Path

import httpx
import pytest

from app.main import app
from app.nlp.analyzer import ResumeAnalyzer

FIXTURES = Path(__file__).parent / "fixtures"
EXPECTED_SKILLS = json.loads((FIXTURES / "expected_skills.json").read_text(encoding="utf-8"))
FIXTURE_FILES = {"ece_core": "ece_resume.txt"}

def post(path: str, **kwargs: object) -> httpx.Response:
    async def send() -> httpx.Response:
        transport = httpx.ASGITransport(app=app)
        async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
            return await client.post(path, **kwargs)

    return asyncio.run(send())


def get(path: str) -> httpx.Response:
    async def send() -> httpx.Response:
        transport = httpx.ASGITransport(app=app)
        async with httpx.AsyncClient(transport=transport, base_url="http://testserver") as client:
            return await client.get(path)

    return asyncio.run(send())


def test_health_check_reports_service_and_spacy_backend() -> None:
    response = get("/health")

    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["service"] == "placement-nlp"
    assert response.json()["nlp_backend"] == "spacy"


def test_resume_analysis_returns_structured_sections_and_normalized_skills() -> None:
    response = post(
        "/v1/resume/analyze",
        json={
            "resume_text": (
                "EDUCATION\nBSc Computer Science\n\n"
                "Experience:\nSoftware Engineer\n\n"
                "Projects\nPlacement portal built with Java and Python.\n\n"
                "Technical Skills:\nJava, AWS, SQL, problem-solving"
            )
        },
    )

    assert response.status_code == 200
    payload = response.json()
    assert payload["schema_version"] == "1.0"
    assert payload["status"] == "ok"
    assert payload["sections"] == {
        "education": True,
        "experience": True,
        "projects": True,
        "technical_skills": True,
        "certifications": False,
    }
    skills = {skill["name"]: skill for skill in payload["identified_skills"]}
    assert set(skills) == {"AWS", "Java", "Python", "Problem Solving", "SQL"}
    assert skills["Problem Solving"]["category"] == "soft"
    assert skills["Java"]["match_method"] == "spacy_phrase_matcher"
    assert "PhraseMatcher" in payload["analysis_method"]


def test_analysis_rejects_oversized_text_without_echoing_submitted_text() -> None:
    private_text = "PRIVATE RESUME CONTENT SHOULD NOT BE RETURNED"
    response = post("/v1/resume/analyze", json={"resume_text": private_text + ("x" * 100_001)})

    assert response.status_code == 422
    assert private_text not in response.text


def test_analysis_rejects_extra_fields() -> None:
    response = post(
        "/v1/resume/analyze",
        json={"resume_text": "Education", "student_id": "PRIVATE_IDENTIFIER"},
    )

    assert response.status_code == 422
    assert "PRIVATE_IDENTIFIER" not in response.text


def test_analysis_rejects_whitespace_only_text() -> None:
    response = post("/v1/resume/analyze", json={"resume_text": " \n \t "})

    assert response.status_code == 422


def test_analysis_rejects_malformed_text_type_without_echoing_value() -> None:
    private_text = "PRIVATE MALFORMED PAYLOAD"
    response = post("/v1/resume/analyze", json={"resume_text": {"value": private_text}})

    assert response.status_code == 422
    assert private_text not in response.text


def test_resume_text_is_not_written_to_application_logs(caplog) -> None:
    private_text = "PRIVATE RESUME LOG SENTINEL"
    with caplog.at_level(logging.DEBUG):
        response = post("/v1/resume/analyze", json={"resume_text": private_text})

    assert response.status_code == 200
    assert private_text not in caplog.text


@pytest.mark.parametrize("case", ["it", "ece_core", "mixed"])
def test_labeled_sample_resume_extraction_accuracy(case: str) -> None:
    fixture_name = FIXTURE_FILES.get(case, f"{case}_resume.txt")
    resume_text = (FIXTURES / fixture_name).read_text(encoding="utf-8")
    expected = set(EXPECTED_SKILLS[case])
    response = post("/v1/resume/analyze", json={"resume_text": resume_text})

    assert response.status_code == 200
    payload = response.json()
    predicted = {skill["name"] for skill in payload["identified_skills"]}
    true_positives = len(expected & predicted)
    precision = true_positives / len(predicted) if predicted else 0.0
    recall = true_positives / len(expected) if expected else 1.0
    f1 = (2 * precision * recall / (precision + recall)) if precision + recall else 0.0
    print(f"{case}: precision={precision:.3f}, recall={recall:.3f}, F1={f1:.3f}")

    assert precision >= 0.90, f"{case} precision={precision:.3f}; unexpected: {sorted(predicted - expected)}"
    assert recall >= 0.90, f"{case} recall={recall:.3f}; missed: {sorted(expected - predicted)}"
    assert payload["sections"] == {
        "education": True,
        "experience": True,
        "projects": True,
        "technical_skills": True,
        "certifications": True,
    }


def test_aliases_normalize_to_one_result_and_count_occurrences() -> None:
    analyzer = ResumeAnalyzer()
    result = analyzer.analyze(
        "Skills and Technologies:\n"
        "JavaScript / JS; TypeScript / TS; Node.js / NodeJS; PostgreSQL / Postgres; "
        "C++ / C plus plus; I2C / IIC; Java / JDK"
    )

    mentions = {skill.name: skill for skill in result.identified_skills}
    assert set(mentions) == {"C++", "I2C", "Java", "JavaScript", "Node.js", "PostgreSQL", "TypeScript"}
    assert mentions["JavaScript"].occurrence_count == 2
    assert mentions["TypeScript"].occurrence_count == 2
    assert mentions["I2C"].occurrence_count == 2


def test_empty_malformed_and_ambiguous_text_is_handled_safely() -> None:
    analyzer = ResumeAnalyzer()
    empty_result = analyzer.analyze(" \n\t ")
    malformed_result = analyzer.analyze("## 1) EDUCATION —\nBSc\n\ud800\n\n• TECHNICAL SKILLS:\nC, C++, C#")
    prose_result = analyzer.analyze("Experience included C++ and a C-shaped connector; it can be used in a sentence.")

    assert empty_result.identified_skills == []
    assert empty_result.sections.education is False
    assert malformed_result.sections.education is True
    assert malformed_result.sections.technical_skills is True
    assert {skill.name for skill in malformed_result.identified_skills} == {"C", "C#", "C++"}
    assert {skill.name for skill in prose_result.identified_skills} == {"C++"}
