# Test Report: Mandatory Checks

Environment: physical Android phone + backend on Windows PC (`http://192.168.1.105:8000`),
AI `gemini-3.5-flash-lite`. Setup and start-up: [integration.md](integration.md).

Each check was done **manually on the phone** and is also covered by **automated tests**.

## How to prepare the special cases

Some failures must be provoked on purpose. Change `backend/.env`, then restart the backend
(Ctrl+C, `python -m app`):

| Check | Backend setting |
|---|---|
| 3. Backend unavailable | Stop the backend (Ctrl+C). |
| 4. AI returned an error | `TEST_SCENARIO=ai_error` |
| 5. Incorrect JSON | `TEST_SCENARIO=invalid_json` |
| All others | `TEST_SCENARIO=none`, `AI_MODE=gemini` |

**After the checks, set `TEST_SCENARIO=none` again.**

## Results

| # | Check | Steps on the phone | Expected | Actual | Result |
|---|---|---|---|---|---|
| 1 | **Correct data** | Type "Cycled 5 km to university instead of taking the bus" → Analyze | Loading, then green card: Transport, CO₂ > 0, tip. Backend log: `200 OK` | As expected: loading, then result card with category, CO₂ and tip | ✅ |
| 2 | **Empty data** | Leave the field empty (or type "ab") → Analyze | Red card immediately: "Please describe your eco action (at least 3 characters)." No Retry button. **No request** in the backend log | As expected: error message shown immediately, no request sent | ✅ |
| 3 | **Backend unavailable** | Backend stopped → type text → Analyze, then Retry | Loading ends (≤ ~10 s), red card "Can't reach the server…" with **Retry**. App does not freeze or crash | After rebuilding the app with the step 8 fix: loading ended after ~10 s, red card "Can't reach the server…" + Retry; Retry repeats the check. No crash | ✅ |
| 4 | **AI returned an error** | `TEST_SCENARIO=ai_error` → Analyze | Red card "AI service is temporarily unavailable. Please try again." + Retry. No technical details on screen. Backend log shows the real reason. Backend answers `502` | As expected: red card with the safe message and Retry, no technical details | ✅ |
| 5 | **Incorrect JSON** | `TEST_SCENARIO=invalid_json` → Analyze | App **does not crash**: red card "Received an unexpected response from the server." + Retry | As expected: no crash, red card "Received an unexpected response from the server." + Retry | ✅ |
| 6 | **Repeated request** | Normal mode. Analyze "Cycled to work", then change the text to "Took a 5-minute shower instead of a bath" → Analyze. Also: after check 3, start the backend and tap Retry | Each time the new result replaces the old one (Transport → Water); after Retry the result appears. **No app restart** | As expected: each new request shows the new result without restarting the app | ✅ |

Date: 2026-11-29. Backend tests: 61 passed.

**Note on check 3:** the first run used an app built before the step 8 fix and showed
"The server took too long to respond." (Windows Firewall silently drops the connection, so the phone
gets a 10 s *connect* timeout). After rebuilding with the fix, the app shows the correct
"Can't reach the server…" message.

## Automated tests covering the same checks

| # | Backend (`backend/tests/`, pytest) | Android (`android/app/src/test/`, JUnit) |
|---|---|---|
| 1 | `test_analyze_success_fake_mode`, `test_endpoint_with_gemini` | `success_mapsJsonToDomainModel_andSendsTrimmedText`, `analyze_showsLoadingThenSuccess` |
| 2 | `test_validation_errors` (empty, spaces, too short/long, missing, wrong type) | `emptyInput_isRejectedWithoutRequest`, `tooLongInput_isRejectedWithoutRequest`, `inputErrors_cannotBeRetried` |
| 3 | – | `serverDown_givesNoConnection`, `connectTimeout_isNoConnection`, `noAnswer_givesTimeout` |
| 4 | `test_ai_errors_are_controlled`, `test_scenario_ai_error_is_controlled`, `test_unexpected_error_hides_details`, `test_endpoint_gemini_busy_is_503` | `serverError_readsCodeAndMessage`, `serverError_withNonJsonBody_stillGivesServerError` |
| 5 | `test_invalid_json` (broken request → `400`), `test_scenario_invalid_json_returns_broken_body` | `invalidJson_givesInvalidResponse`, `missingField_givesInvalidResponse`, `wrongType_givesInvalidResponse`, `unknownCategory_givesInvalidResponse` |
| 6 | – | `repeatedRequest_afterError_returnsNewResult`, `analyze_showsError_andRetryShowsNewResult`, `repeatedAnalyze_withNewText_showsNewResult`, `secondTapWhileLoading_isIgnored` |

