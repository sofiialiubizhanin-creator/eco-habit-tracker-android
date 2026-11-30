"""Use case "Weekly Eco Coach" (Phase 6): three separate steps.

1. prepare_goals  — validate the week's numbers, find the unmet goals, sort them (no AI call if all are done)
2. provider.plan  — the AI (or mock/fallback) suggests actions for the unmet goals
3. transform_plan — keep only valid suggestions for unmet goals, trim texts, clamp numbers

Knows only the domain and the CoachProvider interface: no FastAPI, Pydantic, HTTP or Gemini.
"""

import logging
import math
import time

from app.domain.coach import (
    ACTION_MAX_LENGTH,
    GOAL_CURRENT_MAX,
    GOAL_TARGET_MAX,
    MAX_SUGGESTIONS,
    SUGGESTION_CO2_MAX_KG,
    SUMMARY_MAX_LENGTH,
    TITLE_MAX_LENGTH,
    CoachPlan,
    CoachProviderResult,
    CoachSuggestion,
    GoalStatus,
    Language,
    WeeklyGoal,
)
from app.domain.errors import AIBadResponseError
from app.domain.interfaces import CoachProvider

logger = logging.getLogger("ecohabit")

ALL_DONE_SUMMARY = {
    "en": "All weekly goals are done. Great job, keep it up!",
    "uk": "Усі цілі тижня виконано. Чудова робота, так тримати!",
}
DEFAULT_SUMMARY = {
    "en": "A few small steps will complete this week's goals.",
    "uk": "Кілька невеликих кроків, і цілі тижня буде виконано.",
}


class CoachService:
    def __init__(self, provider: CoachProvider) -> None:
        self._provider = provider

    def plan(self, goals: list[GoalStatus], language: Language = "en") -> CoachPlan:
        started = time.perf_counter()
        unmet = prepare_goals(goals)
        if not unmet:
            return CoachPlan([], ALL_DONE_SUMMARY[language], True, "rules", _elapsed_ms(started))
        raw = self._provider.plan(unmet, language)
        plan = transform_plan(raw, unmet, language)
        return CoachPlan(
            suggestions=plan.suggestions,
            summary=plan.summary,
            all_goals_done=False,
            source=raw.source,
            processing_time_ms=_elapsed_ms(started),
            raw_suggestion_count=plan.raw_suggestion_count,
            raw_on_target_count=plan.raw_on_target_count,
        )


def prepare_goals(goals: list[GoalStatus]) -> list[GoalStatus]:
    """Step 1: checks the input (also enforced by the API schema) and returns the unmet goals, furthest first."""
    if sorted(g.goal.value for g in goals) != sorted(goal.value for goal in WeeklyGoal):
        raise ValueError("exactly the 5 weekly goals, each once, are required")
    for g in goals:
        if not (math.isfinite(g.current) and math.isfinite(g.target)):
            raise ValueError("goal values must be finite")
        if not (0 <= g.current <= GOAL_CURRENT_MAX and 0 < g.target <= GOAL_TARGET_MAX):
            raise ValueError("goal values out of range")
    unmet = [g for g in goals if not g.done]
    order = [goal for goal in WeeklyGoal]
    return sorted(unmet, key=lambda g: (-g.remaining_share, order.index(g.goal)))


def transform_plan(raw: CoachProviderResult, unmet: list[GoalStatus], language: Language) -> CoachPlan:
    """Step 3: the provider's answer -> a checked plan. Raises AIBadResponseError if nothing usable is left."""
    unmet_goals = {g.goal for g in unmet}
    kept: list[CoachSuggestion] = []
    on_target = 0
    for item in raw.suggestions:
        goal = _goal(item.goal)
        if goal not in unmet_goals:
            continue  # done or unknown goal: the backend enforces targeting
        on_target += 1
        title, action, co2 = _text(item.title, TITLE_MAX_LENGTH), _text(item.action, ACTION_MAX_LENGTH), _co2(item.estimated_co2_kg)
        if not title or not action or co2 is None or any(s.goal == goal for s in kept):
            continue
        kept.append(CoachSuggestion(goal, title, action, co2))
    if not kept:
        raise AIBadResponseError(f"no usable suggestion for the unmet goals ({len(raw.suggestions)} in the answer)")
    dropped = len(raw.suggestions) - on_target
    if dropped:
        logger.info("Coach: dropped %d suggestion(s) for goals that are done or unknown", dropped)
    summary = _text(raw.summary, SUMMARY_MAX_LENGTH) or DEFAULT_SUMMARY[language]
    return CoachPlan(
        suggestions=kept[:MAX_SUGGESTIONS],
        summary=summary,
        all_goals_done=False,
        source=raw.source,
        processing_time_ms=0,
        raw_suggestion_count=len(raw.suggestions),
        raw_on_target_count=on_target,
    )


def _goal(value: object) -> WeeklyGoal | None:
    try:
        return WeeklyGoal(str(value).strip().lower())
    except ValueError:
        return None


def _text(value: object, max_length: int) -> str:
    if not isinstance(value, str):
        return ""
    text = " ".join(value.split())
    return text if len(text) <= max_length else text[: max_length - 1].rstrip() + "…"


def _co2(value: object) -> float | None:
    if isinstance(value, bool) or not isinstance(value, (int, float)) or not math.isfinite(value):
        return None
    return round(min(max(float(value), 0.0), SUGGESTION_CO2_MAX_KG), 2)


def _elapsed_ms(started: float) -> int:
    return int((time.perf_counter() - started) * 1000)
