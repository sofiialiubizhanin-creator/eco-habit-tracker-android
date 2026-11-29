# Plan A: Without Context

> **Status: rejected.** Kept only as evidence for the comparison ([comparison.md](comparison.md)). Not implemented.

Produced by a fresh helper agent (Claude Code "Plan" agent) that had **no access to the project**
and was told not to use any tools. It received only the task text and the rules below.
The plan is reproduced **unchanged** (only this header was added).

<details>
<summary>Prompt given to the agent</summary>

```
TASK
Add an optional "distance" input to improve the accuracy of CO2-saving estimates in the "analyze an eco action" feature of EcoHabit, a study project consisting of an Android mobile app, a backend API and an AI component. Today the user types a free-text description of an eco action (e.g. "walked to university instead of taking a taxi"), the app sends it to the backend, the AI returns a category, an estimated CO2 saving and a tip, and the app shows the result. The AI has to guess distances, so CO2 estimates are often inaccurate.

Produce an implementation plan containing:
1. Assumptions you make.
2. Small, incremental steps; each step must be independently verifiable.
3. Definition of done (completion criteria).
4. List of files to create or change.
5. Tests and verification scenarios (for the new feature and for the existing functionality).
6. Risks.

RULES (apply to the plan)
- Study project: only free tools, libraries and services; no paid APIs.
- Do not use or suggest company-specific, proprietary or internal tools or skills.
- Never put API keys or other secrets in code or in the git repository.
- Do not collect or send personal, medical or financial data.
- Keep changes minimal; do not add unnecessary features.

CONTEXT CONSTRAINT FOR THIS RUN
You have NO access to the project. Do NOT use any tools at all: no file reads, no searches, no shell commands, no web access. Base the plan only on the description above and general knowledge. Output the plan only, as Markdown.
```

</details>

---

# Implementation Plan: Optional "Distance" Input for Eco-Action Analysis (EcoHabit)

> Note: This plan was produced without inspecting the project. All file/class names and endpoints are assumptions and must be mapped to the real codebase before step 1.

## 1. Assumptions

1. **Architecture:** Android app (Kotlin, MVVM, Retrofit + a JSON converter) → backend REST endpoint (assumed `POST /api/actions/analyze`) → backend builds a prompt, calls an AI component (a free/local LLM or free-tier model), parses a JSON reply, returns `{ category, co2SavedKg, tip }`.
2. **Current request body:** `{ "description": "<text>" }`.
3. **Distance is optional**, single unit **kilometres** (no unit picker in this iteration), sent as a decimal number named `distanceKm`.
4. **Valid range:** `0 < distanceKm ≤ 1000` (anything larger is implausible for a single daily action; configurable).
5. Distance is meaningful mainly for **transport-type actions**; for other actions (e.g. "turned off the lights") the AI is instructed to ignore it. Distance is never required.
6. Distance is **manually typed** by the user. **No GPS/location data is collected.** Distance is not personal data in this context and is not stored with any identity beyond what the app already stores.
7. Backward compatibility is required: older app versions that do not send `distanceKm` must keep working unchanged.
8. AI credentials (if any) are already supplied via environment variables / local config excluded from git; this plan does not change that.
9. Existing test setup: JUnit on Android and backend (or pytest/Jest depending on stack), possibly Espresso/Compose UI tests. All free.
10. Optional deterministic CO2 calculation can be done on the backend using **free, public average emission factors** (e.g. UK DEFRA/DESNZ GHG conversion factors or EEA averages) stored as a small constant table — this is optional to keep changes minimal (see Step 6).

## 2. Incremental Steps (each independently verifiable)

### Step 0 — Baseline
- Run existing backend and Android unit tests; record results.
- Capture 3–5 sample requests/responses (one transport, one non-transport) as a manual regression baseline.
- **Verify:** all existing tests green; baseline samples saved in test resources/PR description (no personal data).

### Step 1 — Backend: accept optional `distanceKm` in the request model
- Add nullable `distanceKm` to the request DTO.
- Validation: if present, must be a finite number, `> 0` and `≤ 1000`; otherwise return `400` with a clear message.
- **Verify:** unit/controller tests: request without distance → 200 as before; with `5` → 200; with `0`, `-3`, `5000`, `"abc"`, `NaN/Infinity` → 400.

