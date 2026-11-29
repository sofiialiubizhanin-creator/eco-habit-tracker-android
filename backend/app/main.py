"""FastAPI application: creates the app and registers the endpoints."""

from fastapi import Depends, FastAPI
from pydantic import BaseModel

from app import __version__
from app.config import Settings, get_settings

app = FastAPI(
    title="EcoHabit API",
    version=__version__,
    description="Backend for the EcoHabit Android app: analyzes eco-friendly actions with AI.",
)


class HealthResponse(BaseModel):
    status: str
    version: str
    ai_configured: bool


@app.get("/health", response_model=HealthResponse, tags=["service"])
def health(settings: Settings = Depends(get_settings)) -> HealthResponse:
    """Checks that the service is running."""
    return HealthResponse(status="ok", version=__version__, ai_configured=settings.ai_configured)
