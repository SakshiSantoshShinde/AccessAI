from functools import lru_cache
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    """Application configuration loaded from environment variables / .env file."""

    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "AccessAI Backend"
    app_env: str = "development"
    app_version: str = "1.0.0"

    # AI provider configuration (wired in Phase 4)
    ai_provider: str = "gemini"
    gemini_api_key: str = ""
    gemini_model: str = "gemini-3.1-flash-lite"

    openrouter_api_key: str = ""
    openrouter_model: str = "openrouter/free"

    # Upload guardrails
    max_image_size_mb: int = 10
    max_image_dimension_px: int = 1024

    allowed_origins: str = "*"

    @property
    def cors_origins(self) -> list[str]:
        origins = [item.strip() for item in self.allowed_origins.split(",") if item.strip()]
        return origins or ["*"]

    @property
    def ai_configured(self) -> bool:
        if self.ai_provider.lower() == "gemini":
            return bool(self.gemini_api_key)
        if self.ai_provider.lower() == "openrouter":
            return bool(self.openrouter_api_key)
        return False


@lru_cache
def get_settings() -> Settings:
    return Settings()
