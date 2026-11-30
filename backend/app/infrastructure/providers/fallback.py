"""Fallback provider (Phase 5 extension).

Wraps a primary provider (Gemini) and a fallback provider (rule-based MockProvider). If the primary fails with a
provider error (not configured, error, timeout, busy, rate limit, unusable answer), the fallback answers instead,
marked with source="fallback" and a tip that says it is only a rough estimate. Implements the same
AnalysisProvider interface, so the service doesn't know a fallback exists.
"""

import logging
from dataclasses import replace

from app.domain.errors import AIProviderError
from app.domain.coach import CoachProviderResult, GoalStatus, Language
from app.domain.interfaces import AnalysisProvider, CoachProvider
from app.domain.models import ProviderResult

logger = logging.getLogger("ecohabit")

FALLBACK_TIP = "Rough estimate (AI unavailable): a simple rule-based guess. Try again later for an AI analysis."


class FallbackProvider:
    def __init__(self, primary: AnalysisProvider, fallback: AnalysisProvider) -> None:
        self._primary = primary
        self._fallback = fallback

    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult:
        try:
            return self._primary.analyze(text, distance_km=distance_km)
        except AIProviderError as exc:
            logger.warning("Primary AI provider failed (%s: %s); using the fallback provider",
                           type(exc).__name__, exc)
        result = self._fallback.analyze(text, distance_km=distance_km)  # a fallback error propagates as usual
        return replace(result, tip=FALLBACK_TIP, source="fallback")


FALLBACK_COACH_SUMMARY = {
    "en": "Rough plan (AI unavailable): simple rule-based suggestions. Try again later for an AI plan.",
    "uk": "Приблизний план (AI недоступний): прості поради за правилами. Спробуйте пізніше для плану від AI.",
}


class FallbackCoachProvider:
    """Coach version of the fallback: primary (Gemini) or, after a provider error, the template plan."""

    def __init__(self, primary: CoachProvider, fallback: CoachProvider) -> None:
        self._primary = primary
        self._fallback = fallback

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult:
        try:
            return self._primary.plan(unmet, language)
        except AIProviderError as exc:
            logger.warning("Primary coach provider failed (%s: %s); using the fallback provider",
                           type(exc).__name__, exc)
        result = self._fallback.plan(unmet, language)
        return replace(result, summary=FALLBACK_COACH_SUMMARY[language], source="fallback")

