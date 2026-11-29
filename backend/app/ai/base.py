"""Interface of the AI component and the errors it may raise."""

from dataclasses import dataclass
from typing import Protocol


@dataclass(frozen=True)
class AIResult:
    """Raw answer of the AI, before the backend checks it."""

    category: str
    is_eco_action: bool
    co2_saved_kg: float
    tip: str
    # Distance (km) the AI based its CO₂ estimate on, if it reports one. Internal only, never sent to the app.
    distance_used_km: float | None = None


class AIClient(Protocol):
    def analyze(self, text: str, distance_km: float | None = None) -> AIResult: ...


class AIClientError(Exception):
    """Base class. The message is for the server log only, never for the user."""


class AINotConfiguredError(AIClientError):
    pass


class AIServiceError(AIClientError):
    pass


class AIBadResponseError(AIClientError):
    pass


class AITimeoutError(AIClientError):
    pass


class AIRateLimitedError(AIClientError):
    pass


class AIBusyError(AIClientError):
    """The AI provider is temporarily overloaded (e.g. Gemini 503 "high demand")."""
