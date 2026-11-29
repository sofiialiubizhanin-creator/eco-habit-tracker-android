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
      gemini.py      real AI: Google Gemini REST API (AI_MODE=gemini)
  tests/             automated tests (pytest)
  .env.example       settings template (copy it to .env)
  list_models.py     prints the Gemini models your key can use
  evaluate_ai.py     AI evaluation: runs test inputs, writes docs/ai-evaluation.md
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
| `{"text": "Walked to university instead of taking a taxi", "distance_km": 2}` | `200`, `category: "transport"`, `co2_saved_kg: 0.3` (fake mode: 0.15 kg × km) |
| `{"text": "Walked to university instead of taking a taxi", "distance_km": 0}` | `422`, issue `too_small` |
| `{"text": "Walked to university instead of taking a taxi", "distance_km": "5"}` | `422`, issue `invalid_type` |
| `{"text": "Took a short shower", "distance_km": 10}` | `200`, `category: "water"`, CO₂ unchanged (distance ignored) |
| `{"text": "broken` *(invalid JSON)* | `400`, `INVALID_JSON` |

With `AI_MODE=gemini` and no key, the endpoint returns `503 AI_NOT_CONFIGURED`.

## Use the real AI (Gemini, free tier)

1. Go to https://aistudio.google.com/apikey, sign in with a Google account and click
   **Create API key**. The free tier needs no payment card.
2. Open `.env` (`notepad .env`) and set:
   ```
   AI_MODE=gemini
   GEMINI_API_KEY=<your key>
   ```
   Do not put the key anywhere else: not in code, not in the README, not in a commit.
3. Restart the server (Ctrl+C, `python -m app`).
4. http://localhost:8000/health must show `"ai_configured": true`.
5. Try `POST /api/v1/analyze` in Swagger. The answer comes from Gemini, so the tip has no `[test mode]` prefix.

If you get an error, look at the **server window**: the log line `AI error ...` shows the
real reason (the user only gets a safe message). Typical cases:

| Response | Log shows | Fix |
|---|---|---|
| `502 AI_ERROR` | `HTTP 400 ... API key not valid` | Copy the key again into `.env`. |
| `502 AI_ERROR` | `HTTP 404 ... model ... not found` | Run `python list_models.py` and set `GEMINI_MODEL` to one of the listed models. |
| `503 AI_RATE_LIMITED` | `429` | Free quota used up: wait a minute (or until tomorrow). |
| `503 AI_BUSY` | `503 ... high demand` | Google's model is overloaded (the backend already retried once). Try later or pick a lighter model (e.g. a "Flash-Lite" one) in `GEMINI_MODEL`. |
| `504 AI_TIMEOUT` | `timeout` | Slow network: try again or raise `AI_TIMEOUT_SECONDS`. |

## Test scenarios (mandatory checks)

`TEST_SCENARIO` in `.env` deliberately breaks the API to check how the app handles failures
(see [../docs/test-report.md](../docs/test-report.md)). The server prints a warning at startup when it is active.

| `TEST_SCENARIO` | Effect |
|---|---|
| `none` (default) | Normal behaviour. |
| `ai_error` | Every AI call fails → `502 AI_ERROR` with a safe message. |
| `invalid_json` | `POST /api/v1/analyze` returns status 200 with a broken JSON body. |

**Set it back to `none` after testing.**

## AI evaluation

With the server running (`AI_MODE=gemini`, `TEST_SCENARIO=none`), open a **second** `cmd` window:

```bat
cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
.venv\Scripts\activate
python evaluate_ai.py
```

It sends 13 test inputs, including 4 with a distance (5 s apart, about 1–2 minutes in total), compares each answer with the
expected result and writes `docs/ai-evaluation.md`.

## Settings

All settings are environment variables, usually set in `.env`. See `.env.example` and
section 5 of the API specification. **Never commit `.env`**: it will hold your API key.
