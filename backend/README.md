# EcoHabit Backend (FastAPI)

The Python backend for the EcoHabit app. The API is described in [../docs/api-spec.md](../docs/api-spec.md).

## Structure

```
backend/
  app/
    __init__.py      version
    __main__.py      start the server: python -m app
    config.py        settings from environment variables / .env
    main.py          FastAPI app and endpoints
    models.py        Pydantic request/response/error models
    errors.py        common JSON error format, error handlers
    service.py       main logic: call AI, check its answer
    ai/
      base.py        AI interface and AI errors
      fake.py        fake AI for testing (AI_MODE=fake)
  tests/             automated tests (pytest)
  .env.example       settings template (copy it to .env)
  requirements.txt   packages needed to run
  requirements-dev.txt  + packages for tests
```

## Run on Windows (first time)

1. Install **Python 3.12 or newer** from https://www.python.org/downloads/.
   In the installer, tick **"Add python.exe to PATH"**.
2. Open **Command Prompt** (`cmd`) and go to the backend folder:
   ```bat
   cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
   ```
3. Create and activate a virtual environment (a private package folder for this project):
   ```bat
   py -m venv .venv
   .venv\Scripts\activate
   ```
   Your prompt now starts with `(.venv)`.
4. Install the packages:
   ```bat
   pip install -r requirements-dev.txt
   ```
5. Create your settings file from the template:
   ```bat
   copy .env.example .env
   ```
6. Start the server:
   ```bat
   python -m app
   ```
   If **Windows Firewall** asks, allow access on **Private networks** (needed later for the phone).
7. Open in a browser:
   - http://localhost:8000/health → `{"status":"ok","version":"0.1.0","ai_configured":true}`
   - http://localhost:8000/docs → Swagger UI

Stop the server with **Ctrl+C**.

## Run again (next times)

```bat
cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
.venv\Scripts\activate
python -m app
```

## Run tests

```bat
python -m pytest
```

## Try the main endpoint in Swagger UI

1. Start the server with `AI_MODE=fake` in `.env` and open http://localhost:8000/docs.
2. Open **POST /api/v1/analyze** → **Try it out** → edit the body → **Execute**.

| Body | Expected |
|---|---|
| `{"text": "Cycled 5 km to university instead of taking the bus"}` | `200`, `category: "transport"` |
| `{"text": "Sorted plastic bottles for recycling"}` | `200`, `category: "waste"` |
| `{"text": "Watched a movie"}` | `200`, `is_eco_action: false`, `co2_saved_kg: 0` |
| `{"text": "   "}` | `422`, `VALIDATION_ERROR`, issue `too_short` |
| `{}` | `422`, `VALIDATION_ERROR`, issue `missing` |
| `{"text": "Cycled", "name": "Anna"}` | `422`, issue `unknown_field` |
| `{"text": "broken` *(invalid JSON)* | `400`, `INVALID_JSON` |

With `AI_MODE=gemini` and no key, the endpoint returns `503 AI_NOT_CONFIGURED` (Gemini is added in step 4).

## Settings

All settings are environment variables, usually set in `.env`. See `.env.example` and
section 5 of the API specification. **Never commit `.env`**: it will hold your API key.
