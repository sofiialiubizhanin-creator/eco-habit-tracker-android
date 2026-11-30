# Security Check

First checked on 2026-11-29 (Phase 2); updated on 2026-11-30 for the distance field (Phase 3) and the local history (Phase 4).

## Summary

| # | Requirement | Status | How it is met / how it was checked |
|---|---|---|---|
| 1 | Do not store the API key in code or in the git repo | ✅ | The key lives only in `backend/.env`, which is in `backend/.gitignore`. Only `.env.example` (empty key) is committed. **The full git history was scanned**: no Gemini key pattern (`AIza…`), no `.env`, no `local.properties`, no keystore files were ever committed. |
| 2 | Do not transfer personal, medical or financial data | ✅ | The app sends only `text` (the action description) and an optional numeric `distance_km` ([api-spec.md](api-spec.md)). There are no accounts, names, e-mails, location (no GPS) or device IDs. Unknown request fields are rejected (`422`). The backend stores nothing; the app keeps a local history of successful results on the phone only (see *Local history* below). |
| 3 | Do not show the user internal backend stack traces | ✅ | All errors use the common format `{"error": {code, message}}` with prepared messages. Unexpected errors → `500 INTERNAL_ERROR` with a generic message; the trace goes only to the server log. Covered by tests: `test_unexpected_error_hides_details`, `test_ai_errors_are_controlled`, `test_endpoint_gemini_bad_key_is_controlled`, `test_scenario_ai_error_is_controlled`. |
| 4 | Collect only the data and Android permissions the scenario needs | ✅ | The only permission is `android.permission.INTERNET`. No camera, location, storage or contacts. |

## Details

### API key handling
- The key is read by `pydantic-settings` as a `SecretStr`, so it is masked in logs and error messages.
- It is sent to Gemini in the `x-goog-api-key` **header**, not in the URL, so it never appears in
  access logs (the `httpx` log line shows the URL only). Covered by test `test_success_and_request_format`.
- The Android app never sees the key: it talks only to our backend.
- The backend address (`backend.url`) is in `android/local.properties`, which is not committed.

### Network
- **Release** builds allow HTTPS only. **Debug** builds allow plain HTTP, needed for the local backend
  without a certificate (`network_security_config.xml`, debug source set).
- The Windows Firewall rule opens only port 8000, only on **Private** networks (`docs/integration.md`).

### Robustness
- Input is validated on both sides: text 3–500 characters; distance a real number, 0 < d ≤ 200 km.
- The distance reaches Gemini only as a validated number in a separate part, never mixed into the text,
  so it can't carry prompt injection.
- The AI answer is checked before it is returned: category from a fixed list, CO₂ 0–100 kg, non-empty tip.
  This limits the effect of prompt injection; see case 8 in `docs/ai-evaluation.md`.
- `TEST_SCENARIO` (deliberate failures for testing) defaults to `none`, and the server prints a warning when it is active.

### Local history (Phase 4)
- **Stored on the phone**, per successful analysis only: description text, optional distance, category,
  eco yes/no, CO₂, tip, processing time, date/time received, status `COMPLETE`. The data lives in the app's
  private database `ecohabit.db`, which other apps can't read.
- **Transport mode** (Progress feature): for transport results, how the user travelled (`bicycle`, `walking`, …), as
  classified by the AI from the description. No location or GPS data; badges and the checklist are only calculated
  on the phone and never sent anywhere.
- **Waiting requests (Advanced):** only the description text, the optional distance, the time saved and status `WAITING`;
  no result. After a successful manual send the same record receives the result and becomes `COMPLETE`.
- **Never stored:** error messages, HTTP codes, the server address, API keys or tokens, raw JSON, device or user identifiers.
- Records are historic: they are never sent again or re-analyzed.
- **How the user deletes data:** one record (details → *Delete this record*), everything (History → *Clear all*),
  both with a confirmation; or Android Settings → Apps → EcoHabit → Storage → *Clear data*; or uninstall the app.
- Demonstrations and tests use synthetic texts only ([test-report.md → Phase 4](test-report.md#phase-4-local-history)).

### Third-party AI service
- The description text is sent to Google's Gemini API. On the free tier, Google may use submitted
  content to improve its services, which is one more reason the app sends no personal data.

### Known limitations (acceptable for a local study MVP)
- The backend has **no authentication and no rate limiting**: anyone in the same Wi-Fi network could call it
  and use the Gemini quota. Before any public deployment: add an app token or user auth, HTTPS and rate limiting.
- Traffic between the phone and the PC is plain HTTP inside the local network (debug build only).
- `android:allowBackup="true"` (template default): since Phase 4 the app stores a history, so Android's automatic
  backup may copy `ecohabit.db` to the user's own Google account backup. This is the user's own data in their own
  account, but it means "Clear all" on the phone does not remove older cloud backups. A stricter option is to exclude
  the database in `backup_rules.xml` / `data_extraction_rules.xml`; the student decided to keep the default for now.
