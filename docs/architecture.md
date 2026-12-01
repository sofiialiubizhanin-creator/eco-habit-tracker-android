# Architecture: EcoHabit (current implementation)

The system has three components: the **Android app** (Kotlin, Compose, MVVM) with a **local Room database**,
a **FastAPI backend** on a PC, and an **AI component** (Google Gemini API) that only the backend calls.
The API key never leaves the backend. The history is stored only on the phone.

```mermaid
flowchart LR
    User((User))

    subgraph Mobile["Android app (Kotlin, Jetpack Compose, MVVM)"]
        Tabs["MainActivity<br/>bottom tabs: Analyze / History / Progress"]
        ProgressUI["ProgressScreen + ProgressViewModel<br/>weekly checklist, badges<br/>(domain/progress: pure Kotlin),<br/>Weekly Eco Coach card"]
        CoachRepo["NetworkCoachRepository<br/>5 goal numbers + language → JSON,<br/>JSON → CoachPlan"]
        AnalyzeUI["AnalyzeScreen<br/>text, optional distance (km),<br/>Analyze, result / error + Retry"]
        AnalyzeVM["AnalyzeViewModel<br/>Idle / Loading / Success / Error"]
        Repo["NetworkEcoRepository<br/>validates input, JSON → domain,<br/>exceptions → AnalysisError"]
        Http["Retrofit + OkHttp<br/>BACKEND_URL from local.properties"]
        HistoryUI["HistoryScreen + HistoryDetailScreen<br/>list, details, delete / clear (confirm),<br/>Send now for WAITING records"]
        HistoryVM["HistoryViewModel<br/>Loading / Empty / Content,<br/>sending guard"]
        HistoryRepo["RoomHistoryRepository"]
        DB[("Room: ecohabit.db (schema v3)<br/>table history_records<br/>COMPLETE / WAITING, transport_mode")]
    end

    subgraph Backend["Backend (Python, FastAPI) on the PC"]
        Health["GET /health"]
        Analyze["api/routes/analyze.py<br/>POST /api/v1/analyze<br/>schemas: text, distance_km"]
        Deps["api/dependencies.py<br/>composition root"]
        Service["services/AnalysisService<br/>checks AI answer,<br/>rescales CO₂ to the distance field"]
        Port["domain/AnalysisProvider<br/>(interface)"]
        Clients["infrastructure/providers<br/>Gemini · Mock · Fallback ·<br/>NotConfigured · Failing"]
        Config["core/config.py<br/>GEMINI_API_KEY, GEMINI_MODEL, AI_MODE,<br/>AI_TIMEOUT_SECONDS, AI_FALLBACK_ENABLED,<br/>TEST_SCENARIO"]
    end

    subgraph AI["AI component"]
        Gemini["Google Gemini API, free tier<br/>gemini-3.5-flash-lite<br/>category, eco?, CO₂, tip, distance used"]
    end

    User --> Tabs
    Tabs --> AnalyzeUI
    Tabs --> HistoryUI
    Tabs --> ProgressUI
    ProgressUI -- "observes" --> HistoryRepo
    ProgressUI -- "Get my eco plan" --> CoachRepo --> Http
    Http -- "POST /api/v1/coach" --> CoachRoute["api/routes/coach.py"] --> CoachSvc["services/CoachService<br/>prepare → invoke → transform"]
    CoachSvc --> CoachPort["domain/CoachProvider<br/>(interface)"] --> Clients
    AnalyzeUI <--> AnalyzeVM
    AnalyzeVM --> Repo --> Http
    Http -- "HTTP JSON over Wi-Fi<br/>http://&lt;PC LAN IP&gt;:8000" --> Analyze
    Http -.-> Health
    Analyze --> Service --> Port --> Clients
    Deps -. "builds" .-> Service
    Deps -. "chooses" .-> Clients
    Deps --> Config
    Clients -- "HTTPS, key in header" --> Gemini
    Gemini -- JSON --> Clients
    Service -- "AnalyzeResponse / error JSON" --> Http
    AnalyzeVM -- "save on success;<br/>WAITING on Save for later" --> HistoryRepo
    HistoryVM -- "Send now" --> Repo
    HistoryUI <--> HistoryVM --> HistoryRepo --> DB
```

## Main data flow

