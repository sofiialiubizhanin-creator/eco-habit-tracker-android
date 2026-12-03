# Специфікація API: EcoHabit

Версія: `v1` · Базова адреса (локально): `http://<IP ПК у локальній мережі>:8000` · Формат: JSON, UTF-8

<a id="1-scenario"></a>
## 1. Сценарій

**«Проаналізувати еко-дію»** (Analyze an eco action): одна дія користувача дає один корисний результат.

| # | Де | Що відбувається |
|---|---|---|
| 1 | Застосунок | Користувач вводить опис, напр. *«Cycled to university instead of taking the bus»*, за бажанням — **відстань у км**, і натискає **Analyze**. |
| 2 | Застосунок | Застосунок перевіряє введення (текст не порожній і не задовгий; відстань, якщо введено, — число в межах 0–200 км), показує **Loading** і надсилає `POST /api/v1/analyze`. |
| 3 | Backend | FastAPI перевіряє тіло запиту через Pydantic. Неправильне введення → помилка `422`. |
| 4 | Backend → AI | Backend просить Gemini класифікувати дію та оцінити зекономлений CO₂. Введена відстань передається окремим перевіреним числом, і Gemini отримує вказівку використовувати її замість здогадок. |
| 5 | Backend | Backend перевіряє відповідь Gemini (відома категорія, число в допустимому діапазоні) і формує відповідь. |
| 6 | Застосунок | Застосунок перетворює JSON на власну модель і показує **Success**: категорію, зекономлений CO₂, пораду. |
| 7 | Застосунок | При будь-якому збої показує **Error** зі зрозумілим повідомленням і кнопкою **Retry**. |

**AI-функція (одна, чітко визначена):** класифікувати довільний текст про еко-дію за фіксованою категорією та
оцінити зекономлений нею CO₂.

## 2. Endpoints

