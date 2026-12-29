import pytest

from app.config import Settings
from app.schemas.common import ImageMeta
from app.schemas.visual import ConversationTurn
from app.services.ai_service import AiService, AiServiceError, _parse_objects_payload, build_vision_provider
from app.services.base_provider import ProviderTextResult, VisionProvider
from app.services.gemini_provider import GeminiVisionProvider
from app.services.image_service import PreparedImage


class FakeVisionProvider(VisionProvider):
    provider_name = "fake-test"
    model_name = "fake-vlm-1"

    def __init__(self, text: str):
        self.text = text
        self.received_history: list[ConversationTurn] = []

    async def describe_scene(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text=self.text, provider=self.provider_name, model=self.model_name)

    async def identify_objects_json(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text=self.text, provider=self.provider_name, model=self.model_name)

    async def answer_question(
        self,
        image: PreparedImage,
        question: str,
        history: list[ConversationTurn],
        language: str,
    ) -> ProviderTextResult:
        self.received_history = history
        return ProviderTextResult(text=f"{self.text} (Q: {question})", provider=self.provider_name, model=self.model_name)

    async def read_text(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text=self.text, provider=self.provider_name, model=self.model_name)

    async def summarize_text(self, text: str, language: str) -> ProviderTextResult:
        return ProviderTextResult(text=self.text, provider=self.provider_name, model=self.model_name)

    async def identify_currency_json(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text=self.text, provider=self.provider_name, model=self.model_name)


def _sample_image() -> PreparedImage:
    return PreparedImage(
        jpeg_bytes=b"\xff\xd8\xff",
        meta=ImageMeta(
            original_width=800,
            original_height=600,
            processed_width=800,
            processed_height=600,
            processed_size_bytes=3,
        ),
    )


def test_build_vision_provider_requires_key() -> None:
    with pytest.raises(AiServiceError) as exc_info:
        build_vision_provider(Settings(ai_provider="gemini", gemini_api_key=""))
    assert exc_info.value.status_code == 503
    assert exc_info.value.error_code == "AI_NOT_CONFIGURED"


def test_parse_objects_payload_strips_markdown_fences() -> None:
    raw = """```json
    {"summary": "A desk with two items.", "objects": [
        {"name": "laptop", "approximate_position": "center", "confidence_note": "clearly visible"},
        {"name": "bottle", "approximate_position": "left", "confidence_note": "clearly visible"}
    ]}
    ```"""
    summary, objects = _parse_objects_payload(raw)
    assert summary == "A desk with two items."
    assert len(objects) == 2
    assert objects[0].name == "laptop"


def test_parse_objects_payload_falls_back_gracefully_for_plain_text() -> None:
    summary, objects = _parse_objects_payload("A chair near a window.")
    assert summary == "A chair near a window."
    assert objects == []


@pytest.mark.asyncio
async def test_ai_service_describe_objects_and_vqa_with_history() -> None:
    settings = Settings(ai_provider="gemini", gemini_api_key="dummy-not-used")
    provider = FakeVisionProvider(
        '{"summary": "Two items visible.", "objects": [{"name": "cup", "approximate_position": "right", "confidence_note": "visible"}]}'
    )
    service = AiService(settings, provider=provider)

    desc = await service.describe_scene(_sample_image(), "en")
    assert desc.provider == "fake-test"
    assert desc.latency_ms >= 0

    objs = await service.identify_objects(_sample_image(), "en")
    assert objs.summary == "Two items visible."
    assert len(objs.objects) == 1
    assert objs.objects[0].name == "cup"

    history = [ConversationTurn(question="Where?", answer="On a table.")]
    ans = await service.answer_question(_sample_image(), "What color?", history, "en")
    assert "What color?" in ans.answer
    assert provider.received_history == history


def test_gemini_exception_mapping_rate_limit_and_auth() -> None:
    err_429 = GeminiVisionProvider._map_exception(RuntimeError("429 RESOURCE_EXHAUSTED quota"))
    assert err_429.status_code == 429
    assert err_429.error_code == "AI_RATE_LIMITED"

    err_401 = GeminiVisionProvider._map_exception(RuntimeError("401 Invalid API key"))
    assert err_401.status_code == 401
    assert err_401.error_code == "AI_AUTH_ERROR"
