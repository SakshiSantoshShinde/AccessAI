from io import BytesIO

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app.config import Settings
from app.main import app
from app.schemas.common import ImageMeta
from app.services.agent_service import AgentService
from app.services.ai_service import AiService, _parse_currency_payload
from app.services.base_provider import ProviderTextResult, VisionProvider
from app.services.image_service import PreparedImage, analyze_image_quality


client = TestClient(app)


class MockAgentProvider(VisionProvider):
    provider_name = "mock-agent"
    model_name = "mock-vlm"

    async def describe_scene(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text="A wooden table with a notebook.", provider=self.provider_name, model=self.model_name)

    async def identify_objects_json(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text='{"summary": "Notebook on desk.", "objects": []}', provider=self.provider_name, model=self.model_name)

    async def answer_question(self, image: PreparedImage, question: str, history: list, language: str) -> ProviderTextResult:
        return ProviderTextResult(text="Blue", provider=self.provider_name, model=self.model_name)

    async def read_text(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(text="Take 1 tablet daily", provider=self.provider_name, model=self.model_name)

    async def summarize_text(self, text: str, language: str) -> ProviderTextResult:
        return ProviderTextResult(text="Summary", provider=self.provider_name, model=self.model_name)

    async def identify_currency_json(self, image: PreparedImage, language: str) -> ProviderTextResult:
        return ProviderTextResult(
            text='{"denomination": "₹500", "confidence_note": "clearly visible", "summary": "This appears to be a ₹500 Indian Rupee note."}',
            provider=self.provider_name,
            model=self.model_name,
        )


def _jpeg_bytes(rgb: tuple[int, int, int] = (120, 120, 120)) -> bytes:
    img = Image.new("RGB", (400, 300), color=rgb)
    buf = BytesIO()
    img.save(buf, format="JPEG")
    return buf.getvalue()


def test_analyze_image_quality_detects_very_dark_image() -> None:
    dark = analyze_image_quality(_jpeg_bytes((5, 5, 5)))
    assert "too_dark" in str(dark["quality_status"])
    assert "flashlight" in str(dark["advice"]).lower()


def test_parse_currency_payload_handles_json_and_uncertain() -> None:
    denom, conf, summary = _parse_currency_payload(
        '```json\n{"denomination": "₹100", "confidence_note": "clearly visible", "summary": "A ₹100 note."}\n```'
    )
    assert denom == "₹100"
    assert conf == "clearly visible"
    assert "₹100" in summary

    denom2, conf2, _ = _parse_currency_payload("Not sure what this is")
    assert denom2 == "uncertain"
    assert conf2 == "uncertain"


@pytest.mark.asyncio
async def test_ai_service_identify_currency_returns_structured_response() -> None:
    prepared = PreparedImage(
        jpeg_bytes=_jpeg_bytes((150, 150, 150)),
        meta=ImageMeta(original_width=400, original_height=300, processed_width=400, processed_height=300, processed_size_bytes=100),
    )
    service = AiService(Settings(ai_provider="gemini", gemini_api_key="dummy"), provider=MockAgentProvider())
    res = await service.identify_currency(prepared, "en")
    assert res.denomination == "₹500"
    assert res.confidence_note == "clearly visible"


@pytest.mark.asyncio
async def test_agent_service_runs_quality_and_routes_currency_or_text() -> None:
    prepared = PreparedImage(
        jpeg_bytes=_jpeg_bytes((120, 120, 120)),
        meta=ImageMeta(original_width=400, original_height=300, processed_width=400, processed_height=300, processed_size_bytes=100),
    )
    agent = AgentService(Settings(ai_provider="openrouter", openrouter_api_key="dummy"), provider=MockAgentProvider())

    currency_res = await agent.assist(prepared, "Identify this Indian currency note", "en")
    assert len(currency_res.agent_steps) == 2
    assert currency_res.agent_steps[0].tool_name == "check_image_quality"
    assert currency_res.agent_steps[1].tool_name == "identify_indian_currency"

    text_res = await agent.assist(prepared, "Read the text on this medicine label", "en")
    assert text_res.agent_steps[1].tool_name == "read_visible_text"
    assert "Take 1 tablet daily" in text_res.final_answer


def test_currency_and_agent_endpoints_require_api_key_honestly() -> None:
    img_bytes = _jpeg_bytes()
    r1 = client.post("/api/visual/currency", files={"image": ("note.jpg", img_bytes, "image/jpeg")})
    assert r1.status_code == 503
    assert r1.json()["error_code"] == "AI_NOT_CONFIGURED"

    r2 = client.post("/api/agent/assist", files={"image": ("scene.jpg", img_bytes, "image/jpeg")})
    assert r2.status_code == 503
    assert r2.json()["error_code"] == "AI_NOT_CONFIGURED"