| Метод | Шлях | Призначення |
|---|---|---|
| `GET` | `/health` | Перевіряє, що сервіс працює. |
| `POST` | `/api/v1/analyze` | Основний сценарій: аналіз еко-дії. |
| `POST` | `/api/v1/coach` | Weekly Eco Coach: план для невиконаних цілей цього тижня (фаза 6, [розділ 6](#6-weekly-eco-coach-post-apiv1coach)). |
| `GET` | `/docs` | Swagger UI (вбудований у FastAPI) для ручного тестування. |

### 2.1 `GET /health`

Відповідь `200 OK`:

```json
{
  "status": "ok",
  "version": "0.1.0",
  "ai_configured": true
}
```

| Поле | Тип | Опис |
|---|---|---|
| `status` | string | Завжди `"ok"`, коли сервіс працює. |
| `version` | string | Версія backend. |
| `ai_configured` | boolean | `false`, якщо ключ AI відсутній. Сервіс працює, але `/analyze` повертає `503`. |

### 2.2 `POST /api/v1/analyze`

#### Запит: `AnalyzeRequest`

Заголовок: `Content-Type: application/json`

| Поле | Тип | Обов'язкове | Правила |
|---|---|---|---|
| `text` | string | **так** | Пробіли на початку й у кінці обрізаються; результат має містити 3–500 символів. |
| `distance_km` | number \| null | ні | Відстань дії в км: більше 0, не більше 200, скінченне. Має бути числом JSON (не `"5"`, не `true`). Відсутнє або `null` — без відстані. |

Інші поля, крім `text` і `distance_km`, не приймаються (невідомі поля → `422`). Обмеження 200 км утримує
будь-яку реалістичну відповідь щодо CO₂ у межах 100 кг для `co2_saved_kg`.

**Поле відстані має пріоритет.** Якщо текст теж містить відстань (напр. «Cycled 65 km») і вона відрізняється від
`distance_km`, перемагає поле: Gemini повідомляє відстань, на якій базувалася оцінка (внутрішнє поле
`distance_used_km`, ніколи не повертається застосунку), а backend пропорційно перераховує CO₂
(`co2 × distance_km / distance_used_km`, не більше 100 кг). Дії, оцінка яких не залежить від відстані (напр. душ),
не перераховуються. Запит не містить персональних даних, лише опис дії.

#### Успішна відповідь `200 OK`: `AnalyzeResponse`

| Поле | Тип | Завжди присутнє | Опис |
|---|---|---|---|
| `category` | string (enum) | так | Одне з: `transport`, `waste`, `water`, `energy`, `food`, `other`. |
| `is_eco_action` | boolean | так | `false`, якщо текст не описує екологічну дію (напр. «I watched a movie»). |
| `co2_saved_kg` | number | так | Оцінка зекономленого CO₂ у кг, від `0.0` до `100.0`, округлено до 2 знаків. `0.0`, якщо `is_eco_action` = `false`. |
| `tip` | string | так | Одна коротка практична порада (≤ 200 символів) мовою введення. |
| `processing_time_ms` | integer | так | Час обробки на сервері в мілісекундах, використовується у звіті оцінювання AI. |
| `transport_mode` | string (enum) \| null | так | Лише для `category: "transport"`: `bicycle`, `walking`, `public_transport`, `carpool` або `other`; інакше `null`. Запитується в AI і перевіряється backend (невідоме значення стає `null`). Використовується для бейджів застосунку. Додано разом із вкладкою Progress. |
| `source` | string (enum) | так | `"ai"` або `"fallback"`, якщо AI не відповів і fallback-провайдер (вмикається `AI_FALLBACK_ENABLED=true`) дав грубу оцінку за правилами; порада тоді починається з «Rough estimate (AI unavailable)». Додано у фазі 5; клієнти, які не знають цього поля, можуть його ігнорувати. |

<a id="3-errors"></a>
## 3. Помилки

### 3.1 Спільний формат помилки (сервер)

Кожна відповідь з помилкою, незалежно від коду статусу, має однакову JSON-структуру:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Text must be between 3 and 500 characters.",
    "details": [
      { "field": "text", "issue": "too_short" }
    ]
  }
}
```

| Поле | Тип | Опис |
|---|---|---|
| `error.code` | string | Стабільний машинозчитуваний код (див. таблицю нижче). |
| `error.message` | string | Зрозуміле повідомлення, яке можна показати користувачу. |
| `error.details` | array \| null | Необов'язковий перелік проблем за полями (лише для помилок валідації). |

Backend **ніколи** не повертає stack trace, ключ API чи сирий текст помилок AI або бібліотек.
Вони потрапляють лише в лог сервера.

<a id="32-server-side-errors"></a>
### 3.2 Помилки на стороні сервера

Сервіс піднімає **доменні помилки** (без HTTP); `backend/app/api/error_handlers.py` відображає їх на коди нижче в одній
таблиці. З `AI_FALLBACK_ENABLED=true` помилки AI (`AI_*`) замінюються fallback-відповіддю `200` (`"source": "fallback"`).

| HTTP | `error.code` | Коли |
|---|---|---|
| 400 | `INVALID_JSON` | Тіло запиту не є коректним JSON. |
| 422 | `VALIDATION_ERROR` | `text` відсутній, не рядок, закороткий або задовгий після обрізання; `distance_km` не число, ≤ 0, > 200 або не скінченне (issues `invalid_type`, `too_small`, `too_large`); або є невідомі поля. |
| 404 | `NOT_FOUND` | Невідомий шлях. |
| 405 | `METHOD_NOT_ALLOWED` | Неправильний HTTP-метод (напр. `GET /api/v1/analyze`). |
| 502 | `AI_BAD_RESPONSE` | AI відповів, але відповідь не вдалося розібрати або вона не пройшла перевірки. |
| 502 | `AI_ERROR` | Сервіс AI повернув помилку (напр. недійсний ключ, збій сервісу). |
| 503 | `AI_NOT_CONFIGURED` | `GEMINI_API_KEY` не задано. |
| 503 | `AI_RATE_LIMITED` | Квоту безкоштовного тарифу AI вичерпано; спробуйте пізніше. |
| 503 | `AI_BUSY` | Провайдер AI тимчасово перевантажений (Gemini 503 «high demand»), навіть після одного автоматичного повтору. |
| 504 | `AI_TIMEOUT` | AI не відповів за `AI_TIMEOUT_SECONDS`. |
| інші 4xx | `HTTP_ERROR` | Будь-яка інша помилка рівня HTTP, не вказана вище (загальний випадок). |
| 500 | `INTERNAL_ERROR` | Будь-яка інша неочікувана помилка. Лише загальне повідомлення. |

<a id="33-mobile-side-errors"></a>
### 3.3 Помилки на стороні застосунку

| Помилка застосунку | Причина | Повідомлення користувачу | Retry |
|---|---|---|---|
| `EmptyInput` | Текст порожній або коротший за 3 символи (перевіряється **до** надсилання, запит не робиться). | «Please describe your eco action (at least 3 characters).» | – (виправити текст) |
| `TooLong` | Текст довший за 500 символів (перевіряється до надсилання). | «Description is too long (max 500 characters).» | – (виправити текст) |
| `InvalidDistance` | Відстань не число, ≤ 0 або > 200 км (перевіряється до надсилання; порожнє поле — без відстані). | «Distance must be a number greater than 0 and at most 200 km.» | – (виправити відстань) |
| `NoConnection` | Backend недоступний: неправильний IP, сервер вимкнено, телефон не в тій самій Wi-Fi мережі. Включає тайм-аут під час **з'єднання** (напр. брандмауер Windows мовчки відкидає з'єднання). | «Can't reach the server. Check that it is running and you are on the same Wi-Fi.» | так, а також **Save for later** (зберігає запит як `WAITING` у локальній історії) |
| `Timeout` | З'єднання встановлено, але відповіді немає протягом тайм-ауту читання клієнта (30 с). | «The server took too long to respond.» | так |
| `Server` | Backend повернув 4xx/5xx у спільному форматі помилки. | `error.message` з відповіді. | так |
| `InvalidResponse` | Відповідь не є коректним JSON, має неочікувану структуру або невідому категорію. | «Received an unexpected response from the server.» | так |
| `Unknown` | Будь-що інше. | «Something went wrong. Please try again.» | так |

Застосунок ніколи не падає через ці помилки. Він завжди виходить зі стану **Loading** і показує **Error**.
Жодна з цих помилок не зберігається в локальній історії; зберігаються лише успішні результати (`COMPLETE`) і запити,
збережені через **Save for later** (`WAITING`, без результату) ([security.md → Local history](security.md#local-history-phase-4)).

### 3.4 Тайм-аути

| Де | Значення | Де налаштовується |
|---|---|---|
| Backend → Gemini | 20 с загалом, включно з одним автоматичним повтором (через 1 с), якщо Gemini відповідає 503 | змінна `AI_TIMEOUT_SECONDS` |
| Застосунок → backend (з'єднання) | 10 с | константа в застосунку; перевищення → `NoConnection` |
| Застосунок → backend (читання) | 30 с | константа в застосунку; довший за тайм-аут backend, тому `504` від backend надходить першим |

## 4. Приклади

### 4.1 Коректний запит

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Cycled 5 km to university instead of taking the bus"}'
```

