"""Real coach provider: asks Gemini for a short plan for the unmet weekly goals (Phase 6).

Reuses the shared Gemini call of GeminiClientBase (timeout budget, retry on 503, error mapping, JSON parsing).
Model and parameters (reproducibility): model from GEMINI_MODEL, temperature 0.4, JSON response schema below.
"""

from app.domain.coach import (
    ACTION_MAX_LENGTH,
    MAX_SUGGESTIONS,
    TITLE_MAX_LENGTH,
    CoachProviderResult,
    GoalStatus,
    Language,
    RawSuggestion,
    WeeklyGoal,
)
from app.domain.errors import AIBadResponseError
from app.infrastructure.providers.gemini import GeminiClientBase

COACH_TEMPERATURE = 0.4

GOAL_DESCRIPTIONS = {
    WeeklyGoal.cycle_or_walk_km: "cycle or walk instead of driving (km)",
    WeeklyGoal.plant_meals: "eat plant-based meals instead of meat (meals)",
    WeeklyGoal.recycle: "recycle, sort or reuse waste (actions)",
    WeeklyGoal.save_water: "save water, e.g. shorter showers (actions)",
    WeeklyGoal.save_co2_kg: "save CO2 in total with any eco action (kg)",
}

LANGUAGE_NAMES = {"en": "English", "uk": "Ukrainian"}

COACH_PROMPT = f"""You are a friendly eco coach in a habit-tracking app.
The user has weekly goals. You get ONLY the goals that are not done yet, with what is still missing,
ordered from the most important (furthest from its target) to the least.

Answer ONLY with JSON:
- suggestions: at most {MAX_SUGGESTIONS} items, one per goal, most important goal first. Use only goals from the list.
  - goal: the goal id exactly as given.
  - title: a short title (max {TITLE_MAX_LENGTH} characters).
  - action: one concrete, realistic step for the next days that closes (part of) the gap
    (max {ACTION_MAX_LENGTH} characters), e.g. how many times or km.
  - estimated_co2_kg: a realistic estimate of the CO2 this step saves, in kg (0-20).
- summary: one short encouraging sentence (max 200 characters).
Write title, action and summary in the requested language. Never suggest goals that are not in the list."""

COACH_SCHEMA = {
    "type": "OBJECT",
    "properties": {
        "suggestions": {
            "type": "ARRAY",
            "items": {
                "type": "OBJECT",
                "properties": {
                    "goal": {"type": "STRING", "enum": [g.value for g in WeeklyGoal]},
                    "title": {"type": "STRING"},
                    "action": {"type": "STRING"},
                    "estimated_co2_kg": {"type": "NUMBER"},
                },
                "required": ["goal", "title", "action", "estimated_co2_kg"],
            },
        },
        "summary": {"type": "STRING"},
    },
    "required": ["suggestions", "summary"],
}


def coach_parts(unmet: list[GoalStatus], language: Language) -> list[dict]:
    """Data preparation for the prompt: only numbers and fixed goal descriptions, no user text."""
    lines = [
        f"- {g.goal.value}: {GOAL_DESCRIPTIONS[g.goal]}; done {g.current:g} of {g.target:g}, missing {g.remaining:g}"
        for g in unmet
    ]
    return [{"text": "Unmet goals:\n" + "\n".join(lines) + f"\nLanguage: {LANGUAGE_NAMES[language]}"}]


class GeminiCoachProvider(GeminiClientBase):
    """The real CoachProvider."""

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult:
        answer = self._generate(COACH_PROMPT, coach_parts(unmet, language), COACH_SCHEMA, COACH_TEMPERATURE)
        items = answer.get("suggestions")
        if not isinstance(items, list):
            raise AIBadResponseError("coach answer has no suggestions list")
        suggestions = [
            RawSuggestion(i.get("goal"), i.get("title"), i.get("action"), i.get("estimated_co2_kg"))
            for i in items
            if isinstance(i, dict)
        ]
        return CoachProviderResult(suggestions=suggestions, summary=answer.get("summary"))
