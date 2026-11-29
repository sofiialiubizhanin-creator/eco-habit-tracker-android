"""Business logic of the main scenario: call the AI and check its answer."""

import logging
import time

from app.ai.base import (
    AIBadResponseError,
    AIBusyError,
    AIClient,
    AINotConfiguredError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
)
from app.errors import AppError
from app.models import CO2_MAX_KG, TIP_MAX_LENGTH, AnalyzeResponse, Category

logger = logging.getLogger("ecohabit")

# AI error -> what the user gets. The original error text is only logged.
_AI_ERRORS: dict[type, tuple[int, str, str]] = {
    AINotConfiguredError: (503, "AI_NOT_CONFIGURED", "AI service is not configured on the server."),
    AIRateLimitedError: (503, "AI_RATE_LIMITED", "AI service limit reached. Please try again later."),
    AIBusyError: (503, "AI_BUSY", "AI service is busy right now. Please try again in a minute."),
    AITimeoutError: (504, "AI_TIMEOUT", "AI service did not respond in time. Please try again."),
    AIBadResponseError: (502, "AI_BAD_RESPONSE", "AI service returned an unexpected answer. Please try again."),
    AIServiceError: (502, "AI_ERROR", "AI service is temporarily unavailable. Please try again."),
}


class AnalysisService:
    def __init__(self, ai_client: AIClient) -> None:
        self._ai = ai_client

    def analyze(self, text: str, distance_km: float | None = None) -> AnalyzeResponse:
        started = time.perf_counter()
        try:
            result = self._ai.analyze(text, distance_km=distance_km)
            category, is_eco, co2, tip = self._check(result.category, result.is_eco_action,
                                                    result.co2_saved_kg, result.tip)
        except tuple(_AI_ERRORS) as exc:
            status, code, message = next(v for k, v in _AI_ERRORS.items() if isinstance(exc, k))
            logger.warning("AI error %s: %s", code, exc)
            raise AppError(status, code, message) from exc

        elapsed_ms = int((time.perf_counter() - started) * 1000)
        return AnalyzeResponse(
            category=category,
            is_eco_action=is_eco,
            co2_saved_kg=co2,
            tip=tip,
            processing_time_ms=elapsed_ms,
        )

    @staticmethod
    def _check(category: object, is_eco: object, co2: object, tip: object) -> tuple[Category, bool, float, str]:
        """Checks the AI answer against the API contract; raises AIBadResponseError if it fails."""
        try:
            category_value = Category(str(category).strip().lower())
        except ValueError as exc:
            raise AIBadResponseError(f"unknown category {category!r}") from exc
        if not isinstance(is_eco, bool):
            raise AIBadResponseError(f"is_eco_action is not a boolean: {is_eco!r}")
        if isinstance(co2, bool) or not isinstance(co2, (int, float)) or not 0 <= co2 <= CO2_MAX_KG:
            raise AIBadResponseError(f"co2_saved_kg out of range: {co2!r}")
        if not isinstance(tip, str) or not tip.strip():
            raise AIBadResponseError("tip is empty")

        co2_value = round(float(co2), 2) if is_eco else 0.0
        tip_value = tip.strip()
        if len(tip_value) > TIP_MAX_LENGTH:
            tip_value = tip_value[: TIP_MAX_LENGTH - 1].rstrip() + "…"
        return category_value, is_eco, co2_value, tip_value
