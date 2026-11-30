"""GET /health."""

from fastapi import APIRouter, Depends

from app import __version__
from app.core.config import Settings, get_settings
from app.schemas.analyze import HealthResponse

router = APIRouter(tags=["service"])


@router.get("/health", response_model=HealthResponse)
def health(settings: Settings = Depends(get_settings)) -> HealthResponse:
    """Checks that the service is running."""
    return HealthResponse(status="ok", version=__version__, ai_configured=settings.ai_configured)
