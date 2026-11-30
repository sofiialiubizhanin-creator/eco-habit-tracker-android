"""Prints the Gemini models your API key can use with generateContent.

Run from the backend folder (with .venv active):  python list_models.py
Reads GEMINI_API_KEY from .env. The key is sent in a header and never printed.
"""

import sys

import httpx

from app.core.config import get_settings

URL = "https://generativelanguage.googleapis.com/v1beta/models"


def main() -> int:
    settings = get_settings()
    if not settings.gemini_api_key or not settings.gemini_api_key.get_secret_value().strip():
        print("GEMINI_API_KEY is not set in .env")
        return 1

    headers = {"x-goog-api-key": settings.gemini_api_key.get_secret_value().strip()}
    models, page_token = [], None
    try:
        while True:
            params = {"pageSize": 1000, **({"pageToken": page_token} if page_token else {})}
            response = httpx.get(URL, headers=headers, params=params, timeout=20)
            if response.status_code != 200:
                print(f"Error: HTTP {response.status_code}: {response.text[:300]}")
                return 1
            data = response.json()
            models += data.get("models", [])
            page_token = data.get("nextPageToken")
            if not page_token:
                break
    except httpx.HTTPError as exc:
        print(f"Connection error: {type(exc).__name__}")
        return 1

    usable = [
        m for m in models if "generateContent" in m.get("supportedGenerationMethods", [])
    ]
    print(f"Models usable for GEMINI_MODEL ({len(usable)}):\n")
    for m in sorted(usable, key=lambda m: m["name"]):
        name = m["name"].removeprefix("models/")
        marker = "  <-- flash" if "flash" in name else ""
        print(f"  {name:45} {m.get('displayName', '')}{marker}")
    print(f"\nCurrently in .env: GEMINI_MODEL={settings.gemini_model}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
