"""Pydantic models: the JSON contract of the API (see docs/api-spec.md)."""

from enum import Enum
from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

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


class AnalyzeRequest(BaseModel):
    # Unknown fields are rejected with 422.
    model_config = ConfigDict(extra="forbid")

    text: Annotated[
        str,
        StringConstraints(strip_whitespace=True, min_length=TEXT_MIN_LENGTH, max_length=TEXT_MAX_LENGTH),
    ] = Field(
        description="Description of an eco action. Trimmed, 3–500 characters.",
        examples=["Cycled 5 km to university instead of taking the bus"],
    )
    # Optional. strict=True: only real JSON numbers (no "5" strings, no true/false).
    distance_km: Annotated[float, Field(strict=True, gt=0, le=DISTANCE_MAX_KM, allow_inf_nan=False)] | None = Field(
        default=None,
        description="Optional distance of the action in km (0 < d ≤ 200). Makes the CO₂ estimate more accurate.",
        examples=[5],
    )


class AnalyzeResponse(BaseModel):
    category: Category
    is_eco_action: bool
    co2_saved_kg: float = Field(ge=0, le=CO2_MAX_KG, description="Estimated CO₂ saved, kg.")
    tip: str = Field(max_length=TIP_MAX_LENGTH)
    processing_time_ms: int = Field(ge=0)


class ErrorDetail(BaseModel):
    field: str
    issue: str


class ErrorBody(BaseModel):
    code: str
    message: str
    details: list[ErrorDetail] | None = None


class ErrorResponse(BaseModel):
    """Common format of every error response."""

    error: ErrorBody
