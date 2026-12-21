from fastapi.testclient import TestClient

from app.main import app


client = TestClient(app)


def test_health_endpoint_returns_ok_without_secrets() -> None:
    response = client.get("/api/health")
    assert response.status_code == 200
    payload = response.json()
    assert payload["status"] == "ok"
    assert payload["service"] == "AccessAI Backend"
    assert "ai_provider" in payload
    assert "ai_configured" in payload
    assert "gemini_api_key" not in payload
    assert "openrouter_api_key" not in payload


def test_root_endpoint_points_to_health_and_docs() -> None:
    response = client.get("/")
    assert response.status_code == 200
    payload = response.json()
    assert payload["health"] == "/api/health"
    assert payload["docs"] == "/docs"
