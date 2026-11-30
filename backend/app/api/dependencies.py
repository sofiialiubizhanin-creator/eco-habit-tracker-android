"""Composition root: the only place that decides which concrete objects are used.

settings (core/config.py) → provider (infrastructure) → AnalysisService (services). Wired with FastAPI's
Depends, so tests can replace any level (app.dependency_overrides[get_provider] = ...).
"""

from fastapi import Depends

from app.core.config import Settings, get_settings
from app.domain.interfaces import AnalysisProvider, CoachProvider
from app.infrastructure.providers.fallback import FallbackCoachProvider, FallbackProvider
from app.infrastructure.providers.gemini import GeminiProvider
from app.infrastructure.providers.gemini_coach import GeminiCoachProvider
from app.infrastructure.providers.mock_coach import MockCoachProvider
from app.infrastructure.providers.mock import MockProvider
from app.infrastructure.providers.unavailable import FailingProvider, NotConfiguredProvider
from app.services.analysis_service import AnalysisService
from app.services.coach_service import CoachService


def get_provider(settings: Settings = Depends(get_settings)) -> AnalysisProvider:
    """Chooses the AI provider from the settings (AI_MODE, GEMINI_API_KEY, TEST_SCENARIO, AI_FALLBACK_ENABLED)."""
    primary = _primary_provider(settings)
    if settings.ai_fallback_enabled and settings.ai_mode != "fake":
        return FallbackProvider(primary=primary, fallback=MockProvider())
    return primary


def _primary_provider(settings: Settings) -> AnalysisProvider:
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


def get_coach_provider(settings: Settings = Depends(get_settings)) -> CoachProvider:
    """Same rules as get_provider, for the Weekly Eco Coach (Phase 6)."""
    primary = _primary_coach_provider(settings)
    if settings.ai_fallback_enabled and settings.ai_mode != "fake":
        return FallbackCoachProvider(primary=primary, fallback=MockCoachProvider())
    return primary


def _primary_coach_provider(settings: Settings) -> CoachProvider:
    if settings.test_scenario == "ai_error":
        return FailingProvider()
    if settings.ai_mode == "fake":
        return MockCoachProvider()
    if not settings.ai_configured:
        return NotConfiguredProvider()
    return GeminiCoachProvider(
        api_key=settings.gemini_api_key.get_secret_value(),
        model=settings.gemini_model,
        timeout_seconds=settings.ai_timeout_seconds,
    )


def get_coach_service(provider: CoachProvider = Depends(get_coach_provider)) -> CoachService:
    return CoachService(provider)

