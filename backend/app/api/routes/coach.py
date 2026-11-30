"""POST /api/v1/coach: request schema → CoachService → response schema. No business logic here."""

from fastapi import APIRouter, Depends

from app.api.dependencies import get_coach_service
from app.schemas.analyze import ErrorResponse
from app.schemas.coach import CoachRequest, CoachResponse, to_coach_response
from app.services.coach_service import CoachService

router = APIRouter(prefix="/api/v1", tags=["coach"])

_ERROR_RESPONSES = {
    status: {"model": ErrorResponse, "description": description}
    for status, description in {
        400: "Body is not valid JSON",
        422: "Validation error (goals missing/duplicated/out of range, unknown language or fields)",
        500: "Unexpected server error",
        502: "AI error or unusable AI answer",
        503: "AI not configured, busy or rate limited",
        504: "AI timeout",
    }.items()
}


@router.post("/coach", response_model=CoachResponse, responses=_ERROR_RESPONSES)
def coach(request: CoachRequest, service: CoachService = Depends(get_coach_service)) -> CoachResponse:
    """Weekly Eco Coach: up to 3 suggestions for this week's unmet goals."""
    return to_coach_response(service.plan(request.to_domain(), request.language))
