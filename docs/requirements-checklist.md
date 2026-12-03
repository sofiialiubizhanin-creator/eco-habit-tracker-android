# Requirements Checklist

Where each requirement of the assignment is met in this repository.

## Phase 1

| Requirement | Status | Where |
|---|---|---|
| Pick an area and justify it in 2–3 sentences | ✅ | [README.md → Area: Ecology](../README.md#area-ecology) |
| General idea of the app | ✅ | [README.md](../README.md) (intro, MVP scenario) |
| Every prompt sent to the AI agent is recorded | ✅ | [PROMPTS.md](../PROMPTS.md) |
| Conceptual architecture diagram | ✅ | [architecture.md](architecture.md) (Mermaid diagram) |
| At least 5 main functional requirements as a list | ✅ | [requirements.md](requirements.md) (8 requirements, with implementation status) |
| Public git repo with a descriptive name and a README | ✅ | `eco-habit-tracker-android`, [README.md](../README.md) |

## Phase 2: expected result

| Requirement | Status | Where |
|---|---|---|
| MVP runs on a device and shows the full data flow | ✅ | [integration.md](integration.md), section 6 (physical phone, `http://192.168.1.105:8000`) |
| One or more functional screens | ✅ | `android/.../ui/analyze/AnalyzeScreen.kt` |
| User inputs data | ✅ | Text field on the main screen |
| App sends requests to the backend via HTTP API | ✅ | `android/.../data/remote/EcoApi.kt` (Retrofit) |
| Backend checks data and does one useful action | ✅ | `backend/app/schemas/analyze.py` (validation), `backend/app/services/analysis_service.py` |
| Simple AI function is part of the main scenario | ✅ | `backend/app/infrastructure/providers/gemini.py`: classification + CO₂ estimate + tip |
| Mobile UI shows the result, loading and error | ✅ | `AnalyzeScreen.kt`, `AnalyzeUiState.kt` |

## Phase 2: technical requirements

| Requirement | Status | Where |
|---|---|---|
| **App:** main screen | ✅ | `AnalyzeScreen.kt` |
| **App:** component for entering data | ✅ | `OutlinedTextField` with a character counter |
| **App:** calls the API and turns JSON into an internal model | ✅ | `AnalyzeDtos.kt` → `EcoRepository.kt` (`toDomain()`) → `EcoAnalysis` |
| **App:** separate states for start, loading, success and error | ✅ | `AnalyzeStatus` (`Idle`, `Loading`, `Success`, `Error`) |
| **App:** repeated request without restarting the app | ✅ | `AnalyzeViewModel.analyze()` / `retry()`; tests in `AnalyzeViewModelTest` |
| **Backend:** `GET /health` | ✅ | `backend/app/api/routes/health.py` |
| **Backend:** one main POST endpoint | ✅ | `POST /api/v1/analyze` |
| **Backend:** input/output models described | ✅ | `backend/app/schemas/analyze.py`, [api-spec.md](api-spec.md) |
| **Backend:** validation of required fields, clear HTTP errors | ✅ | `backend/app/api/error_handlers.py`, [api-spec.md, section 3](api-spec.md#3-errors) |
| **Backend:** URLs, keys and parameters set by environment variables | ✅ | `backend/app/core/config.py`, `backend/.env.example` |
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
| AI function: at least 5 inputs with expected result, actual result, time and conclusion | ✅ 9 inputs (13 with the Phase 3 distance cases) | [ai-evaluation.md](ai-evaluation.md) |

## Security requirements

| Requirement | Status | Where |
|---|---|---|
| API key not in code or git | ✅ | [security.md](security.md) (whole git history scanned) |
| No personal, medical or financial data sent | ✅ | [security.md](security.md) |
| No internal stack traces shown to the user | ✅ | [security.md](security.md), backend tests |
| Only the data and Android permissions the scenario needs | ✅ | `INTERNET` only ([security.md](security.md)) |

## Phase 3: knowledge base and a new feature

| Requirement | Status | Where |
|---|---|---|
| Knowledge base describing the actual mobile, backend and AI components | ✅ | `docs/`: [architecture.md](architecture.md), [api-spec.md](api-spec.md), [integration.md](integration.md), [requirements.md](requirements.md), [security.md](security.md), [test-report.md](test-report.md), [ai-evaluation.md](ai-evaluation.md); [backend/README.md](../backend/README.md) |
| `ai-instructions.md` with rules for the coding agent | ✅ | [ai-instructions.md](../ai-instructions.md) (+ [CLAUDE.md](../CLAUDE.md) pointer) |
| The agent accurately explains the system's purpose and data flow | ✅ | "System explanation" in [plans/plan-b-with-knowledge-base.md](plans/plan-b-with-knowledge-base.md) |
| Two plans for one task: without context and with the knowledge base | ✅ | [plans/plan-a-without-context.md](plans/plan-a-without-context.md), [plans/plan-b-with-knowledge-base.md](plans/plan-b-with-knowledge-base.md) |
| Comparison table and a brief conclusion | ✅ | [plans/comparison.md](plans/comparison.md) |
| New feature affecting at least two components | ✅ | Optional distance: app (field, validation) → backend (`distance_km`, rescaling) → AI (separate prompt part) |
| Structured plan, incremental changes, `git diff` verification | ✅ | Plan B steps 1–8, one commit each; diffs reviewed before each push ([PROMPTS.md](../PROMPTS.md), prompts 54–62) |
| The Lab 2 scenario remains functional | ✅ | 6 mandatory checks re-run in Phase 4 (check H11 in [test-report.md](test-report.md#phase-4-local-history)) |
| At least five saved prompts with explanations of the outcomes | ✅ | [PROMPTS.md](../PROMPTS.md), Phase 3 section (prompts 52–63) |
| Git history of small, meaningful commits | ✅ | `git log`: one commit per step |
| Tests or verification scenarios for new and existing functionality | ✅ | Backend `test_analyze.py` / `test_gemini.py` (distance and override tests), Android `NetworkEcoRepositoryTest`, `AnalyzeViewModelTest`; 4 distance cases in `evaluate_ai.py` |
| Updated README with run and verification commands | ✅ | [README.md](../README.md) |

## Phase 4: local history (Basic level)

| Requirement | Status | Where |
|---|---|---|
| After a successful request, the app saves input, result and date/time | ✅ | `AnalyzeViewModel.saveToHistory`, `RoomHistoryRepository` |
| List of requests and details of a chosen result | ✅ | `ui/history/HistoryScreen.kt`, `HistoryDetailScreen.kt` |
| Records survive closing and restarting the app | ✅ | Room database `ecohabit.db`; checks H8, H10 |
| Current scenario works as before | ✅ | Check H11 (6 Lab 2 checks) |
| Room storage; record with local ID, date/time, input, result, status `COMPLETE` | ✅ | `data/local/HistoryEntity.kt` ([plans/phase4-history-plan.md](plans/phase4-history-plan.md), §2) |
| Only successful results are saved | ✅ | `failures_areNeverSaved` test; check H6 |
| Newest first; empty state | ✅ | `HistoryDao.observeAll`; checks H1, H3 |
| Details show input and output; long texts shortened (and reported) | ✅ | `shortenForList` (60 characters + "…"); check H4 |
| Delete one / clear all with mandatory confirmation | ✅ | `PendingConfirmation` + dialogs; `HistoryViewModelTest`; checks H7, H10 |
| Storage operations separated from the UI | ✅ | `HistoryRepository` interface ([architecture.md](architecture.md)) |
| What is stored and how to delete it is described | ✅ | [security.md → Local history](security.md#local-history-phase-4) |
| Saved results are historic, never changed by a new AI call | ✅ | Read-only details; check H9 |


## Phase 4: Advanced level (waiting requests)

| Requirement | Status | Where |
|---|---|---|
| Prepare a request without backend access; saved locally as "waiting" | ✅ | **Save for later** on the connection-error card; `AnalyzeViewModel.saveForLater`, `HistoryRepository.addWaiting`; check W1 |
| Without network: saved as "waiting", not as a complete result | ✅ | `failures_areNeverSaved`, `noConnection_canBeSavedForLater_asWaiting`; checks W1, W8 |
| After reconnecting, the user sends it with a button; processing time changes; the successful result appears in the list | ✅ | **Send now** in History; `HistoryViewModel.send`, `completeWaiting`; check W4 |
| Protection against sending the same request twice at the same time | ✅ | IDs in flight + conditional DB update; `doubleTap_sendsOnlyOnce`; check W5 |
| A failed resend keeps the request and allows another try | ✅ | `send_failure_keepsWaiting_andCanBeRetried`; check W3 |
| Existing history kept (schema change) | ✅ | Migration 1 → 2 ([plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md), §3) |

## Phase 5: architecture refactoring (option B, backend)

| Requirement | Status | Where |
|---|---|---|
| Option and scenario fixed in the README | ✅ | [README.md → Status](../README.md#status): option B, `POST /api/v1/analyze` |
| At least three mixed responsibilities found | ✅ | 5 problems in [plans/phase5-backend-refactoring-plan.md](plans/phase5-backend-refactoring-plan.md), §1 |
| Current behaviour fixed before refactoring | ✅ | `backend/tests/test_contract.py` (written in step 1, unchanged in steps 2–5) |
| Refactoring plan with list of files | ✅ | [plans/phase5-backend-refactoring-plan.md](plans/phase5-backend-refactoring-plan.md) |
| Router: request → service → response model only | ✅ | `app/api/routes/analyze.py` |
| Pydantic schemas separate from domain models | ✅ | `app/schemas/analyze.py` ↔ `app/domain/models.py`, `to_response()` |
| Use case in a separate service | ✅ | `app/services/analysis_service.py` |
| Protocol for the AI provider | ✅ | `app/domain/interfaces.py` (`AnalysisProvider`) |
| Mock and Real provider with a common contract | ✅ | `MockProvider`, `GeminiProvider` (+ `FallbackProvider`, unavailable providers); `test_providers_contract.py` |
| Services and providers created via `Depends` / composition root | ✅ | `app/api/dependencies.py` |
| Domain errors mapped to HTTP centrally | ✅ | `app/domain/errors.py` → `DOMAIN_ERRORS` in `app/api/error_handlers.py` |
| Provider, model, timeout, secrets in central configuration | ✅ | `app/core/config.py` (only place reading settings) |
| Logic tested without real AI / network | ✅ | `test_service.py`, `test_fallback.py`, `test_providers_contract.py`, contract tests (stubs, `httpx.MockTransport`) |
| Extension through the new structure, with tests | ✅ | Fallback provider (`infrastructure/providers/fallback.py`), `test_fallback.py`, 3 contract tests |
| Full scenario, `git diff` reviewed, docs updated | ✅ | Steps reviewed before each push; phone + fallback check ([test-report.md → Phase 5](test-report.md#phase-5-backend-refactoring)) |

## Extra feature: Progress (weekly checklist and badges)

| Item | Status | Where |
|---|---|---|
| Plan, definition of done, files, approved before coding | ✅ | [plans/progress-badges-plan.md](plans/progress-badges-plan.md) |
| Transport mode from the AI through the Phase 5 architecture | ✅ | `domain/models.py` (`TransportMode`), service normalization, `GeminiProvider` / `MockProvider`, schema |
| Room schema v3 with migration, history kept | ✅ | `EcoDatabase.MIGRATION_2_3`; check P1 |
| Weekly checklist and 8 badges, pure Kotlin with tests | ✅ | `domain/progress/Progress.kt`, `ProgressTest` |
| Progress tab and "New badge" message | ✅ | `ui/progress/`, `AnalyzeViewModel`; checks P3–P5 |

## Phase 6: new AI feature (option B, Weekly Eco Coach)

| Requirement | Status | Where |
|---|---|---|
| Baseline: version, actual results of the examples, known limitations | ✅ | [baseline-phase6.md](baseline-phase6.md), [baseline-phase6-results.md](baseline-phase6-results.md) (commit `6b6f781`) |
| Action and benefit, data format and ranges, response, no-result cases | ✅ | [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md) §2, [api-spec.md §6](api-spec.md#6-weekly-eco-coach-post-apiv1coach) |
| Quality metric and acceptance criterion | ✅ | Plan §2; met: [coach-evaluation.md](coach-evaluation.md) |
| Components, data flow, API contract, where the AI runs | ✅ | Plan §3, [architecture.md](architecture.md#weekly-eco-coach-data-flow-phase-6), backend via Gemini |
| Separate steps: validation/preparation, AI invocation, result transformation | ✅ | `prepare_goals`, `CoachProvider.plan`, `transform_plan` in `services/coach_service.py` |
| Model version, parameters, dependencies recorded | ✅ | [ai-component.md](ai-component.md) (`gemini-3.5-flash-lite`, temperature 0.4, JSON schema, 20 s timeout, versions) |
| Feature in the mobile flow with loading, success, error, no result, retry | ✅ | Progress tab coach card; `ProgressViewModelTest`; checks C1–C5 |
| No arbitrary confidence score | ✅ | None shown (explained in [api-spec.md §6.2](api-spec.md#62-response-200-ok-coachresponse)) |
| Evaluation against criteria + regression of the existing feature | ✅ | [coach-evaluation.md](coach-evaluation.md); C8 in [test-report.md](test-report.md#phase-6-weekly-eco-coach) |
| Invalid input, unavailable service, processing errors, retry, timeouts | ✅ | Contract tests for `/api/v1/coach`, `NetworkCoachRepositoryTest`; checks C3, C5–C7 |
| README, AI component description, API contract, data flow diagram updated | ✅ | [README](../README.md), [ai-component.md](ai-component.md), [api-spec.md](api-spec.md), [architecture.md](architecture.md) |

## Lab 7: final build

| Requirement | Status | Where |
|---|---|---|
| Final scenario, user, input, result, 3–5 criteria, next action | ✅ | [final-scenario.md](final-scenario.md) |
| Integration check, architecture and API contract updated | ✅ | [lab7-report.md](lab7-report.md), section 2 |
| UI behaviour (progress, errors vs. no result, retry, double tap, background, permission) | ✅ | section 3 |
| AI check: 6 typical + 2 boundary + 2 invalid, ≥ 5 examples of the previous function | ✅ partly (results from earlier measured runs; C8 not measured) | [lab7-ai-check.md](lab7-ai-check.md) |
| 8–10 functional checks with evidence, device, Android version, commit | ✅ partly (F1–F9 passed, no evidence kept; F7 not applicable; F10 not done) | section 5 |
| Defects fixed or listed as known limitations | ✅ | section 6, [known-limitations.md](known-limitations.md) |
| Final commit / tag `lab7-final`, APK version | ⏳ tag to be created by the student | section 7 |

## Constraints of the assignment

| Constraint | Status |
|---|---|
| Completely free | ✅ Android Studio, open-source libraries, Gemini API free tier |
| Built in Android Studio | ✅ `android/` is an Android Studio project |
| Only standard AI-agent tools, no company-specific skills | ✅ No company or organisation skills were used during development |
