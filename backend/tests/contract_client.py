"""Builds a test client for the contract tests (tests/test_contract.py).

This is the ONLY place where the contract tests touch the backend's internals (app wiring, settings,
provider stubs). During the Phase 5 refactoring this adapter may change with the code; the contract tests
themselves must stay unchanged, so they prove that the HTTP behaviour didn't change.
"""

from fastapi.testclient import TestClient

from app.domain.errors import (
    AIBusyError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
)
from app.domain.models import ProviderResult
from app.core.config import Settings, get_settings
from app.api.dependencies import get_coach_provider, get_provider
from app.main import app


class _StubProvider:
    """Provider replacement with a fixed behaviour (no network)."""

    def __init__(self, behaviour: str):
        self.behaviour = behaviour

    def analyze(self, text, distance_km=None):
        if self.behaviour == "timeout":
            raise AITimeoutError("stub timeout")
        if self.behaviour == "busy":
            raise AIBusyError("stub 503")
        if self.behaviour == "rate_limited":
            raise AIRateLimitedError("stub 429")
        if self.behaviour == "service_error":
            raise AIServiceError("stub secret-internal-detail")
        if self.behaviour == "bad_answer":
            return ProviderResult("space travel", True, 1.0, "Tip")
        if self.behaviour == "crash":
            raise RuntimeError("stub password=secret")
        if self.behaviour == "used_other_distance":  # AI used 65 km from the text, 10 kg
            return ProviderResult("transport", True, 10.0, "Tip", distance_used_km=65)
        raise AssertionError(f"unknown behaviour {self.behaviour}")


class _StubCoachProvider:
    """Coach provider replacement with a fixed behaviour (no network)."""

    def __init__(self, behaviour: str):
        self.behaviour = behaviour

    def plan(self, unmet, language):
        from app.domain.coach import CoachProviderResult, RawSuggestion

        if self.behaviour == "timeout":
            raise AITimeoutError("stub timeout")
        if self.behaviour == "only_done_goals":  # suggests only a goal that is already done
            return CoachProviderResult([RawSuggestion("recycle", "Recycle", "Sort waste", 0.2)], "Go")
        raise AssertionError(f"unknown behaviour {self.behaviour}")


def make_contract_client(provider: str | None = None, coach: str | None = None, **settings) -> TestClient:
    """provider=None: the provider chosen by the settings (e.g. ai_mode="fake"); otherwise a stub behaviour."""
    app.dependency_overrides.clear()
    app.dependency_overrides[get_settings] = lambda: Settings(_env_file=None, **settings)
    if provider is not None:
        app.dependency_overrides[get_provider] = lambda: _StubProvider(provider)
    if coach is not None:
        app.dependency_overrides[get_coach_provider] = lambda: _StubCoachProvider(coach)
    return TestClient(app, raise_server_exceptions=False)


def reset() -> None:
    app.dependency_overrides.clear()
