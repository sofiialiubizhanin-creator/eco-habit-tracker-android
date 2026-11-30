"""Mock coach provider: fixed templates per goal (AI_MODE=fake, and the rule-based fallback). No network."""

from app.domain.coach import MAX_SUGGESTIONS, CoachProviderResult, GoalStatus, Language, RawSuggestion, WeeklyGoal

# goal -> (en title, en action, uk title, uk action, kg CO2 per unit of the goal, cap)
_TEMPLATES = {
    WeeklyGoal.cycle_or_walk_km: (
        "Bike or walk short trips",
        "Replace car or bus trips with cycling or walking for about {gap} km this week.",
        "Велосипед або пішки",
        "Замініть поїздки авто чи автобусом на велосипед або ходьбу: приблизно {gap} км цього тижня.",
        0.15,
    ),
    WeeklyGoal.plant_meals: (
        "Plant-based meals",
        "Plan {gap} meals with beans, lentils or vegetables instead of meat.",
        "Рослинні страви",
        "Заплануйте {gap} страв(и) з квасолею, сочевицею чи овочами замість мʼяса.",
        1.5,
    ),
    WeeklyGoal.recycle: (
        "Sort your waste",
        "Sort plastic, paper and glass {gap} time(s), or reuse a bag or bottle.",
        "Сортуйте відходи",
        "Відсортуйте пластик, папір і скло {gap} раз(и) або використайте сумку чи пляшку повторно.",
        0.2,
    ),
    WeeklyGoal.save_water: (
        "Shorter showers",
        "Keep {gap} shower(s) under 5 minutes and turn off the tap while brushing.",
        "Коротший душ",
        "Приймайте душ до 5 хвилин {gap} раз(и) і закривайте кран, коли чистите зуби.",
        0.3,
    ),
    WeeklyGoal.save_co2_kg: (
        "One bigger step",
        "Save about {gap} kg CO2 more: e.g. one car-free day or a plant-based day.",
        "Один більший крок",
        "Збережіть ще приблизно {gap} кг CO2: наприклад, день без авто або рослинний день.",
        1.0,
    ),
}

_SUMMARY = {
    "en": "[test mode] A few small steps will complete this week's goals.",
    "uk": "[test mode] Кілька невеликих кроків, і цілі тижня буде виконано.",
}


class MockCoachProvider:
    """Deterministic plan: one template suggestion per unmet goal, furthest first."""

    def __init__(self, summary: dict[str, str] | None = None) -> None:
        self._summary = summary or _SUMMARY

    def plan(self, unmet: list[GoalStatus], language: Language) -> CoachProviderResult:
        suggestions = []
        for g in unmet[:MAX_SUGGESTIONS]:
            en_title, en_action, uk_title, uk_action, kg_per_unit = _TEMPLATES[g.goal]
            gap = f"{g.remaining:g}" if g.goal is WeeklyGoal.cycle_or_walk_km else f"{max(round(g.remaining), 1):g}"
            title, action = (uk_title, uk_action) if language == "uk" else (en_title, en_action)
            co2 = min(round(g.remaining * kg_per_unit, 2), 20.0)
            suggestions.append(RawSuggestion(g.goal.value, title, action.format(gap=gap), co2))
        return CoachProviderResult(suggestions=suggestions, summary=self._summary[language])
