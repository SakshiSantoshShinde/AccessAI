import asyncio
from typing import Any

from app.schemas.visual import ConversationTurn, SupportedLanguage
from app.services import prompts
from app.services.ai_service import AiServiceError
from app.services.base_provider import ProviderTextResult, VisionProvider
from app.services.image_service import PreparedImage


_CLIENT_CACHE: dict[str, Any] = {}


class GeminiVisionProvider(VisionProvider):
    """Google Gemini API provider using the official `google-genai` SDK."""

    provider_name = "gemini"

    def __init__(self, api_key: str, model_name: str):
        self.api_key = api_key
        self.model_name = model_name

    def _build_client_and_types(self) -> tuple[Any, Any]:
        try:
            from google import genai
            from google.genai import types
        except ImportError as exc:
            raise AiServiceError(
                detail="The 'google-genai' package is not installed on the backend.",
                error_code="SDK_NOT_INSTALLED",
                status_code=500,
            ) from exc
        client = _CLIENT_CACHE.get(self.api_key)
        if client is None:
            client = genai.Client(api_key=self.api_key)
            _CLIENT_CACHE[self.api_key] = client
        return client, types

    def _generate_sync(self, prompt: str, jpeg_bytes: bytes | None) -> str:
        client, types = self._build_client_and_types()
        contents: list[Any] = [prompt]
        if jpeg_bytes is not None:
            contents.append(types.Part.from_bytes(data=jpeg_bytes, mime_type="image/jpeg"))

        try:
            response = client.models.generate_content(
                model=self.model_name,
                contents=contents,
                config=types.GenerateContentConfig(
                    temperature=0.2,
                    max_output_tokens=350,
                ),
            )
        except Exception as exc:
            raise self._map_exception(exc) from exc

        text = (getattr(response, "text", None) or "").strip()
        if not text:
            raise AiServiceError(
                detail="The AI model returned an empty or safety-filtered response. Please try another photo.",
                error_code="AI_EMPTY_RESPONSE",
                status_code=502,
            )
        return text

    @staticmethod
    def _map_exception(exc: Exception) -> AiServiceError:
        message = str(exc)
        lower = message.lower()
        if "429" in message or "quota" in lower or "rate" in lower or "resource_exhausted" in lower:
            return AiServiceError(
                detail="Gemini API rate limit or free quota exceeded. Please wait a moment and try again.",
                error_code="AI_RATE_LIMITED",
                status_code=429,
            )
        if "401" in message or "403" in message or "api key" in lower or "permission" in lower:
            return AiServiceError(
                detail="Gemini API key was rejected. Check GEMINI_API_KEY in backend/.env.",
                error_code="AI_AUTH_ERROR",
                status_code=401,
            )
        if "timeout" in lower or "timed out" in lower:
            return AiServiceError(
                detail="Gemini API request timed out. Please try again.",
                error_code="AI_TIMEOUT",
                status_code=504,
            )
        return AiServiceError(
            detail=f"Gemini API error: {message}",
            error_code="AI_PROVIDER_ERROR",
            status_code=502,
        )

    async def _run(self, prompt: str, jpeg_bytes: bytes | None) -> ProviderTextResult:
        text = await asyncio.to_thread(self._generate_sync, prompt, jpeg_bytes)
        return ProviderTextResult(
            text=text,
            provider=self.provider_name,
            model=self.model_name,
        )

    async def describe_scene(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(prompts.build_describe_prompt(language), image.jpeg_bytes)

    async def identify_objects_json(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(prompts.build_objects_prompt(language), image.jpeg_bytes)

    async def answer_question(
        self,
        image: PreparedImage,
        question: str,
        history: list[ConversationTurn],
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(
            prompts.build_vqa_prompt(question, history, language),
            image.jpeg_bytes,
        )

    async def read_text(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(prompts.build_cloud_ocr_prompt(language), image.jpeg_bytes)

    async def summarize_text(
        self,
        text: str,
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(prompts.build_summarize_prompt(text, language), None)

    async def identify_currency_json(
        self,
        image: PreparedImage,
        language: SupportedLanguage,
    ) -> ProviderTextResult:
        return await self._run(prompts.build_currency_prompt(language), image.jpeg_bytes)
