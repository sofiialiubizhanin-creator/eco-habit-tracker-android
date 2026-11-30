"""Evaluation of the Weekly Eco Coach (Phase 6) against the acceptance criteria of the plan.

Runs the real use case in-process (CoachService + the provider chosen from .env, i.e. Gemini with AI_MODE=gemini),
so it can also measure the RAW answer of the model (targeting before the backend's checks). No server needed.

    python evaluate_coach.py                 # writes ../docs/coach-evaluation.md

Only synthetic week numbers are sent (no texts, no personal data).
"""

import argparse
import re
import statistics
import sys
import time
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path

from app.api.dependencies import get_coach_provider
from app.core.config import get_settings
from app.domain.coach import GoalStatus, WeeklyGoal
from app.domain.errors import DomainError
from app.services.coach_service import CoachService, prepare_goals

OUTPUT = Path(__file__).resolve().parent.parent / "docs" / "coach-evaluation.md"
PAUSE_SECONDS = 5  # stays within the free-tier rate limit
TARGETS = {"cycle_or_walk_km": 20, "plant_meals": 3, "recycle": 2, "save_water": 3, "save_co2_kg": 5}
CYRILLIC = re.compile(r"[а-яА-ЯіїєґІЇЄҐ]")


@dataclass
class Scenario:
    name: str
    current: dict[str, float]
    language: str = "en"

    def goals(self) -> list[GoalStatus]:
        return [GoalStatus(WeeklyGoal(g), float(self.current.get(g, 0)), float(t)) for g, t in TARGETS.items()]


SCENARIOS = [
    Scenario("Empty week (nothing done)", {}),
    Scenario("Only water missing", {"cycle_or_walk_km": 22, "plant_meals": 3, "recycle": 2, "save_co2_kg": 6}),
    Scenario("Transport far behind, rest almost done",
             {"cycle_or_walk_km": 2, "plant_meals": 2, "recycle": 2, "save_water": 2, "save_co2_kg": 4}),
    Scenario("Mixed progress", {"cycle_or_walk_km": 12.5, "plant_meals": 1, "recycle": 2, "save_co2_kg": 3.4}),
    Scenario("Only CO₂ total missing",
             {"cycle_or_walk_km": 20, "plant_meals": 3, "recycle": 2, "save_water": 3, "save_co2_kg": 3}),
    Scenario("All goals done (no AI call expected)",
             {"cycle_or_walk_km": 25, "plant_meals": 4, "recycle": 3, "save_water": 5, "save_co2_kg": 9}),
    Scenario("Empty week, Ukrainian", {}, "uk"),
    Scenario("Mixed progress, Ukrainian", {"cycle_or_walk_km": 8, "plant_meals": 2, "save_water": 1}, "uk"),
]


def language_ok(plan, language: str) -> bool:
    texts = " ".join([plan.summary] + [s.title + " " + s.action for s in plan.suggestions])
    return bool(CYRILLIC.search(texts)) if language == "uk" else not CYRILLIC.search(texts)


def run(output: Path) -> int:
    settings = get_settings()
    if settings.ai_mode != "gemini" or settings.test_scenario != "none" or settings.ai_fallback_enabled:
        print("Warning: expected AI_MODE=gemini, TEST_SCENARIO=none, AI_FALLBACK_ENABLED=false "
              f"(now {settings.ai_mode}, {settings.test_scenario}, fallback={settings.ai_fallback_enabled}).")
    service = CoachService(get_coach_provider(settings))

    rows, raw_total, raw_on_target, times = [], 0, 0, []
    checks = {"valid": 0, "coverage": 0, "furthest": 0, "all_done": 0, "language": 0}
    with_unmet = 0
    for number, scenario in enumerate(SCENARIOS, start=1):
        unmet = prepare_goals(scenario.goals())
        if number > 1 and unmet:
            time.sleep(PAUSE_SECONDS)
        try:
            plan = service.plan(scenario.goals(), scenario.language)
        except DomainError as exc:
            rows.append((number, scenario, None, f"❌ {type(exc).__name__}"))
            print(f"{number}. ❌ {type(exc).__name__}")
            with_unmet += bool(unmet)
            continue
        checks["valid"] += 1
        notes = []
        if unmet:
            with_unmet += 1
            raw_total += plan.raw_suggestion_count
            raw_on_target += plan.raw_on_target_count
            times.append(plan.processing_time_ms)
            if plan.suggestions:
                checks["coverage"] += 1
            if any(s.goal == unmet[0].goal for s in plan.suggestions):
                checks["furthest"] += 1
            else:
                notes.append(f"furthest goal {unmet[0].goal.value} not suggested")
            if plan.raw_on_target_count < plan.raw_suggestion_count:
                notes.append(f"{plan.raw_suggestion_count - plan.raw_on_target_count} off-target dropped")
        elif plan.all_goals_done and not plan.suggestions and plan.source == "rules":
            checks["all_done"] += 1
        if language_ok(plan, scenario.language):
            checks["language"] += 1
        else:
            notes.append("wrong language")
        verdict = "✅ As expected" if not notes else "⚠️ " + "; ".join(notes)
        rows.append((number, scenario, plan, verdict))
        print(f"{number}. {verdict}")

    write_report(output, rows, checks, with_unmet, raw_total, raw_on_target, times, settings.gemini_model)
    print(f"Report: {output}")
    return 0