Totals at the end of Phase 2: backend **61** tests, Android **22** unit tests.

---

# Phase 3: Distance Field

Optional `distance_km` (0 < d ≤ 200 km), implemented by [Plan B](plans/plan-b-with-knowledge-base.md).
Physical phone + backend with real Gemini (`gemini-3.5-flash-lite`).

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| D1 | Request without distance unchanged | Swagger: `{"text": "Walked to university"}` | `200`, same fields as before | ✅ (prompt 57) |
| D2 | Valid distance accepted | Swagger: `"distance_km": 2` | `200` | ✅ (prompt 57) |
| D3 | Invalid distance rejected | Swagger: `"distance_km": 0` / `"5"`; app: "abc", "0", "500" | `422 too_small` / `invalid_type`; in the app a red card without Retry, no request | ✅ (prompts 57, H6b) |
| D4 | **Distance in the field overrides the text** | Text "Cycled 65 km instead of driving" with field 5 vs 150 | Different CO₂, following the field | ❌ at first: Gemini followed the text (prompt 59). ✅ after the fix: Gemini reports `distance_used_km`, the backend rescales CO₂ (prompts 60–61) |
| D5 | Comma decimal | App: "2,5" | Accepted as 2.5 | ✅ (unit test `distance_isSentAsNumber_commaAccepted`) |

