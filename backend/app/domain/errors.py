"""Domain errors. They carry no HTTP status: api/error_handlers.py maps them to HTTP in one place.

The message is for the server log only, never for the client.
"""


class DomainError(Exception):
    """Base class of all expected, controlled errors of the scenario."""


class AIProviderError(DomainError):
    """Base class of errors coming from an AI provider."""


class AINotConfiguredError(AIProviderError):
    """The provider can't be used (e.g. no API key)."""


class AIServiceError(AIProviderError):
    """The provider returned an error or couldn't be reached."""


class AIBadResponseError(AIProviderError):
    """The provider answered, but the answer is unusable or breaks the contract."""


class AITimeoutError(AIProviderError):
    """The provider didn't answer in time."""


class AIRateLimitedError(AIProviderError):
    """The provider's quota is used up."""


class AIBusyError(AIProviderError):
    """The provider is temporarily overloaded."""
