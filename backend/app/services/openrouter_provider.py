import base64
from typing import Any

import httpx

from app.schemas.visual import ConversationTurn, SupportedLanguage
from app.services import prompts
from app.services.ai_service import AiServiceError
from app.services.base_provider import ProviderTextResult, VisionProvider
from app.services.image_service import PreparedImage


class OpenRouterVisionProvider(VisionProvider):
    """Optional OpenAI-compatible fallback provider using OpenRouter (`openrouter/free` or `:free` VLMs)."""

    provider_name = "openrouter"
    endpoint = "https://openrouter.ai/api/v1/chat/completions"

    def __init__(self, api_key: str, model_name: str):
        self.api_key = api_key
        self.model_name = model_name

    async def _run(self, prompt: str, jpeg_bytes: bytes | None) -> ProviderTextResult:
        content: list[dict[str, Any]] = [{"type": "text", "text": prompt}]
        if jpeg_bytes is not None:
            encoded = base64.b64encode(jpeg_bytes).decode("ascii")
            content.append(
                {
                    "type": "image_url",
                    "image_url": {"url": f"data:image/jpeg;base64,{encoded}"},
                }
            )

        payload = {
            "model": self.model_name,
            "messages": [{"role": "user", "content": content}],
            "temperature": 0.2,
            "max_tokens": 600,
        }
        headers = {
            "Authorization": f"Bearer {self.api_key}",
            "Content-Type": "application/json",
            "X-Title": "AccessAI",
        }

        try:
            async with httpx.AsyncClient(timeout=45.0) as client:
                response = await client.post(self.endpoint, headers=headers, json=payload)
        except httpx.TimeoutException as exc:
            raise AiServiceError(
                detail="OpenRouter API timed out. Please try again.",
                error_code="AI_TIMEOUT",
                status_code=504,
            ) from exc
        except httpx.RequestError as exc:
            raise AiServiceError(
                detail="Could not reach OpenRouter API. Check backend internet access.",
                error_code="AI_PROVIDER_ERROR",
                status_code=502,
            ) from exc

        if response.status_code == 429:
            raise AiServiceError(
                detail="OpenRouter free-tier rate limit reached. Please wait and try again.",
                error_code="AI_RATE_LIMITED",
                status_code=429,
            )
        if response.status_code in (401, 403):
            raise AiServiceError(
                detail="OpenRouter API key was rejected. Check OPENROUTER_API_KEY in backend/.env.",
                error_code="AI_AUTH_ERROR",
                status_code=401,
            )
        if response.status_code >= 400:
            raise AiServiceError(
                detail=f"OpenRouter API error ({response.status_code}).",
                error_code="AI_PROVIDER_ERROR",
                status_code=502,
            )

        data = response.json()
        choices = data.get("choices") or []
        message_content = ""
        if choices and isinstance(choices[0], dict):
            message_content = str((choices[0].get("message") or {}).get("content") or "").strip()

        if not message_content:
            raise AiServiceError(
                detail="OpenRouter returned an empty response. Please try another image.",
                error_code="AI_EMPTY_RESPONSE",
                status_code=502,
            )

        actual_model = str(data.get("model") or self.model_name)
        return ProviderTextResult(
            text=message_content,
            provider=self.provider_name,
            model=actual_model,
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