**Lesson:** the instruction "the field overrides the text" in the system prompt was not enough for the model;
only a real end-to-end test revealed it, and the fix had to be enforced in code (see [comparison.md](plans/comparison.md#lessons-from-the-implementation)).

Automated tests added in Phase 3: backend `test_distance_*`, `test_fake_ai_uses_distance_for_transport`,
`test_distance_field_overrides_ai_distance` (9 cases), `test_rescaling_happens_before_range_check`, Gemini request/answer tests;
Android `distance_isSentAsNumber_commaAccepted`, `blankDistance_isOmitted`, `invalidDistance_isRejectedWithoutRequest`,
`textErrorWins_overDistanceError`, `maxDistance_isAccepted`, `analyze_passesDistanceToRepository`, `retry_reusesDistance`,
`invalidDistance_cannotBeRetried`. AI quality with distance: cases 10–13 in [ai-evaluation.md](ai-evaluation.md).

Totals at the end of Phase 3: backend **93** tests, Android **30** unit tests.

---

# Phase 4: Local History

Physical phone (Xiaomi, Android 13), backend `http://192.168.1.105:8000`, `AI_MODE=gemini`, `gemini-3.5-flash-lite`.
Use **synthetic texts only** (like the examples below), never personal data.

## How to prepare

- Start with an empty history: History tab → **Clear all** → Delete.
- `TEST_SCENARIO=none` unless a check says otherwise; restart the backend after each `.env` change.

## Results

| # | Check | Steps on the phone | Expected | Actual | Result |
|---|---|---|---|---|---|
| H1 | **Empty history** | Open the History tab with no records | Text "No saved results yet…", no list, no "Clear all" | As expected | ✅ |
| H2 | **Success is saved** | Analyze "Walked to university instead of taking a taxi", distance 2 → open History | Result card shows "✓ Saved to history"; History lists it at the top with category, CO₂, short text, date/time, "Complete" | As expected | ✅ |
| H3 | **Newest first, repeated requests** | Analyze "Took a 5-minute shower instead of a bath", then analyze the **same** text again | Two separate records; the newest is at the top; earlier records unchanged | As expected | ✅ |
| H4 | **Long text is shortened** | Analyze a text of ~150 characters, e.g. "Today I walked to university instead of taking a taxi, then sorted plastic and paper for recycling and took a short shower instead of a bath" | List: one line ending with "…" (max 60 characters); details: the full text | As expected | ✅ |
| H5 | **Details** | Tap a record | Full text, distance (or "No distance entered"), category, CO₂, tip, processing time, date/time, status, note "saved result … not analyzed again"; phone **Back** returns to the list | As expected | ✅ |
| H6 | **Failures are not saved** | a) empty text; b) distance "abc"; c) backend stopped; d) `TEST_SCENARIO=ai_error`; e) `TEST_SCENARIO=invalid_json` → each time Analyze, then open History | Red error card each time; **no new record** in History | As expected | ✅ |
| H7 | **Delete one, with confirmation** | Open a record → Delete this record → **Cancel**; then again → **Delete** | Cancel: record stays. Delete: record disappears, back on the list | As expected | ✅ |
| H8 | **Persistence after restart** | Close the app completely (swipe it away from recent apps), reopen, open History | All records still there, same order and values; deleted record still gone | As expected | ✅ |
| H9 | **Historic records don't change** | Note the CO₂ of an old record, analyze the same text again, open the old record | Old record shows its original values; the new analysis is a separate record | As expected | ✅ |
| H10 | **Clear all, with confirmation** | History → Clear all → **Cancel**; then Clear all → **Delete**; then restart the app | Cancel: nothing changes. Delete: empty state. After restart: still empty | As expected | ✅ |
| H11 | **Main scenario not degraded** | Repeat the 6 mandatory checks of Lab 2 (top of this file) | Same results as before; only addition: "✓ Saved to history" on success | As expected | ✅ |

Date: 2026-11-30. All 11 checks passed (reported by the student after running them on the phone). `TEST_SCENARIO` reset to `none` afterwards.

## What is stored on the phone and how to delete it

- Stored, per **successful** analysis only: the description text, the optional distance, category, eco yes/no, CO₂,
  tip, processing time, date/time received and status `COMPLETE`, in the app's private database `ecohabit.db`.
- **Not stored:** error messages, HTTP codes, server address, API keys or tokens, raw JSON, device or user identifiers.
- Delete: one record (details → Delete this record), everything (History → Clear all), or uninstall the app /
  Android Settings → Apps → EcoHabit → Storage → Clear data.

## Automated tests (Phase 4)

| Area | Tests |
|---|---|
| Room DAO (instrumented, on a phone) | `HistoryDaoTest` (5): all fields, newest first, empty, delete one, delete all. **Could not run on the student's Xiaomi phone**: MIUI blocks installing test APKs with the "grant permissions" flag (`INSTALL_GRANT_RUNTIME_PERMISSIONS`) even with "Install via USB" enabled. Covered instead by the manual checks H2–H10. |
| Repository and mapping | `RoomHistoryRepositoryTest` (7) |
| Save only on success | `AnalyzeViewModelTest`: `success_isSavedWithTrimmedTextDistanceResultAndTime`, `success_withoutDistance_savesNullDistance`, `failures_areNeverSaved` (8 error types), `repeatedSuccesses_createSeparateRecords`, `saveFailure_stillShowsResult_andDoesNotCrash` |
| History list, details, deleting | `HistoryViewModelTest` (6): loading/empty/content, open/close, missing record, delete needs confirmation, cancel keeps everything, clear all needs confirmation |
| Shortening and formatting | `ShortenForListTest` (5) |

Totals after Phase 4 Basic: backend **93** tests, Android **53** unit tests (+ 5 instrumented).

---

# Phase 4 Advanced: Waiting Requests

