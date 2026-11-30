# Phase 6 Plan: Weekly Eco Coach (Option B, new AI feature)

Status: **approved by the student and implemented**. Results: [coach-evaluation.md](../coach-evaluation.md), [test-report.md → Phase 6](../test-report.md#phase-6-weekly-eco-coach). Option **B**: a new AI-driven feature for a separate user task, using the outputs of the
existing feature (the weekly checklist calculated from analyzed actions).

## 1. Stage 1: Baseline

- Version: git tag `v1.0-baseline` on the current `main` (before any Phase 6 change). Backend version `0.1.0`,
  model `gemini-3.5-flash-lite`, app schema v3.
- Re-run `backend/evaluate_ai.py` (13 cases: the original 9 incl. the 5+ from the AI check, and 4 distance cases) with
  real Gemini → saved as `docs/baseline-phase6.md` with the actual results, times and known limitations.
- Known limitations to record: rough CO₂ estimates, answers vary between runs, case 8 category, Gemini free-tier
  quota/overload, no statistics beyond the week, no personalised advice.

## 2. Stage 2: The feature and its acceptance criteria

**User task:** "What should I do next to complete this week's goals?" Today the Progress tab shows *what* is missing,
but not *how* to catch up. The coach turns the week's progress into **up to 3 concrete, personalised actions**,
each aimed at an unmet goal, with an estimated CO₂ saving.

**User flow:** Progress tab → **💡 Get my eco plan** → loading → plan cards (or a message, or an error with Retry).

### Request `POST /api/v1/coach`

Only aggregated numbers for the current week, **no description texts, no personal data**.

| Field | Type | Required | Valid range |
|---|---|---|---|
| `goals` | array of 5 objects | yes | exactly the 5 checklist goals, each once |
| `goals[].goal` | string enum | yes | `cycle_or_walk_km`, `plant_meals`, `recycle`, `save_water`, `save_co2_kg` |
| `goals[].current` | number | yes | 0 ≤ current ≤ 10 000, finite |
| `goals[].target` | number | yes | 0 < target ≤ 1 000, finite |
| `language` | string enum | no (default `en`) | `en`, `uk` (from the phone's language) |

### Response `200`

| Field | Type | Notes |
|---|---|---|
| `suggestions` | array (0–3) | ordered by priority |
| `suggestions[].goal` | goal enum | **always one of the unmet goals** (checked by the backend) |
| `suggestions[].title` | string ≤ 60 | e.g. "Bike to university twice" |
| `suggestions[].action` | string ≤ 200 | concrete step, in the requested language |
| `suggestions[].estimated_co2_kg` | number 0–20 | rough estimate, shown with "≈" |
| `summary` | string ≤ 200 | one encouraging sentence |
| `all_goals_done` | boolean | `true` → no suggestions needed |
| `source` | `ai` / `fallback` | as in the analysis endpoint |
| `processing_time_ms` | integer | |

**No confidence score**: the model doesn't provide a calibrated one, so none is shown.

### When the system can't give a result

| Situation | Result |
|---|---|
| All 5 goals done | `200`, `all_goals_done: true`, no suggestions, a congratulation; **no AI call** |
| Invalid input (missing goal, duplicate, out of range, unknown language) | `422 VALIDATION_ERROR` (app sends only valid data, so this means a bug) |
| AI not configured / error / timeout / busy / rate limit | the same controlled `503/502/504` errors as today, or a rule-based plan (`source: "fallback"`) if `AI_FALLBACK_ENABLED=true` |
| AI answer unusable (bad JSON, no suggestion for an unmet goal after checks) | `502 AI_BAD_RESPONSE` (or fallback) |
| App can't reach the backend | error card with Retry (existing error categories) |

### Quality metric and acceptance criterion

Evaluated with `backend/evaluate_coach.py` on **8 fixed week scenarios** (empty week, one goal missing, all but CO₂
done, all done, mostly transport missing, …) in English and Ukrainian, with real Gemini:

| Metric | Acceptance |
|---|---|
| **Valid responses** (HTTP 200 and the contract) | 8 / 8 |
| **Targeting rate**: suggestions in the raw AI answer that address an unmet goal | **≥ 90 %** (the backend drops the rest) |
| **Coverage**: scenarios with unmet goals get ≥ 1 suggestion, and the goal furthest from its target is among them | 100 % / ≥ 80 % |
| **All goals done** → 0 suggestions | 100 % |
| **Language**: action text in the requested language | 100 % |
| **Latency**: server processing time | median ≤ 5 s |

## 3. Stage 3: Implementation plan

### Data flow

```
ProgressScreen [Get my eco plan]
 → ProgressViewModel (coach state: Idle / Loading / Success / NoResult / Error)
 → CoachRepository (app) — builds the request from the WeeklyChecklist, maps JSON → CoachPlan, errors → AnalysisError
 → POST /api/v1/coach
 → api/routes/coach.py → CoachService
     1. prepare: validate stats, find unmet goals, sort by gap (no AI call if none)
     2. invoke:  CoachProvider (Protocol) → GeminiCoachProvider | MockCoachProvider | fallback
     3. transform: keep only suggestions for unmet goals, clamp lengths/ranges, max 3 → CoachPlan
 → schemas → JSON → app → plan cards
```

AI processing runs **on the backend via the external Gemini API** (the key stays on the server).

### Files

| Part | Files |
|---|---|
| Backend domain | `domain/coach.py` (WeeklyGoal, GoalStatus, CoachSuggestion, CoachPlan), `domain/interfaces.py` (+ `CoachProvider`) |
| Backend service | `services/coach_service.py` (prepare → invoke → transform, as separate functions) |
| Backend providers | `infrastructure/providers/gemini_coach.py`, `mock_coach.py`, `fallback.py` (+ coach fallback) |
| Backend API | `schemas/coach.py`, `api/routes/coach.py`, `api/dependencies.py` |
| Backend tests | `tests/test_coach_service.py`, `tests/test_coach_providers.py`, contract tests for `/api/v1/coach` |
| Evaluation | `backend/evaluate_coach.py` → `docs/coach-evaluation.md` |
| App | `data/remote/CoachDtos.kt`, `EcoApi.kt` (+ endpoint), `data/CoachRepository.kt`, `domain/CoachPlan.kt`, `ui/progress/ProgressViewModel.kt`, `ProgressScreen.kt`, strings |
| App tests | `CoachRepositoryTest` (MockWebServer), `ProgressViewModelTest` (coach states, retry) |
| Docs | `api-spec.md` (new endpoint), new `docs/ai-component.md` (both AI functions, model, parameters, prompts), `architecture.md` (data flow diagram), README, test report |

**Reproducibility:** model `gemini-3.5-flash-lite`, temperature 0.4 for the coach (0.2 for the analysis), JSON response
schema, prompt text versioned in the code, timeout `AI_TIMEOUT_SECONDS` (20 s), no new dependencies.

## 4. Steps (one commit each, reviewed before pushing)

| # | Step | Manual check |
|---|---|---|
| 1 | **Baseline:** tag `v1.0-baseline`; student runs `evaluate_ai.py`; `docs/baseline-phase6.md` | student runs the script |
| 2 | **Spec:** `api-spec.md` section for `/api/v1/coach`, `docs/ai-component.md` | review |
| 3 | **Backend:** domain, service (3 separate steps), providers, route, DI, tests, contract tests | pytest, Swagger |
| 4 | **Evaluation script** and the Gemini run | student runs it; agent writes conclusions |
| 5 | **App:** DTOs, repository, ViewModel states, Progress tab button and plan cards | tests; phone |
| 6 | **Verification and docs:** baseline re-run and comparison, invalid input, backend down, AI error/fallback, retry; README, architecture diagram | phone, scripts |

## 5. Definition of done

- [ ] Baseline recorded with version, results and limitations.
- [ ] Input, output, ranges, no-result cases, metric and acceptance criterion documented.
- [ ] Preparation, AI invocation and result transformation are separate functions; model and parameters recorded.
- [ ] "Get my eco plan" works on the phone with all states (loading, success, no result, error + retry).
- [ ] The acceptance criteria are met on the 8 scenarios (or the gaps are explained).
- [ ] The existing analysis scenario still matches the baseline; all tests green; docs updated.

## 6. Risks

| Risk | Mitigation |
|---|---|
| Model suggests actions for goals already done | Backend drops them (targeting enforced in code); metric measured on the raw answer |
| Generic or unrealistic suggestions | Prompt with goal gaps and examples; CO₂ clamped to 0–20 kg; shown as "≈" |
| Free-tier quota with two AI features | Coach only on button tap; fallback option; evaluation runs with pauses |
| Ukrainian language quality | Explicit language field; language metric in the evaluation |
