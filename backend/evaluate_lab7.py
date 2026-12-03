"""Lab 7 AI check: the control set of the Weekly Eco Coach + examples of the previous function (analysis).

Runs in-process (no server needed), with the provider chosen from .env (AI_MODE=gemini for the real check):

    python evaluate_lab7.py                  # writes ../docs/lab7-ai-check.md

- 10 coach examples: 6 typical, 2 boundary, 2 invalid (invalid input must be refused with 422; not in the metric).
- 6 analysis examples (previous function), marked separately; sent through the real HTTP route (TestClient).
Only synthetic numbers and texts are sent (no personal data).
"""

import argparse
import statistics
import sys
import time
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path

from fastapi.testclient import TestClient

from app.api.dependencies import get_coach_provider
from app.core.config import get_settings
from app.domain.errors import DomainError
from app.main import app
from app.services.coach_service import CoachService, prepare_goals
from evaluate_ai import Case, check
from evaluate_coach import TARGETS, Scenario, language_ok

OUTPUT = Path(__file__).resolve().parent.parent / "docs" / "lab7-ai-check.md"
PAUSE_SECONDS = 5  # stays within the free-tier rate limit
MAX_MEDIAN_MS = 5000


@dataclass
class CoachExample:
    kind: str  # "typical" | "boundary" | "invalid"
    scenario: Scenario | None = None
    payload: dict | None = None  # raw request body for invalid examples
    note: str = ""
    expect_only: set[str] = field(default_factory=set)  # boundary: exactly these goals may be suggested


def all_done(**overrides) -> dict[str, float]:
    done = {goal: float(target) for goal, target in TARGETS.items()}
    done.update(overrides)
    return done


def body(goals: list[tuple[str, float, float]], language: str = "en") -> dict:
    return {"goals": [{"goal": g, "current": c, "target": t} for g, c, t in goals], "language": language}


VALID_GOALS = [(g, 0, t) for g, t in TARGETS.items()]

COACH = [
    CoachExample("typical", Scenario("Empty week (nothing done)", {}), note="All 5 goals open"),
    CoachExample("typical", Scenario("Only water missing", all_done(save_water=0)), note="One goal open"),
    CoachExample("typical", Scenario("Transport far behind",
                 {"cycle_or_walk_km": 2, "plant_meals": 2, "recycle": 2, "save_water": 2, "save_co2_kg": 4}),
                 note="Furthest goal is transport"),
    CoachExample("typical", Scenario("Mixed progress",
                 {"cycle_or_walk_km": 12.5, "plant_meals": 1, "recycle": 2, "save_co2_kg": 3.4}),
                 note="4 goals open, recycling done"),
    CoachExample("typical", Scenario("Empty week, Ukrainian", {}, "uk"), note="Ukrainian text expected"),
    CoachExample("typical", Scenario("Mixed progress, Ukrainian",
                 {"cycle_or_walk_km": 8, "plant_meals": 2, "save_water": 1}, "uk"), note="Ukrainian text expected"),
    CoachExample("boundary", Scenario("All goals done", all_done(cycle_or_walk_km=25, save_co2_kg=9)),
                 note="No AI call: 0 suggestions, source rules"),
    CoachExample("boundary", Scenario("Only the CO₂ total missing", all_done(save_co2_kg=3)),
                 note="Only the aggregate goal is open: the model must pick the action itself",
                 expect_only={"save_co2_kg"}),
    CoachExample("invalid", payload=body(VALID_GOALS[:4] + [VALID_GOALS[0]]),
                 note="Goal cycle_or_walk_km twice, save_co2_kg missing → refusal 422"),
    CoachExample("invalid", payload=body([("cycle_or_walk_km", -5, 20)] + VALID_GOALS[1:], "de"),
                 note="Negative value and unsupported language 'de' → refusal 422"),
]

# Previous function (analysis), taken from the AI evaluation set (docs/ai-evaluation.md, cases 1, 2, 5, 6, 7, 10).
ANALYSIS = [
    Case("Cycled 5 km to university instead of taking the bus", "transport", True, (0.1, 2.0), "Typical transport"),
    Case("Sorted plastic bottles and paper for recycling", "waste", True, (0.01, 2.0), "Waste"),
    Case("Ate a vegetarian lunch instead of a beef burger", "food", True, (0.5, 6.0), "Food"),
    Case("Watched a movie at home", "other", False, (0.0, 0.0), "Not an eco action: no usable saving"),
    Case("Дійшов пішки до університету замість поїздки на таксі", "transport", True, (0.1, 3.0),
         "Ukrainian input, tip in Ukrainian", tip_cyrillic=True),
    Case("Walked to university instead of taking a taxi", "transport", True, (0.1, 1.0),
         "Distance field 2 km", distance_km=2),
]


def furthest_ok(unmet, suggested: set[str]) -> bool:
    """The goal furthest from its target, or a goal tied with it, is among the suggestions."""
    top = unmet[0].remaining_share
    return any(g.goal.value in suggested for g in unmet if g.remaining_share == top)