Plan: [plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md). Same phone and backend as above, synthetic texts only.
"No connection" = the backend can't be reached (stop it with Ctrl+C, or turn off the phone's Wi-Fi).

| # | Check | Steps | Expected | Actual | Result |
|---|---|---|---|---|---|
| W1 | **Save for later** | Backend stopped → Analyze "Cycled to work instead of driving", distance 8 → **Save for later** → History | Card: "Saved as waiting…"; History: ⏳ Waiting, "not sent yet", no CO₂, status Waiting; details: no result, only the note | As expected | ✅ |
| W2 | **No duplicate** | Same text and distance again → Analyze → Save for later | "Already waiting in History"; still one waiting record | As expected | ✅ |
| W3 | **Send without connection** | Backend still stopped → **Send now** | "Not sent: Can't reach the server…"; record still Waiting; Send available again | As expected | ✅ |
| W4 | **Send after recovery** | Start the backend → **Send now** | "✓ Sent…"; record shows category and CO₂, status Complete, new time, moved to the top | As expected | ✅ |
| W5 | **Double sending blocked** | Save a new waiting request; backend running; tap **Send now** several times quickly | Button disabled ("Sending…"); exactly **one** `POST /api/v1/analyze` in the backend log; one result | As expected | ✅ |
| W6 | **Waiting survives restart** | Save a waiting request → close the app completely → reopen → History | The waiting record is still there and can be sent | As expected | ✅ |
| W7 | **Delete / clear include waiting** | Delete a waiting record (Cancel, then Delete); Clear all | Confirmation required; waiting records removed like complete ones | As expected | ✅ |
| W8 | **Only connection errors offer it** | Backend running: `TEST_SCENARIO=ai_error`; invalid input (empty text, distance "abc") | Error card **without** Save for later | As expected | ✅ |
| W9 | **Regression** | Repeat H1–H11 (Basic history) and the 6 Lab 2 checks | Same results as before | As expected | ✅ |

Date: 2026-11-30. All 9 checks passed (reported by the student after running them on the phone).

## What is stored for a waiting request

Only the description text, the optional distance, the time it was saved and the status `WAITING`.
No result, no error message, no HTTP code. After a successful send the same record gets the result and becomes `COMPLETE`.
It is deleted like any other record.

## Automated tests (Phase 4 Advanced)

| Area | Tests |
|---|---|
| Migration v1 → v2 | SQL checked on a real SQLite database (see [PROMPTS.md](../PROMPTS.md), prompt 85); manual check on the phone: existing history kept (prompt 87) |
| Repository | `waitingRow_isShownAsWaiting_withoutResult`, `completeStatusWithoutResult_isNeverShownAsComplete`, `completeWaiting_onlyOnce_andNeverOverwritesComplete`, `addWaiting_savesWaitingWithoutResult_andNoDuplicates`, `completeWaiting_turnsWaitingIntoComplete_onlyOnce` |
| Save for later | `AnalyzeViewModelTest`: `noConnection_canBeSavedForLater_asWaiting`, `otherErrors_cannotBeSavedForLater`, `sameRequestTwice_isNotDuplicated`, `doubleTap_savesOnce`, `saveForLaterFailure_isShown_noCrash` |
| Sending | `HistoryViewModelTest`: `send_success_completesRecord_withNewTime`, `send_failure_keepsWaiting_andCanBeRetried`, `doubleTap_sendsOnlyOnce`, `send_completeRecord_doesNothing`, `differentRecords_canBeSentAtTheSameTime` |

Totals after Phase 4 Advanced: backend **93** tests, Android **69** unit tests (+ 5 instrumented).

---

# Phase 5: Backend Refactoring

Scenario "Analyze an eco action" (`POST /api/v1/analyze`), option B. Plan:
[plans/phase5-backend-refactoring-plan.md](plans/phase5-backend-refactoring-plan.md).

## No regression

