"""Domain models and rules of the scenario "Analyze an eco action"."""

from dataclasses import dataclass
from enum import Enum
from typing import Literal

# Where a result comes from: the AI provider, or the fallback provider after an AI failure (Phase 5 extension).
ResultSource = Literal["ai", "fallback"]

# Input and result limits (mirrored in the Android app: InputRules).
TEXT_MIN_LENGTH = 3
TEXT_MAX_LENGTH = 500
TIP_MAX_LENGTH = 200
CO2_MAX_KG = 100.0
# Max distance of one action. Coupled with CO2_MAX_KG: a car emits ~0.15–0.2 kg CO₂/km, so 200 km stays
# well below 100 kg and a correct AI answer is never rejected. Mirrored in the app: InputRules.MAX_DISTANCE_KM.
DISTANCE_MAX_KM = 200.0


class Category(str, Enum):
    transport = "transport"
    waste = "waste"
    water = "water"
    energy = "energy"
    food = "food"
    other = "other"


class TransportMode(str, Enum):
    """How the user travelled (only for the category transport). Used for the app's badges."""

    bicycle = "bicycle"
    walking = "walking"
    public_transport = "public_transport"
    carpool = "carpool"
    other = "other"


@dataclass(frozen=True)
class ProviderResult:
    """Raw answer of an AI provider, before the service checks it (values are untrusted)."""

    category: str
    is_eco_action: bool
    co2_saved_kg: float
    tip: str
    # Distance (km) the AI based its CO₂ estimate on, if it reports one. Internal only, never sent to the app.
    distance_used_km: float | None = None
    source: ResultSource = "ai"
    # Raw transport mode from the provider (untrusted); normalized by the service.
    transport_mode: str | None = None


@dataclass(frozen=True)
class Analysis:
    """Checked result of the scenario, returned by the service."""

    category: Category
    is_eco_action: bool
    co2_saved_kg: float
    tip: str
    processing_time_ms: int
    source: ResultSource = "ai"
    transport_mode: TransportMode | None = None