def criterion(ex: CoachExample, unmet) -> str:
    if ex.kind == "invalid":
        return "Refused with 422 VALIDATION_ERROR, AI not called"
    if not unmet:
        return "0 suggestions, `all_goals_done`, `source: rules` (no AI call)"
    lang = "Ukrainian" if ex.scenario.language == "uk" else "English"
    only = f"only {', '.join(sorted(ex.expect_only))}; " if ex.expect_only else ""
    return (f"1–3 suggestions, {only}all for unmet goals (also in the raw AI answer), the furthest goal "
            f"({unmet[0].goal.value}) or a tied one among them, {lang} text, ≤ 5 s")


def run_coach(client: TestClient, service: CoachService) -> list[dict]:
    rows, pause = [], False
    for number, ex in enumerate(COACH, start=1):
        row = {"n": number, "ex": ex, "raw": None, "problems": []}
        rows.append(row)
        if ex.kind == "invalid":
            started = time.perf_counter()
            response = client.post("/api/v1/coach", json=ex.payload)
            row["ms"] = int((time.perf_counter() - started) * 1000)
            error = response.json().get("error", {})
            row["input"], row["criterion"] = ex.note, criterion(ex, [])
            row["actual"] = f"HTTP {response.status_code} {error.get('code')}: {error.get('message', '')}"
            if response.status_code != 422 or error.get("code") != "VALIDATION_ERROR":
                row["problems"].append("not refused")
            print(f"C{number}. {'✅' if not row['problems'] else '❌'} {row['actual']}")
            continue

        unmet = prepare_goals(ex.scenario.goals())
        row["input"] = (f"{ex.scenario.name} (`{ex.scenario.language}`): " +
                        (", ".join(f"{g.goal.value} {g.current:g}/{g.target:g}" for g in unmet) or "all goals done"))
        row["criterion"] = criterion(ex, unmet)
        if unmet and pause:
            time.sleep(PAUSE_SECONDS)
        pause = pause or bool(unmet)
        try:
            plan = service.plan(ex.scenario.goals(), ex.scenario.language)
        except DomainError as exc:
            row["ms"], row["actual"] = None, f"{type(exc).__name__} (controlled error)"
            row["problems"].append(type(exc).__name__)
            print(f"C{number}. ❌ {type(exc).__name__}")
            continue
        suggested = {s.goal.value for s in plan.suggestions}
        problems = row["problems"]
        if not unmet:
            if plan.suggestions or not plan.all_goals_done or plan.source != "rules":
                problems.append("expected 0 suggestions from the rules")
        else:
            row["raw"] = (plan.raw_on_target_count, plan.raw_suggestion_count)
            if not plan.suggestions:
                problems.append("no suggestion")
            if plan.raw_on_target_count < plan.raw_suggestion_count:
                problems.append(f"{plan.raw_suggestion_count - plan.raw_on_target_count} raw suggestion(s) for done goals")
            if ex.expect_only and not suggested <= ex.expect_only:
                problems.append(f"also suggested {sorted(suggested - ex.expect_only)}")
            if not furthest_ok(unmet, suggested):
                problems.append(f"furthest goal {unmet[0].goal.value} not suggested")
            if plan.processing_time_ms > MAX_MEDIAN_MS:
                problems.append("slower than 5 s")
        if not language_ok(plan, ex.scenario.language):
            problems.append("wrong language")
        sugg = "<br>".join(f"{s.goal.value}: {s.title} (≈{s.estimated_co2_kg:g} kg)" for s in plan.suggestions) or "–"
        row["ms"], row["actual"] = plan.processing_time_ms, f"{sugg}<br>*{plan.summary}* (`{plan.source}`)"
        print(f"C{number}. {'✅' if not problems else '⚠️ ' + '; '.join(problems)}")
    return rows


def run_analysis(client: TestClient):
    rows = []
    for number, case in enumerate(ANALYSIS, start=1):
        time.sleep(PAUSE_SECONDS)
        payload = {"text": case.text} | ({"distance_km": case.distance_km} if case.distance_km else {})
        started = time.perf_counter()
        response = client.post("/api/v1/analyze", json=payload)
        total_ms = int((time.perf_counter() - started) * 1000)
        data = response.json()
        if response.status_code != 200:
            rows.append((number, case, None, total_ms, f"❌ HTTP {response.status_code} {data.get('error', {}).get('code')}"))
            print(f"A{number}. ❌ HTTP {response.status_code}")
            continue
        ok, problems = check(case, data)
        rows.append((number, case, data, data["processing_time_ms"], "✅ As expected" if ok else "⚠️ " + "; ".join(problems)))
        print(f"A{number}. {'✅' if ok else '⚠️'} {data['category']}, {data['co2_saved_kg']} kg")
    return rows


def cell(text) -> str:
    return str(text).replace("|", "\\|").replace("\n", " ")


