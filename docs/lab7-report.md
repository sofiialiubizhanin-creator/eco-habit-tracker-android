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

Аудит коду всіх екранів (агент, 2026-12-03); підтвердження на телефоні — перевірки F1–F9.

### Індикація обробки та завершення операції

| Операція | Під час обробки | Завершення |
|---|---|---|
| Analyze | кнопка Analyze вимкнена, індикатор + «Analyzing…» | картка результату (з «✓ Saved to history» або «Could not save this result to history.») або картка помилки |
| Get my eco plan | індикатор + «Preparing your plan…» | картки плану + «New plan»; «усі цілі виконано»; або помилка + Retry |
| Send now (History) | кнопка вимкнена, індикатор «Sending…» | діалог «✓ Sent…» або «Not sent: … The request is still waiting…» + OK |
| Завантаження History / Progress | індикатор | список / порожній стан з підказкою |

Нескінченне очікування неможливе: тайм-аути 10 / 30 с у застосунку і 20 с на backend ([розділ 2](#2-інтеграція)).

### Технічна помилка ≠ успішна обробка без придатного результату

| Ситуація | Тип | Що бачить користувач | Доступна дія |
|---|---|---|---|
| Дія не екологічна («Watched a movie at home») | оброблено, результату-економії немає | картка результату: категорія + «This doesn't look like an eco action. Try describing something you did to help the environment.» | описати іншу дію |
| AI недоступний, fallback увімкнено | оброблено грубо, за правилами | аналіз: порада починається з «Rough estimate (AI unavailable)»; коуч: «Rough plan: the AI is unavailable…» | повторити пізніше |
| Усі цілі тижня виконано | оброблено без AI | «All weekly goals are done. Great job, keep it up!» | — |
| AI відповів непридатно (`502 AI_BAD_RESPONSE`) | технічна помилка | картка помилки з повідомленням backend | Retry |
| Немає мережі / сервер вимкнено | технічна помилка | «Can't reach the server. Check that it is running and you are on the same Wi-Fi.» | Retry, Save for later |
| Тайм-аут / збій AI / неправильний JSON | технічна помилка | «The server took too long…» / «AI service is temporarily unavailable…» / «Received an unexpected response…» | Retry |
| Неправильне введення | помилка користувача | «Please describe your eco action (at least 3 characters).» тощо, без запиту | виправити введення |

Користувач бачить лише підготовлені тексти: повідомлення backend формуються в одній таблиці (`error_handlers.py`) без
stack trace, а застосунок показує власні тексти (`ui/common/ErrorUi.kt`). Повідомлення Gemini / httpx / OkHttp ніколи
не показуються (вони лише в лозі сервера).

### Повтор, повторне натискання, фон, дозвіл

| Ситуація | Поведінка | Де забезпечено |
|---|---|---|
| Повтор після помилки | Retry / New plan / Send now повторюють операцію без перезапуску застосунку; текст і відстань зберігаються в полях | `AnalyzeViewModel.retry()`, `ProgressViewModel.requestPlan()`, `HistoryViewModel` |
| Повторне натискання під час обробки | ігнорується: один запит і один запис | перевірка стану Loading у ViewModel, вимкнені кнопки; Send now — ID у процесі + умовне оновлення в Room |
| Поворот екрана | стан, введення, вкладка зберігаються | ViewModel, `rememberSaveable` |
| Згортання і повернення (звичайно) | запит продовжується у `viewModelScope`; після повернення видно результат або помилку, керування доступне | ViewModel живе, поки живе процес |
| Система знищила процес у фоні | застосунок відкривається заново без аварії: введений текст і незавершений запит втрачено, збережена історія на місці | **знахідка Z1**, див. нижче |
| Дозвіл | лише `INTERNET` — normal permission, надається під час встановлення, користувач не може відмовити; runtime-дозволів немає, тому перевірку 7 пропущено | `AndroidManifest.xml` |

### Знахідки аудиту

| ID | Знахідка | Вплив | Пропозиція |
|---|---|---|---|
| Z1 | Після знищення процесу системою (або з опцією розробника «Don't keep activities») введений текст і відстань не відновлюються | неблокуюча: без аварії й зависання, користувач вводить текст знову | зберігати текст і відстань у `SavedStateHandle` (рішення студентки) |
| Z2 | Показаний план коуча не оновлюється сам після нового аналізу (чекліст змінився) | неблокуюча: кнопка «New plan» дає новий план | залишити як відоме обмеження |

## 4. Перевірка AI

*(крок 4)*

## 5. Функціональне тестування

*(крок 5)*

## 6. Дефекти та виправлення

*(крок 6)*

## 7. Передача

*(крок 6)*
