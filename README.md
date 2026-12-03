# EcoHabit: Eco Habit Tracker for Android

EcoHabit is a free Android app that helps people build eco-friendly everyday habits and see their
real impact. The user describes an eco action in their own words (e.g. *"cycled to university
instead of taking the bus"*) and can add the distance. The backend uses an AI model to work out the
action's category, estimate how much CO₂ was saved, and suggest a short tip. The app shows the result
and keeps a history of successful results on the phone.

> Study project. Completely free: Android Studio, open-source libraries and the free tier of the Gemini API.

## Area: Ecology

Climate change and waste are some of the most pressing problems today, yet most people don't
know how much their small daily choices actually matter. A personal habit tracker turns abstract
"be green" advice into measurable, motivating progress. That makes it a good fit for a mobile
app that people use every day.

**Target audience:** students and young adults (16–35) who want to live more sustainably but
need motivation and simple feedback.

## Features

```
Phone (EcoHabit app) --HTTP JSON, Wi-Fi--> Backend (FastAPI on PC) --HTTPS--> Gemini API
        │
        └── Room database on the phone (history)
```

1. **Analyze** tab: the user types a description, optionally a **distance in km**, and taps **Analyze**.
2. The app validates the input and sends `POST /api/v1/analyze` to the backend.
3. The backend validates the request and asks Gemini to classify the action; the distance field overrides any
   distance in the text.
4. The backend checks the AI answer and returns JSON: category, eco yes/no, estimated CO₂ saved, a tip and the processing time.
5. The app shows the result card (or an error with **Retry**). Every **successful** result is saved on the phone.
6. **History** tab: saved results, newest first; tap one for details; delete one record or clear everything (with confirmation).
   The history survives an app restart.
7. **No connection?** On "Can't reach the server" the request can be kept with **Save for later** (status ⏳ Waiting) and
   sent later from History with **Send now**; on success it gets its result.
8. **Progress** tab 🏆: a weekly checklist (5 goals, ticks itself from this week's results, resets every Monday) and
   8 badges with emoji stickers (e.g. 🚲 *Cyclist*: 100 km by bicycle), calculated from the history. A result that earns
   a badge shows "🎉 New badge" on the result card. The AI also returns the transport mode (bicycle, walking, …).
9. **Weekly Eco Coach** 💡 (Phase 6, second AI function): on the Progress tab, **Get my eco plan** sends only this week's
   5 checklist numbers to `POST /api/v1/coach`; Gemini returns up to 3 concrete steps for the unmet goals, each with an
   estimated CO₂ saving (English or Ukrainian, from the phone's language).

## Tech stack

| Part | Technology |
|---|---|
| Mobile app | Kotlin, Jetpack Compose + Material 3, MVVM (ViewModel + Repository), Retrofit + OkHttp + kotlinx.serialization, **Room** (+ KSP) |
| Backend API | Python 3.12+, FastAPI, Pydantic, Uvicorn, httpx; layered: router → service → provider interface (Phase 5) |
| AI component | Google Gemini API, `gemini-3.5-flash-lite` (free tier), called from the backend only |
| Configuration | Environment variables (`backend/.env`), `android/local.properties`; neither is committed |
| Tests | pytest (**189** backend tests, incl. 40 HTTP contract tests), JUnit + MockWebServer (**93** Android unit tests + the template's `ExampleUnitTest`), 5 instrumented Room tests |

## Repository structure

```
android/                 Android Studio project (open this folder in Android Studio)
  app/src/main/java/com/ecohabit/app/
    MainActivity.kt        bottom tabs Analyze / History / Progress
    EcoHabitApp.kt         creates the database, history repository and shared API client
    domain/                app models, errors, input rules, HistoryRepository interface
      progress/            weekly checklist and badges (pure Kotlin)
    data/                  network repository, Room history repository
      remote/              Retrofit API, JSON DTOs
      local/               Room entity, DAO, database
    ui/analyze/            Analyze screen, ViewModel, UI state
    ui/history/            History list, details, sending waiting requests, ViewModel
    ui/progress/           Progress tab: checklist and badges, ViewModel
    ui/common/             shared category and error texts
  app/src/test/            unit tests (run on the PC)
  app/src/androidTest/     Room DAO test (runs on a phone)
backend/                 FastAPI service (see backend/README.md)
  app/                     api/ (routes, DI, error handlers), schemas/, domain/, services/,
                           infrastructure/providers/ (Gemini, Mock, Fallback), core/ (config, logging)
  tests/                   pytest tests
  evaluate_ai.py           AI evaluation script
  list_models.py           lists the Gemini models available to your key
docs/                    knowledge base (see the table below)
  plans/                   plans with/without context, comparison, Phase 4 plan
ai-instructions.md       rules for AI coding agents (CLAUDE.md points to it)
PROMPTS.md               every prompt sent to the AI agent during development
```

## Run (Windows + Android phone)

Full step-by-step guide with troubleshooting: [docs/integration.md](docs/integration.md).

**1. Backend.** Needs Python 3.12+ and a free Gemini key from https://aistudio.google.com/apikey.

```bat
cd backend
py -m venv .venv
.venv\Scripts\activate
pip install -r requirements-dev.txt
copy .env.example .env
```

In `.env`, set `AI_MODE=gemini` and `GEMINI_API_KEY=<your key>` (or keep `AI_MODE=fake` to test without a key),
then start the server:

```bat
python -m app
```

Check http://localhost:8000/health and the Swagger UI at http://localhost:8000/docs.

**2. Network.** The PC and the phone must be on the same Wi-Fi. Find the PC's IPv4 address with
`ipconfig` and allow port 8000 in Windows Firewall ([integration.md, section 3](docs/integration.md#3-allow-the-connection-in-windows)).
Check `http://<PC_IP>:8000/health` in the phone's browser. If the PC's IP changes, update `backend.url` and run the app again.

**3. App.** Open the `android` folder in Android Studio and add this line to `android/local.properties`:

```
backend.url=http://<PC_IP>:8000/
```

Connect the phone (USB debugging on) and press **Run ▶**.

**4. Install the APK without Android Studio (lab 7).** Current version: **1.1** (versionCode 2).

1. Set `backend.url` in `android/local.properties` first: the address is built into the APK.
2. Android Studio: **Build → Generate App Bundles or APKs → Generate APKs** (older versions: **Build → Build APK(s)**).
   The file is `android/app/build/outputs/apk/debug/app-debug.apk` (the notification's **locate** link opens the folder).
3. Copy it to the phone (USB, cloud drive) and open it, allowing "Install unknown apps" for the file manager when asked;
   or, with USB debugging on: `adb install -r app-debug.apk`.
4. Start **EcoHabit**; the backend must be running and reachable (`http://<PC_IP>:8000/health` in the phone's browser).

Use the **debug** APK: the release build allows HTTPS only, so it can't reach the local HTTP backend
([security.md](docs/security.md)). Installing over an older version keeps the history (Room migrations).

## Verify

| What | How | Expected |
|---|---|---|
| Backend tests | `python -m pytest` in `backend` (venv active) | 189 passed |
| Backend contract only | `python -m pytest tests/test_contract.py` | 40 passed |
| Fallback provider | `.env`: `AI_FALLBACK_ENABLED=true`, `TEST_SCENARIO=ai_error` → Analyze | `200`, `"source": "fallback"` |
| Android unit tests | Android Studio: right-click `app/src/test/java` → **Run 'All Tests'** | 94 passed (93 + the template's `ExampleUnitTest`) |
| Room DAO tests | Right-click `app/src/androidTest/.../HistoryDaoTest` → **Run** (phone connected) | 5 passed (blocked on some Xiaomi phones, see [test-report.md](docs/test-report.md#phase-4-local-history)) |
| API by hand | Swagger UI → `POST /api/v1/analyze`, examples in [backend/README.md](backend/README.md) | Responses as in [api-spec.md](docs/api-spec.md) |
| AI quality | Second window: `.venv\Scripts\python evaluate_ai.py` (backend running with `AI_MODE=gemini`) | Writes [docs/ai-evaluation.md](docs/ai-evaluation.md) |
| Coach quality | `.venv\Scripts\python evaluate_coach.py` (`AI_MODE=gemini`, no server needed) | Writes [docs/coach-evaluation.md](docs/coach-evaluation.md); all 7 acceptance criteria met |
| Weekly Eco Coach in the app | Checks C1–C8 in [test-report.md](docs/test-report.md#phase-6-weekly-eco-coach) | All pass |
| Main scenario | The 6 mandatory checks in [test-report.md](docs/test-report.md) | All pass |
| Distance field | Swagger rows in [backend/README.md](backend/README.md); "Phase 3" in [test-report.md](docs/test-report.md#phase-3-distance-field) | Field overrides the text |
| History | Checks H1–H11 in [test-report.md](docs/test-report.md#phase-4-local-history) | All pass, also after a restart |
| Progress and badges | Checks P1–P8 in [test-report.md](docs/test-report.md#progress-weekly-checklist-and-badges) | All pass |
| Waiting requests | Checks W1–W9 in [test-report.md](docs/test-report.md#phase-4-advanced-waiting-requests) | All pass |

## Documentation (knowledge base)

| Document | Contents |
|---|---|
| [Requirements](docs/requirements.md) | Functional requirements with implementation status, non-functional and security requirements |
| [Architecture](docs/architecture.md) | Component diagram, data flow, files per component |
| [AI component](docs/ai-component.md) | Both AI functions (analysis, Weekly Eco Coach): model, parameters, prompts, pipelines, quality |
| [Phase 6 baseline](docs/baseline-phase6.md) | Version, results and known limitations before the Weekly Eco Coach |
| [API specification](docs/api-spec.md) | Scenario, endpoints, models (incl. `distance_km`), errors, examples, configuration |
| [Full integration](docs/integration.md) | Running phone + backend, address used, troubleshooting |
| [Test report](docs/test-report.md) | Mandatory checks (Phase 2), distance field (Phase 3), history checks (Phase 4), automated tests |
| [AI evaluation](docs/ai-evaluation.md) | Test inputs: expected vs. actual result, time, conclusions |
| [Coach evaluation](docs/coach-evaluation.md) | Weekly Eco Coach: 8 scenarios against the acceptance criteria, conclusions |
| [Security check](docs/security.md) | Secrets, personal data, stored data and how to delete it, known limitations |
| [Plans](docs/plans/) | [Plan without context](docs/plans/plan-a-without-context.md), [plan with knowledge base](docs/plans/plan-b-with-knowledge-base.md), [comparison](docs/plans/comparison.md), [Phase 4 plan](docs/plans/phase4-history-plan.md), [Phase 4 Advanced plan](docs/plans/phase4-advanced-plan.md) |
| [Requirements checklist](docs/requirements-checklist.md) | Where each requirement of the assignment (Phases 1–6) is met |
| Ukrainian summaries | [Project overview](docs/project-overview.md), [API contract](docs/api-contract.md), [testing](docs/testing.md), [known limitations](docs/known-limitations.md), [decisions](docs/decisions.md) |
| [AI instructions](ai-instructions.md) | Rules for AI coding agents in this repository |
| [AI prompts report](PROMPTS.md) | Every prompt sent to the AI agent, with decisions and results |

## Status

- [x] Phase 1: idea, requirements, architecture, repository
- [x] Phase 2: MVP (mobile app → backend → AI → mobile app), tested on a physical device
- [x] Phase 3: knowledge base, plans with/without context, optional distance feature
- [x] Phase 4: local history (Basic level): save, list, details, delete/clear, survives restart
- [x] Phase 4 Advanced level: "waiting" requests without a connection, manual sending, double-send protection
- [x] Phase 5: architecture refactoring, **option B: FastAPI backend**, scenario **"Analyze an eco action"**
  (`POST /api/v1/analyze`): router → service → `AnalysisProvider` interface → Gemini / Mock providers, composition root,
  central error mapping; extension: **fallback provider**. Plan: [docs/plans/phase5-backend-refactoring-plan.md](docs/plans/phase5-backend-refactoring-plan.md).
  No regression: the contract tests (`backend/tests/test_contract.py`) were not changed during the refactoring.
- [x] Extra: **Progress** tab with weekly checklist and badges, transport mode from the AI, Room schema v3.
- [x] Phase 6, option B: **Weekly Eco Coach**, a second AI function (`POST /api/v1/coach`, prepare → invoke → transform),
  baseline [docs/baseline-phase6.md](docs/baseline-phase6.md), plan [docs/plans/phase6-eco-coach-plan.md](docs/plans/phase6-eco-coach-plan.md).
  Plan: [docs/plans/progress-badges-plan.md](docs/plans/progress-badges-plan.md).
