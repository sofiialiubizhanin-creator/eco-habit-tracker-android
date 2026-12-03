# API Specification: EcoHabit

Version: `v1` · Base URL (local): `http://<PC LAN IP>:8000` · Format: JSON, UTF-8

## 1. Scenario

**"Analyze an eco action"**: one user action leads to one useful result.

| # | Where | What happens |
|---|---|---|
| 1 | Mobile | The user types a description, e.g. *"Cycled to university instead of taking the bus"*, optionally enters a **distance in km**, and taps **Analyze**. |
| 2 | Mobile | The app checks the input (text not empty or too long; distance, if entered, a number in 0–200 km), shows **Loading** and sends `POST /api/v1/analyze`. |
| 3 | Backend | FastAPI validates the body with Pydantic. Invalid input → `422` error. |
| 4 | Backend → AI | The backend asks Gemini to classify the action and estimate the CO₂ saved. A given distance is sent as a separate, validated number, and Gemini is told to use it instead of guessing. |
| 5 | Backend | The backend checks Gemini's answer (known category, number in a valid range) and builds the response. |
| 6 | Mobile | The app turns the JSON into its own model and shows **Success**: category, CO₂ saved, tip. |
| 7 | Mobile | On any failure it shows **Error** with a clear message and a **Retry** button. |

**AI function (one, clearly defined):** classify a free-text eco action into a fixed category and
estimate the CO₂ it saved.

## 2. Endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Checks that the service is running. |
| `POST` | `/api/v1/analyze` | Main scenario: analyze an eco action. |
| `POST` | `/api/v1/coach` | Weekly Eco Coach: a plan for this week's unmet goals (Phase 6, [section 6](#6-weekly-eco-coach-post-apiv1coach)). |
| `GET` | `/docs` | Swagger UI (built into FastAPI) for manual testing. |

### 2.1 `GET /health`

Response `200 OK`:

```json
{
  "status": "ok",
  "version": "0.1.0",
  "ai_configured": true
}
```

| Field | Type | Description |
|---|---|---|
| `status` | string | Always `"ok"` when the service is running. |
| `version` | string | Backend version. |
| `ai_configured` | boolean | `false` if the AI key is missing. The service still runs, but `/analyze` returns `503`. |

### 2.2 `POST /api/v1/analyze`

#### Request: `AnalyzeRequest`

Header: `Content-Type: application/json`

| Field | Type | Required | Rules |
|---|---|---|---|
| `text` | string | **yes** | Leading and trailing spaces are trimmed; the result must be 3–500 characters. |
| `distance_km` | number \| null | no | Distance of the action in km: greater than 0, at most 200, finite. Must be a JSON number (not `"5"`, not `true`). Omitted or `null` = no distance. |

No fields other than `text` and `distance_km` are accepted (unknown fields → `422`). The 200 km limit keeps
any realistic CO₂ answer under the 100 kg cap of `co2_saved_kg`.

**The distance field is authoritative.** If the text also contains a distance (e.g. "Cycled 65 km") and it
differs from `distance_km`, the field wins: Gemini reports the distance it based its estimate on (internal
field `distance_used_km`, never returned to the app), and the backend rescales the CO₂ proportionally
(`co2 × distance_km / distance_used_km`, capped at 100 kg). Actions whose estimate does not depend on a distance
(e.g. a shower) are not rescaled. The request contains no personal data,
only the description of the action.

#### Successful response `200 OK`: `AnalyzeResponse`

