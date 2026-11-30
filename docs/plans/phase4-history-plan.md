# Phase 4 Plan: Local History (Basic Level)

> **Note:** this is the Basic-level plan as approved. The record was later extended for the Advanced level
> (schema v2: nullable result columns, `completed_at`, status `WAITING`), see [phase4-advanced-plan.md](phase4-advanced-plan.md).
> The current table is described in [architecture.md](../architecture.md).

Status: **approved by the student and implemented** (steps 1–7; checks H1–H11 passed). Results: [test-report.md → Phase 4](../test-report.md#phase-4-local-history). Decisions made by the student: Basic level first (Advanced may follow),
**Room** database, **bottom tabs** Analyze / History, Phase 3 documentation finished at the end.

## 1. Analysis: where history fits into the current scenario

```
AnalyzeScreen → AnalyzeViewModel.analyze() → EcoRepository.analyze(text, distance)
                                               → backend → Gemini
             ← AnalyzeStatus.Success(EcoAnalysis)  |  AnalyzeStatus.Error(AnalysisError)
```

- The only place where a **complete, validated** result exists is `AnalysisOutcome.Success` in
  `AnalyzeViewModel.analyze()` (`android/.../ui/analyze/AnalyzeViewModel.kt`). By then the backend checked
  the AI answer (`AnalysisService._check`), and the app checked the JSON (`toDomain()`: known category,
  CO₂ ≥ 0). **That is where a record is saved.**
- Every failure (`EmptyInput`, `TooLong`, `InvalidDistance`, `NoConnection`, `Timeout`, `Server`,
  `InvalidResponse`, `Unknown`) arrives as `AnalysisOutcome.Failure`, so **nothing is saved**.
- History is **read** from a new local repository by a new History tab. It never calls the backend.

## 2. Local record design

Room table `history_records`, one row per successful analysis:

| Field | Type | Used in | Notes |
|---|---|---|---|
| `id` | Long (auto) | list, details, delete | local ID |
| `createdAt` | Long (epoch ms) | list, details | time the result was **received** |
| `inputText` | String | list (shortened), details (full) | already limited to 3–500 characters by validation |
| `distanceKm` | Double? | details | optional distance from the field |
| `category` | String | list, details | API value, e.g. `transport` |
| `isEcoAction` | Boolean | details | |
| `co2SavedKg` | Double | list, details | value **as received**, never recalculated |
| `tip` | String | details | ≤ 200 characters (backend limit) |
| `processingTimeMs` | Long | details | |
| `status` | String | list, details | always `COMPLETE` at the Basic level (`WAITING` reserved for Advanced) |

**Not saved:** error messages, HTTP codes, backend address, API keys or tokens, raw JSON, device or user
identifiers. There are no accounts. The description text is the only user-written data. The app's
existing hint warns against personal data, and the docs will say so explicitly.

**Long texts:** the list shows the description on **one line, shortened with "…"** (max ~60 characters).
Details show the full text (max 500). This will be mentioned in the test report.

**Historic records:** a saved record is read-only. Opening details never calls the AI again, and nothing
updates a record later.

## 3. Architecture (new parts)

| Layer | New file(s) | Responsibility |
|---|---|---|
| Domain | `domain/HistoryRecord.kt` | Record model + `HistoryRepository` interface (`add`, `observeAll`, `get`, `delete`, `clear`) |
| Data (Room) | `data/local/HistoryEntity.kt`, `HistoryDao.kt`, `EcoDatabase.kt` | Table, queries (ordered by `createdAt DESC`), database |
| Data | `data/RoomHistoryRepository.kt` | Entity ↔ domain mapping, implements `HistoryRepository` |
| App | `EcoHabitApp.kt` (Application) | Creates the database and repositories once (simple manual dependency container) |
| UI | `ui/history/HistoryViewModel.kt`, `HistoryScreen.kt`, `HistoryDetailScreen.kt` | List (loading / empty / content), details, delete and clear with confirmation |
| UI | `MainActivity.kt` | Bottom bar with Analyze / History tabs; details on top; system Back closes details |

Storage operations are only in the repository, never in UI code (step 3 of the assignment).

**New dependencies (free, official):** `androidx.room:room-runtime`, `room-ktx`, `room-compiler`
(through the **KSP** plugin `com.google.devtools.ksp` 2.3.12, the line that supports AGP 9's built-in
Kotlin). For an instrumented DAO test on the phone: `androidx.room:room-testing` (test only).

## 4. Steps (one commit each, reviewed before pushing)

| # | Step | Verification |
|---|---|---|
| 1 | **Room setup:** dependencies, KSP, entity, DAO, database, `EcoHabitApp` | Gradle sync + build on the student's PC; instrumented DAO test on the phone (insert, list order, get, delete, clear) |
| 2 | **Domain model + `RoomHistoryRepository`** | Unit tests for mapping; build |
| 3 | **Save on success** in `AnalyzeViewModel` | Unit tests: saved only on Success (with text, distance, result, time); nothing saved on each error type; a save failure doesn't break the result screen |
| 4 | **Bottom tabs + History list** (loading, empty state, newest first, shortened text) | `HistoryViewModel` unit tests; manual check on the phone |
| 5 | **Details + delete one + clear all** (confirmation dialogs) | Unit tests (delete/clear only after confirm); manual check |
| 6 | **Verification:** restart (close app, swipe from recents, reopen), repeated requests, deleted records, the 6 mandatory checks of Lab 2 | Test report section "Phase 4" |
| 7 | **Docs** (with the Phase 3 leftovers): README (run + verify), architecture, requirements, test report, security (what is stored on the phone, how to delete it), known limitations, `ai-instructions.md`, AI evaluation conclusions | Review |

## 5. Definition of done

- [ ] After a successful analysis, a record (text, distance, result, date/time, status `COMPLETE`) is saved on the phone.
- [ ] No record is created for input errors, network errors, backend errors or invalid responses.
- [ ] The History tab lists records newest first, shows an empty state, and shortens long texts.
- [ ] Tapping a record shows full details. Records are read-only and never re-analyzed.
- [ ] Deleting one record and clearing the history both need a confirmation.
- [ ] Records survive closing and restarting the app.
- [ ] The Analyze scenario and the 6 Lab 2 mandatory checks still pass. All existing tests pass.
- [ ] Docs and README describe the actual implementation, including what is stored and how to delete it.

## 6. Risks

| Risk | Mitigation |
|---|---|
| Room/KSP version doesn't match AGP 9 / Kotlin 2.2 | KSP 2.3.x (AGP 9 support); the student's first sync in step 1 is a dedicated check before any other code depends on Room |
| Room code can't be compiled in the agent's sandbox (Google Maven unreachable) | Keep Room-specific code small; logic in plain Kotlin with unit tests that run here; instrumented DAO test on the phone |
| Saving fails (e.g. storage full) | Catch it: the result is still shown, the app doesn't crash |
| Personal data typed into the description gets stored | Docs state what is stored; the user can delete single records or everything; Android's "Clear storage" also removes it |
| Advanced level later needs `WAITING` | The `status` column already exists |
