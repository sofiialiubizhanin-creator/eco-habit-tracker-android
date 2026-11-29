# EcoHabit: Eco Habit Tracker for Android

EcoHabit is a free, offline Android app that helps people build eco-friendly everyday habits
and see their real impact. The user logs simple actions (cycling instead of driving, using a
reusable bag, sorting waste, saving water) and the app shows how much CO₂, plastic and water
they have saved, with goals, streaks and daily tips.

> Study project. Completely free: no paid APIs, no accounts, no backend.

## Area: Ecology

Climate change and waste are some of the most pressing problems today, yet most people don't
know how much their small daily choices actually matter. A personal habit tracker turns abstract
"be green" advice into measurable, motivating progress. That makes it a good fit for a mobile
app that people use every day.

**Target audience:** students and young adults (16–35) who want to live more sustainably but
need motivation and simple feedback.

## Tech stack

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Architecture | MVVM (ViewModel + Repository) |
| Local storage | Room (SQLite), DataStore (settings) |
| Background work | WorkManager (daily reminders) |
| IDE | Android Studio |

## Documentation

- [Functional requirements](docs/requirements.md)
- [Conceptual architecture](docs/architecture.md)
- [AI prompts report](PROMPTS.md)

## Status

- [x] Phase 1: idea, requirements, architecture, repository
- [ ] Phase 2: basic implementation