| Field | Type | Always present | Description |
|---|---|---|---|
| `category` | string (enum) | yes | One of: `transport`, `waste`, `water`, `energy`, `food`, `other`. |
| `is_eco_action` | boolean | yes | `false` if the text doesn't describe an eco-friendly action (e.g. "I watched a movie"). |
| `co2_saved_kg` | number | yes | Estimated CO₂ saved, in kg, from `0.0` to `100.0`, rounded to 2 decimals. `0.0` if `is_eco_action` is `false`. |
| `tip` | string | yes | One short, practical tip (≤ 200 characters), in the language of the input. |
| `processing_time_ms` | integer | yes | Server processing time in milliseconds, used for the AI evaluation report. |
| `transport_mode` | string (enum) \| null | yes | Only for `category: "transport"`: `bicycle`, `walking`, `public_transport`, `carpool` or `other`; `null` otherwise. Asked from the AI and validated by the backend (an unknown value becomes `null`). Used by the app's badges. Added with the Progress feature. |
| `source` | string (enum) | yes | `"ai"`, or `"fallback"` if the AI failed and the fallback provider (enabled with `AI_FALLBACK_ENABLED=true`) gave a rough rule-based estimate; its tip then starts with "Rough estimate (AI unavailable)". Added in Phase 5; clients that don't know it can ignore it. |

## 3. Errors

### 3.1 Common error format (server)

Every error response, whatever the status code, has the same JSON structure:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Text must be between 3 and 500 characters.",
    "details": [
      { "field": "text", "issue": "too_short" }
    ]
  }
}
```

| Field | Type | Description |
|---|---|---|
| `error.code` | string | Stable, machine-readable code (see the table below). |
| `error.message` | string | Human-readable message that can be shown to the user. |
| `error.details` | array \| null | Optional per-field problems (only for validation errors). |

The backend **never** returns stack traces, the API key, or raw AI or library error text.
Those go only to the server log.

### 3.2 Server-side errors

The service raises **domain errors** (no HTTP); `backend/app/api/error_handlers.py` maps them to the codes below in one
table. With `AI_FALLBACK_ENABLED=true`, the AI errors (`AI_*`) are replaced by a `200` fallback answer (`"source": "fallback"`).

| HTTP | `error.code` | When |
|---|---|---|
| 400 | `INVALID_JSON` | The body is not valid JSON. |
| 422 | `VALIDATION_ERROR` | `text` is missing, not a string, too short or too long after trimming; `distance_km` is not a number, ≤ 0, > 200 or not finite (issues `invalid_type`, `too_small`, `too_large`); or there are unknown fields. |
| 404 | `NOT_FOUND` | Unknown path. |
| 405 | `METHOD_NOT_ALLOWED` | Wrong HTTP method (e.g. `GET /api/v1/analyze`). |
| 502 | `AI_BAD_RESPONSE` | The AI answered, but its answer couldn't be parsed or failed the checks. |
| 502 | `AI_ERROR` | The AI service returned an error (e.g. invalid key, service failure). |
| 503 | `AI_NOT_CONFIGURED` | `GEMINI_API_KEY` is not set. |
| 503 | `AI_RATE_LIMITED` | The free-tier quota of the AI service is used up; try again later. |
| 503 | `AI_BUSY` | The AI provider is temporarily overloaded (Gemini 503 "high demand"), even after one automatic retry. |
| 504 | `AI_TIMEOUT` | The AI didn't answer within `AI_TIMEOUT_SECONDS`. |
| other 4xx | `HTTP_ERROR` | Any other HTTP-level error not listed above (generic fallback). |
| 500 | `INTERNAL_ERROR` | Any other unexpected error. Generic message only. |

### 3.3 Mobile-side errors

| App error | Cause | Message shown to the user | Retry |
|---|---|---|---|
| `EmptyInput` | Text is empty or shorter than 3 characters (checked **before** sending, no request is made). | "Please describe your eco action (at least 3 characters)." | – (edit text) |
| `TooLong` | Text is longer than 500 characters (checked before sending). | "Description is too long (max 500 characters)." | – (edit text) |
| `InvalidDistance` | Distance is not a number, ≤ 0 or > 200 km (checked before sending; blank = no distance). | "Distance must be a number greater than 0 and at most 200 km." | – (edit distance) |
| `NoConnection` | Backend unreachable: wrong IP, server off, phone not on the same Wi-Fi. Includes a timeout while **connecting** (e.g. Windows Firewall silently drops the connection). | "Can't reach the server. Check that it is running and you are on the same Wi-Fi." | yes, plus **Save for later** (keeps the request as `WAITING` in the local history) |
| `Timeout` | Connected, but no response within the client read timeout (30 s). | "The server took too long to respond." | yes |
| `Server` | The backend returned a 4xx/5xx with the common error format. | `error.message` from the response. | yes |
| `InvalidResponse` | The response isn't valid JSON, isn't in the expected structure, or the category is unknown. | "Received an unexpected response from the server." | yes |
| `Unknown` | Anything else. | "Something went wrong. Please try again." | yes |

The app never crashes on these errors. It always leaves the **Loading** state and shows **Error**.
None of these errors is stored in the local history; only successful results (`COMPLETE`) and requests kept with
**Save for later** (`WAITING`, no result) are stored ([security.md → Local history](security.md#local-history-phase-4)).

### 3.4 Timeouts

| Where | Value | Configured by |
|---|---|---|
| Backend → Gemini | 20 s in total, including one automatic retry (after 1 s) if Gemini answers 503 | env `AI_TIMEOUT_SECONDS` |
| Mobile → Backend (connect) | 10 s | constant in the app; exceeded → `NoConnection` |
| Mobile → Backend (read) | 30 s | constant in the app; longer than the backend timeout, so the backend's `504` arrives first |

## 4. Examples

### 4.1 Correct request

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Cycled 5 km to university instead of taking the bus"}'
```

