# Conceptual Architecture: EcoHabit

The system has three components: the **Android app** (MVVM), a **FastAPI backend**, and an
**AI component** (Google Gemini API) that only the backend calls. The API key never leaves the backend.

```mermaid
flowchart LR
    User((User))

    subgraph Mobile["Android app (Kotlin, Jetpack Compose)"]
        UI["Main screen<br/>text input, Analyze, result,<br/>loading / error + Retry"]
        VM["AnalyzeViewModel<br/>UI state: Idle / Loading /<br/>Success / Error"]
        Repo["EcoRepository<br/>maps JSON → domain model,<br/>maps errors"]
        Http["Retrofit + OkHttp<br/>base URL from BuildConfig"]
    end

    subgraph Backend["Backend (Python, FastAPI) on local PC"]
        Health["GET /health"]
        Analyze["POST /api/v1/analyze<br/>Pydantic validation"]
        Service["AnalysisService<br/>business logic, error handling"]
        Config["Settings<br/>env vars: GEMINI_API_KEY,<br/>MODEL, TIMEOUT"]
    end

    subgraph AI["AI component"]
        Gemini["Google Gemini API<br/>(free tier)<br/>classify action, estimate CO₂, tip"]
    end

    User --> UI
    UI <--> VM
    VM --> Repo
    Repo --> Http
    Http -- "HTTP JSON over Wi-Fi<br/>http://&lt;PC LAN IP&gt;:8000" --> Analyze
    Http -.-> Health
    Analyze --> Service
    Service --> Config
    Service -- HTTPS --> Gemini
    Gemini -- JSON --> Service
    Service -- "AnalyzeResponse / error JSON" --> Http
```

## Main data flow (MVP scenario)

1. The user enters a description and taps **Analyze**. The ViewModel switches to **Loading**.
2. The repository sends `POST /api/v1/analyze` with `{ "text": "..." }`.
3. FastAPI validates the body with Pydantic. Empty or too-long text → `422` with a clear message.
4. `AnalysisService` sends a prompt to Gemini and parses its JSON answer
   (category, CO₂ estimate, tip). AI failure or timeout → controlled `502`/`504` error, with no internals.
5. The backend returns `200` with `AnalyzeResponse`. The app maps it to a domain model and shows **Success**.
6. A network error, error response or malformed JSON → **Error** state with a message and **Retry**.

## Layers

| Component | Responsibility |
|---|---|
| UI (Compose) | Draws the screen, sends user events, observes UI state. |
| ViewModel | Holds UI state, survives rotation, starts requests, allows retry. |
| Repository | Calls the API, converts DTOs to domain models, converts exceptions to user-friendly errors. |
| FastAPI endpoints | HTTP contract, input validation, stable JSON responses and errors. |
| AnalysisService | Builds the AI prompt, calls Gemini, validates and normalizes its answer. |
| Gemini API | AI function: classifies the eco action and estimates its CO₂ impact. |

## Future extensions (after MVP)

- A local Room database for the daily log, statistics, goals and streaks.
- WorkManager for daily reminder notifications.
