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