Response `200 OK`:

```json
{
  "category": "transport",
  "is_eco_action": true,
  "co2_saved_kg": 0.5,
  "tip": "Try cycling at least three times a week to make it a habit.",
  "processing_time_ms": 1240,
  "source": "ai",
  "transport_mode": "bicycle"
}
```

### 4.2 Incorrect request: empty text

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "   "}'
```

Response `422 Unprocessable Entity`:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Text must be between 3 and 500 characters.",
    "details": [
      { "field": "text", "issue": "too_short" }
    ]
  }
}
```

### 4.3 Correct request with a distance

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Walked to university instead of taking a taxi", "distance_km": 2}'
```

Response `200 OK` (same structure as 4.1; the CO₂ value is based on 2 km).

Invalid distance, e.g. `"distance_km": 0`, gives `422`:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Distance must be a number greater than 0 and at most 200 km.",
    "details": [
      { "field": "distance_km", "issue": "too_small" }
    ]
  }
}
```

*(The IP `192.168.0.105` is only an example. The address used in this project is in [integration.md](integration.md).)*

## 5. Configuration (environment variables, backend)

| Variable | Required | Default | Description |
|---|---|---|---|
| `GEMINI_API_KEY` | yes (for real AI) | – | Free key from Google AI Studio. Never committed. |
| `GEMINI_MODEL` | no | `gemini-3.5-flash-lite` | Gemini model name. |
| `AI_TIMEOUT_SECONDS` | no | `20` | Timeout for one AI call. |
| `AI_MODE` | no | `gemini` | `gemini` = real AI, `fake` = fixed test answer (no key needed). |
| `AI_FALLBACK_ENABLED` | no | `false` | `true`: if the AI fails, answer with a rough rule-based estimate (`"source": "fallback"`) instead of an `AI_*` error. |
| `TEST_SCENARIO` | no | `none` | Only for the mandatory checks: `ai_error` (AI always fails → `502 AI_ERROR`), `invalid_json` (`/analyze` returns 200 with broken JSON). |
| `HOST` / `PORT` | no | `0.0.0.0` / `8000` | Address the server listens on. |

## 6. Weekly Eco Coach: `POST /api/v1/coach`

