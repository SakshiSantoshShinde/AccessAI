from app.config import Settings
from app.schemas.ocr import OcrResponse, SummarizeResponse
from app.schemas.visual import (
    AskResponse,
    ConversationTurn,
    DescribeResponse,
    ObjectsResponse,
    SupportedLanguage,
)
from app.services.image_service import PreparedImage


class AiServiceError(Exception):
    """Structured error raised when an AI provider is unconfigured or fails."""

    def __init__(self, detail: str, error_code: str, status_code: int):
        super().__init__(detail)
        self.detail = detail
        self.error_code = error_code
        self.status_code = status_code


class AiService:
    """Orchestrates visual understanding, VQA, OCR fallback, and summarization.

    Phase 3 validates real image uploads end-to-end and explicitly returns HTTP 503
    when no AI provider is configured yet (never returns fake AI descriptions).
    Phase 4 plugs in GeminiVisionProvider and optional OpenRouterVisionProvider.
    """

    def __init__(self, settings: Settings):
        self.settings = settings

    def _raise_not_ready(self, feature: str) -> None:
        if not self.settings.ai_configured:
            raise AiServiceError(
                detail=(
                    f"Image validated, but AI provider '{self.settings.ai_provider}' is not "
                    f"configured yet for {feature}. Configure API credentials in Phase 4 "
                    "inside backend/.env."
                ),
                error_code="AI_NOT_CONFIGURED",
                status_code=503,
            )
        raise AiServiceError(
            detail=(
                f"AI provider '{self.settings.ai_provider}' credentials were detected, "
                "but provider execution is wired in Phase 4."
            ),
            error_code="AI_PROVIDER_PENDING_PHASE4",
            status_code=503,
        )

    async def describe_scene(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> DescribeResponse:
        self._raise_not_ready("scene description")
        raise AssertionError("Unreachable")

    async def identify_objects(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ObjectsResponse:
        self._raise_not_ready("object identification")
        raise AssertionError("Unreachable")

    async def answer_question(
        self,
        image: PreparedImage,
        question: str,
        history: list[ConversationTurn],
        language: SupportedLanguage,
    ) -> AskResponse:
        self._raise_not_ready("visual question answering")
        raise AssertionError("Unreachable")

    async def read_text_cloud(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> OcrResponse:
        self._raise_not_ready("cloud OCR fallback")
        raise AssertionError("Unreachable")

    async def summarize_text(
        self,
        text: str,
        language: SupportedLanguage,
    ) -> SummarizeResponse:
        self._raise_not_ready("text summarization")
        raise AssertionError("Unreachable")
