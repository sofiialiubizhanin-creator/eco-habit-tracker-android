"""Pydantic schemas of the Weekly Eco Coach endpoint (docs/api-spec.md, section 6), and the mapping to/from the domain."""

from typing import Annotated, Literal

from pydantic import BaseModel, ConfigDict, Field, field_validator

from app.domain.coach import (
    ACTION_MAX_LENGTH,
    GOAL_CURRENT_MAX,
    GOAL_TARGET_MAX,
    MAX_SUGGESTIONS,
    SUGGESTION_CO2_MAX_KG,
    SUMMARY_MAX_LENGTH,
    TITLE_MAX_LENGTH,
    CoachPlan,
    GoalStatus,
    PlanSource,
    WeeklyGoal,
)

StrictNumber = Annotated[float, Field(strict=True, allow_inf_nan=False)]


class GoalInput(BaseModel):
    model_config = ConfigDict(extra="forbid")

    goal: WeeklyGoal
    current: Annotated[StrictNumber, Field(ge=0, le=GOAL_CURRENT_MAX)]
    target: Annotated[StrictNumber, Field(gt=0, le=GOAL_TARGET_MAX)]


class CoachRequest(BaseModel):
    model_config = ConfigDict(extra="forbid")

    goals: list[GoalInput] = Field(min_length=5, max_length=5, description="Exactly the 5 weekly goals, each once.")
    language: Literal["en", "uk"] = "en"

    @field_validator("goals")
    @classmethod
    def _each_goal_once(cls, goals: list[GoalInput]) -> list[GoalInput]:
        if len({g.goal for g in goals}) != len(goals):
            raise ValueError("each goal must appear exactly once")
        return goals

    def to_domain(self) -> list[GoalStatus]:
        return [GoalStatus(g.goal, float(g.current), float(g.target)) for g in self.goals]


class SuggestionResponse(BaseModel):
    goal: WeeklyGoal
    title: str = Field(max_length=TITLE_MAX_LENGTH)
    action: str = Field(max_length=ACTION_MAX_LENGTH)
    estimated_co2_kg: float = Field(ge=0, le=SUGGESTION_CO2_MAX_KG)


class CoachResponse(BaseModel):
    suggestions: list[SuggestionResponse] = Field(max_length=MAX_SUGGESTIONS)
    summary: str = Field(max_length=SUMMARY_MAX_LENGTH)
    all_goals_done: bool
    source: PlanSource = Field(description='"ai", "fallback" (rule-based after an AI failure) or "rules" (all goals done, no AI call).')
    processing_time_ms: int = Field(ge=0)


def to_coach_response(plan: CoachPlan) -> CoachResponse:
    """Domain plan -> API schema (the evaluation-only counters are not sent)."""
    return CoachResponse(
        suggestions=[
            SuggestionResponse(goal=s.goal, title=s.title, action=s.action, estimated_co2_kg=s.estimated_co2_kg)
            for s in plan.suggestions
        ],
        summary=plan.summary,
        all_goals_done=plan.all_goals_done,
        source=plan.source,
        processing_time_ms=plan.processing_time_ms,
    )
