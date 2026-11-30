# Architecture: EcoHabit (current implementation)

The system has three components: the **Android app** (Kotlin, Compose, MVVM) with a **local Room database**,
a **FastAPI backend** on a PC, and an **AI component** (Google Gemini API) that only the backend calls.
The API key never leaves the backend. The history is stored only on the phone.

```mermaid
flowchart LR
    User((User))

    subgraph Mobile["Android app (Kotlin, Jetpack Compose, MVVM)"]
        Tabs["MainActivity<br/>bottom tabs: Analyze / History"]
        AnalyzeUI["AnalyzeScreen<br/>text, optional distance (km),<br/>Analyze, result / error + Retry"]
        AnalyzeVM["AnalyzeViewModel<br/>Idle / Loading / Success / Error"]
        Repo["NetworkEcoRepository<br/>validates input, JSON → domain,<br/>exceptions → AnalysisError"]
        Http["Retrofit + OkHttp<br/>BACKEND_URL from local.properties"]
        HistoryUI["HistoryScreen + HistoryDetailScreen<br/>list, details, delete / clear (confirm),<br/>Send now for WAITING records"]
        HistoryVM["HistoryViewModel<br/>Loading / Empty / Content,<br/>sending guard"]
        HistoryRepo["RoomHistoryRepository"]
        DB[("Room: ecohabit.db (schema v2)<br/>table history_records<br/>COMPLETE / WAITING")]
    end

    subgraph Backend["Backend (Python, FastAPI) on the PC"]
        Health["GET /health"]
        Analyze["POST /api/v1/analyze<br/>Pydantic: text, distance_km"]
        Service["AnalysisService<br/>checks AI answer,<br/>rescales CO₂ to the distance field"]
        Clients["AI clients: Gemini / fake /<br/>test scenarios"]
        Config["Settings from .env<br/>GEMINI_API_KEY, GEMINI_MODEL, AI_MODE,<br/>AI_TIMEOUT_SECONDS, TEST_SCENARIO"]
    end

    subgraph AI["AI component"]
        Gemini["Google Gemini API, free tier<br/>gemini-3.5-flash-lite<br/>category, eco?, CO₂, tip, distance used"]
    end

    User --> Tabs
    Tabs --> AnalyzeUI
    Tabs --> HistoryUI
    AnalyzeUI <--> AnalyzeVM
    AnalyzeVM --> Repo --> Http
    Http -- "HTTP JSON over Wi-Fi<br/>http://&lt;PC LAN IP&gt;:8000" --> Analyze
    Http -.-> Health
    Analyze --> Service --> Clients
    Clients --> Config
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
5. `AnalysisService` calls the AI client. `GeminiClient` sends the text and, as a separate part, the distance,
   with a JSON response schema; one automatic retry if Gemini answers 503.
6. The service makes the distance field authoritative (if Gemini used another distance, CO₂ is rescaled),
   checks the answer (known category, CO₂ 0–100 kg, non-empty tip) and returns `200 AnalyzeResponse`.
   AI failures → controlled `502` / `503` / `504` with safe messages.
7. The app maps the JSON to `EcoAnalysis` and shows **Success**. **Only now** the result is saved to the local
   history (text, distance, result, time received, status `COMPLETE`). Any failure → **Error** + Retry, nothing saved.
8. If the backend can't be reached (`NoConnection`), the error card also offers **Save for later**: the sent text and
   distance are stored with status `WAITING` and no result (an identical waiting request isn't stored twice).
9. The History tab observes the database: newest first, updates automatically, details are read-only.
   A `WAITING` record has a **Send now** button: on success it gets the result, becomes `COMPLETE` and moves to the top;
   on failure it stays `WAITING`. Double sending is blocked in the ViewModel (IDs in flight) and in the database
   (`completeWaiting` only updates rows that are still `WAITING`).
   Deleting one record or clearing all needs a confirmation.

## Components and files

| Component | Files | Responsibility |
|---|---|---|
| Navigation | `MainActivity.kt` | Bottom tabs, system Back closes details, creates the ViewModels |
| Dependency container | `EcoHabitApp.kt` | Creates the Room database and `HistoryRepository` once |
| Analyze UI | `ui/analyze/AnalyzeScreen.kt`, `AnalyzeUiState.kt`, `AnalyzeViewModel.kt` | Input, 4 states, Retry, saving successful results |
| History UI | `ui/history/HistoryScreen.kt`, `HistoryDetailScreen.kt`, `SendUi.kt`, `HistoryViewModel.kt`, `HistoryUiState.kt` | List, empty/loading states, details, delete/clear with confirmation, sending waiting requests |
| Shared UI | `ui/common/CategoryUi.kt`, `ErrorUi.kt` | Category names/emojis, error texts |
| Domain | `domain/EcoAnalysis.kt`, `AnalysisError.kt`, `HistoryRecord.kt` | App models, error types, input rules, `HistoryRepository` interface |
| Network | `data/EcoRepository.kt`, `data/remote/EcoApi.kt`, `AnalyzeDtos.kt` | Validation, HTTP, JSON ↔ domain, error mapping |
| Local storage | `data/RoomHistoryRepository.kt`, `data/local/HistoryEntity.kt`, `HistoryDao.kt`, `EcoDatabase.kt` | Room table (schema v2 + migration 1 → 2), queries, row ↔ record mapping |
| Backend API | `backend/app/main.py`, `models.py`, `errors.py` | Endpoints, Pydantic models, common error format |
| Backend logic | `backend/app/service.py` | Distance override, answer checks, AI error mapping |
| AI clients | `backend/app/ai/gemini.py`, `fake.py`, `base.py` | Gemini REST call, fake keyword AI, interface and errors |
| Configuration | `backend/app/config.py`, `backend/.env` (not committed), `android/local.properties` (not committed) | Keys, model, mode, timeouts, backend address |

## Local database (Room, schema version 2)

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

Migration 1 → 2 (Phase 4 Advanced) rebuilds the table and keeps all existing records. A row is shown as complete only
if its status is `COMPLETE` **and** it has a full result.

Detailed contracts: [api-spec.md](api-spec.md). How to run everything: [integration.md](integration.md).
Design of the history: [plans/phase4-history-plan.md](plans/phase4-history-plan.md),
[plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md).

## Not implemented (possible extensions)

- Impact statistics, weekly goals, streaks and reminders ([requirements.md](requirements.md), FR 7–8).
- Authentication, HTTPS and rate limiting for the backend ([security.md](security.md), known limitations).
