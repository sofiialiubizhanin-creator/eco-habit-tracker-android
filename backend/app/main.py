"""FastAPI application: creates the app and registers the endpoints."""

import logging

from fastapi import Depends, FastAPI
from fastapi.responses import Response

from app import __version__
from app.domain.errors import AINotConfiguredError, AIServiceError
from app.domain.interfaces import AnalysisProvider
from app.ai.fake import FakeAIClient
from app.ai.gemini import GeminiClient
from app.config import Settings, get_settings
from app.errors import register_error_handlers
from app.schemas.analyze import AnalyzeRequest, AnalyzeResponse, ErrorResponse, HealthResponse, to_response
from app.services.analysis_service import AnalysisService

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
logger = logging.getLogger("ecohabit")

if get_settings().test_scenario != "none":
    logger.warning("TEST_SCENARIO=%s is active: the API is deliberately broken for testing!",
                   get_settings().test_scenario)

app = FastAPI(
    title="EcoHabit API",
    version=__version__,
    description="Backend for the EcoHabit Android app: analyzes eco-friendly actions with AI.",
)
register_error_handlers(app)



class _NotConfiguredAIClient:
    """Used in gemini mode when GEMINI_API_KEY is missing: every call gives 503 AI_NOT_CONFIGURED."""

    def analyze(self, text: str, distance_km: float | None = None):
        raise AINotConfiguredError("GEMINI_API_KEY is not set")


class _FailingAIClient:
    """TEST_SCENARIO=ai_error: simulates an AI provider failure (with internal details that must not leak)."""

    def analyze(self, text: str, distance_km: float | None = None):
        raise AIServiceError("Simulated AI failure: internal-host=10.0.0.7, trace-id=abc123")


def get_ai_client(settings: Settings = Depends(get_settings)) -> AnalysisProvider:
    if settings.test_scenario == "ai_error":
        return _FailingAIClient()
    if settings.ai_mode == "fake":
        return FakeAIClient()
    if not settings.ai_configured:
        return _NotConfiguredAIClient()
    return GeminiClient(
        api_key=settings.gemini_api_key.get_secret_value(),
        model=settings.gemini_model,
        timeout_seconds=settings.ai_timeout_seconds,
    )


def get_analysis_service(ai_client: AnalysisProvider = Depends(get_ai_client)) -> AnalysisService:
    return AnalysisService(ai_client)


@app.get("/health", response_model=HealthResponse, tags=["service"])
def health(settings: Settings = Depends(get_settings)) -> HealthResponse:
    """Checks that the service is running."""
    return HealthResponse(status="ok", version=__version__, ai_configured=settings.ai_configured)


_ERROR_RESPONSES = {
    status: {"model": ErrorResponse, "description": description}
    for status, description in {
        400: "Body is not valid JSON",
        422: "Validation error (missing, too short/long text, invalid distance_km, unknown fields)",
        500: "Unexpected server error",
        502: "AI error or unexpected AI answer",
        503: "AI not configured or rate limited",
        504: "AI timeout",
    }.items()
}


@app.post("/api/v1/analyze", response_model=AnalyzeResponse, responses=_ERROR_RESPONSES, tags=["analysis"])
def analyze(
    request: AnalyzeRequest,
    service: AnalysisService = Depends(get_analysis_service),
    settings: Settings = Depends(get_settings),
) -> AnalyzeResponse | Response:
    """Analyzes a described eco action: category, estimated CO₂ saved and a tip."""
    if settings.test_scenario == "invalid_json":
        # Deliberately broken body with status 200, to check that the app does not crash.
        return Response(content='{"category": "transport", "is_eco', media_type="application/json")
    return to_response(service.analyze(request.text, request.distance_km))
