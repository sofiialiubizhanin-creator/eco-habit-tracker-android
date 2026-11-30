import pytest
from fastapi.testclient import TestClient

from app.core.config import Settings, get_settings
from app.api.dependencies import get_provider
from app.main import app


@pytest.fixture
def make_client():
    """Creates a test client with given settings and, optionally, a replacement AI client."""

    def _make(ai_client=None, **settings) -> TestClient:
        app.dependency_overrides[get_settings] = lambda: Settings(_env_file=None, **settings)
        if ai_client is not None:
            app.dependency_overrides[get_provider] = lambda: ai_client
        # raise_server_exceptions=False: see the real 500 response instead of a raised exception
        return TestClient(app, raise_server_exceptions=False)

    yield _make
    app.dependency_overrides.clear()


@pytest.fixture
def make_client_fixture(make_client):
    """Same as make_client, for test files that use that name for something else."""
    return make_client
