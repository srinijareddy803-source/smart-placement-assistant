from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from app.nlp.analyzer import ResumeAnalyzer
from app.schemas import HealthResponse, ResumeAnalysisRequest, ResumeAnalysisResponse

app = FastAPI(
    title="Smart Placement Assistant NLP Service",
    version="0.1.0",
    description="Private NLP service called by the Spring Boot backend.",
)
analyzer = ResumeAnalyzer()


@app.exception_handler(RequestValidationError)
async def validation_error_handler(_request: Request, exc: RequestValidationError) -> JSONResponse:
    # Pydantic errors may include rejected input. Return only locations and messages.
    sanitized = [
        {"loc": list(error.get("loc", ())), "msg": error.get("msg", "Invalid request"), "type": error.get("type", "value_error")}
        for error in exc.errors()
    ]
    return JSONResponse(status_code=422, content={"detail": sanitized})


@app.get("/health", response_model=HealthResponse, tags=["health"])
def health_check() -> HealthResponse:
    return HealthResponse(spacy_model=analyzer.model_name)


@app.post("/v1/resume/analyze", response_model=ResumeAnalysisResponse, tags=["analysis"])
def analyze_resume(request: ResumeAnalysisRequest) -> ResumeAnalysisResponse:
    return analyzer.analyze(request.resume_text)
