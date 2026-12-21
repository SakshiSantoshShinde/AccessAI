from pydantic import BaseModel


class HealthResponse(BaseModel):
    """Safe health-check response (never exposes secrets or API keys)."""

    status: str
    service: str
    version: str
    environment: str
    ai_provider: str
    ai_configured: bool
    phase: str


class ErrorResponse(BaseModel):
    detail: str
    error_code: str
