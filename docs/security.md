# Security Check

Checked on 2026-11-29, against the security requirements of Phase 2.

## Summary

| # | Requirement | Status | How it is met / how it was checked |
|---|---|---|---|
| 1 | Do not store the API key in code or in the git repo | ✅ | The key lives only in `backend/.env`, which is in `backend/.gitignore`. Only `.env.example` (empty key) is committed. **The full git history was scanned**: no Gemini key pattern (`AIza…`), no `.env`, no `local.properties`, no keystore files were ever committed. |
| 2 | Do not transfer personal, medical or financial data | ✅ | The app sends only one field, `text`, the action description (`docs/api-spec.md`). There are no accounts, names, e-mails, location or device IDs. Unknown request fields are rejected (`422`). Neither the backend nor the app stores the text. |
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
- Input is validated on both sides (3–500 characters).
- The AI answer is checked before it is returned: category from a fixed list, CO₂ 0–100 kg, non-empty tip.
  This limits the effect of prompt injection; see case 8 in `docs/ai-evaluation.md`.
- `TEST_SCENARIO` (deliberate failures for testing) defaults to `none`, and the server prints a warning when it is active.

### Third-party AI service
- The description text is sent to Google's Gemini API. On the free tier, Google may use submitted
  content to improve its services, which is one more reason the app sends no personal data.

### Known limitations (acceptable for a local study MVP)
- The backend has **no authentication and no rate limiting**: anyone in the same Wi-Fi network could call it
  and use the Gemini quota. Before any public deployment: add an app token or user auth, HTTPS and rate limiting.
- Traffic between the phone and the PC is plain HTTP inside the local network (debug build only).
- `android:allowBackup="true"` (template default) has no effect on privacy here, because the app stores no data.
