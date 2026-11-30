"""Weekly Eco Coach use case: the three steps, without HTTP and without network."""

import pytest

from app.domain.coach import CoachProviderResult, GoalStatus, RawSuggestion, WeeklyGoal
from app.domain.errors import AIBadResponseError, AITimeoutError
from app.infrastructure.providers.mock_coach import MockCoachProvider
from app.services.coach_service import ALL_DONE_SUMMARY, CoachService, prepare_goals, transform_plan

G = WeeklyGoal


def week(cycle=12.5, meals=1.0, recycle=2.0, water=0.0, co2=3.4) -> list[GoalStatus]:
    return [
        GoalStatus(G.cycle_or_walk_km, cycle, 20), GoalStatus(G.plant_meals, meals, 3),
        GoalStatus(G.recycle, recycle, 2), GoalStatus(G.save_water, water, 3), GoalStatus(G.save_co2_kg, co2, 5),
    ]


class Stub:
    def __init__(self, result=None, error=None):
        self.result, self.error, self.calls = result, error, []

    def plan(self, unmet, language):
        self.calls.append(([g.goal for g in unmet], language))
        if self.error:
            raise self.error
        return self.result


def raw(*items, summary="Go!"):
    return CoachProviderResult([RawSuggestion(*i) for i in items], summary)


# --- step 1: prepare ----------------------------------------------------------------------

def test_prepare_returns_unmet_goals_furthest_first():
    unmet = prepare_goals(week())
    assert [g.goal for g in unmet] == [G.save_water, G.plant_meals, G.cycle_or_walk_km, G.save_co2_kg]
    assert G.recycle not in [g.goal for g in unmet]  # 2 / 2 done


@pytest.mark.parametrize(
    "goals",
    [
        week()[:4],  # a goal missing
        week()[:4] + [GoalStatus(G.recycle, 1, 2)],  # duplicate
        [GoalStatus(G.cycle_or_walk_km, -1, 20)] + week()[1:],  # negative
        [GoalStatus(G.cycle_or_walk_km, 1, 0)] + week()[1:],  # target 0
        [GoalStatus(G.cycle_or_walk_km, float("nan"), 20)] + week()[1:],
    ],
)
def test_prepare_rejects_invalid_input(goals):
    with pytest.raises(ValueError):
        prepare_goals(goals)


def test_all_goals_done_no_ai_call():
    provider = Stub(error=AssertionError("must not be called"))
    plan = CoachService(provider).plan(week(20, 3, 2, 3, 5), "uk")
    assert plan.all_goals_done and plan.suggestions == [] and plan.source == "rules"
    assert plan.summary == ALL_DONE_SUMMARY["uk"]
    assert provider.calls == []


# --- step 2: invoke ------------------------------------------------------------------------

def test_provider_gets_only_unmet_goals_and_language():
    provider = Stub(raw(("save_water", "Shower", "Short showers", 0.9)))
    CoachService(provider).plan(week(), "uk")
    assert provider.calls == [([G.save_water, G.plant_meals, G.cycle_or_walk_km, G.save_co2_kg], "uk")]


def test_provider_errors_stay_domain_errors():
    with pytest.raises(AITimeoutError):
        CoachService(Stub(error=AITimeoutError("t"))).plan(week())


# --- step 3: transform ---------------------------------------------------------------------

def test_transform_keeps_only_unmet_goals_and_counts_targeting():
    unmet = prepare_goals(week())
    plan = transform_plan(raw(
        ("recycle", "Recycle", "Sort waste", 0.2),  # already done -> dropped
        ("space", "?", "?", 1),  # unknown -> dropped
        ("save_water", "Shower", "Short showers", 0.9),
        ("save_water", "Again", "Duplicate goal", 0.5),  # second for the same goal -> dropped
        ("plant_meals", "Lentils", "Two lentil lunches", 2.0),
    ), unmet, "en")
    assert [s.goal for s in plan.suggestions] == [G.save_water, G.plant_meals]
    assert (plan.raw_suggestion_count, plan.raw_on_target_count) == (5, 3)


def test_transform_trims_texts_and_clamps_co2():
    unmet = prepare_goals(week())
    plan = transform_plan(raw(
        ("save_water", "x" * 100, "y" * 300, 99.0),
        ("plant_meals", "Meals", "Lunch", -3),
        ("save_co2_kg", "Bad", "number", "a lot"),  # not a number -> dropped
    ), unmet, "en")
    first, second = plan.suggestions
    assert len(first.title) == 60 and len(first.action) == 200 and first.estimated_co2_kg == 20.0
    assert second.estimated_co2_kg == 0.0
    assert len(plan.suggestions) == 2


def test_transform_max_three_and_default_summary():
    unmet = prepare_goals(week())
    plan = transform_plan(raw(*[(g.goal.value, "T", "A", 1.0) for g in unmet], summary=None), unmet, "en")
    assert len(plan.suggestions) == 3
    assert plan.summary  # default text when the AI gave none


def test_nothing_usable_is_bad_response():
    unmet = prepare_goals(week())
    with pytest.raises(AIBadResponseError):
        transform_plan(raw(("recycle", "Done already", "x", 1.0)), unmet, "en")
    with pytest.raises(AIBadResponseError):
        transform_plan(raw(), unmet, "en")


def test_mock_provider_end_to_end_in_both_languages():
    for language in ("en", "uk"):
        plan = CoachService(MockCoachProvider()).plan(week(), language)
        assert [s.goal for s in plan.suggestions] == [G.save_water, G.plant_meals, G.cycle_or_walk_km]
        assert plan.source == "ai" and not plan.all_goals_done
    assert "Приймайте" in CoachService(MockCoachProvider()).plan(week(), "uk").suggestions[0].action
