# Plan: Weekly Checklist and Badges ("Progress" tab)

Status: **approved by the student and implemented** (steps 1–6). Results: [test-report.md → Progress](../test-report.md#progress-weekly-checklist-and-badges). Student's decisions: badges are **calculated from the history** (not stored),
the **AI returns `transport_mode`**, the weekly checklist is **fixed and ticks automatically**.

## 1. Goal

A third tab **🏆 Progress** that motivates over time:
- **Weekly checklist** (resets every Monday, ticks itself from this week's history).
- **Badges** with emoji stickers for long-term achievements, e.g. 🚲 *Cyclist* for 100 km by bicycle.

Only `COMPLETE` records count (never `WAITING`). Kilometres come from the **distance field**; actions without a
distance count as actions but add no kilometres.

## 2. New data: transport mode

Today "transport" doesn't say *how* the user travelled. The AI will also return:

| Field | Values | Notes |
|---|---|---|
| `transport_mode` | `bicycle`, `walking`, `public_transport`, `carpool`, `other`, or `null` | `null` for non-transport actions. An unknown value from the AI becomes `null` (optional metadata; never a `502`). |

- **Backend:** `ProviderResult`/`Analysis`/response schema get the optional field; `GeminiProvider` asks for it
  (prompt rule + response schema enum); `MockProvider` sets it by keywords (bike → `bicycle`, walk → `walking`,
  bus/train/tram/metro → `public_transport`); `FallbackProvider` passes the mock's value; the service normalizes it.
  The contract tests change **on purpose** (new response field), together with `docs/api-spec.md`.
- **App:** DTO + domain (`TransportMode` enum), Room **schema v3** with a new nullable column `transport_mode`
  (migration 2 → 3 is a simple `ALTER TABLE … ADD COLUMN`, existing records keep everything, mode = `null`).
  Sending a waiting request also stores the mode.
- Old records (before this change) have no mode: their kilometres don't count toward bicycle/walking badges.

## 3. Weekly checklist (fixed)

Week = Monday 00:00 to next Monday 00:00 in the phone's time zone, by the record's time.

| Item | Done when (this week) |
|---|---|
| 🚲 Cycle or walk 20 km | sum of distances of `bicycle` + `walking` records ≥ 20 |
| 🥗 3 plant-based meals | ≥ 3 eco records in category `food` |
| ♻️ Recycle or reuse 2 times | ≥ 2 eco records in category `waste` |
| 💧 Save water 3 times | ≥ 3 eco records in category `water` |
| 🌍 Save 5 kg CO₂ | sum of `co2_saved_kg` ≥ 5 |

Each item shows progress (e.g. "12.5 / 20 km") and a bar; all done → "🎉 Week complete!".

## 4. Badges (calculated from the whole history)

| Sticker | Name | Goal |
|---|---|---|
| 🚲 | Cyclist | 100 km by bicycle |
| 🚶 | Walker | 50 km on foot |
| 🚌 | Commuter | 20 public-transport trips |
| ♻️ | Recycler | 10 waste actions |
| 🥗 | Green Eater | 10 plant-based meals |
| 💧 | Water Saver | 10 water actions |
| 🌍 | CO₂ Hero | 50 kg CO₂ saved in total |
| ⭐ | Perfect Week | one week with the whole checklist done |

Locked badges are grey with progress ("64 / 100 km"); earned ones are in colour. Because badges are calculated,
deleting history records can lock a badge again (the student's decision). After a successful analysis that earns a
new badge, the result card shows "🎉 New badge: Cyclist!".

## 5. Architecture

- `domain/progress/`: badge and checklist **definitions** and pure functions
  `weeklyChecklist(records, now, zone)` and `badges(records, now, zone)`: no Android, fully unit-tested.
- `ui/progress/`: `ProgressViewModel` (observes `HistoryRepository`, maps to UI state), `ProgressScreen`.
- `MainActivity`: third tab. `AnalyzeViewModel`: compares earned badges before/after saving for the "New badge" line.
- No new libraries: emojis as stickers, Material 3 `LinearProgressIndicator`. Week boundaries use
  `java.util.Calendar` (minSdk 24 has no `java.time` without extra desugaring setup).

## 6. Steps (one commit each, reviewed before pushing)

| # | Step | Verification |
|---|---|---|
| 1 | **Backend `transport_mode`**: domain, schema, Gemini prompt/schema, Mock keywords, service normalization; contract + api-spec updated on purpose | pytest (contract, service, providers); Swagger |
| 2 | **App data**: DTO, domain enum, Room v3 + migration, repository, waiting completion stores the mode | unit tests; migration SQL checked on SQLite; **phone: install over → history kept** |
| 3 | **Progress logic** (pure Kotlin): checklist + badges | unit tests (week boundaries, km sums, only COMPLETE, thresholds) |
| 4 | **Progress tab**: ViewModel + screen + third tab | ViewModel tests; phone check |
| 5 | **"New badge" line** on the result card | ViewModel test; phone check |
| 6 | **Verification + docs**: checks P1–P8, README, architecture, api-spec, requirements (FR 7–8), test report, checklist | student |

## 7. Definition of done

- [ ] The AI returns a validated `transport_mode`; old clients and records keep working.
- [ ] Existing history survives the v2 → v3 migration.
- [ ] Progress tab: weekly checklist (auto, resets Monday) and 8 badges with progress, from `COMPLETE` records only.
- [ ] "New badge" message after the analysis that earns it.
- [ ] Main scenario, history and waiting requests unchanged; all tests green; docs updated.

## 8. Risks

| Risk | Mitigation |
|---|---|
| The AI picks a wrong mode (e.g. "scooter") | Fixed enum in the response schema, `other` as a catch-all, unknown → `null`; evaluation cases later if needed |
| Migration loses data | Nullable `ADD COLUMN` only; SQL checked on SQLite; install-over check on the phone |
| Week boundaries / time zones | Calendar with the phone's zone and Monday as first day; unit tests at Sunday 23:59 / Monday 00:00 |
| Badge lost after deleting history surprises the user | Short note on the Progress tab: "Calculated from your history" |
