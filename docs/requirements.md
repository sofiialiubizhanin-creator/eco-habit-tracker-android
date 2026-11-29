# Functional Requirements: EcoHabit

## Main functional requirements

1. **Eco action catalog.** The app provides a predefined list of eco-friendly actions grouped by
   category (Transport, Waste, Water, Energy, Food). Each action has an estimated saving
   (e.g. "Cycled instead of driving 5 km ≈ 1 kg CO₂"). The user can also create custom actions.
2. **Daily logging.** The user can mark actions as done for a given day (with a quantity where
   relevant), view the day's log, and edit or delete entries.
3. **Impact statistics.** The app calculates and shows the total CO₂, plastic and water saved for
   today, this week, this month and all time, with a chart by day and by category.
4. **Goals and streaks.** The user can set a weekly goal (e.g. "save 10 kg CO₂"). The app shows
   progress toward the goal and a streak counter of consecutive days with at least one action.
5. **Daily reminders.** The user can turn on a daily notification at a chosen time that reminds
   them to log their actions.
6. **Eco tips.** The home screen shows a "tip of the day" from a built-in offline list of tips.
7. **Offline and private.** All data is stored locally on the device. No registration and no
   internet connection are required.

## Non-functional requirements

- Free: no paid services or APIs.
- Android 8.0+ (API 26+).
- Material 3 design with light and dark themes.
