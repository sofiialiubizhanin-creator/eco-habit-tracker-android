"""HTTP-level test aid for the mandatory checks (TEST_SCENARIO=invalid_json). Kept out of the router logic."""

from fastapi.responses import Response

from app.core.config import Settings


def broken_json_response(settings: Settings) -> Response | None:
    """TEST_SCENARIO=invalid_json: a deliberately broken body with status 200 (the app must not crash)."""
    if settings.test_scenario != "invalid_json":
        return None
    return Response(content='{"category": "transport", "is_eco', media_type="application/json")
