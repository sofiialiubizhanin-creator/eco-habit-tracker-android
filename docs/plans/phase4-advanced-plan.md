# Phase 4 Plan: Advanced Level (Waiting Requests)

Status: **approved by the student and implemented** (steps 1–5; checks W1–W9 passed, see [test-report.md](../test-report.md#phase-4-advanced-waiting-requests)). Builds on the Basic level ([phase4-history-plan.md](phase4-history-plan.md)).

## 1. Goal

When the backend can't be reached, the user can keep the request as a **waiting** record in the local
history and **send it manually** later. On success the same record gets the result and becomes `COMPLETE`.
A request must never be sent twice at the same time, and a failed resend keeps it `WAITING` for another try.

"No network" in this app means **the backend can't be reached** (`AnalysisError.NoConnection`): phone offline,
other Wi-Fi, PC or server off. The app doesn't monitor the network itself, which would need a new permission
(`ACCESS_NETWORK_STATE`); the user decides when to try again.

## 2. User flow

1. Analyze tab, backend unreachable → red card "Can't reach the server…" with **Retry** and a new button
   **Save for later**.
2. **Save for later** → the request (text + distance) is stored with status **WAITING**. The card confirms
   "Saved as waiting. Send it from History when you're connected." No result, no CO₂, nothing marked complete.
3. History tab: the waiting record shows **⏳ Waiting · not sent yet** and a **Send** button
   (in the list and in the details).
4. **Send** → the button shows a spinner and is disabled; a second tap is ignored.
   - Success: the record receives the result, its status becomes **COMPLETE**, its time becomes the time the
     result was received, and it moves to the top of the list.
   - Failure: the record stays **WAITING**; a short message is shown (e.g. "Still can't reach the server" or the
     server's safe message); **Send** is available again. No error text is stored.

## 3. Data changes (Room schema version 1 → 2)

| Field | Change | Why |
|---|---|---|
| `category`, `is_eco_action`, `co2_saved_kg`, `tip`, `processing_time_ms` | become **nullable** | a waiting record has no result yet |
| `status` | `COMPLETE` or **`WAITING`** | as required |
| `completed_at` (new, nullable) | time the result was received; for existing rows = `created_at` | list order and "time changes after sending" |
| `created_at` | time the record was created (prepared or received) | unchanged meaning |

- **Migration 1 → 2** written by hand. SQLite can't make columns nullable, so: create the new table, copy all
  rows (`completed_at = created_at`), drop the old table, rename. **Existing history is kept.**
- List order: `COALESCE(completed_at, created_at) DESC`, so a just-completed request moves to the top.
- **Never stored** (unchanged): error messages, HTTP codes, keys, addresses, device data.

## 4. Protection against double sending

1. **In the app:** `HistoryViewModel` keeps a set of record IDs being sent. `send(id)` returns immediately if
   the ID is already in the set; the button is disabled while sending.
2. **In the database:** completing is a conditional update,
   `UPDATE … SET status='COMPLETE', … WHERE id = :id AND status = 'WAITING'`. Even if two sends ever ran,
   only the first result is written, and a completed record is never overwritten (historic records stay unchanged).
3. **No duplicates when saving:** if an identical waiting request (same text and distance) already exists,
   **Save for later** doesn't create a second one; it shows "Already waiting in History".

## 5. Steps (one commit each, reviewed before pushing)

| # | Step | Verification |
|---|---|---|
| 1 | **Schema v2 + migration:** nullable result columns, `completed_at`, `WAITING`; DAO: insert waiting, find identical waiting, conditional complete; repository; mapping | Unit tests (mapping, repository with fake DAO); **on the phone: install over the current app → old history still there** |
| 2 | **History shows waiting records:** domain (`analysis` nullable, `RecordStatus.WAITING`), list badge, details without result | Unit tests; manual check |
| 3 | **Save for later** on the NoConnection error card, with the no-duplicate rule | ViewModel tests: only for NoConnection, never as COMPLETE, no duplicates |
| 4 | **Send** from History: guard, conditional completion, failure keeps WAITING | ViewModel tests: success → COMPLETE + time changes; failure → still WAITING, can retry; double tap → one request |
| 5 | **Verification and docs:** checks W1–W8 (below) + regression of H1–H11 and the main scenario; README, architecture, security, test report, checklist | Test report section |

## 6. Manual checks (step 5)

| # | Check |
|---|---|
| W1 | Backend stopped → Analyze → **Save for later** → History shows ⏳ Waiting, no result, no CO₂ |
| W2 | Tap **Save for later** again (same text) → "Already waiting", still one record |
| W3 | Backend still stopped → **Send** → message, record still Waiting, Send available again |
| W4 | Backend started → **Send** → result appears, status Complete, time updated, record at the top |
| W5 | Double-tap **Send** quickly → only one request in the backend log |
| W6 | Waiting record survives an app restart |
| W7 | Delete / Clear all also remove waiting records (with confirmation) |
| W8 | Other errors (e.g. `TEST_SCENARIO=ai_error`, invalid input) offer **no** Save for later |

## 7. Definition of done

- [ ] Without a backend connection the request can be saved as `WAITING` (never as `COMPLETE`).
- [ ] A waiting request can be sent manually; on success it receives the result, becomes `COMPLETE` and its time is updated.
- [ ] A request can't be sent twice at the same time; a completed record is never overwritten.
- [ ] A failed resend keeps the request `WAITING` and allows another try.
- [ ] The existing history survives the schema migration; the Basic checks H1–H11 and the main scenario still pass.
- [ ] Docs updated (what is stored for waiting records, new statuses, checks).

## 8. Risks

| Risk | Mitigation |
|---|---|
| Migration bug loses the user's history | Small, explicit SQL migration; manual check on the phone with existing records before anything else depends on it |
| Migration can't be tested automatically (instrumented tests blocked on the Xiaomi phone, no exported schema) | Manual install-over check (step 1); migration SQL kept minimal and reviewed in the diff |
| Many waiting copies of the same request | No-duplicate rule on saving |
| App closed while sending | The record stays `WAITING` (it only changes after a successful response), so it can simply be sent again |
