# EcoHabit: Eco Habit Tracker for Android

EcoHabit is a free Android app that helps people build eco-friendly everyday habits and see their
real impact. The user describes an eco action in their own words (e.g. *"cycled 5 km to university
instead of taking the bus"*). The backend uses an AI model to work out the action's category, estimate
how much CO₂ was saved, and suggest a short tip, and the app shows the result.

> Study project. Completely free: Android Studio, open-source libraries and the free tier of the Gemini API.

## Area: Ecology

Climate change and waste are some of the most pressing problems today, yet most people don't
know how much their small daily choices actually matter. A personal habit tracker turns abstract
"be green" advice into measurable, motivating progress. That makes it a good fit for a mobile
app that people use every day.

**Target audience:** students and young adults (16–35) who want to live more sustainably but
need motivation and simple feedback.

## MVP scenario (Phase 2)

1. The user types a description of an eco action on the main screen and taps **Analyze**.
2. The app sends `POST /api/v1/analyze` to the backend.
3. The backend validates the input and asks the AI component (Gemini) to classify the action.
4. The backend returns JSON: category, estimated CO₂ saved, and a tip.
5. The app shows the result, plus loading and error states with a **Retry** button.

## Tech stack

| Part | Technology |
|---|---|
| Mobile app | Kotlin, Jetpack Compose + Material 3, MVVM, Retrofit + Kotlinx Serialization |
| Backend API | Python, FastAPI, Pydantic, Uvicorn |
| AI component | Google Gemini API (free tier), called from the backend only |
| Configuration | Environment variables (`.env`, not committed) |
| IDE | Android Studio (app), any editor (backend) |

## Repository structure (planned)

```
android/   Android Studio project
backend/   FastAPI service
docs/      requirements, architecture, API specification
```

## Documentation

- [Functional requirements](docs/requirements.md)
- [Conceptual architecture](docs/architecture.md)
- [API specification](docs/api-spec.md)
- [Full integration (run phone + backend)](docs/integration.md)
- [Test report (mandatory checks)](docs/test-report.md)
- [AI evaluation](docs/ai-evaluation.md)
- [AI prompts report](PROMPTS.md)

## Status

- [x] Phase 1: idea, requirements, architecture, repository
- [ ] Phase 2: MVP (mobile app → backend → AI → mobile app)
