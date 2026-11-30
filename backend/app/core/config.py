"""Application settings, read from environment variables and the optional .env file."""

from functools import lru_cache
from typing import Literal

from pydantic import Field, SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    ai_mode: Literal["gemini", "fake"] = "gemini"
    # SecretStr hides the value in logs and error messages.
    gemini_api_key: SecretStr | None = None
    gemini_model: str = "gemini-3.5-flash-lite"
    ai_timeout_seconds: float = Field(default=20, gt=0, le=120)
    # Phase 5 extension: if the AI fails, answer with a rough rule-based estimate (source "fallback")
    # instead of an error. Off by default, so AI errors stay visible.
    ai_fallback_enabled: bool = False

    # Only for the mandatory checks (docs/test-report.md). Never set it in normal use.
    #   none         - normal behaviour
    #   ai_error     - the AI call always fails -> controlled 502 AI_ERROR
    #   invalid_json - /api/v1/analyze answers 200 with broken JSON (to test the app)
    test_scenario: Literal["none", "ai_error", "invalid_json"] = "none"

    host: str = "0.0.0.0"
    port: int = Field(default=8000, ge=1, le=65535)

    @property
    def ai_configured(self) -> bool:
        """True if the AI part can work: fake mode, or Gemini mode with a key."""
        if self.ai_mode == "fake":
            return True
        return bool(self.gemini_api_key and self.gemini_api_key.get_secret_value().strip())


@lru_cache
def get_settings() -> Settings:
    return Settings()