1. The user types a description, optionally a distance in km, and taps **Analyze**. The ViewModel switches to **Loading**.
2. `NetworkEcoRepository` checks the input locally (text 3–500 characters; distance blank or 0 < d ≤ 200,
   comma or dot). Invalid input → **Error** right away, no request.
3. Retrofit sends `POST /api/v1/analyze` with `{"text": "...", "distance_km": 5}` (the distance only if entered).
4. FastAPI validates the body with Pydantic. Invalid → `422 VALIDATION_ERROR` in the common error format.
5. The router calls `AnalysisService`, which calls the provider through the `AnalysisProvider` interface. With real AI
   this is `GeminiProvider`: it sends the text and, as a separate part, the distance, with a JSON response schema;
   one automatic retry if Gemini answers 503. (With `AI_FALLBACK_ENABLED=true`, `FallbackProvider` wraps it.)
6. The service makes the distance field authoritative (if Gemini used another distance, CO₂ is rescaled),
   checks the answer (known category, CO₂ 0–100 kg, non-empty tip) and returns a domain `Analysis`; the router
   converts it to `200 AnalyzeResponse` (`source: "ai"` or `"fallback"`). AI failures are domain errors, mapped in
   `api/error_handlers.py` to controlled `502` / `503` / `504` with safe messages (or a fallback answer if enabled).
7. The app maps the JSON to `EcoAnalysis` and shows **Success**. **Only now** the result is saved to the local
   history (text, distance, result, time received, status `COMPLETE`). Any failure → **Error** + Retry, nothing saved.