### Step 2 — Backend: pass distance to the AI prompt
- Modify the prompt builder: when `distanceKm` is present, append a line such as: *"The user reports a distance of X km. Use this exact distance if relevant to the action; ignore it if the action is not distance-based."*
- When absent, the prompt is **byte-for-byte unchanged**.
- Insert distance only as a **formatted number** (never raw user text) to limit prompt-injection risk.
- **Verify:** unit tests on the prompt builder: snapshot without distance equals the old prompt; with distance contains `"5.0 km"` (or locale-independent `"5 km"`).

### Step 3 — Backend: response compatibility and AI output validation
- Keep the response schema unchanged. Optionally add `distanceUsedKm` (nullable) echo so the UI can show "based on 5 km" (only additive change; skip if not wanted).
- Keep/add sanity checks on the AI result (CO2 ≥ 0, cap at a plausible maximum).
- **Verify:** service tests with a mocked AI client: when distance is given, the mock receives a prompt containing it; response maps correctly.

### Step 4 — Android: data layer
- Add nullable `distanceKm: Double?` to the Retrofit request model; configure the serializer to omit nulls (or confirm the backend accepts `null`).
- Pass it through Repository → UseCase → ViewModel (default `null` to keep the existing call signature).
- **Verify:** Android unit tests: ViewModel/Repository sends `distanceKm = null` when the field is empty and `2.5` when filled (JSON serialization test with MockWebServer, which is free/OkHttp).

### Step 5 — Android: UI
- Add one optional numeric field below the description: label e.g. "Distance (km, optional)".
  - Input type: decimal number.
  - Accept both `,` and `.` as decimal separator (device locale).
  - Inline error for invalid/out-of-range values; disable submit or block send.
  - Use string resources for all labels/errors (no hardcoded text).
- Optionally show "Estimate based on X km" in the result when distance was used.
- **Verify:** manual test on emulator; UI test (if a UI test framework already exists): empty field → request without distance; `3,5` → sends `3.5`; `-1` → error shown, no request.

### Step 6 (optional) — Deterministic CO2 for transport actions
Only if the team wants more accuracy than prompting alone:
- If the AI category is transport-related **and** distance exists, backend computes `saving = distance × (baselineFactor − chosenModeFactor)` from a small constant table; otherwise keep the AI value if modes can't be reliably identified.
- **Verify:** pure-function unit tests with known numbers (e.g. 5 km car vs walking ≈ 5 × 0.17 ≈ 0.85 kg using the documented factor; test cites the factor source).
- If this adds too much scope, skip it — steps 1–5 already satisfy the goal.

### Step 7 — Documentation
- Update API docs (README/OpenAPI spec) with the new optional field, unit, range and examples.
- Update app user-facing help text if any exists.
- **Verify:** review shows docs match the implementation.

## 3. Definition of Done

- [ ] User can optionally enter a distance in km on the analyze screen; leaving it empty behaves exactly as before.
- [ ] Invalid input (negative, zero, non-numeric, too large) is rejected on the client with a localized message and on the server with `400`.
- [ ] The backend includes the distance in the AI prompt only when provided; the prompt is unchanged when absent.
- [ ] For transport actions, providing a distance yields CO2 estimates that scale roughly proportionally with distance (manual check: same description with 2 km vs 20 km shows a clearly proportional difference).
- [ ] Old clients (no `distanceKm`) still receive `200` with the same schema.
- [ ] All new and existing unit tests pass on backend and Android; the app builds without new warnings/lint errors.
- [ ] No new dependencies except free/open-source ones if strictly needed (none expected).
- [ ] No secrets in code/git; no location or other personal data collected.
- [ ] API documentation updated.

## 4. Files to Create or Change (names are assumptions — map to real ones)

**Backend**
- Change: `AnalyzeActionRequest` (DTO/schema) — add optional `distanceKm` + validation.
- Change: analyze controller/route handler — pass distance through; map validation errors to 400.
- Change: `ActionAnalysisService` / AI service — forward distance to the prompt builder.
- Change: `PromptBuilder` / prompt template — conditional distance line.
- Change (optional): `AnalyzeActionResponse` — nullable `distanceUsedKm`.
- Create (optional, Step 6): `EmissionFactors` (constant table with source comments), `Co2Calculator`.
- Create/Change tests: request validation tests, prompt builder tests, service tests with mocked AI client, (optional) calculator tests.
- Change: `README.md` / `openapi.yaml`.

