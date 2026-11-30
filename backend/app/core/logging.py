"""Logging setup, in one place."""

import logging

LOGGER_NAME = "ecohabit"


def setup_logging() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")


def get_logger() -> logging.Logger:
    return logging.getLogger(LOGGER_NAME)
