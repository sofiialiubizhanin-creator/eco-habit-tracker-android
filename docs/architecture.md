# Conceptual Architecture: EcoHabit

The app follows the **MVVM** pattern recommended by Google, with a single source of truth
(Room database) behind a Repository layer. Everything runs on the device; there is no backend.

```mermaid
flowchart TB
    User((User))

    subgraph UI["UI layer (Jetpack Compose)"]
        Home["Home screen<br/>today's actions, tip of the day"]
        Log["Log / Catalog screen<br/>add and edit actions"]
        Stats["Statistics screen<br/>charts, totals"]
        Goals["Goals screen<br/>weekly goal, streak"]
        Settings["Settings screen<br/>reminders, theme"]
    end

    subgraph VM["Presentation layer"]
        ViewModels["ViewModels<br/>UI state (StateFlow)"]
    end

    subgraph Domain["Domain / Data layer"]
        Repo["Repositories<br/>ActionRepository, LogRepository,<br/>GoalRepository, SettingsRepository"]
        Calc["ImpactCalculator<br/>CO₂ / plastic / water"]
    end

    subgraph Storage["Local storage"]
        Room[("Room database<br/>EcoAction, LogEntry, Goal")]
        DataStore[("DataStore<br/>user preferences")]
        Tips[["Built-in tips<br/>(app resources)"]]
    end

    subgraph System["Android system"]
        WM["WorkManager<br/>daily reminder"]
        Notif["Notifications"]
    end

    User --> UI
    UI <--> ViewModels
    ViewModels --> Repo
    ViewModels --> Calc
    Repo --> Room
    Repo --> DataStore
    Repo --> Tips
    Settings -. schedules .-> WM
    WM --> Notif
    Notif -. opens app .-> User
```

## Layers

| Layer | Responsibility |
|---|---|
| UI (Compose) | Draws screens, sends user events to ViewModels, observes UI state. |
| ViewModels | Hold screen state, survive configuration changes, call repositories. |
| Repositories | Single access point to data and hide where the data comes from. |
| ImpactCalculator | Pure Kotlin logic that sums savings and computes streaks and goal progress. |
| Room / DataStore | Persistent local storage. |
| WorkManager | Schedules the daily reminder notification even when the app is closed. |

## Main data entities

- **EcoAction**: id, name, category, unit, co2PerUnit, plasticPerUnit, waterPerUnit, isCustom
- **LogEntry**: id, actionId, date, quantity
- **Goal**: id, weekStart, targetCo2
