import json
from typing import Annotated

from fastapi import APIRouter, Depends, File, Form, HTTPException, UploadFile
from pydantic import ValidationError

from app.config import Settings, get_settings
from app.schemas.visual import (
    AskResponse,
    ConversationTurn,
    CurrencyResponse,
    DescribeResponse,
    ObjectsResponse,
    SupportedLanguage,
)
from app.services.ai_service import AiService
from app.services.image_service import validate_and_prepare_image

router = APIRouter(prefix="/api/visual", tags=["Visual Understanding"])


def _normalize_language(raw: str) -> SupportedLanguage:
    value = raw.strip().lower()
    if value in ("en", "hi", "mr"):
        return value  # type: ignore[return-value]
    return "en"


@router.post("/describe", response_model=DescribeResponse)
async def describe_image(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> DescribeResponse:
    prepared = await validate_and_prepare_image(image, settings)
    service = AiService(settings)
    return await service.describe_scene(prepared, _normalize_language(language))


@router.post("/objects", response_model=ObjectsResponse)
async def identify_objects(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> ObjectsResponse:
    prepared = await validate_and_prepare_image(image, settings)
    service = AiService(settings)
    return await service.identify_objects(prepared, _normalize_language(language))


@router.post("/ask", response_model=AskResponse)
async def ask_about_image(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    question: Annotated[str, Form(min_length=1, max_length=500)],
    history: Annotated[str, Form()] = "[]",
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> AskResponse:
    cleaned_question = question.strip()
    if not cleaned_question:
        raise HTTPException(status_code=400, detail="Question cannot be blank.")

    try:
        raw_history = json.loads(history)
        if not isinstance(raw_history, list):
            raise ValueError("History must be a JSON array.")
        turns = [ConversationTurn.model_validate(item) for item in raw_history[-6:]]
    except (json.JSONDecodeError, ValueError, ValidationError) as exc:
        raise HTTPException(
            status_code=400,
            detail="Invalid conversation history format. Expected a JSON array of {question, answer}.",
        ) from exc

    prepared = await validate_and_prepare_image(image, settings)
    service = AiService(settings)
    return await service.answer_question(
        image=prepared,
        question=cleaned_question,
        history=turns,
        language=_normalize_language(language),
    )


@router.post("/currency", response_model=CurrencyResponse)
async def identify_indian_currency(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> CurrencyResponse:
    prepared = await validate_and_prepare_image(image, settings)
    service = AiService(settings)
    return await service.identify_currency(prepared, _normalize_language(language))