Phase 6, option B: a separate AI task. The app sends **only this week's aggregated checklist numbers** (no description
texts, no personal data); the backend returns up to 3 concrete actions for the goals that are not done yet.
Design and acceptance criteria: [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md).
AI details: [ai-component.md](ai-component.md#2-weekly-eco-coach).

### 6.1 Request: `CoachRequest`

| Field | Type | Required | Rules |
|---|---|---|---|
| `goals` | array | **yes** | exactly 5 items, each goal once |
| `goals[].goal` | string enum | **yes** | `cycle_or_walk_km`, `plant_meals`, `recycle`, `save_water`, `save_co2_kg` |
| `goals[].current` | number | **yes** | finite, 0 ≤ current ≤ 10 000 |
| `goals[].target` | number | **yes** | finite, 0 < target ≤ 1 000 |
| `language` | string enum | no (default `en`) | `en` or `uk`: language of the suggestions |

Unknown fields → `422`. Example:

```json
{
  "goals": [
    {"goal": "cycle_or_walk_km", "current": 12.5, "target": 20},
    {"goal": "plant_meals", "current": 1, "target": 3},
    {"goal": "recycle", "current": 2, "target": 2},
    {"goal": "save_water", "current": 0, "target": 3},
    {"goal": "save_co2_kg", "current": 3.4, "target": 5}
  ],
  "language": "en"
}
```

### 6.2 Response `200 OK`: `CoachResponse`

| Field | Type | Notes |
|---|---|---|
| `suggestions` | array, 0–3 | ordered by priority; empty when all goals are done |
| `suggestions[].goal` | goal enum | always one of the **unmet** goals (enforced by the backend) |
| `suggestions[].title` | string, ≤ 60 characters | short, e.g. "Bike to university twice" |
| `suggestions[].action` | string, ≤ 200 characters | one concrete step, in the requested language |
| `suggestions[].estimated_co2_kg` | number, 0–20 | rough estimate (shown with "≈") |
| `summary` | string, ≤ 200 characters | one encouraging sentence |
| `all_goals_done` | boolean | `true`: nothing to suggest (no AI call is made) |
| `source` | `"ai"` / `"fallback"` / `"rules"` | `fallback`: rule-based plan after an AI failure (`AI_FALLBACK_ENABLED=true`); `rules`: all goals done, answered without AI |
| `processing_time_ms` | integer | |

There is **no confidence score**: the model doesn't provide a calibrated probability, so none is invented.

```json
{
  "suggestions": [
    {"goal": "save_water", "title": "Shorter showers", "action": "Keep your next three showers under 5 minutes.", "estimated_co2_kg": 0.9},
    {"goal": "cycle_or_walk_km", "title": "Bike to university", "action": "Cycle instead of taking the bus on two days (about 8 km).", "estimated_co2_kg": 1.2},
    {"goal": "plant_meals", "title": "Two plant-based lunches", "action": "Swap meat for beans or lentils in two lunches.", "estimated_co2_kg": 2.0}
  ],
  "summary": "Great progress: water and two lunches will close most of your gaps.",
  "all_goals_done": false,
  "source": "ai",
  "processing_time_ms": 1450
}
```

### 6.3 When there is no result

| Situation | Response |
|---|---|
| All goals done | `200`, `all_goals_done: true`, `suggestions: []`, `source: "rules"`, a congratulation; the AI is not called |
| Invalid request (goal missing or duplicated, value out of range, unknown language) | `422 VALIDATION_ERROR` |
| AI not configured / error / timeout / busy / rate limit | `503` / `502` / `504` with the codes of [section 3.2](#32-server-side-errors), or a fallback plan if enabled |
| AI answer unusable (bad JSON, or no valid suggestion for an unmet goal after the checks) | `502 AI_BAD_RESPONSE`, or a fallback plan if enabled |
| The app can't reach the backend | app error categories of [section 3.3](#33-mobile-side-errors), with Retry |

