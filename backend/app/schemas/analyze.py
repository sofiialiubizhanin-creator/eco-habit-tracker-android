"""Pydantic schemas: the JSON contract of the API (docs/api-spec.md). Only the API layer uses them."""

from typing import Annotated

from pydantic import BaseModel, ConfigDict, Field, StringConstraints

from app.domain.models import (
    CO2_MAX_KG,
    DISTANCE_MAX_KM,
    TEXT_MAX_LENGTH,
    TEXT_MIN_LENGTH,
    TIP_MAX_LENGTH,
    Analysis,
    Category,
    ResultSource,
    TransportMode,
)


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
    transport_mode: TransportMode | None = Field(
        default=None,
        description="Only for category transport: bicycle, walking, public_transport, carpool or other; otherwise null.",
    )
    source: ResultSource = Field(
        default="ai",
        description='"ai", or "fallback" if the AI failed and the fallback provider gave a rough estimate.',
    )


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


class HealthResponse(BaseModel):
    status: str
    version: str
    ai_configured: bool


def to_response(analysis: Analysis) -> AnalyzeResponse:
    """Domain result -> API schema (the only place that knows both)."""
    return AnalyzeResponse(
        category=analysis.category,
        is_eco_action=analysis.is_eco_action,
        co2_saved_kg=analysis.co2_saved_kg,
        tip=analysis.tip,
        processing_time_ms=analysis.processing_time_ms,
        source=analysis.source,
        transport_mode=analysis.transport_mode,
    )