`backend/tests/test_contract.py` (23 HTTP-only tests: success values, all request errors, all AI errors with exact
codes and messages, test scenarios) was written **before** the refactoring (step 1) and **not changed** in steps 2–5,
while the code was moved into `api/`, `schemas/`, `domain/`, `services/`, `infrastructure/` and `core/`. It stayed green
after every step. Step 6 extended the contract on purpose (field `source`, 3 fallback tests → 26 contract tests).

## Results

| # | Check | How | Result |
|---|---|---|---|
| R1 | All backend tests | `python -m pytest` after each step (116 → 125 → 131 → 131 → 143) | ✅ (student, prompts 98–106) |
| R2 | API unchanged during steps 2–5 | Contract tests unchanged and green; Swagger paths unchanged | ✅ |
| R3 | Main scenario from the phone, real Gemini | Analyze with `TEST_SCENARIO=none` | ✅ (prompt 108) |
| R4 | Fallback provider | `AI_FALLBACK_ENABLED=true`, `TEST_SCENARIO=ai_error` → Analyze from the phone | ✅ `200`, tip "Rough estimate (AI unavailable)…" (prompt 107) |
| R5 | Fallback off | `AI_FALLBACK_ENABLED=false`, `TEST_SCENARIO=ai_error` | ✅ `502 AI_ERROR` as before (contract test) |

## Automated tests without external dependencies (Phase 5)

| Test file | What it proves |
|---|---|
| `test_contract.py` (26) | HTTP behaviour of the scenario; stubs injected through `tests/contract_client.py` |
| `test_service.py` (9) | The use case returns domain objects and domain errors, with `MockProvider` / stub providers, no HTTP |
| `test_providers_contract.py` (6) | `MockProvider` and `GeminiProvider` (via `httpx.MockTransport`) are interchangeable for the service |
| `test_fallback.py` (9) | Fallback used for each of the 6 AI errors, not for bugs; `source` passed through |

Totals after Phase 5: backend **143** tests, Android **69** unit tests (+ 5 instrumented).

---

# Progress: Weekly Checklist and Badges

Extra feature after Phase 5. Plan: [plans/progress-badges-plan.md](plans/progress-badges-plan.md).
Use synthetic texts only. Kilometres count only for results with a distance and a transport mode
(records saved before this feature have no mode).

| # | Check | Steps | Expected | Actual | Result |
|---|---|---|---|---|---|
| P1 | **Migration v3** | Install over the previous version | History kept, app starts | As expected | ✅ (prompt 113) |
| P2 | **Transport mode from the AI** | Swagger, real Gemini: "Cycled to university instead of driving", distance 5 | `"transport_mode": "bicycle"`; a non-transport text gives `null` | As expected | ✅ (prompt 115) |
| P3 | **Progress tab** | Open 🏆 Progress | "This week" with dates, 5 checklist items, 8 badges (locked ones faded with progress) | As expected | ✅ (prompt 114) |
| P4 | **Checklist ticks itself** | Analyze "Cycled to university instead of driving", distance 12; "Ate a vegetarian lunch instead of a burger" | "Cycle or walk" 12 / 20 km; "3 plant-based meals" 1 / 3 | As expected | ✅ (prompt 114) |
| P5 | **New badge** | Reach 100 km by bicycle (e.g. 60 km + 45 km) | The result that crosses 100 km shows "🎉 New badge: 🚲 Cyclist!"; Cyclist in colour with "✓ Earned"; the next result doesn't repeat the message | As expected | ✅ (prompt 115) |
| P6 | **Only completed results count** | Save a cycling request for later (backend stopped) | Progress unchanged until it is sent; after **Send now** it counts | As expected | ✅ (prompt 115) |
| P7 | **Deleting updates progress** | Delete a cycling record | Kilometres go down; a badge can become locked again | As expected | ✅ (prompt 114) |
| P8 | **Regression** | Analyze, History, waiting requests, 6 Lab 2 checks | Unchanged | As expected | ✅ (prompt 115) |

## Automated tests (Progress feature)

