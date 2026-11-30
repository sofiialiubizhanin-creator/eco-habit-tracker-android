"""Mock provider: a simple keyword rule instead of a real model (AI_MODE=fake). No network.

A keyword must start at the beginning of a word, so "cycl" matches "cycling"
but not "recycling".

Used with AI_MODE=fake for testing without an API key. Not a real analysis.
"""

import re

from app.domain.models import CO2_MAX_KG, ProviderResult

# Fake transport saving per km when a distance is given (rough car average; test aid only).
FAKE_TRANSPORT_KG_PER_KM = 0.15

_RULES: list[tuple[str, tuple[str, ...], float]] = [
    ("transport", ("bike", "bicycle", "cycl", "walk", "bus", "train", "tram", "metro"), 0.5),
    ("waste", ("recycl", "sort", "plastic", "bag", "bottle", "compost", "reusable"), 0.1),
    ("water", ("water", "shower", "tap"), 0.05),
    ("energy", ("light", "lamp", "electric", "heating", "unplug", "solar"), 0.2),
    ("food", ("vegetarian", "vegan", "meat", "local food", "leftover"), 1.0),
]


class MockProvider:
    def analyze(self, text: str, distance_km: float | None = None) -> ProviderResult:
        lowered = text.lower()
        for category, keywords, co2 in _RULES:
            if any(re.search(r"\b" + re.escape(keyword), lowered) for keyword in keywords):
                if category == "transport" and distance_km is not None:
                    co2 = min(round(FAKE_TRANSPORT_KG_PER_KM * distance_km, 2), CO2_MAX_KG)
                return ProviderResult(
                    category=category,
                    is_eco_action=True,
                    co2_saved_kg=co2,
                    tip=f"[test mode] Nice {category} action! Try to repeat it this week.",
                )
        return ProviderResult(
            category="other",
            is_eco_action=False,
            co2_saved_kg=0.0,
            tip="[test mode] Describe an action like cycling, recycling or saving water.",
        )
