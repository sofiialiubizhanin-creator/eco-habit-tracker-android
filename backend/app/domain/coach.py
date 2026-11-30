"""Domain of the Weekly Eco Coach (Phase 6): the week's goals and the plan. No FastAPI, Pydantic or HTTP."""

from dataclasses import dataclass
from enum import Enum
from typing import Literal

Language = Literal["en", "uk"]
# "rules": answered without AI (all goals done); "ai" / "fallback" as in the analysis.
PlanSource = Literal["ai", "fallback", "rules"]

MAX_SUGGESTIONS = 3
TITLE_MAX_LENGTH = 60
ACTION_MAX_LENGTH = 200
SUMMARY_MAX_LENGTH = 200
SUGGESTION_CO2_MAX_KG = 20.0
GOAL_CURRENT_MAX = 10_000.0
GOAL_TARGET_MAX = 1_000.0


class WeeklyGoal(str, Enum):
    """The 5 goals of the app's weekly checklist (mirrors android domain/progress ChecklistGoal)."""

    cycle_or_walk_km = "cycle_or_walk_km"
    plant_meals = "plant_meals"
    recycle = "recycle"
    save_water = "save_water"
    save_co2_kg = "save_co2_kg"

    @property
    def unit(self) -> str:
        return {"cycle_or_walk_km": "km", "save_co2_kg": "kg CO2"}.get(self.value, "actions")


@dataclass(frozen=True)
class GoalStatus:
    goal: WeeklyGoal
    current: float
    target: float

    @property
    def done(self) -> bool:
        return self.current >= self.target

    @property
    def remaining(self) -> float:
        return max(self.target - self.current, 0.0)

    @property
    def remaining_share(self) -> float:
        """0.0 (done) … 1.0 (nothing done yet): used to put the goal furthest from its target first."""
        return self.remaining / self.target


@dataclass(frozen=True)
class RawSuggestion:
    """One suggestion as the provider returned it (untrusted)."""

    goal: object
    title: object
    action: object
    estimated_co2_kg: object


@dataclass(frozen=True)
class CoachProviderResult:
    """Raw answer of a coach provider, before the service checks it."""

    suggestions: list[RawSuggestion]
    summary: object
    source: Literal["ai", "fallback"] = "ai"


@dataclass(frozen=True)
class CoachSuggestion:
    goal: WeeklyGoal
    title: str
    action: str
    estimated_co2_kg: float


@dataclass(frozen=True)
class CoachPlan:
    """Checked result returned by the CoachService."""

    suggestions: list[CoachSuggestion]
    summary: str
    all_goals_done: bool
    source: PlanSource
    processing_time_ms: int
    # For the evaluation only (not sent to the app): suggestions in the raw answer / kept after the checks.
    raw_suggestion_count: int = 0
    raw_on_target_count: int = 0