| Area | Tests |
|---|---|
| Backend `transport_mode` | contract `test_transport_mode` (4), `test_transport_mode_is_normalized` (6), `test_transport_mode_requested_and_parsed` |
| App data and Room v3 | `transportMode_isMapped_unknownOrMissingIsNull`, `transportMode_isStoredAndRead`, `olderRecordsWithoutMode_readAsNull`, `sendingWaiting_storesTransportMode`; migration SQL v1 → v2 → v3 checked on SQLite |
| Progress logic | `ProgressTest` (9): week boundaries, only this week, all goals, ignored records, progress cap, Cyclist at 100 km, count badges, Perfect Week, empty history |
| Progress tab and new badge | `ProgressViewModelTest`, `resultThatCrossesTheThreshold_showsNewBadge_once`, `saveFailure_showsNoNewBadge` |

Totals after the Progress feature: backend **154** tests, Android **85** unit tests (+ 5 instrumented).

*Note on Android counts:* all Android totals in this report count the project's own tests. Android Studio's
"Run 'All Tests'" also runs the Android Studio template's `ExampleUnitTest` (1 test), so it shows one more
(86 now); likewise the template's `ExampleInstrumentedTest` runs next to the 5 Room tests on a phone.


---

# Phase 6: Weekly Eco Coach

Option B. Plan: [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md). Baseline: [baseline-phase6.md](baseline-phase6.md).
AI quality: [coach-evaluation.md](coach-evaluation.md) (**all 7 acceptance criteria met**).

| # | Check | How | Expected | Result |
|---|---|---|---|---|
| C1 | **Plan on the phone** | Progress tab → Get my eco plan (real Gemini) | "Preparing your plan…", then up to 3 cards for unmet goals with ≈ CO₂ | ✅ (prompt 123) |
| C2 | **Repeat** | New plan | A fresh plan without restarting the app | ✅ (prompt 123) |
| C3 | **Backend unavailable + Retry** | Backend stopped → Get my eco plan → start backend → Retry | Error card "Can't reach the server…" with Retry; after Retry the plan appears | ✅ (prompt 123) |
| C4 | **No result needed** | All 5 goals done | `all_goals_done: true`, `source: "rules"`, no AI call, congratulation | ✅ automated: contract test `test_coach_all_done_no_suggestions`, evaluation scenario 6 |
| C5 | **AI failure** | `TEST_SCENARIO=ai_error`; fallback off / on | `502 AI_ERROR` (error card + Retry) / `200` rough plan with the note | ✅ automated: `test_coach_ai_errors_are_controlled`, `test_coach_fallback`, `test_fallback_coach_on_any_provider_error` |
| C6 | **Invalid input** | Missing/duplicate goal, negative value, string number, unknown language or field | `422 VALIDATION_ERROR` with a clear message | ✅ automated: `test_coach_validation_errors` (6 cases) |
| C7 | **Timeouts** | Gemini slow; app read timeout | `504 AI_TIMEOUT` (20 s budget incl. one retry); app `Timeout` after 30 s | ✅ automated: `test_timeout_is_domain_error`, `errors_useTheSameCategories` |
| C8 | **Regression of the analysis scenario** | Re-run `evaluate_ai.py` after Phase 6 and compare with the baseline | Same quality as [baseline-phase6.md](baseline-phase6.md) | ✅ 11/13 as at the baseline, same categories in 13/13; only CO₂ run-to-run variation ([comparison](baseline-phase6.md#comparison-after-phase-6-regression-check)) |

Totals after Phase 6: backend **189** tests (40 contract), Android **93** unit tests (+ template example test, + 5 instrumented).

---

# Lab 7: Final Build

Functional checks F1–F10 of the final build, integration check, UI behaviour audit and AI check: [lab7-report.md](lab7-report.md)
(in Ukrainian). F1–F9 passed (student, 2026-12-03, no screenshots kept); F7 not applicable; F10 (APK install) not done.
Automated tests re-run: backend **189** passed, Android **93** passed (agent).