**Android**
- Change: `AnalyzeActionRequest.kt` (network model).
- Change: `EcoActionApi.kt` (Retrofit interface), only if the signature changes.
- Change: `EcoActionRepository.kt`.
- Change: `AnalyzeActionViewModel.kt` — distance input state, parsing, validation.
- Change: analyze screen layout (`fragment_analyze_action.xml` or Compose screen file) — distance field + optional "based on X km" label.
- Change: `res/values/strings.xml` (+ other locale files if present) — label, hint, error messages.
- Create/Change tests: `AnalyzeActionViewModelTest.kt`, repository/API test with MockWebServer, (optional) UI test.

**AI component** (if a separate module)
- Change: prompt template/system prompt file — instructions on using the provided distance.

## 5. Tests and Verification Scenarios

### New feature — automated
1. Backend validation: absent → 200; `0.1`, `5`, `1000` → 200; `0`, `-1`, `1000.01`, `"abc"`, `null` (if nulls are sent) → 400 / treated as absent for `null`.
2. Prompt builder: no distance → output equals stored baseline snapshot; with distance → includes formatted distance line; number formatting is locale-independent (`3.5`, not `3,5`).
3. Service: mocked AI client receives the prompt with distance; result mapped unchanged.
4. Android ViewModel parsing: `""` → null; `"3.5"`, `"3,5"` → 3.5; `" 2 "` → 2.0; `"-1"`, `"0"`, `"abc"`, `"100000"` → error state, repository not called.
5. Android network layer (MockWebServer): request body contains `"distanceKm":3.5` when set; no key (or null) when not set.
6. (Optional) Calculator: known inputs → expected outputs within a small tolerance; non-transport category with distance → AI value untouched.

### New feature — manual / end-to-end
- "Walked to university instead of taking a taxi" + 2 km, then + 20 km → CO2 scales roughly ×10.
- "Cycled to work instead of driving" + 8 km → transport category, plausible CO2 (order of 1–2 kg).
- "Turned off lights for the evening" + 5 km → distance ignored; result similar to the no-distance run.
- Device rotation/backgrounding keeps the entered distance and description (if the existing screen preserves state).
- Device locale set to Ukrainian/German (decimal comma) → `3,5` accepted.
- Network error with distance entered → existing error handling unchanged.

### Existing functionality (regression)
- Analyze without distance: same category/tip/CO2 range as the Step 0 baseline (AI output varies — compare plausibility, not exact equality).
- Old app build / raw request without `distanceKm` → 200.
- Existing validation (empty description, too-long description) behaves the same.
- Existing history/saved actions (if any) still display, including those saved before this change.
- Full existing backend and Android test suites pass.

## 6. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| AI ignores or misuses the distance (e.g. doubles it as round trip) | Estimates still inaccurate | Explicit prompt wording ("use exactly X km one way, do not multiply"); manual checks; optional deterministic calculation (Step 6). |
| Prompt injection via the distance field | AI manipulation | Accept and forward only a validated number, never raw text. |
| Locale decimal separators (`3,5`) | Valid input rejected or mis-parsed | Normalize separators on the client; locale-independent formatting on the server/prompt; tests. |
| Unit confusion (miles vs km) | Wrong estimates | Explicit "km" in label/hint; single unit in this iteration. |
| Breaking older clients | Production regression | Field optional; response schema compatible; regression test without the field. |
| Emission factors (optional Step 6) outdated or country-dependent | Biased/rough estimates | Use documented public averages with source comments; label results as estimates. |
| Non-deterministic AI output makes tests flaky | Unreliable CI | Mock the AI in automated tests; only plausibility checks in manual tests. |
| Scope creep (GPS, maps, unit pickers, trip types) | Delays, privacy concerns | Explicitly out of scope; no location collection. |
| Free AI tier rate limits during manual testing | Testing blocked | Keep manual E2E runs few; rely on mocked tests; use a local free model if available. |

### Critical Files for Implementation (assumed names — map to real project)
- Backend: analyze request DTO/schema (e.g. `AnalyzeActionRequest`)
- Backend: AI prompt builder / prompt template (e.g. `PromptBuilder`)
- Android: `AnalyzeActionViewModel.kt`
- Android: analyze screen layout/Compose file + `res/values/strings.xml`
- Android: network request model `AnalyzeActionRequest.kt`
