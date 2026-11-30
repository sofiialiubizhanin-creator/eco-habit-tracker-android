"""Creates the FastAPI application: logging, routers, error handlers. Nothing else."""

from fastapi import FastAPI

from app import __version__
from app.api.error_handlers import register_error_handlers
from app.api.routes import analyze, coach, health
from app.core.config import get_settings
from app.core.logging import get_logger, setup_logging


def create_app() -> FastAPI:
    setup_logging()
    scenario = get_settings().test_scenario
    if scenario != "none":
        get_logger().warning("TEST_SCENARIO=%s is active: the API is deliberately broken for testing!", scenario)

    application = FastAPI(
        title="EcoHabit API",
        version=__version__,
        description="Backend for the EcoHabit Android app: analyzes eco-friendly actions with AI.",
    )
    register_error_handlers(application)
    application.include_router(health.router)
    application.include_router(analyze.router)
    application.include_router(coach.router)
    return application


app = create_app()
