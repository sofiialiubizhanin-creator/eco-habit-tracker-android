# Requirements: EcoHabit

Status after Phase 6. ✅ = implemented and verified; "partly" = the rest is listed in [architecture.md → Not implemented](architecture.md#not-implemented-possible-extensions).

## Functional requirements

| # | Requirement | Status | Details |
|---|---|---|---|
| 1 | **AI analysis of eco actions.** The user describes an eco action in free text; the backend uses AI to return the category (Transport, Waste, Water, Energy, Food or Other), whether it is an eco action, the estimated CO₂ saved (kg) and a short tip. | ✅ Phase 2 | [api-spec.md](api-spec.md) |
| 2 | **Optional distance.** The user can enter a distance in km to make the CO₂ estimate more accurate; the distance field overrides a distance written in the text. | ✅ Phase 3 | [api-spec.md, §2.2](api-spec.md#22-post-apiv1analyze), [plans/plan-b-with-knowledge-base.md](plans/plan-b-with-knowledge-base.md) |
| 3 | **Result and status display.** Separate states: start, loading, success, error; on an error a clear message and **Retry** without restarting the app. | ✅ Phase 2 | [test-report.md](test-report.md) |
| 4 | **Input validation.** Empty or too-long text and invalid distances are rejected in the app before sending, and by the backend with a clear HTTP error. | ✅ Phase 2–3 | [api-spec.md, §3](api-spec.md#3-errors) |
| 5 | **Backend health check.** `GET /health`. | ✅ Phase 2 | [api-spec.md, §2.1](api-spec.md#21-get-health) |
| 6 | **Local history.** Each successful result is saved on the phone (text, distance, result, date/time); a History tab lists it newest first, shows details, and allows deleting one record or clearing all with confirmation. Records survive an app restart. | ✅ Phase 4 | [plans/phase4-history-plan.md](plans/phase4-history-plan.md), [test-report.md → Phase 4](test-report.md#phase-4-local-history) |
| 6a | **Waiting requests.** When the backend can't be reached, the request can be saved as **waiting** and sent manually later; on success it gets the result and becomes complete; it can't be sent twice at the same time. | ✅ Phase 4 (Advanced) | [plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md), [test-report.md → Advanced](test-report.md#phase-4-advanced-waiting-requests) |
| 6b | **Weekly Eco Coach.** On request, up to 3 concrete AI suggestions for the unmet weekly goals, with estimated CO₂ savings, in English or Ukrainian; only aggregated numbers are sent. | ✅ Phase 6 | [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md), [coach-evaluation.md](coach-evaluation.md) |
| 7 | **Impact statistics.** CO₂ saved this week (checklist) and in total (CO₂ Hero badge); per-day/month totals not shown. | ✅ partly (extra feature) | [plans/progress-badges-plan.md](plans/progress-badges-plan.md) |
| 8 | **Goals and reminders.** A fixed weekly checklist with 5 goals that ticks itself from the history, and 8 badges for long-term achievements; daily reminder notifications are not implemented. | ✅ partly (extra feature) | [plans/progress-badges-plan.md](plans/progress-badges-plan.md), [test-report.md → Progress](test-report.md#progress-weekly-checklist-and-badges) |

## Non-functional requirements

- Free: open-source libraries and the free tier of the Gemini API only.
- Android 7.0+ (API 24+), tested on a physical device (Xiaomi, Android 13).
- The backend runs locally on a PC; the phone reaches it over the same Wi-Fi by the PC's LAN IP address.
- Material 3 design.

## Security and data requirements

- The Gemini API key is stored only in a backend environment variable (`.env` is in `.gitignore`),
  never in the app or the git repository.
- No personal, medical or financial data is collected; only the action description and an optional distance are sent.
- The backend never returns stack traces or internal details; errors use a stable JSON format.
- The app requests only the `INTERNET` permission.
- The local history stores only successful results and waiting requests (text + distance, no result), never error messages, keys or device identifiers;
  the user can delete single records or the whole history. Details: [security.md](security.md).

## Unfinished features

Daily/monthly statistics, streaks, daily reminders, user-chosen goals, authentication/HTTPS/rate limiting for the
backend. Details and risks: [known-limitations.md](known-limitations.md).

## Definition of done (for every feature)

- Behaviour matches the plan and [api-spec.md](api-spec.md); invalid input and AI/network failures give controlled errors.
- Backend tests (`python -m pytest`) and Android unit tests pass; new behaviour has tests ([testing.md](testing.md)).
- The manual checks on the physical phone pass and are recorded in [test-report.md](test-report.md).
- No secrets or personal data in code, docs or commits; docs and [requirements-checklist.md](requirements-checklist.md) updated.
