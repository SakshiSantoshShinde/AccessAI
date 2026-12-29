from typing import Annotated

from fastapi import APIRouter, Depends, File, Form, UploadFile

from app.config import Settings, get_settings
from app.schemas.visual import AgentAssistResponse, SupportedLanguage
from app.services.agent_service import AgentService
from app.services.image_service import validate_and_prepare_image

router = APIRouter(prefix="/api/agent", tags=["Agentic Smart Assist"])


def _normalize_language(raw: str) -> SupportedLanguage:
    value = raw.strip().lower()
    if value in ("en", "hi", "mr"):
        return value  # type: ignore[return-value]
    return "en"


@router.post("/assist", response_model=AgentAssistResponse)
async def agentic_assist(
    image: Annotated[UploadFile, File(description="JPEG, PNG, or WEBP image")],
    goal: Annotated[str, Form()] = (
        "Inspect image quality first, then help the user understand what is most important "
        "(read labels/text, identify Indian currency if present, or describe key objects)."
    ),
    language: Annotated[str, Form()] = "en",
    settings: Settings = Depends(get_settings),
) -> AgentAssistResponse:
    cleaned_goal = goal.strip() or (
        "Check image quality and describe key objects, text, or currency clearly."
    )
    prepared = await validate_and_prepare_image(image, settings)
    agent = AgentService(settings)
    return await agent.assist(
        image=prepared,
        goal=cleaned_goal,
        language=_normalize_language(language),
    )
