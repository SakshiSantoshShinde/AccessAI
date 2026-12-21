from io import BytesIO

from fastapi.testclient import TestClient
from PIL import Image

from app.main import app


client = TestClient(app)


def _make_jpeg_bytes(width: int = 1600, height: int = 1200) -> bytes:
    image = Image.new("RGB", (width, height), color=(20, 90, 180))
    buf = BytesIO()
    image.save(buf, format="JPEG")
    return buf.getvalue()


def test_describe_rejects_empty_file() -> None:
    response = client.post(
        "/api/visual/describe",
        files={"image": ("empty.jpg", b"", "image/jpeg")},
    )
    assert response.status_code == 400
    assert response.json()["error_code"] == "EMPTY_IMAGE"


def test_describe_rejects_corrupt_file() -> None:
    response = client.post(
        "/api/visual/describe",
        files={"image": ("fake.jpg", b"not-a-real-image", "image/jpeg")},
    )
    assert response.status_code == 400
    assert response.json()["error_code"] == "CORRUPT_IMAGE"


def test_describe_valid_image_returns_honest_503_when_ai_not_configured() -> None:
    response = client.post(
        "/api/visual/describe",
        files={"image": ("sample.jpg", _make_jpeg_bytes(), "image/jpeg")},
        data={"language": "en"},
    )
    assert response.status_code == 503
    assert response.json()["error_code"] in ("AI_NOT_CONFIGURED", "AI_PROVIDER_PENDING_PHASE4")


def test_objects_valid_image_returns_honest_503() -> None:
    response = client.post(
        "/api/visual/objects",
        files={"image": ("sample.jpg", _make_jpeg_bytes(640, 480), "image/jpeg")},
        data={"language": "hi"},
    )
    assert response.status_code == 503


def test_ask_rejects_invalid_history_json() -> None:
    response = client.post(
        "/api/visual/ask",
        files={"image": ("sample.jpg", _make_jpeg_bytes(320, 240), "image/jpeg")},
        data={"question": "What color is the bottle?", "history": "{bad-json"},
    )
    assert response.status_code == 400
    assert response.json()["error_code"] == "HTTP_400"


def test_ask_valid_request_returns_honest_503() -> None:
    response = client.post(
        "/api/visual/ask",
        files={"image": ("sample.jpg", _make_jpeg_bytes(320, 240), "image/jpeg")},
        data={
            "question": "What is on the table?",
            "history": '[{"question":"Where am I?","answer":"In a study room."}]',
            "language": "mr",
        },
    )
    assert response.status_code == 503


def test_ocr_read_and_summarize_validate_inputs() -> None:
    empty_resp = client.post(
        "/api/ocr/read",
        files={"image": ("empty.png", b"", "image/png")},
    )
    assert empty_resp.status_code == 400

    valid_summary = client.post(
        "/api/ocr/summarize",
        json={"text": "AccessAI helps users read printed documents.", "language": "en"},
    )
    assert valid_summary.status_code == 503

    missing_text = client.post("/api/ocr/summarize", json={"text": "", "language": "en"})
    assert missing_text.status_code == 422