Відповідь `200 OK`:

```json
{
  "category": "transport",
  "is_eco_action": true,
  "co2_saved_kg": 0.5,
  "tip": "Try cycling at least three times a week to make it a habit.",
  "processing_time_ms": 1240,
  "source": "ai",
  "transport_mode": "bicycle"
}
```

### 4.2 Некоректний запит: порожній текст

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "   "}'
```

Відповідь `422 Unprocessable Entity`:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Text must be between 3 and 500 characters.",
    "details": [
      { "field": "text", "issue": "too_short" }
    ]
  }
}
```

### 4.3 Коректний запит з відстанню

```bash
curl -X POST http://192.168.0.105:8000/api/v1/analyze \
  -H "Content-Type: application/json" \
  -d '{"text": "Walked to university instead of taking a taxi", "distance_km": 2}'
```

Відповідь `200 OK` (та сама структура, що й у 4.1; значення CO₂ розраховано для 2 км).

Неправильна відстань, напр. `"distance_km": 0`, дає `422`:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Distance must be a number greater than 0 and at most 200 km.",
    "details": [
      { "field": "distance_km", "issue": "too_small" }
    ]
  }
}
```

*(IP `192.168.0.105` — лише приклад. Адресу, використану в цьому проєкті, наведено в [integration.md](integration.md).)*

## 5. Конфігурація (змінні середовища backend)

| Змінна | Обов'язкова | Типово | Опис |
|---|---|---|---|
| `GEMINI_API_KEY` | так (для реального AI) | – | Безкоштовний ключ із Google AI Studio. Ніколи не комітиться. |
| `GEMINI_MODEL` | ні | `gemini-3.5-flash-lite` | Назва моделі Gemini. |
| `AI_TIMEOUT_SECONDS` | ні | `20` | Тайм-аут одного виклику AI. |
| `AI_MODE` | ні | `gemini` | `gemini` — реальний AI, `fake` — фіксована тестова відповідь (ключ не потрібен). |
| `AI_FALLBACK_ENABLED` | ні | `false` | `true`: якщо AI не відповів, повернути грубу оцінку за правилами (`"source": "fallback"`) замість помилки `AI_*`. |
| `TEST_SCENARIO` | ні | `none` | Лише для обов'язкових перевірок: `ai_error` (AI завжди падає → `502 AI_ERROR`), `invalid_json` (`/analyze` повертає 200 зі зламаним JSON). |
| `HOST` / `PORT` | ні | `0.0.0.0` / `8000` | Адреса, яку слухає сервер. |

## 6. Weekly Eco Coach: `POST /api/v1/coach`

Фаза 6, варіант B: окрема AI-задача. Застосунок надсилає **лише агреговані числа чекліста цього тижня** (без текстів
описів, без персональних даних); backend повертає до 3 конкретних дій для ще не виконаних цілей.
Дизайн і критерії приймання: [plans/phase6-eco-coach-plan.md](plans/phase6-eco-coach-plan.md).
Деталі AI: [ai-component.md](ai-component.md#2-weekly-eco-coach).

### 6.1 Запит: `CoachRequest`

| Поле | Тип | Обов'язкове | Правила |
|---|---|---|---|
| `goals` | array | **так** | рівно 5 елементів, кожна ціль один раз |
| `goals[].goal` | string enum | **так** | `cycle_or_walk_km`, `plant_meals`, `recycle`, `save_water`, `save_co2_kg` |
| `goals[].current` | number | **так** | скінченне, 0 ≤ current ≤ 10 000 |
| `goals[].target` | number | **так** | скінченне, 0 < target ≤ 1 000 |
| `language` | string enum | ні (типово `en`) | `en` або `uk`: мова порад |

Невідомі поля → `422`. Приклад:

```json
{
  "goals": [
    {"goal": "cycle_or_walk_km", "current": 12.5, "target": 20},
    {"goal": "plant_meals", "current": 1, "target": 3},
    {"goal": "recycle", "current": 2, "target": 2},
    {"goal": "save_water", "current": 0, "target": 3},
    {"goal": "save_co2_kg", "current": 3.4, "target": 5}
  ],
  "language": "en"
}
```

<a id="62-response-200-ok-coachresponse"></a>
### 6.2 Відповідь `200 OK`: `CoachResponse`

| Поле | Тип | Примітки |
|---|---|---|
| `suggestions` | array, 0–3 | упорядковано за пріоритетом; порожній, коли всі цілі виконано |
| `suggestions[].goal` | goal enum | завжди одна з **невиконаних** цілей (гарантує backend) |
| `suggestions[].title` | string, ≤ 60 символів | коротко, напр. «Bike to university twice» |
| `suggestions[].action` | string, ≤ 200 символів | один конкретний крок запитаною мовою |
| `suggestions[].estimated_co2_kg` | number, 0–20 | приблизна оцінка (показується з «≈») |
| `summary` | string, ≤ 200 символів | одне підбадьорливе речення |
| `all_goals_done` | boolean | `true`: пропонувати нічого (AI не викликається) |
| `source` | `"ai"` / `"fallback"` / `"rules"` | `fallback`: план за правилами після збою AI (`AI_FALLBACK_ENABLED=true`); `rules`: усі цілі виконано, відповідь без AI |
| `processing_time_ms` | integer | |

Оцінки **впевненості немає**: модель не дає каліброваної ймовірності, тому вона не вигадується.

```json
{
  "suggestions": [
    {"goal": "save_water", "title": "Shorter showers", "action": "Keep your next three showers under 5 minutes.", "estimated_co2_kg": 0.9},
    {"goal": "cycle_or_walk_km", "title": "Bike to university", "action": "Cycle instead of taking the bus on two days (about 8 km).", "estimated_co2_kg": 1.2},
    {"goal": "plant_meals", "title": "Two plant-based lunches", "action": "Swap meat for beans or lentils in two lunches.", "estimated_co2_kg": 2.0}
  ],
  "summary": "Great progress: water and two lunches will close most of your gaps.",
  "all_goals_done": false,
  "source": "ai",
  "processing_time_ms": 1450
}
```

### 6.3 Коли результату немає

| Ситуація | Відповідь |
|---|---|
| Усі цілі виконано | `200`, `all_goals_done: true`, `suggestions: []`, `source: "rules"`, привітання; AI не викликається |
| Некоректний запит (ціль відсутня чи повторюється, значення поза діапазоном, невідома мова) | `422 VALIDATION_ERROR` |
| AI не налаштовано / помилка / тайм-аут / перевантаження / ліміт квоти | `503` / `502` / `504` з кодами з [розділу 3.2](#32-server-side-errors) або fallback-план, якщо увімкнено |
| Відповідь AI непридатна (зламаний JSON або після перевірок немає жодної коректної поради для невиконаної цілі) | `502 AI_BAD_RESPONSE` або fallback-план, якщо увімкнено |
| Застосунок не може зв'язатися з backend | категорії помилок застосунку з [розділу 3.3](#33-mobile-side-errors), з Retry |
