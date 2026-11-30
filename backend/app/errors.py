"""Error handling: every error becomes the common JSON format, with no internal details."""

import logging

from fastapi import FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse
from starlette.exceptions import HTTPException as StarletteHTTPException

from app.domain.models import DISTANCE_MAX_KM, TEXT_MAX_LENGTH, TEXT_MIN_LENGTH
from app.schemas.analyze import ErrorBody, ErrorDetail, ErrorResponse

logger = logging.getLogger("ecohabit")


class AppError(Exception):
    """An error with a known HTTP status, code and a user-safe message."""

    def __init__(self, status_code: int, code: str, message: str) -> None:
        super().__init__(message)
        self.status_code = status_code
        self.code = code
        self.message = message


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
    for error in errors:
        issue, message = _VALIDATION_ISSUES.get(error.get("type", ""), ("invalid", "Invalid request."))
        details.append(ErrorDetail(field=_field_name(tuple(error.get("loc", ()))), issue=issue))
        messages.append(message)
    return error_response(422, "VALIDATION_ERROR", messages[0] if messages else "Invalid request.", details)


async def _http_handler(request: Request, exc: StarletteHTTPException) -> JSONResponse:
    if exc.status_code == 404:
        return error_response(404, "NOT_FOUND", "Endpoint not found.")
    if exc.status_code == 405:
        return error_response(405, "METHOD_NOT_ALLOWED", "HTTP method not allowed for this endpoint.")
    return error_response(exc.status_code, "HTTP_ERROR", "Request could not be processed.")


async def _app_error_handler(request: Request, exc: AppError) -> JSONResponse:
    return error_response(exc.status_code, exc.code, exc.message)


async def _unexpected_handler(request: Request, exc: Exception) -> JSONResponse:
    # The full stack trace goes to the server log only.
    logger.exception("Unexpected error on %s %s", request.method, request.url.path)
    return error_response(500, "INTERNAL_ERROR", "Internal server error. Please try again later.")


def register_error_handlers(app: FastAPI) -> None:
    app.add_exception_handler(RequestValidationError, _validation_handler)
    app.add_exception_handler(StarletteHTTPException, _http_handler)
    app.add_exception_handler(AppError, _app_error_handler)
    app.add_exception_handler(Exception, _unexpected_handler)
