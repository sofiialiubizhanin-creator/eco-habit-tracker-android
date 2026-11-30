"""Use case "Analyze an eco action": call the AI provider and check its answer.

Knows only domain models, domain errors and the AnalysisProvider interface: no FastAPI, no Pydantic,
no HTTP status codes, no concrete AI provider. Errors are raised as domain errors and mapped to HTTP in
one place (the API's error handlers).
"""

import logging
import math
import time

from app.domain.errors import AIBadResponseError
from app.domain.interfaces import AnalysisProvider
from app.domain.models import CO2_MAX_KG, TIP_MAX_LENGTH, Analysis, Category, TransportMode

logger = logging.getLogger("ecohabit")


class AnalysisService:
    def __init__(self, provider: AnalysisProvider) -> None:
        self._provider = provider

    def analyze(self, text: str, distance_km: float | None = None) -> Analysis:
        """Returns the checked analysis. Raises an AIProviderError subclass if the provider fails or answers badly."""
        started = time.perf_counter()
        result = self._provider.analyze(text, distance_km=distance_km)
        co2_raw = self._apply_distance(result.co2_saved_kg, result.distance_used_km, distance_km)
        category, is_eco, co2, tip = self._check(result.category, result.is_eco_action, co2_raw, result.tip)
        elapsed_ms = int((time.perf_counter() - started) * 1000)
        return Analysis(
            category=category,
            is_eco_action=is_eco,
            co2_saved_kg=co2,
            tip=tip,
            processing_time_ms=elapsed_ms,
            source=result.source,
            transport_mode=self._transport_mode(category, result.transport_mode),
        )

    @staticmethod
    def _transport_mode(category: Category, raw: object) -> TransportMode | None:
        """Optional metadata: only for transport; an unknown or missing value becomes None (never an error)."""
        if category is not Category.transport or not isinstance(raw, str):
            return None
        try:
            return TransportMode(raw.strip().lower())
        except ValueError:
            return None

    @staticmethod
    def _apply_distance(co2: object, distance_used: object, distance_km: float | None) -> object:
        """Makes the distance field authoritative.

        The AI is told to use the distance from the field, but it may still use a distance written in the
        text (e.g. "65 km"). It reports the distance it actually used; if that differs from the field,
        CO₂ is rescaled proportionally: co2 * field / used. Anything unusable is left unchanged.
        """
        if distance_km is None or isinstance(co2, bool) or not isinstance(co2, (int, float)):
            return co2
        if isinstance(distance_used, bool) or not isinstance(distance_used, (int, float)):
            return co2
        if not math.isfinite(distance_used) or distance_used <= 0:
            return co2  # the estimate does not depend on a distance (e.g. a shower)
        if math.isclose(distance_used, distance_km, rel_tol=0.01):
            return co2
        scaled = min(co2 * distance_km / distance_used, CO2_MAX_KG)
        logger.info("AI used %.4g km instead of %.4g km from the field; CO2 rescaled %.4g -> %.4g kg",
                    distance_used, distance_km, co2, scaled)
        return scaled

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
