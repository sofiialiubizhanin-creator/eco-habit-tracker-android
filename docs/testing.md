# Тестування

Детальні результати всіх перевірок (англійською): [test-report.md](test-report.md).
Запуск системи телефон ↔ backend: [integration.md](integration.md).

## Команди запуску тестів

**Backend** (Windows, у папці `backend`, з активованим `.venv`):

```bat
python -m pytest                          :: усі тести (189)
python -m pytest tests/test_contract.py   :: лише HTTP-контракт (40)
```

Тести не потребують мережі та ключа Gemini (AI підміняється заглушками).

**Android:**

| Що | Як | Очікувано |
|---|---|---|
| Unit-тести | Android Studio: ПКМ на `app/src/test/java` → **Run 'All Tests'** (або `gradlew testDebugUnitTest` у папці `android`) | 94 пройдено (93 + шаблонний `ExampleUnitTest`) |
| Room DAO (instrumented) | ПКМ на `app/src/androidTest/.../HistoryDaoTest` → **Run**, телефон підключено | 5 пройдено (на Xiaomi MIUI блокує встановлення тестового APK — див. [known-limitations.md](known-limitations.md)) |

**Оцінювання AI** (реальний Gemini, `AI_MODE=gemini`):

```bat
.venv\Scripts\python evaluate_ai.py       :: 13 випадків аналізу → docs/ai-evaluation.md (сервер має працювати)
.venv\Scripts\python evaluate_coach.py    :: 8 сценаріїв коуча → docs/coach-evaluation.md (сервер не потрібен)
.venv\Scripts\python evaluate_lab7.py     :: ЛР7: 10 прикладів коуча + 6 аналізу → docs/lab7-ai-check.md (сервер не потрібен)
```

`evaluate_ai.py --output <файл>` зберігає результат в інший файл (так зроблено базову лінію та регресію фази 6).

## Обов'язкові сценарії (ручна перевірка на телефоні)

Для особливих випадків змінюють `backend/.env` і перезапускають backend; після перевірок — `TEST_SCENARIO=none`.

| # | Сценарій | Як | Очікуваний результат |
|---|---|---|---|
| 1 | Коректні дані | «Cycled 5 km to university instead of taking the bus» → Analyze | Завантаження, потім картка: Transport, CO₂ > 0, порада |
| 2 | Порожні дані | Порожнє поле або «ab» | Помилка одразу, запит не надсилається |
| 3 | Backend недоступний | Зупинити backend → Analyze → запустити → Retry | «Can't reach the server…» + Retry (+ Save for later); після Retry — результат |
| 4 | Помилка AI | `TEST_SCENARIO=ai_error` | Безпечне повідомлення + Retry, `502`, без технічних деталей |
| 5 | Некоректний JSON | `TEST_SCENARIO=invalid_json` | Застосунок не падає: «Received an unexpected response…» + Retry |
| 6 | Повторний запит | Два різні тексти підряд; Retry після помилки | Новий результат замінює старий без перезапуску |

Додаткові набори перевірок (усі ✅, деталі в [test-report.md](test-report.md)):

| Набір | Що перевіряє |
|---|---|
| Фаза 3: поле відстані | поле має пріоритет над текстом, валідація 0–200 км |
| H1–H11 (фаза 4) | збереження лише успішних результатів, список, деталі, видалення з підтвердженням, після перезапуску |
| W1–W9 (фаза 4 Advanced) | Save for later, Send now, захист від подвійного надсилання, міграція |
| R1–R5 (фаза 5) | контрактні тести без змін під час рефакторингу, fallback-провайдер |
| P1–P8 (Progress) | міграція v3, transport_mode, чекліст, бейджі, видалення оновлює прогрес |
| C1–C8 (фаза 6) | план коуча на телефоні, Retry, «все виконано», помилки AI, валідація, тайм-аути, регресія аналізу |

## Правила

- Після кожного кроку запускаються тести backend і Android unit-тести; що не вдалося запустити — чесно фіксується.
- Лише синтетичні тестові дані, без персональних даних.
- Перевірку на пристрої підтверджує студентка; агент не стверджує, що щось працює на телефоні, без підтвердження.
