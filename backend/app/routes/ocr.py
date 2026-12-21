from typing import Annotated

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile

from app.config import Settings, get_settings
from app.schemas.ocr import OcrResponse, SummarizeRequest, SummarizeResponse
from app.schemas.visual import SupportedLanguage
from app.services.ai_service import AiService
from app.services.image_service import validate_and_prepare_image

router = APIRouter(prefix="/api/ocr", tags=["OCR & Summarization"])


def _normalize_language(raw: str) -> SupportedLanguage:
    value = raw.strip().lower()
    if value in ("en", "hi", "mr"):
        return value  # type: ignore[return-value]
    return "en"


@router.post("/read", response_model=OcrResponse)
async def read_text_cloud(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> OcrResponse:
    """Optional cloud OCR fallback. Primary OCR runs on-device via ML Kit v2 in Phase 5."""
    prepared = await validate_and_prepare_image(image, settings)
    service = AiService(settings)
    return await service.read_text_cloud(prepared, _normalize_language(language))


@router.post("/summarize", response_model=SummarizeResponse)
async def summarize_extracted_text(
    payload: SummarizeRequest,
    settings: Settings = Depends(get_settings),
) -> SummarizeResponse:
    cleaned = payload.text.strip()
    if not cleaned:
        raise HTTPException(status_code=400, detail="Text to summarize cannot be blank.")
    service = AiService(settings)
    return await service.summarize_text(cleaned, payload.language)