8. If the backend can't be reached (`NoConnection`), the error card also offers **Save for later**: the sent text and
   distance are stored with status `WAITING` and no result (an identical waiting request isn't stored twice).
9. The History tab observes the database: newest first, updates automatically, details are read-only.
   A `WAITING` record has a **Send now** button: on success it gets the result, becomes `COMPLETE` and moves to the top;
   on failure it stays `WAITING`. Double sending is blocked in the ViewModel (IDs in flight) and in the database
   (`completeWaiting` only updates rows that are still `WAITING`).
   Deleting one record or clearing all needs a confirmation.

### Weekly Eco Coach data flow (Phase 6)

1. Progress tab → **Get my eco plan**: `ProgressViewModel` takes the current `WeeklyChecklist` (Loading state).
2. `NetworkCoachRepository` prepares the request: only the 5 goal numbers and `en`/`uk` → `POST /api/v1/coach`.
3. `CoachService.prepare_goals` validates them and sorts the unmet goals; all done → `source: "rules"`, no AI call.
4. `CoachProvider.plan` (Gemini, temperature 0.4, JSON schema) suggests actions for the unmet goals.
5. `transform_plan` keeps only valid suggestions for unmet goals (max 3) → `CoachResponse`.
6. The app shows the plan cards, "all done", or an error with Retry (same error categories as the analysis).

## Components and files

| Component | Files | Responsibility |
|---|---|---|
| Navigation | `MainActivity.kt` | Bottom tabs, system Back closes details, creates the ViewModels |
| Dependency container | `EcoHabitApp.kt` | Creates the Room database, `HistoryRepository` and the shared `EcoApi` once |
| Analyze UI | `ui/analyze/AnalyzeScreen.kt`, `AnalyzeUiState.kt`, `AnalyzeViewModel.kt` | Input, 4 states, Retry, saving successful results |
| Weekly Eco Coach (Phase 6) | app: `data/NetworkCoachRepository.kt`, `domain/CoachPlan.kt`, `ui/progress/*`; backend: `api/routes/coach.py`, `schemas/coach.py`, `domain/coach.py`, `services/coach_service.py`, `infrastructure/providers/gemini_coach.py`, `mock_coach.py`, `fallback.py` | Second AI function: a plan for the unmet weekly goals ([ai-component.md](ai-component.md#2-weekly-eco-coach)) |
| Progress | `domain/progress/Progress.kt`, `ui/progress/ProgressScreen.kt`, `ProgressViewModel.kt` | Weekly checklist and badges calculated from `COMPLETE` records; "new badge" detection in `AnalyzeViewModel` |
| History UI | `ui/history/HistoryScreen.kt`, `HistoryDetailScreen.kt`, `SendUi.kt`, `HistoryViewModel.kt`, `HistoryUiState.kt` | List, empty/loading states, details, delete/clear with confirmation, sending waiting requests |
| Shared UI | `ui/common/CategoryUi.kt`, `ErrorUi.kt` | Category names/emojis, error texts |
| Domain | `domain/EcoAnalysis.kt`, `AnalysisError.kt`, `HistoryRecord.kt` | App models, error types, input rules, `HistoryRepository` interface |
| Network | `data/EcoRepository.kt`, `data/remote/EcoApi.kt`, `AnalyzeDtos.kt` | Validation, HTTP, JSON ↔ domain, error mapping |
| Local storage | `data/RoomHistoryRepository.kt`, `data/local/HistoryEntity.kt`, `HistoryDao.kt`, `EcoDatabase.kt` | Room table (schema v3, migrations 1 → 2 → 3), queries, row ↔ record mapping |
| Backend API | `backend/app/main.py`, `api/routes/*`, `api/error_handlers.py`, `schemas/analyze.py` | Thin routes, central error mapping, Pydantic schemas |
| Backend wiring | `backend/app/api/dependencies.py` | Composition root: settings → provider → service |
| Backend logic | `backend/app/services/analysis_service.py`, `domain/*` | Use case, domain models, errors, provider interface |
| AI providers | `backend/app/infrastructure/providers/gemini.py`, `mock.py`, `fallback.py`, `unavailable.py` | Real Gemini, mock, fallback, test providers |
| Configuration | `backend/app/core/config.py`, `backend/.env` (not committed), `android/local.properties` (not committed) | Keys, model, mode, timeouts, fallback, backend address |

## Backend layers

Since Phase 5 (option B), the backend follows **router → service → provider interface → provider implementation**:

| Layer | Package | Knows | Must not know |
|---|---|---|---|
| API | `app/api/`, `app/schemas/` | FastAPI, Pydantic, HTTP status codes | Gemini, business rules |
| Composition root | `app/api/dependencies.py` | which provider to build from the settings | — |
| Application | `app/services/` | domain models, the provider interface | HTTP, Pydantic, Gemini |
| Domain | `app/domain/` | models, rules, errors, `AnalysisProvider` | everything external |
| Infrastructure | `app/infrastructure/providers/` | Gemini REST API, httpx | HTTP status codes of our API |
| Core | `app/core/` | settings (`.env`), logging | — |

Domain errors are mapped to HTTP in **one table** (`DOMAIN_ERRORS` in `api/error_handlers.py`). Plan and reasons:
[plans/phase5-backend-refactoring-plan.md](plans/phase5-backend-refactoring-plan.md).

## Local database (Room, schema version 3)

Table `history_records` in `ecohabit.db` (app-private storage):

| Column | Type | Notes |
|---|---|---|
| `id` | INTEGER, auto | local ID |
| `created_at` | INTEGER (epoch ms) | when the record was created (result received, or request saved for later) |
| `input_text` | TEXT | description as sent (trimmed, 3–500 characters) |
| `distance_km` | REAL, nullable | optional distance |
| `category`, `is_eco_action`, `co2_saved_kg`, `tip`, `processing_time_ms` | nullable | the result; `NULL` while `WAITING` |
| `status` | TEXT | `COMPLETE` or `WAITING` |
| `completed_at` | INTEGER, nullable | when the result was received; list order = `COALESCE(completed_at, created_at)` newest first |
| `transport_mode` | TEXT, nullable | schema v3: `bicycle`, `walking`, `public_transport`, `carpool`, `other` for transport results; `NULL` otherwise and for older records |

Migration 1 → 2 (Phase 4 Advanced) rebuilds the table and keeps all existing records; migration 2 → 3 (Progress
feature) adds the nullable `transport_mode` column. A row is shown as complete only
if its status is `COMPLETE` **and** it has a full result.

Detailed contracts: [api-spec.md](api-spec.md). How to run everything: [integration.md](integration.md).
Design of the history: [plans/phase4-history-plan.md](plans/phase4-history-plan.md),
[plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md).

## Not implemented (possible extensions)

- Daily and monthly CO₂ statistics (only this week's total and the all-time total exist: weekly checklist and
  CO₂ Hero badge), a streak counter, daily reminder notifications, and user-chosen weekly goals (the checklist is fixed)
  ([requirements.md](requirements.md), FR 7–8 "partly").
- Authentication, HTTPS and rate limiting for the backend ([security.md](security.md), known limitations).
