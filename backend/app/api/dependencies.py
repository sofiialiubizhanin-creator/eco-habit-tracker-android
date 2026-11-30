"""Composition root: the only place that decides which concrete objects are used.

settings (core/config.py) → provider (infrastructure) → AnalysisService (services). Wired with FastAPI's
Depends, so tests can replace any level (app.dependency_overrides[get_provider] = ...).
"""

from fastapi import Depends

from app.core.config import Settings, get_settings
from app.domain.interfaces import AnalysisProvider
from app.infrastructure.providers.gemini import GeminiProvider
from app.infrastructure.providers.mock import MockProvider
from app.infrastructure.providers.unavailable import FailingProvider, NotConfiguredProvider
from app.services.analysis_service import AnalysisService


def get_provider(settings: Settings = Depends(get_settings)) -> AnalysisProvider:
    """Chooses the AI provider from the settings (AI_MODE, GEMINI_API_KEY, TEST_SCENARIO)."""
    if settings.test_scenario == "ai_error":
        return FailingProvider()
    if settings.ai_mode == "fake":
        return MockProvider()
    if not settings.ai_configured:
        return NotConfiguredProvider()
    return GeminiProvider(
        api_key=settings.gemini_api_key.get_secret_value(),
        model=settings.gemini_model,
        timeout_seconds=settings.ai_timeout_seconds,
    )


def get_analysis_service(provider: AnalysisProvider = Depends(get_provider)) -> AnalysisService:
    """The service gets its provider through the constructor (constructor injection)."""
    return AnalysisService(provider)
