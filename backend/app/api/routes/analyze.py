"""POST /api/v1/analyze: request schema → AnalysisService → response schema. No business logic here."""

from fastapi import APIRouter, Depends
from fastapi.responses import Response

from app.api.dependencies import get_analysis_service
from app.api.test_scenarios import broken_json_response
from app.core.config import Settings, get_settings
from app.schemas.analyze import AnalyzeRequest, AnalyzeResponse, ErrorResponse, to_response
from app.services.analysis_service import AnalysisService

router = APIRouter(prefix="/api/v1", tags=["analysis"])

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


@router.post("/analyze", response_model=AnalyzeResponse, responses=_ERROR_RESPONSES)
def analyze(
    request: AnalyzeRequest,
    service: AnalysisService = Depends(get_analysis_service),
    settings: Settings = Depends(get_settings),
) -> AnalyzeResponse | Response:
    """Analyzes a described eco action: category, estimated CO₂ saved and a tip."""
    if (broken := broken_json_response(settings)) is not None:
        return broken
    return to_response(service.analyze(request.text, request.distance_km))