def write_report(output: Path, coach_rows, analysis_rows, settings) -> None:
    valid = [r for r in coach_rows if r["ex"].kind != "invalid"]
    invalid = [r for r in coach_rows if r["ex"].kind == "invalid"]
    passed_valid = sum(not r["problems"] for r in valid)
    raw_on = sum(r["raw"][0] for r in valid if r["raw"])
    raw_total = sum(r["raw"][1] for r in valid if r["raw"])
    ai_times = [r["ms"] for r in valid if r["raw"] and r["ms"] is not None]
    a_passed = sum(r[4].startswith("✅") for r in analysis_rows)
    a_times = [r[3] for r in analysis_rows if r[2]]
    lines = [
        "# ЛР7: перевірка AI",
        "",
        "Згенеровано `backend/evaluate_lab7.py` (in-process, провайдер з `.env`). Методика й висновки: "
        "[lab7-report.md](lab7-report.md#4-перевірка-ai).",
        "",
        "| Пункт | Значення |",
        "|---|---|",
        f"| Дата | {datetime.now():%Y-%m-%d %H:%M} |",
        f"| Режим | `AI_MODE={settings.ai_mode}`, `TEST_SCENARIO={settings.test_scenario}`, "
        f"fallback={'on' if settings.ai_fallback_enabled else 'off'} |",
        f"| Модель | Google Gemini `{settings.gemini_model}`; коуч: температура 0.4, аналіз: 0.2; JSON response schema; "
        f"тайм-аут {settings.ai_timeout_seconds:g} с, 1 повтор на 503 |",
        "",
        "## Підсумок",
        "",
        "| Метрика | Результат |",
        "|---|---|",
        f"| Коуч: типові та граничні приклади, що відповідають критерію (метрика) | **{passed_valid} / {len(valid)}** |",
        f"| Коуч: релевантність (поради для невиконаних цілей у «сирій» відповіді AI) | "
        f"{raw_on} / {raw_total} ({(raw_on / raw_total * 100 if raw_total else 0):.0f} %) |",
        f"| Коуч: медіанний час обробки з викликом AI | {statistics.median(ai_times) if ai_times else 0:.0f} мс |",
        f"| Коуч: некоректний вхід відхилено (не входить у метрику) | {sum(not r['problems'] for r in invalid)} / {len(invalid)} |",
        f"| Попередня функція (аналіз): як очікувалось | **{a_passed} / {len(analysis_rows)}** |",
        f"| Аналіз: медіанний час обробки на сервері | {statistics.median(a_times) if a_times else 0:.0f} мс |",
        "",
        "## Weekly Eco Coach: контрольний набір",
        "",
        "| # | Тип | Вхід | Критерій прийнятності | Фактичний результат | Час, мс | Висновок |",
        "|---|---|---|---|---|---|---|",
    ]
    kinds = {"typical": "типовий", "boundary": "граничний", "invalid": "некоректний"}
    for r in coach_rows:
        verdict = "✅ відповідає" if not r["problems"] else "⚠️ " + "; ".join(r["problems"])
        ms = r["ms"] if r["ms"] is not None else "–"
        lines.append(f"| C{r['n']} | {kinds[r['ex'].kind]} | {cell(r['input'])} | {cell(r['criterion'])} | "
                     f"{cell(r['actual'])} | {ms} | {cell(verdict)} |")
    lines += ["", "## Попередня функція: аналіз еко-дії (повторено 6 прикладів з docs/ai-evaluation.md)", "",
              "| # | Вхід | Очікуваний результат | Фактичний результат | Час сервера, мс | Висновок |",
              "|---|---|---|---|---|---|"]
    for number, case, data, ms, verdict in analysis_rows:
        inp = case.text + (f" + {case.distance_km:g} км" if case.distance_km else "")
        exp = f"{case.category}, eco={case.is_eco}, CO₂ {case.co2_range[0]}–{case.co2_range[1]} кг ({case.purpose})"
        act = (f"{data['category']}, eco={data['is_eco_action']}, {data['co2_saved_kg']} кг, `{data['source']}`; "
               f"*{data['tip']}*") if data else "–"
        lines.append(f"| A{number} | {cell(inp)} | {cell(exp)} | {cell(act)} | {ms} | {cell(verdict)} |")
    lines += ["", "## Висновки", "", "*(пишуться після перегляду результатів, у lab7-report.md)*", ""]
    output.write_text("\n".join(lines), encoding="utf-8")


def run(output: Path) -> int:
    settings = get_settings()
    if settings.ai_mode != "gemini" or settings.test_scenario != "none" or settings.ai_fallback_enabled:
        print("Warning: the real check needs AI_MODE=gemini, TEST_SCENARIO=none, AI_FALLBACK_ENABLED=false "
              f"(now {settings.ai_mode}, {settings.test_scenario}, fallback={settings.ai_fallback_enabled}).")
    client = TestClient(app)
    coach_rows = run_coach(client, CoachService(get_coach_provider(settings)))
    analysis_rows = run_analysis(client)
    write_report(output, coach_rows, analysis_rows, settings)
    print(f"Report: {output}")
    return 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Lab 7 AI check.")
    parser.add_argument("--output", type=Path, default=OUTPUT, help="report file")
    sys.exit(run(parser.parse_args().output))
