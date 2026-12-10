from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class ResumeAnalysisRequest(BaseModel):
    """Resume text supplied by the trusted Java backend; never include account IDs."""

    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)

    resume_text: str = Field(min_length=1, max_length=100_000)


class SkillMention(BaseModel):
    name: str
    category: Literal["technical", "soft"]
    occurrence_count: int = Field(ge=1)
    match_method: Literal["spacy_phrase_matcher"]


class ResumeSections(BaseModel):
    education: bool = False
    experience: bool = False
    projects: bool = False
    technical_skills: bool = False
    certifications: bool = False


class ResumeAnalysisResponse(BaseModel):
    schema_version: Literal["1.0"] = "1.0"
    status: Literal["ok"] = "ok"
    analysis_method: str
    spacy_model: str
    identified_skills: list[SkillMention]
    sections: ResumeSections


class HealthResponse(BaseModel):
    status: Literal["ok"] = "ok"
    service: Literal["placement-nlp"] = "placement-nlp"
    nlp_backend: Literal["spacy"] = "spacy"
    spacy_model: str
