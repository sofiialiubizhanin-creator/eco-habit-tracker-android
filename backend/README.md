# EcoHabit Backend (FastAPI)

The Python backend for the EcoHabit app. The API is described in [../docs/api-spec.md](../docs/api-spec.md).

## Structure

```
backend/
  app/
    __init__.py      version
    __main__.py      start the server: python -m app
    config.py        settings from environment variables / .env
    main.py          FastAPI app and endpoints
  tests/             automated tests (pytest)
  .env.example       settings template (copy it to .env)
  requirements.txt   packages needed to run
  requirements-dev.txt  + packages for tests
```

## Run on Windows (first time)

1. Install **Python 3.12 or newer** from https://www.python.org/downloads/.
   In the installer, tick **"Add python.exe to PATH"**.
2. Open **Command Prompt** (`cmd`) and go to the backend folder:
   ```bat
   cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
   ```
3. Create and activate a virtual environment (a private package folder for this project):
   ```bat
   py -m venv .venv
   .venv\Scripts\activate
   ```
   Your prompt now starts with `(.venv)`.
4. Install the packages:
   ```bat
   pip install -r requirements-dev.txt
   ```
5. Create your settings file from the template:
   ```bat
   copy .env.example .env
   ```
6. Start the server:
   ```bat
   python -m app
   ```
   If **Windows Firewall** asks, allow access on **Private networks** (needed later for the phone).
7. Open in a browser:
   - http://localhost:8000/health → `{"status":"ok","version":"0.1.0","ai_configured":true}`
   - http://localhost:8000/docs → Swagger UI

Stop the server with **Ctrl+C**.

## Run again (next times)

```bat
cd %USERPROFILE%\Documents\GitHub\eco-habit-tracker-android\backend
.venv\Scripts\activate
python -m app
```

## Run tests

```bat
python -m pytest
```

## Settings

All settings are environment variables, usually set in `.env`. See `.env.example` and
section 5 of the API specification. **Never commit `.env`**: it will hold your API key.
