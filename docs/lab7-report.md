# Звіт ЛР7: фінальна збірка

План: [plans/lab7-final-plan.md](plans/lab7-final-plan.md).

## 1. Фінальний сценарій

[final-scenario.md](final-scenario.md): користувач, задача, вхід, очікуваний результат, критерії K1–K5, подальша дія.

## 2. Інтеграція

Фактична схема: [architecture.md](architecture.md) (діаграма й потік даних актуальні; ЛР7 додала розділ «Тайм-аути та
адреса»). Контракт: [api-contract.md](api-contract.md).

### Ланцюжок основного сценарію

| # | Ланка | Де | Перевірка |
|---|---|---|---|
| 1 | Дія користувача | `AnalyzeScreen` → `AnalyzeViewModel.analyze()` | повторне натискання під час Loading ігнорується |
| 2 | Перевірка вхідних даних | `NetworkEcoRepository` (`InputRules`) | текст 3–500, відстань 0 < d ≤ 200 (кома або крапка); помилка → без запиту |
| 3 | Запит | Retrofit `POST /api/v1/analyze`, `{"text", "distance_km"}` (відстань лише якщо введено) | DTO = схема backend (таблиця нижче) |
| 4 | Перевірка на backend | Pydantic-схема | `422` / `400` у спільному форматі |
| 5 | Обробка даних | `AnalysisService` | відстань окремим числом для AI |
| 6 | AI-компонент | `GeminiProvider` → Gemini `gemini-3.5-flash-lite` | JSON-схема відповіді, 20 с, 1 повтор на 503 |
| 7 | Обробка відповіді після AI | `AnalysisService` | пріоритет поля відстані (перерахунок CO₂), категорія зі списку, CO₂ 0–100, непорожня порада, нормалізація `transport_mode`; інакше `502 AI_BAD_RESPONSE` |
| 8 | Обробка відповіді в застосунку | `NetworkEcoRepository` | JSON → доменний `EcoAnalysis`; невідома категорія / зламаний JSON → `InvalidResponse` |
| 9 | Відображення | `AnalyzeScreen` | картка результату або помилка з дією |
| 10 | Подальша дія | `RoomHistoryRepository`, `ProgressViewModel` | запис `COMPLETE` у History → чекліст Progress → Get my eco plan |

Жодна ланка не потребує ручного редагування даних, запитів чи бази: застосунок сам формує запит, а історія та прогрес
оновлюються з бази автоматично.

### Перевірка backend (агент, 2026-12-03, `AI_MODE=fake`, локально)

| Запит | Очікувано | Фактично |
|---|---|---|
| `GET /health` | `200`, `status: ok` | `200` `{"status":"ok","version":"0.1.0","ai_configured":true}` |
| analyze: текст + 5 км | `200`, усі 7 полів | `200`, `transport`, `bicycle`, `source: ai` |
| analyze: текст із пробілів | `422 VALIDATION_ERROR`, `text/too_short` | так само |
| analyze: відстань 500 | `422`, `distance_km/too_large` | так само |
| analyze: зламаний JSON | `400 INVALID_JSON` | так само |
| coach: змішаний тиждень, `uk` | `200`, ≤ 3 поради для невиконаних цілей українською | `200`, 3 поради (`save_water`, `save_co2_kg`, `cycle_or_walk_km`), `recycle` (виконано) не запропоновано |
| coach: усі цілі виконано | `200`, `all_goals_done`, `source: rules`, без AI | так само |
| coach: дубль цілі | `422 VALIDATION_ERROR` | так само |

Автотести backend: **189 passed** (з них 40 контрактних). Реальний Gemini у середовищі агента недоступний (ключ лише
у студентки); перевірка з реальною моделлю — F1 і крок 4.

### Узгодженість запиту й відповіді (DTO застосунку ↔ схеми backend)

| Застосунок (`data/remote/`) | Backend (`schemas/`) | Збіг |
|---|---|---|
| `AnalyzeRequestDto`: text, distance_km | `AnalyzeRequest`: text, distance_km | ✅ |
| `AnalyzeResponseDto`: category, is_eco_action, co2_saved_kg, tip, processing_time_ms, transport_mode | `AnalyzeResponse`: ті самі + `source` | ✅ свідомо без `source`: застосунок ігнорує невідомі поля (`ignoreUnknownKeys`), а fallback-результат позначено початком поради «Rough estimate (AI unavailable)» |
| `ErrorResponseDto` / `ErrorBodyDto` / `ErrorDetailDto` | `ErrorResponse` / `ErrorBody` / `ErrorDetail` | ✅ |
| `CoachRequestDto` / `CoachGoalDto` | `CoachRequest` / `GoalInput` | ✅ |
| `CoachResponseDto` / `CoachSuggestionDto` | `CoachResponse` / `SuggestionResponse` | ✅ |

### Адреса, доступність і тайм-аути

| Параметр | Значення | Де задано |
|---|---|---|
| Адреса backend | `http://<IP ПК>:8000/` (у проєкті — `192.168.1.105`, див. [integration.md](integration.md)) | `android/local.properties` → `BuildConfig.BACKEND_URL` (вшивається під час збирання) |
| Доступність | `GET /health` з браузера телефона; брандмауер Windows: порт 8000, приватна мережа | [integration.md](integration.md) |
| Застосунок → backend: з'єднання | 10 с → `NoConnection` («Can't reach the server…») | `EcoApi.kt` |
| Застосунок → backend: читання | 30 с → `Timeout` | `EcoApi.kt` |
| Backend → Gemini | 20 с на весь виклик, з одним повтором через 1 с на 503 → `504 AI_TIMEOUT` | `AI_TIMEOUT_SECONDS` |

Тайм-аут застосунку (30 с) більший за тайм-аут backend (20 с), тому користувач отримує зрозумілу `504` раніше, ніж
спрацює тайм-аут телефона; нескінченне очікування неможливе.

**Перевірка на телефоні (студентка):** `/health` у браузері телефона і основний сценарій — у F1 / F10.

## 3. Поведінка інтерфейсу

*(крок 3)*

## 4. Перевірка AI

*(крок 4)*

## 5. Функціональне тестування

*(крок 5)*

## 6. Дефекти та виправлення

*(крок 6)*

## 7. Передача

*(крок 6)*
