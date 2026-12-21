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


class ImageMeta(BaseModel):
    """Metadata describing the temporarily validated, resized image (never saved to disk)."""

    original_width: int
    original_height: int
    processed_width: int
    processed_height: int
    processed_size_bytes: int
    content_type: str = "image/jpeg"


class ErrorResponse(BaseModel):
    detail: str
    error_code: str
