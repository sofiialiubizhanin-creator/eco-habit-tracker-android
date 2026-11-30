"""Error handling: every error becomes the common JSON format, with no internal details."""

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.core.logging import get_logger
from app.domain.errors import (
    AIBadResponseError,
    AIBusyError,
    AINotConfiguredError,
    AIRateLimitedError,
    AIServiceError,
    AITimeoutError,
    DomainError,
)
from app.domain.models import DISTANCE_MAX_KM, TEXT_MAX_LENGTH, TEXT_MIN_LENGTH
from app.schemas.analyze import ErrorBody, ErrorDetail, ErrorResponse

logger = get_logger()


def error_response(
    status_code: int, code: str, message: str, details: list[ErrorDetail] | None = None
) -> JSONResponse:
    body = ErrorResponse(error=ErrorBody(code=code, message=message, details=details))
    return JSONResponse(status_code=status_code, content=body.model_dump())


# Pydantic error type -> (issue in the response, message for the user)
_LENGTH_MESSAGE = f"Text must be between {TEXT_MIN_LENGTH} and {TEXT_MAX_LENGTH} characters."
# Numeric error types can only come from distance_km (the only numeric field).
_DISTANCE_MESSAGE = f"Distance must be a number greater than 0 and at most {DISTANCE_MAX_KM:g} km."
_VALIDATION_ISSUES: dict[str, tuple[str, str]] = {
    "missing": ("missing", "Field 'text' is required."),
    "string_type": ("invalid_type", "Field 'text' must be a string."),
    "string_too_short": ("too_short", _LENGTH_MESSAGE),
    "string_too_long": ("too_long", _LENGTH_MESSAGE),
    "extra_forbidden": ("unknown_field", "Request contains unknown fields. Only 'text' and 'distance_km' are allowed."),
    "greater_than": ("too_small", _DISTANCE_MESSAGE),
    "less_than_equal": ("too_large", _DISTANCE_MESSAGE),
    "float_type": ("invalid_type", _DISTANCE_MESSAGE),
    "float_parsing": ("invalid_type", _DISTANCE_MESSAGE),
    "finite_number": ("invalid_type", _DISTANCE_MESSAGE),
    "model_attributes_type": ("invalid_type", "Request body must be a JSON object."),
    "dict_type": ("invalid_type", "Request body must be a JSON object."),
}

# Weekly Eco Coach (Phase 6): same issue codes, messages for its fields.
_GOALS_MESSAGE = "Goals must contain each of the 5 weekly goals once, with 0 ≤ current ≤ 10000 and 0 < target ≤ 1000."
_COACH_ISSUES: dict[str, str] = {
    "too_short": "wrong_count",
    "too_long": "wrong_count",
    "enum": "invalid_value",
    "value_error": "invalid_value",
    "literal_error": "invalid_value",
    "list_type": "invalid_type",
    "greater_than_equal": "too_small",
}


def _coach_message(error_type: str, field: str) -> str:
    if error_type == "extra_forbidden":
        return "Request contains unknown fields. Only 'goals' and 'language' are allowed."
    if error_type in ("model_attributes_type", "dict_type") and field == "body":
        return "Request body must be a JSON object."
    if field.startswith("language"):
        return "Language must be 'en' or 'uk'."
    return _GOALS_MESSAGE


def _field_name(location: tuple) -> str:
    # location looks like ("body", "text"); for the whole body it is ("body",)
    parts = [str(part) for part in location if part != "body"]
    return ".".join(parts) or "body"


async def _validation_handler(request: Request, exc: RequestValidationError) -> JSONResponse:
    errors = exc.errors()
    if any(error.get("type") == "json_invalid" for error in errors):
        return error_response(400, "INVALID_JSON", "Request body is not valid JSON.")

    details: list[ErrorDetail] = []
    messages: list[str] = []
    coach = request.url.path.endswith("/coach")
    for error in errors:
        error_type = error.get("type", "")
        field = _field_name(tuple(error.get("loc", ())))
        issue, message = _VALIDATION_ISSUES.get(error_type, ("invalid", "Invalid request."))
        if coach:
            issue = _COACH_ISSUES.get(error_type, issue)
            message = _coach_message(error_type, field)
        details.append(ErrorDetail(field=field, issue=issue))
        messages.append(message)
    return error_response(422, "VALIDATION_ERROR", messages[0] if messages else "Invalid request.", details)


async def _http_handler(request: Request, exc: StarletteHTTPException) -> JSONResponse:
    if exc.status_code == 404:
        return error_response(404, "NOT_FOUND", "Endpoint not found.")
    if exc.status_code == 405:
        return error_response(405, "METHOD_NOT_ALLOWED", "HTTP method not allowed for this endpoint.")
    return error_response(exc.status_code, "HTTP_ERROR", "Request could not be processed.")


# THE central mapping: domain error -> (HTTP status, error code, user-safe message).
# The service never sees HTTP; the original error text goes only to the server log.
DOMAIN_ERRORS: dict[type[DomainError], tuple[int, str, str]] = {
    AINotConfiguredError: (503, "AI_NOT_CONFIGURED", "AI service is not configured on the server."),
    AIRateLimitedError: (503, "AI_RATE_LIMITED", "AI service limit reached. Please try again later."),
    AIBusyError: (503, "AI_BUSY", "AI service is busy right now. Please try again in a minute."),
    AITimeoutError: (504, "AI_TIMEOUT", "AI service did not respond in time. Please try again."),
    AIBadResponseError: (502, "AI_BAD_RESPONSE", "AI service returned an unexpected answer. Please try again."),
    AIServiceError: (502, "AI_ERROR", "AI service is temporarily unavailable. Please try again."),
}


async def _domain_error_handler(request: Request, exc: DomainError) -> JSONResponse:
    for error_type, (status, code, message) in DOMAIN_ERRORS.items():
        if isinstance(exc, error_type):
            logger.warning("AI error %s: %s", code, exc)
            return error_response(status, code, message)
    # A domain error without a mapping is a programming mistake: treat it as unexpected.
    return await _unexpected_handler(request, exc)


async def _unexpected_handler(request: Request, exc: Exception) -> JSONResponse:
    # The full stack trace goes to the server log only.
    logger.exception("Unexpected error on %s %s", request.method, request.url.path)
    return error_response(500, "INTERNAL_ERROR", "Internal server error. Please try again later.")


def register_error_handlers(app: FastAPI) -> None:
    app.add_exception_handler(RequestValidationError, _validation_handler)
    app.add_exception_handler(StarletteHTTPException, _http_handler)
    app.add_exception_handler(DomainError, _domain_error_handler)
    app.add_exception_handler(Exception, _unexpected_handler)
