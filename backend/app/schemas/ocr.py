from pydantic import BaseModel, Field

from app.schemas.common import ImageMeta
from app.schemas.visual import SupportedLanguage


class OcrResponse(BaseModel):
    extracted_text: str
    language: SupportedLanguage
    provider: str
    model: str
    latency_ms: int
    image_meta: ImageMeta


class SummarizeRequest(BaseModel):
    text: str = Field(min_length=1, max_length=20000)
    language: SupportedLanguage = "en"


class SummarizeResponse(BaseModel):
    summary: str
    language: SupportedLanguage
    provider: str
    model: str
    latency_ms: int
