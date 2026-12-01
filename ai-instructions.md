# AI Instructions: rules for coding agents in this repository

These rules apply to any AI coding agent (e.g. Claude Code) working on EcoHabit. They summarize how the
project was built in Phases 2–6 and what the student expects. [CLAUDE.md](CLAUDE.md) points here.

## 1. Read before you change anything

1. Read the knowledge base first: [README.md](README.md), [docs/architecture.md](docs/architecture.md),
   [docs/api-spec.md](docs/api-spec.md), and the documents relevant to the task
   ([docs/integration.md](docs/integration.md), [docs/test-report.md](docs/test-report.md),
   [docs/security.md](docs/security.md), [docs/ai-evaluation.md](docs/ai-evaluation.md), [docs/ai-component.md](docs/ai-component.md),
   [backend/README.md](backend/README.md)). Short Ukrainian summaries: [docs/project-overview.md](docs/project-overview.md),
   [docs/known-limitations.md](docs/known-limitations.md), [docs/decisions.md](docs/decisions.md).
2. Then read the source files you will touch, and their tests.
3. Never read or print `backend/.env` (API key) or `android/local.properties` (local address); use
   `backend/.env.example` to learn the settings.

## 2. Plan, then wait for approval

Before writing code, give the student:
- a short plan of **small steps**, each independently verifiable;
- a **definition of done** (completion criteria);
- the **list of files** to create or change, and any **new dependencies** (with versions and why).

Ask before any decision that changes behaviour, scope, the API contract or dependencies. The student
removes unnecessary changes from the plan. Plans for larger tasks are saved in [docs/plans/](docs/plans/).

## 3. Implement in small, verified steps

- One step = one commit with a clear message. Show the `git diff` summary and the new dependencies
  **before** committing; commit and push only after the student says so.
- Every commit must build. If a change in one layer breaks another (e.g. a new error type and the
  screen's exhaustive `when`), fix it in the same step.
- Run the tests after each step: `python -m pytest` in `backend/`; Android unit tests in `android/app/src/test/`.
  Say honestly what could not be run (e.g. Compose screens or Room only compile in Android Studio).
- The student checks each step on the PC and the physical phone; don't claim something works on the
  device before the student confirms it.

## 4. Keep the system consistent

- **API contract:** `backend/app/schemas/analyze.py`, `coach.py` ↔ `android/.../data/remote/AnalyzeDtos.kt`, `CoachDtos.kt` ↔
  `docs/api-spec.md` (and its summary `docs/api-contract.md`) must always match (snake_case JSON). `backend/tests/test_contract.py` fixes the HTTP behaviour: change it only on
  purpose, together with the spec.
- **Backend layers** ([docs/architecture.md](docs/architecture.md#backend-layers)): routes only map schema → service →
  schema; the service uses only the domain and the `AnalysisProvider` interface (no FastAPI, Pydantic or HTTP codes);
  only `infrastructure/providers/gemini.py` knows Gemini; providers are chosen only in `api/dependencies.py`;
  domain errors are mapped to HTTP only in `api/error_handlers.py`; settings are read only in `core/config.py`. Errors use the common format `{"error": {code, message, details}}`.
- **Mirrored limits:** text 3–500 characters (`TEXT_MIN/MAX_LENGTH` ↔ `InputRules`); distance 0 < d ≤ 200 km
  (`DISTANCE_MAX_KM` ↔ `InputRules.MAX_DISTANCE_KM`, coupled with `CO2_MAX_KG = 100`).
- **AI output is untrusted:** the backend validates every answer (`AnalysisService`). Prompt rules are not
  guarantees; enforce important rules in code (example: the distance override, `distance_used_km` rescaling).
- **History:** save only `AnalysisOutcome.Success` as `COMPLETE`; a request is stored as `WAITING` only via
  "Save for later" after `NoConnection`, and becomes `COMPLETE` only through `completeWaiting` (never overwrite a
  completed record); never store errors, keys, addresses or device data; completed records are historic (never
  re-analyzed); deleting always needs a confirmation. Schema changes need a Room migration that keeps existing data.
- **Progress:** the checklist and badges are calculated from `COMPLETE` records only (`domain/progress/`, pure Kotlin,
  unit-tested); they are not stored. Kilometres come from the distance field and `transport_mode`.
- **Weekly Eco Coach:** send only the 5 goal numbers and the language (never texts or history); keep the three
  steps of `CoachService` separate (prepare → invoke → transform); suggestions are only for unmet goals (enforced
  in `transform_plan`); no AI call when all goals are done; no invented confidence scores.
- Update the docs, the test report, [docs/requirements-checklist.md](docs/requirements-checklist.md) and, if affected,
  [docs/known-limitations.md](docs/known-limitations.md) and [docs/decisions.md](docs/decisions.md) when behaviour changes.

## 5. Security and data

- Never put API keys, tokens or passwords in code, docs, commits or logs. The Gemini key lives only in `backend/.env`.
- No personal, medical or financial data; only synthetic examples in tests, docs and demonstrations.
- The backend never returns stack traces or raw provider errors to the client.
- Request only the Android permissions the scenario needs (currently `INTERNET`).
- Before publishing, scan the diff (and, when needed, the git history) for secrets.

## 6. Tools and cost

- **Only free tools, libraries and services** (study project): Gemini free tier, open-source libraries.
- **No company-specific, proprietary or internal tools or skills**; only standard agent tools.
- Prefer existing dependencies; add a new one only with a reason and the student's approval.
  Use versions that are released and compatible (AGP 9 / Kotlin 2.2 / KSP 2.3.x).

## 7. Record the work

- Append every prompt from the student to [PROMPTS.md](PROMPTS.md) **verbatim** (replace personal data such as
  user names in paths with `<user>`), with the decisions taken and a short result.
- Keep messages to the student short and concrete: what changed, how to verify it, what is still open.
