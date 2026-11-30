# Plan Comparison: Without Context vs. With the Knowledge Base

**Task (identical for both):** add an optional "distance" input so that CO₂ estimates are more accurate.

| | Plan A: [without context](plan-a-without-context.md) | Plan B: [with knowledge base](plan-b-with-knowledge-base.md) |
|---|---|---|
| Agent | Fresh Claude Code "Plan" agent | Fresh Claude Code "Plan" agent |
| Input | Task text + rules only | Same task text + rules + instruction to read `README.md`, `docs/`, `backend/README.md` and the source files |
| Tools | None allowed (no file access, no web) | Read-only access to the repository; `backend/.env` excluded |
| Run time / size | short; no tool calls | ~2.5 min; 8 read-only tool calls over the docs and source files |

Both agents received the **same safety rules**: free tools only, no company-specific or proprietary
tools or skills, no secrets in code or git, no personal data, minimal changes.
Both plans are reproduced unchanged. The facts below were checked against the code by the main agent.

## Most important visible differences

1. **Plan A guesses the project; Plan B knows it.** Plan A opens with *"All file/class names and endpoints
   are assumptions and must be mapped to the real codebase"*. Most of its guesses are wrong:

   | Plan A assumed | Actual project (used correctly by Plan B) |
   |---|---|
   | Endpoint `POST /api/actions/analyze` | `POST /api/v1/analyze` |
   | Request field `description`, new field `distanceKm` (camelCase) | Field `text`; JSON uses snake_case → `distance_km` |
   | Invalid input → `400` | Project convention: `422 VALIDATION_ERROR` in the common error format (`400` is only for broken JSON) |
   | Repository → **UseCase** → ViewModel | There is no UseCase layer |
   | XML layout `fragment_analyze_action.xml` "or Compose" | Compose only (`AnalyzeScreen.kt`) |
   | `openapi.yaml` to update | No such file; FastAPI generates OpenAPI, the contract is in `docs/api-spec.md` |
   | "Existing history/saved actions" to regression-test | The app has no history |
   | Prompt builder `PromptBuilder` | `SYSTEM_PROMPT` + content parts in `backend/app/ai/gemini.py` |

2. **Plan A contains a hidden bug; Plan B prevents it.** Plan A allows distances up to **1000 km**.
   The backend rejects any AI answer above `CO2_MAX_KG = 100` kg, and a 1000 km car trip is ~150–200 kg CO₂,
   so a correct AI answer would become **`502 AI_BAD_RESPONSE`**. Plan B found this coupling in
   `backend/app/models.py` and chose **200 km** for exactly that reason.

3. **Plan B finds the knock-on effects in the existing code; Plan A can't.** Only Plan B knows that:
   - `extra="forbid"` makes an **old backend reject the new field**, so the backend must be deployed first,
     and the app must omit the field when it is blank;
   - the 4 Compose `@Preview`s call `AnalyzeContent` with positional lambdas and will **stop compiling**;
   - the test doubles (`StubAI`, `RecordingAI`, `FakeGemini`, `FakeRepository`) must change signature;
   - an existing test already asserts the exact request body `{"text":"Cycled to work"}`, which proves
     that the field is omitted when there is no distance;
   - `evaluate_ai.py` overwrites `docs/ai-evaluation.md`, including the hand-written conclusions.

4. **Plan B builds on the project's own findings.** It cites `docs/ai-evaluation.md` (conclusion 5, "the
   model has to guess distances"). It extends the existing evaluation with 3 distance cases, re-runs the
   6 mandatory checks from `docs/test-report.md`, and uses the existing fake AI mode for phone tests
   without a Gemini key.

5. **Plan B's verification is concrete; Plan A's is generic.** Plan B names 16 new tests (B1–B6, G1–G3,
   A1–A4, V1–V3) and 6 manual checks, in the project's style, plus the existing tests that must still pass
   (61 backend + 22 Android). Plan A lists test ideas, e.g. "UI test (if a UI test framework exists)".

6. **Plan A is more generic and adds optional scope**: a "Step 0 baseline", an emission-factor table
   with a CO₂ calculator, an optional `distanceUsedKm` response field. Plan B explicitly keeps the response
   unchanged ("no new source files needed") and lists those ideas as scope creep.

7. **Both plans got some things right on their own.** Optional field, km only, no GPS/location, distance passed
   to the AI as a validated number (prompt-injection safety), comma decimal separator, mocking the AI in
   tests, backward compatibility. This is general good practice, so it doesn't need context.

## Comparison table

| Criterion | Plan A (no context) | Plan B (knowledge base) |
|---|---|---|
| Correct endpoint, field names, error codes | ❌ guessed, mostly wrong | ✅ exact |
| Files to change | ❌ invented names ("map to real ones") | ✅ 21 real paths + list of files *not* to touch |
| Fits existing architecture (layers, Compose, error format) | ⚠️ partly (adds a non-existent UseCase layer, 400 instead of 422) | ✅ follows existing patterns |
| Detects coupling with existing limits (`CO2_MAX_KG`) | ❌ no, 1000 km would cause 502 errors | ✅ yes, 200 km cap with explanation |
| Backward compatibility / deployment order | ⚠️ generic ("old clients still work") | ✅ specific (`extra="forbid"`, omit blank field, backend first) |
| Impact on existing code (previews, test doubles) | ❌ not visible | ✅ listed per step |
| Tests: new + regression | ⚠️ generic ideas | ✅ 16 named tests + 6 manual checks + existing suites |
| AI evaluation | ❌ none | ✅ 3 new cases (scales with distance, ignored for non-transport) |
| Minimal scope | ⚠️ optional extras (calculator, response field) | ✅ explicitly minimal, extras marked out of scope |
| Safety rules (free tools, no company skills, no secrets, no personal data) | ✅ followed | ✅ followed |
| Usable without rework | ❌ must be re-mapped to the project first | ✅ directly executable step by step |

## Conclusion

Without context, the agent produced a **reasonable generic plan**: good practice, but full of guessed
names, wrong conventions and one real bug (the 1000 km limit vs. the 100 kg CO₂ check). With the knowledge
base, the same agent and task produced a plan that is **accurate, minimal and directly executable**. It
reuses existing patterns, predicts what will break (previews, test doubles, deployment order), and links
verification to the project's existing tests and evaluation. The knowledge base turned the agent's output
from "a template to adapt" into "a plan to follow". Its cost is extra reading time (~2.5 minutes)
and the need to keep the documentation up to date.

Both agents respected the safety rules. Plan B was also kept away from secrets (it was told not to read
`backend/.env` and did not).

## Lessons from the implementation

Plan B was implemented without changes (steps 1–8, one commit each). Real testing still found one problem
that no plan had solved: with a distance written in the text ("Cycled 65 km") **and** a different value in the
field, Gemini followed the text. Plan B had listed this exact risk ("model ignores the distance") and relied on a
prompt rule. The fix had to be **enforced in code**: Gemini now reports the distance it used (`distance_used_km`),
and the backend rescales the CO₂ to the field's distance ([api-spec.md](../api-spec.md#22-post-apiv1analyze)).

Takeaways: the knowledge base makes a plan accurate and executable, but it doesn't replace end-to-end
testing; and rules that matter should not depend only on what an AI model is told.

