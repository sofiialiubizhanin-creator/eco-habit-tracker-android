# Phase 5 Plan: Backend Architecture Refactoring (Option B)

Status: **approved by the student and implemented** (steps 1–7). Results: [test-report.md → Phase 5](../test-report.md#phase-5-backend-refactoring). Option **B (FastAPI backend)**, scenario **"Analyze an eco action"** (`POST /api/v1/analyze`).
Extension: **fallback provider**.

## 1. Current state (analysis)

The backend already has a service (`AnalysisService`), a provider interface (`AIClient` Protocol), two providers
(`GeminiClient`, `FakeAIClient`), `Depends`-based wiring and a central config (`config.py`). What is mixed or too tightly coupled:

| # | Problem | Where |
|---|---|---|
| 1 | **The application service knows HTTP:** it maps AI errors to 502/503/504 and raises `AppError(status_code, …)` | `app/service.py` (`_AI_ERRORS`) |
| 2 | **The service returns the Pydantic API schema** (`AnalyzeResponse`) instead of a domain result; API schemas and domain constants (limits, categories) live together | `app/service.py`, `app/models.py` |
| 3 | **`main.py` mixes** app creation, routes, provider selection, two inline providers (`_NotConfiguredAIClient`, `_FailingAIClient`) and the `invalid_json` test scenario | `app/main.py` |
| 4 | **Provider errors are defined next to the interface in the AI package**, not as domain errors; there is no domain package | `app/ai/base.py` |
| 5 | Flat structure: no `api/`, `schemas/`, `domain/`, `services/`, `infrastructure/`, `core/` separation | `app/` |

## 2. Target structure

```
backend/app/
  main.py                       creates the app, includes routers, registers error handlers (nothing else)
  core/config.py                Settings (moved from app/config.py): provider, model, timeout, key, fallback
  core/logging.py               logging setup
  api/dependencies.py           composition root: settings → provider → service (FastAPI Depends)
  api/error_handlers.py         ONE place that maps domain errors + validation errors → HTTP + common error JSON
  api/routes/health.py          GET /health
  api/routes/analyze.py         POST /api/v1/analyze: schema in → service → schema out (no logic)
  api/test_scenarios.py         TEST_SCENARIO=invalid_json (HTTP-level test aid, kept out of the router)
  schemas/analyze.py            Pydantic request/response/error schemas + mapping domain ↔ schema
  domain/models.py              AnalysisInput, ProviderResult, Analysis, Category, limits (no Pydantic, no FastAPI)
  domain/errors.py              DomainError hierarchy: AINotConfigured, AIRateLimited, AIBusy, AITimeout, AIBadResponse, AIUnavailable
  domain/interfaces.py          AnalysisProvider (Protocol): analyze(input) -> ProviderResult
  services/analysis_service.py  use case: call provider, distance override, validate answer → Analysis (no HTTP)
  infrastructure/providers/
    gemini.py                   RealProvider: Gemini REST via httpx (the only place that knows Gemini)
    mock.py                     MockProvider: keyword rules (AI_MODE=fake), no network
    unavailable.py              providers for "no key" and TEST_SCENARIO=ai_error
    fallback.py                 (extension) FallbackProvider(primary, fallback)
```

Flow: `router → AnalysisService → AnalysisProvider (Protocol) → GeminiProvider | MockProvider`.

## 3. Decisions (defaults; the student can change them)

| Decision | Default | Why |
|---|---|---|
| Keep the HTTP API **exactly** the same | yes | no regression for the app; the contract tests prove it |
| Sync or `async` provider | **keep sync** (`def`) | FastAPI runs sync endpoints in a thread pool; `async` isn't required and would rewrite every provider test |
| Fallback provider on by default | **off** (`AI_FALLBACK_ENABLED=false`) | with it off, the Lab 2 check "AI returned an error" still gives `502`; turning it on demonstrates the extension |
| How a fallback answer is marked | new optional response field `source`: `"ai"` or `"fallback"`, and the tip starts with "Rough estimate (AI unavailable):" | additive change; the app ignores unknown fields (`ignoreUnknownKeys`), so no app change is needed |

## 4. Steps (one commit each; all tests green after each)

| # | Step | Files | Verification |
|---|---|---|---|
| 1 | **Fix current behaviour:** HTTP-only **contract tests** that must not change during the refactoring (status, error code, response keys for: success, empty text, invalid distance, invalid JSON, unknown field, AI error, timeout, not configured, busy, health); README: option B + scenario | `tests/test_contract.py`, `README.md` | `pytest` |
| 2 | **Domain layer + schemas:** domain models, domain errors, provider Protocol; Pydantic schemas moved to `schemas/` with mapping functions | `domain/*`, `schemas/analyze.py`, old `models.py`, `ai/base.py` | `pytest` (contract tests unchanged) |
| 3 | **Service without HTTP:** returns a domain `Analysis`, raises domain errors only | `services/analysis_service.py`, old `service.py` | service unit tests with MockProvider and stubs, no HTTP |
| 4 | **Infrastructure providers:** Gemini (Real), Mock, unavailable providers | `infrastructure/providers/*`, old `ai/*` | provider tests (Gemini with `httpx.MockTransport`) |
| 5 | **API layer + composition root + central error mapping;** `core/config.py`, `core/logging.py`; thin `main.py` | `api/*`, `core/*`, `main.py`, `__main__.py` | contract tests + Swagger check by the student |
| 6 | **Extension: fallback provider** (+ `source` field, config, tests) | `infrastructure/providers/fallback.py`, `api/dependencies.py`, `core/config.py`, `schemas/analyze.py`, tests | tests: primary OK → `ai`; primary fails → `fallback`; fallback off → old errors |
| 7 | **Full scenario + docs:** phone + real Gemini; README, architecture, api-spec, backend README, test report, checklist, ai-instructions | docs | student: Swagger, phone, `git diff` |

Old modules (`app/models.py`, `app/service.py`, `app/errors.py`, `app/ai/*`, `app/config.py`) are removed when their
content has moved; `evaluate_ai.py` and `list_models.py` are updated to the new imports.

## 5. Definition of done

- [ ] The router contains no business logic and no provider/SDK code; the service contains no HTTP or Pydantic.
- [ ] Domain errors are mapped to HTTP in one place (`api/error_handlers.py`).
- [ ] `AnalysisProvider` Protocol with at least two implementations (Gemini = Real, Mock), chosen in the composition root via `Depends`.
- [ ] Provider, model, timeout, key and fallback switch only in `core/config.py`.
- [ ] Contract tests unchanged and green → no regression; the service is tested with MockProvider/stubs without network.
- [ ] Fallback provider works through the provider interface, with tests.
- [ ] The full scenario works on the phone with real Gemini; docs updated.

## 6. Risks

| Risk | Mitigation |
|---|---|
| Hidden behaviour change during the move | Contract tests written **before** and never edited during steps 2–5 |
| Broken imports in scripts (`evaluate_ai.py`, `list_models.py`) | Updated in the step that moves the module; script smoke-run in fake mode |
| Fallback hides real AI problems | Off by default; marked with `source: "fallback"` and a tip prefix; logged as a warning |
