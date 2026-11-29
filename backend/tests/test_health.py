def test_health_ok_in_fake_mode(make_client):
    response = make_client(ai_mode="fake").get("/health")
    assert response.status_code == 200
    assert response.json() == {"status": "ok", "version": "0.1.0", "ai_configured": True}


def test_health_reports_missing_gemini_key(make_client):
    response = make_client(ai_mode="gemini", gemini_api_key=None).get("/health")
    assert response.status_code == 200
    assert response.json()["ai_configured"] is False


def test_health_with_gemini_key(make_client):
    response = make_client(ai_mode="gemini", gemini_api_key="test-key").get("/health")
    assert response.json()["ai_configured"] is True
