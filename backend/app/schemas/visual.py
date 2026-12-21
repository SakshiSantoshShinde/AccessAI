from typing import Literal
from pydantic import BaseModel, Field

from app.schemas.common import ImageMeta


SupportedLanguage = Literal["en", "hi", "mr"]


class DescribeResponse(BaseModel):
    description: str
    language: SupportedLanguage
    provider: str
    model: str
    latency_ms: int
    image_meta: ImageMeta


class DetectedObject(BaseModel):
    name: str
    approximate_position: str = Field(
        default="unspecified",
        description="Relative position such as left, center, right, foreground, or background.",
    )
    confidence_note: str = Field(
        default="visible",
        description="Qualitative certainty note (never fabricated probabilities).",
    )


class ObjectsResponse(BaseModel):
    summary: str
    objects: list[DetectedObject]
    language: SupportedLanguage
    provider: str
    model: str
    latency_ms: int
    image_meta: ImageMeta


class ConversationTurn(BaseModel):
    question: str = Field(min_length=1, max_length=500)
    answer: str = Field(min_length=1, max_length=2000)


class AskResponse(BaseModel):
    question: str
    answer: str
    language: SupportedLanguage
    provider: str
    model: str
    latency_ms: int
    image_meta: ImageMeta
