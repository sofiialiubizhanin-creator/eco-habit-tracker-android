# Requirements Checklist

Where each requirement of the assignment is met in this repository.

## Phase 1

| Requirement | Status | Where |
|---|---|---|
| Pick an area and justify it in 2–3 sentences | ✅ | [README.md → Area: Ecology](../README.md#area-ecology) |
| General idea of the app | ✅ | [README.md](../README.md) (intro, MVP scenario) |
| Every prompt sent to the AI agent is recorded | ✅ | [PROMPTS.md](../PROMPTS.md) |
| Conceptual architecture diagram | ✅ | [architecture.md](architecture.md) (Mermaid diagram) |
| At least 5 main functional requirements as a list | ✅ | [requirements.md](requirements.md) (7 requirements) |
| Public git repo with a descriptive name and a README | ✅ | `eco-habit-tracker-android`, [README.md](../README.md) |

## Phase 2: expected result

| Requirement | Status | Where |
|---|---|---|
| MVP runs on a device and shows the full data flow | ✅ | [integration.md](integration.md), section 6 (physical phone, `http://192.168.1.105:8000`) |
| One or more functional screens | ✅ | `android/.../ui/analyze/AnalyzeScreen.kt` |
| User inputs data | ✅ | Text field on the main screen |
| App sends requests to the backend via HTTP API | ✅ | `android/.../data/remote/EcoApi.kt` (Retrofit) |
| Backend checks data and does one useful action | ✅ | `backend/app/models.py` (validation), `backend/app/service.py` |
| Simple AI function is part of the main scenario | ✅ | `backend/app/ai/gemini.py`: classification + CO₂ estimate + tip |
| Mobile UI shows the result, loading and error | ✅ | `AnalyzeScreen.kt`, `AnalyzeUiState.kt` |

## Phase 2: technical requirements

| Requirement | Status | Where |
|---|---|---|
| **App:** main screen | ✅ | `AnalyzeScreen.kt` |
| **App:** component for entering data | ✅ | `OutlinedTextField` with a character counter |
| **App:** calls the API and turns JSON into an internal model | ✅ | `AnalyzeDtos.kt` → `EcoRepository.kt` (`toDomain()`) → `EcoAnalysis` |
| **App:** separate states for start, loading, success and error | ✅ | `AnalyzeStatus` (`Idle`, `Loading`, `Success`, `Error`) |
| **App:** repeated request without restarting the app | ✅ | `AnalyzeViewModel.analyze()` / `retry()`; tests in `AnalyzeViewModelTest` |
| **Backend:** `GET /health` | ✅ | `backend/app/main.py` |
| **Backend:** one main POST endpoint | ✅ | `POST /api/v1/analyze` |
| **Backend:** input/output models described | ✅ | `backend/app/models.py`, [api-spec.md](api-spec.md) |
| **Backend:** validation of required fields, clear HTTP errors | ✅ | `backend/app/errors.py`, [api-spec.md, section 3](api-spec.md#3-errors) |
| **Backend:** URLs, keys and parameters set by environment variables | ✅ | `backend/app/config.py`, `backend/.env.example` |
| **AI:** one clearly defined function | ✅ | Classify an eco action ([api-spec.md, section 1](api-spec.md#1-scenario)) |

## Phase 2: stages

| Stage | Status | Where |
|---|---|---|
| 1. Pick a scenario | ✅ | [api-spec.md, section 1](api-spec.md#1-scenario) |
| 2. Specify the function: inputs, response, errors, correct and incorrect example | ✅ | [api-spec.md](api-spec.md), sections 2–4 |
| 3. Backend: structure, `/health`, main endpoint, Pydantic, checked in Swagger, stable JSON | ✅ | `backend/`; Swagger checks in [backend/README.md](../backend/README.md) |
| 4. Mobile: screen, models, HTTP client, backend address, states, check on device | ✅ | `android/`; backend address in `local.properties` → `BuildConfig.BACKEND_URL` |
| 5. Full integration: network address and how both parts are started | ✅ | [integration.md](integration.md) |

## Mandatory checks

| Check | Status | Where |
|---|---|---|
| Correct data, empty data, backend unavailable, AI error, incorrect JSON, repeated request | ✅ 6/6 | [test-report.md](test-report.md) |
| AI function: at least 5 inputs with expected result, actual result, time and conclusion | ✅ 9 inputs | [ai-evaluation.md](ai-evaluation.md) |

## Security requirements

| Requirement | Status | Where |
|---|---|---|
| API key not in code or git | ✅ | [security.md](security.md) (whole git history scanned) |
| No personal, medical or financial data sent | ✅ | [security.md](security.md) |
| No internal stack traces shown to the user | ✅ | [security.md](security.md), backend tests |
| Only the data and Android permissions the scenario needs | ✅ | `INTERNET` only ([security.md](security.md)) |

## Constraints of the assignment

| Constraint | Status |
|---|---|
| Completely free | ✅ Android Studio, open-source libraries, Gemini API free tier |
| Built in Android Studio | ✅ `android/` is an Android Studio project |
| Only standard AI-agent tools, no company-specific skills | ✅ No company or organisation skills were used during development |
