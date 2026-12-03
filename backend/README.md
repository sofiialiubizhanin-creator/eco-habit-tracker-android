# EcoHabit Backend (FastAPI)

The Python backend for the EcoHabit app. The API is described in [../docs/api-spec.md](../docs/api-spec.md).

## Structure

Layered since Phase 5 (option B): **router → service → provider interface → provider implementation**.
Design and reasons: [../docs/plans/phase5-backend-refactoring-plan.md](../docs/plans/phase5-backend-refactoring-plan.md),
overview: [../docs/architecture.md](../docs/architecture.md#backend-layers).

```
backend/
  app/
    __init__.py               version
    __main__.py               start the server: python -m app
    main.py                   create_app(): logging, routers, error handlers (nothing else)
    core/
      config.py               ALL settings from environment variables / .env (key, model, timeout, fallback, ...)
      logging.py              logging setup
    api/                      HTTP layer (FastAPI)
      routes/health.py        GET /health
      routes/analyze.py       POST /api/v1/analyze: schema in → service → schema out
      dependencies.py         composition root: settings → provider → service (Depends)
      error_handlers.py       domain errors + validation errors → HTTP + common error JSON (one table)
      test_scenarios.py       TEST_SCENARIO=invalid_json test aid
    schemas/analyze.py        Pydantic request/response/error schemas, to_response()
    domain/                   no FastAPI, no Pydantic, no HTTP, no AI SDK
      models.py               limits, Category, ProviderResult, Analysis
      errors.py               DomainError → AIProviderError → 6 AI errors
      interfaces.py           AnalysisProvider (Protocol)
    services/
      analysis_service.py     use case: call provider, distance override, check answer → Analysis
    infrastructure/providers/ implementations of AnalysisProvider
      gemini.py               GeminiProvider: the real provider (Google Gemini REST API, the only Gemini code)
      mock.py                 MockProvider: keyword rules, no network (AI_MODE=fake)
      unavailable.py          NotConfiguredProvider (no key), FailingProvider (TEST_SCENARIO=ai_error)
      fallback.py             FallbackProvider: primary, or a rule-based estimate if the AI fails
  tests/                      automated tests (pytest), no network
    test_contract.py          HTTP contract of the scenario (fixed before the refactoring)
    contract_client.py        the only wiring used by the contract tests
    test_service.py           use case with MockProvider / stubs, no HTTP
    test_providers_contract.py  Mock and Gemini are interchangeable for the service
    test_fallback.py          fallback provider
    test_analyze.py, test_gemini.py, test_health.py   endpoint and provider details
  .env.example                settings template (copy it to .env)
  list_models.py              prints the Gemini models your key can use
  evaluate_ai.py              AI evaluation: runs test inputs, writes docs/ai-evaluation.md (--output for another file)
  evaluate_coach.py           Weekly Eco Coach evaluation: 8 scenarios, writes docs/coach-evaluation.md
  requirements.txt            packages needed to run
  requirements-dev.txt        + packages for tests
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

## Weekly Eco Coach evaluation (Phase 6)

With `AI_MODE=gemini`, `TEST_SCENARIO=none` and `AI_FALLBACK_ENABLED=false` in `.env` (no server needed):

```bat
.venv\Scripts\python evaluate_coach.py
```

It runs 8 fixed week scenarios (6 English, 2 Ukrainian) through the real `CoachService` with Gemini, 5 s apart, checks
the acceptance criteria (valid responses, targeting rate of the raw AI answer, coverage, language, time) and writes
`docs/coach-evaluation.md`.

## Lab 7 AI check

Same `.env` as above (no server needed):

```bat
.venv\Scripts\python evaluate_lab7.py
```

10 Weekly Eco Coach examples (6 typical, 2 boundary, 2 invalid that must be refused with `422`) and 6 examples of the
analysis (the previous function), each with input, acceptance criterion, actual result, time and verdict →
`docs/lab7-ai-check.md`.

## Fallback provider (Phase 5 extension)

With `AI_FALLBACK_ENABLED=true` in `.env`, an AI failure (no key, error, timeout, busy, rate limit, unusable answer)
doesn't return an error: the backend answers with a rough rule-based estimate, marked `"source": "fallback"`, and the
tip says "Rough estimate (AI unavailable)…". The real reason is logged as a warning. Off by default.

Try it: `AI_MODE=gemini`, `AI_FALLBACK_ENABLED=true`, `TEST_SCENARIO=ai_error` → Analyze → `200` with `"source": "fallback"`.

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