def cell(text) -> str:
    return str(text).replace("|", "\\|").replace("\n", " ")


def write_report(output, rows, checks, with_unmet, raw_total, raw_on_target, times, model) -> None:
    n = len(SCENARIOS)
    all_done_cases = n - with_unmet
    targeting = raw_on_target / raw_total * 100 if raw_total else 0.0
    median = statistics.median(times) if times else 0
    criteria = [
        ("Valid responses", f"{checks['valid']} / {n}", "8 / 8", checks["valid"] == n),
        ("Targeting rate (raw AI answer)", f"{targeting:.0f} % ({raw_on_target} / {raw_total})", "≥ 90 %", targeting >= 90),
        ("Coverage: ≥ 1 suggestion when goals are unmet", f"{checks['coverage']} / {with_unmet}", "100 %",
         checks["coverage"] == with_unmet),
        ("Furthest goal among the suggestions", f"{checks['furthest']} / {with_unmet}", "≥ 80 %",
         with_unmet and checks["furthest"] / with_unmet >= 0.8),
        ("All goals done → 0 suggestions, no AI call", f"{checks['all_done']} / {all_done_cases}", "100 %",
         checks["all_done"] == all_done_cases),
        ("Text in the requested language", f"{checks['language']} / {n}", "100 %", checks["language"] == n),
        ("Median server processing time", f"{median:.0f} ms", "≤ 5000 ms", median <= 5000),
    ]
    lines = [
        "# Weekly Eco Coach: Evaluation",
        "",
        "Generated by `backend/evaluate_coach.py` (the real `CoachService` with the provider from `.env`).",
        "Acceptance criteria: [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md), section 2.",
        "",
        "| Item | Value |",
        "|---|---|",
        f"| Date | {datetime.now():%Y-%m-%d %H:%M} |",
        f"| Model | `{model}`, temperature 0.4, JSON response schema |",
        f"| Scenarios | {n} (6 English, 2 Ukrainian) |",
        "",
        "## Acceptance criteria",
        "",
        "| Metric | Result | Criterion | Met |",
        "|---|---|---|---|",
    ]
    lines += [f"| {m} | {r} | {c} | {'✅' if ok else '❌'} |" for m, r, c, ok in criteria]
    lines += ["", "## Scenarios", "",
              "| # | Scenario | Unmet goals (furthest first) | Suggestions (goal: title, ≈CO₂) | Summary | Time, ms | Verdict |",
              "|---|---|---|---|---|---|---|"]
    for number, scenario, plan, verdict in rows:
        unmet = ", ".join(f"{g.goal.value} ({g.current:g}/{g.target:g})" for g in prepare_goals(scenario.goals())) or "–"
        if plan:
            sugg = "<br>".join(f"{s.goal.value}: {s.title} (≈{s.estimated_co2_kg:g} kg)" for s in plan.suggestions) or "–"
            summary, ms = plan.summary, plan.processing_time_ms
        else:
            sugg, summary, ms = "–", "–", "–"
        lines.append(f"| {number} | {cell(scenario.name)} ({scenario.language}) | {cell(unmet)} | {cell(sugg)} | "
                     f"{cell(summary)} | {ms} | {cell(verdict)} |")
    lines += ["", "## Conclusions", "", "*(to be written after reviewing the results)*", ""]
    output.write_text("\n".join(lines), encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Evaluate the Weekly Eco Coach.")
    parser.add_argument("--output", type=Path, default=OUTPUT, help="report file")
    sys.exit(run(parser.parse_args().output))
