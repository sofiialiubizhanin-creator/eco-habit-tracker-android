# Functional Requirements: EcoHabit

## Main functional requirements

1. **AI analysis of eco actions (MVP scenario).** The user describes an eco action in free text.
   The app sends it to the backend, which uses an AI model to return the action's category
   (Transport, Waste, Water, Energy, Food or Other), the estimated CO₂ saved in kg, and a short tip.
2. **Result and status display.** The app shows separate states: start, loading, success and error.
   On an error the user sees a clear message and can **Retry** without restarting the app.
3. **Input validation.** Empty or too-long input is rejected in the app before sending, and the
   backend rejects it too, with a clear HTTP error.
4. **Backend health check.** The backend provides `GET /health` so its availability can be checked.
5. **Daily logging** *(after MVP)*. The user can save analyzed actions to a daily log, view the log,
   and delete entries.
6. **Impact statistics** *(after MVP)*. The app shows the total CO₂ saved for today, this week and
   this month.
7. **Goals and reminders** *(after MVP)*. The user can set a weekly CO₂ goal, see a streak counter,
   and turn on a daily reminder notification.

## Non-functional requirements

- Free: open-source libraries and the free tier of the Gemini API only.
- Android 8.0+ (API 26+), tested on a physical device.
- The backend runs locally on a PC. The phone reaches it over the same Wi-Fi network by the PC's
  LAN IP address.
- Material 3 design.

## Security requirements

- The Gemini API key is stored only in a backend environment variable (`.env` is in `.gitignore`),
  never in the app or the git repository.
- No personal, medical or financial data is collected or sent. Only the action description is sent.
- The backend never returns stack traces or internal details. Errors use a stable JSON format.
- The app requests only the `INTERNET` permission.
