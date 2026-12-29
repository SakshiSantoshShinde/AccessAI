import json
import re
import time

from app.config import Settings
from app.schemas.ocr import OcrResponse, SummarizeResponse
from app.schemas.visual import (
    AskResponse,
    ConversationTurn,
    CurrencyResponse,
    DescribeResponse,
    DetectedObject,
    ObjectsResponse,
    SupportedLanguage,
)
from app.services.base_provider import VisionProvider
from app.services.image_service import PreparedImage


class AiServiceError(Exception):
    """Structured error raised when an AI provider is unconfigured or fails."""

    def __init__(self, detail: str, error_code: str, status_code: int):
        super().__init__(detail)
        self.detail = detail
        self.error_code = error_code
        self.status_code = status_code


def build_vision_provider(settings: Settings) -> VisionProvider:
    """Factory returning the configured VLM provider (raises honest 503 if no key is set)."""
    provider_id = settings.ai_provider.strip().lower()

    if provider_id == "gemini":
        if not settings.gemini_api_key.strip():
            raise AiServiceError(
                detail=(
                    "Gemini API key is not configured yet. Add GEMINI_API_KEY in backend/.env "
                    "and restart the server."
                ),
                error_code="AI_NOT_CONFIGURED",
                status_code=503,
            )
        from app.services.gemini_provider import GeminiVisionProvider

        return GeminiVisionProvider(
            api_key=settings.gemini_api_key.strip(),
            model_name=settings.gemini_model.strip(),
        )

    if provider_id == "openrouter":
        if not settings.openrouter_api_key.strip():
            raise AiServiceError(
                detail=(
                    "OpenRouter API key is not configured yet. Add OPENROUTER_API_KEY in backend/.env "
                    "and restart the server."
                ),
                error_code="AI_NOT_CONFIGURED",
                status_code=503,
            )
        from app.services.openrouter_provider import OpenRouterVisionProvider

        return OpenRouterVisionProvider(
            api_key=settings.openrouter_api_key.strip(),
            model_name=settings.openrouter_model.strip(),
        )

    raise AiServiceError(
        detail=f"Unsupported AI_PROVIDER '{settings.ai_provider}'. Use 'gemini' or 'openrouter'.",
        error_code="UNSUPPORTED_AI_PROVIDER",
        status_code=500,
    )


def _elapsed_ms(start_perf: float) -> int:
    return int((time.perf_counter() - start_perf) * 1000)


def _parse_objects_payload(raw_text: str) -> tuple[str, list[DetectedObject]]:
    """Extracts JSON object list from a VLM response, stripping optional markdown fences."""
    cleaned = raw_text.strip()
    fence_match = re.search(r"```(?:json)?\s*(.*?)```", cleaned, flags=re.DOTALL | re.IGNORECASE)
    if fence_match:
        cleaned = fence_match.group(1).strip()

    try:
        parsed = json.loads(cleaned)
    except json.JSONDecodeError:
        return raw_text.strip(), []

    if not isinstance(parsed, dict):
        return raw_text.strip(), []

    summary = str(parsed.get("summary") or raw_text.strip()).strip()
    raw_objects = parsed.get("objects") or []
    objects: list[DetectedObject] = []
    if isinstance(raw_objects, list):
        for item in raw_objects:
            if not isinstance(item, dict):
                continue
            name = str(item.get("name") or "").strip()
            if not name:
                continue
            objects.append(
                DetectedObject(
                    name=name,
                    approximate_position=str(item.get("approximate_position") or "unspecified").strip(),
                    confidence_note=str(item.get("confidence_note") or "visible").strip(),
                )
            )
    return summary, objects


def _parse_currency_payload(raw_text: str) -> tuple[str, str, str]:
    """Extracts denomination, confidence_note, and summary from currency JSON."""
    cleaned = raw_text.strip()
    fence_match = re.search(r"```(?:json)?\s*(.*?)```", cleaned, flags=re.DOTALL | re.IGNORECASE)
    if fence_match:
        cleaned = fence_match.group(1).strip()

    try:
        parsed = json.loads(cleaned)
    except json.JSONDecodeError:
        return "uncertain", "uncertain", raw_text.strip()

    if not isinstance(parsed, dict):
        return "uncertain", "uncertain", raw_text.strip()

    denomination = str(parsed.get("denomination") or "uncertain").strip()
    confidence_note = str(parsed.get("confidence_note") or "uncertain").strip()
    summary = str(parsed.get("summary") or raw_text.strip()).strip()
    return denomination, confidence_note, summary


class AiService:
    """Orchestrates visual understanding, VQA, cloud OCR fallback, and summarization."""

    def __init__(self, settings: Settings, provider: VisionProvider | None = None):
        self.settings = settings
        self._provider = provider

    def _get_provider(self) -> VisionProvider:
        if self._provider is not None:
            return self._provider
        return build_vision_provider(self.settings)

    async def describe_scene(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> DescribeResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.describe_scene(image, language)
        return DescribeResponse(
            description=result.text,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
            image_meta=image.meta,
        )

    async def identify_objects(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ObjectsResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.identify_objects_json(image, language)
        summary, objects = _parse_objects_payload(result.text)
        return ObjectsResponse(
            summary=summary,
            objects=objects,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
            image_meta=image.meta,
        )

    async def answer_question(
        self,
        image: PreparedImage,
        question: str,
        history: list[ConversationTurn],
        language: SupportedLanguage,
    ) -> AskResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.answer_question(image, question, history, language)
        return AskResponse(
            question=question,
            answer=result.text,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
            image_meta=image.meta,
        )

    async def read_text_cloud(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> OcrResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.read_text(image, language)
        return OcrResponse(
            extracted_text=result.text,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
            image_meta=image.meta,
        )

    async def summarize_text(
        self,
        text: str,
        language: SupportedLanguage,
    ) -> SummarizeResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.summarize_text(text, language)
        return SummarizeResponse(
            summary=result.text,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
        )

    async def identify_currency(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> CurrencyResponse:
        provider = self._get_provider()
        start = time.perf_counter()
        result = await provider.identify_currency_json(image, language)
        denomination, confidence_note, summary = _parse_currency_payload(result.text)
        return CurrencyResponse(
            summary=summary,
            denomination=denomination,
            confidence_note=confidence_note,
            language=language,
            provider=result.provider,
            model=result.model,
            latency_ms=_elapsed_ms(start),
            image_meta=image.meta,
        )
