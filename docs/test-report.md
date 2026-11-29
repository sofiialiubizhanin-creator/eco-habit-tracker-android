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

Totals: backend **61** tests, Android **22** unit tests.
