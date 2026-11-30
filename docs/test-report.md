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

Totals after Phase 4: backend **93** tests, Android **53** unit tests (+ 5 instrumented).
