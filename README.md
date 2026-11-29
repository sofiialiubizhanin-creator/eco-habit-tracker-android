# EcoHabit: Eco Habit Tracker for Android

EcoHabit is a free Android app that helps people build eco-friendly everyday habits and see their
real impact. The user describes an eco action in their own words (e.g. *"cycled 5 km to university
instead of taking the bus"*). The backend uses an AI model to work out the action's category, estimate
how much CO₂ was saved, and suggest a short tip, and the app shows the result.

> Study project. Completely free: Android Studio, open-source libraries and the free tier of the Gemini API.

## Area: Ecology

Climate change and waste are some of the most pressing problems today, yet most people don't
know how much their small daily choices actually matter. A personal habit tracker turns abstract
"be green" advice into measurable, motivating progress. That makes it a good fit for a mobile
app that people use every day.

**Target audience:** students and young adults (16–35) who want to live more sustainably but
need motivation and simple feedback.

## MVP scenario (Phase 2)

```
Phone (EcoHabit app) --HTTP JSON, Wi-Fi--> Backend (FastAPI on PC) --HTTPS--> Gemini API
```

1. The user types a description of an eco action on the main screen and taps **Analyze**.
2. The app checks the input and sends `POST /api/v1/analyze` to the backend.
3. The backend validates the input and asks the AI component (Gemini) to classify the action.
4. The backend checks the AI answer and returns JSON: category, estimated CO₂ saved, a tip and the processing time.
5. The app shows the result card, or an error with a **Retry** button.

## Tech stack

| Part | Technology |
|---|---|
| Mobile app | Kotlin, Jetpack Compose + Material 3, MVVM (ViewModel + Repository), Retrofit + OkHttp + kotlinx.serialization |
| Backend API | Python 3.12+, FastAPI, Pydantic, Uvicorn, httpx |
| AI component | Google Gemini API, `gemini-3.5-flash-lite` (free tier), called from the backend only |
| Configuration | Environment variables (`backend/.env`), `android/local.properties`; neither is committed |
| Tests | pytest (61 backend tests), JUnit + MockWebServer (22 Android unit tests) |

## Repository structure

```
android/   Android Studio project (open this folder in Android Studio)
  app/src/main/java/com/ecohabit/app/
    domain/          app models and errors
    data/            Retrofit API, DTOs, repository
    ui/analyze/      main screen, ViewModel, UI state
backend/   FastAPI service (see backend/README.md)
  app/               endpoints, models, errors, AI clients
  tests/             pytest tests
  evaluate_ai.py     AI evaluation script
  list_models.py     lists the Gemini models available to your key
docs/      requirements, architecture, API spec, integration, tests, AI evaluation, security
PROMPTS.md every prompt sent to the AI agent during development
```

## Quick start (Windows + Android phone)

Full step-by-step guide with troubleshooting:
[docs/integration.md](docs/integration.md).

**1. Backend.** Needs Python 3.12+ and a free Gemini key from https://aistudio.google.com/apikey.

```bat
cd backend
py -m venv .venv
.venv\Scripts\activate
pip install -r requirements-dev.txt
copy .env.example .env
```

In `.env`, set `AI_MODE=gemini` and `GEMINI_API_KEY=<your key>`, then start the server:

```bat
python -m app
```

Check http://localhost:8000/health and the Swagger UI at http://localhost:8000/docs.

**2. Network.** The PC and the phone must be on the same Wi-Fi. Find the PC's IPv4 address with
`ipconfig` and allow port 8000 in Windows Firewall ([integration.md, section 3](docs/integration.md#3-allow-the-connection-in-windows)).
Check `http://<PC_IP>:8000/health` in the phone's browser.

**3. App.** Open the `android` folder in Android Studio and add this line to `android/local.properties`:

```
backend.url=http://<PC_IP>:8000/
```

Connect the phone (USB debugging on) and press **Run ▶**.

**Tests.** Backend: `python -m pytest` in `backend`. App: in Android Studio, right-click
`app/src/test/java` → **Run 'All Tests'**.

## Documentation

| Document | Contents |
|---|---|
| [Functional requirements](docs/requirements.md) | Requirements, non-functional and security requirements |
| [Conceptual architecture](docs/architecture.md) | Component diagram, data flow, layers |
| [API specification](docs/api-spec.md) | Scenario, endpoints, models, errors, examples, configuration |
| [Full integration](docs/integration.md) | Running phone + backend, address used, troubleshooting |
| [Test report](docs/test-report.md) | The 6 mandatory checks and the automated tests that cover them |
| [AI evaluation](docs/ai-evaluation.md) | 9 test inputs: expected vs. actual result, time, conclusions |
| [Security check](docs/security.md) | Secrets, personal data, errors, permissions, known limitations |
| [Requirements checklist](docs/requirements-checklist.md) | Where each requirement of the assignment is met |
| [AI prompts report](PROMPTS.md) | Every prompt sent to the AI agent, with decisions and results |

## Status

- [x] Phase 1: idea, requirements, architecture, repository
- [x] Phase 2: MVP (mobile app → backend → AI → mobile app), tested on a physical device
