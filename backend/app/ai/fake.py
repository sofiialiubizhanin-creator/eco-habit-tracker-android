"""Fake AI: a simple keyword rule instead of a real model.

A keyword must start at the beginning of a word, so "cycl" matches "cycling"
but not "recycling".

Used with AI_MODE=fake for testing without an API key. Not a real analysis.
"""

import re

from app.ai.base import AIResult

_RULES: list[tuple[str, tuple[str, ...], float]] = [
    ("transport", ("bike", "bicycle", "cycl", "walk", "bus", "train", "tram", "metro"), 0.5),
    ("waste", ("recycl", "sort", "plastic", "bag", "bottle", "compost", "reusable"), 0.1),
    ("water", ("water", "shower", "tap"), 0.05),
    ("energy", ("light", "lamp", "electric", "heating", "unplug", "solar"), 0.2),
    ("food", ("vegetarian", "vegan", "meat", "local food", "leftover"), 1.0),
]


class FakeAIClient:
    def analyze(self, text: str) -> AIResult:
        lowered = text.lower()
        for category, keywords, co2 in _RULES:
            if any(re.search(r"\b" + re.escape(keyword), lowered) for keyword in keywords):
                return AIResult(
                    category=category,
                    is_eco_action=True,
                    co2_saved_kg=co2,
                    tip=f"[test mode] Nice {category} action! Try to repeat it this week.",
                )
        return AIResult(
            category="other",
            is_eco_action=False,
            co2_saved_kg=0.0,
            tip="[test mode] Describe an action like cycling, recycling or saving water.",
        )
