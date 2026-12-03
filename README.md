# EcoHabit: трекер еко-звичок для Android

EcoHabit — безкоштовний Android-застосунок, який допомагає формувати екологічні щоденні звички й бачити їхній
реальний вплив. Користувач описує еко-дію своїми словами (напр. *«поїхав до університету на велосипеді замість
автобуса»*) і може додати відстань. Backend за допомогою AI-моделі визначає категорію дії, оцінює, скільки CO₂
зекономлено, і пропонує коротку пораду. Застосунок показує результат і зберігає історію успішних результатів на
телефоні.

> Навчальний проєкт. Повністю безкоштовний: Android Studio, бібліотеки з відкритим кодом і безкоштовний тариф Gemini API.

<a id="area-ecology"></a>
## Галузь: екологія

Зміна клімату та відходи — одні з найгостріших проблем сьогодення, але більшість людей не знає, наскільки важливі
їхні маленькі щоденні рішення. Особистий трекер звичок перетворює абстрактну пораду «будь екологічним» на вимірюваний
прогрес, що мотивує. Тому це добре підходить для мобільного застосунку, яким користуються щодня.

**Цільова аудиторія:** студенти й дорослі (16–45 років), які хочуть жити екологічніше, але потребують мотивації
та простого зворотного зв'язку.

## Функції

```
Телефон (EcoHabit) --HTTP JSON, Wi-Fi--> Backend (FastAPI на ПК) --HTTPS--> Gemini API
        │
        └── база Room на телефоні (історія)
```

1. Вкладка **Analyze**: користувач вводить опис, за бажанням **відстань у км**, і натискає **Analyze**.
2. Застосунок перевіряє введення і надсилає `POST /api/v1/analyze` на backend.
3. Backend перевіряє запит і просить Gemini класифікувати дію; поле відстані має пріоритет над відстанню в тексті.
4. Backend перевіряє відповідь AI і повертає JSON: категорію, еко так/ні, оцінку зекономленого CO₂, пораду й час обробки.
5. Застосунок показує картку результату (або помилку з **Retry**). Кожен **успішний** результат зберігається на телефоні.
6. Вкладка **History**: збережені результати від найновіших; натискання відкриває деталі; можна видалити один запис або
   очистити все (з підтвердженням). Історія зберігається після перезапуску.
7. **Немає зв'язку?** При «Can't reach the server» запит можна зберегти кнопкою **Save for later** (статус ⏳ Waiting) і
   надіслати пізніше з History кнопкою **Send now**; у разі успіху він отримує результат.
8. Вкладка **Progress** 🏆: тижневий чекліст (5 цілей, відмічається сам за результатами цього тижня, скидається щопонеділка) і
   8 бейджів з емодзі-наліпками (напр. 🚲 *Cyclist*: 100 км на велосипеді), обчислені з історії. Якщо результат приносить
   бейдж, на картці результату з'являється «🎉 New badge». AI також повертає вид транспорту (велосипед, пішки, …).
9. **Weekly Eco Coach** 💡 (фаза 6, друга AI-функція): на вкладці Progress кнопка **Get my eco plan** надсилає лише
   5 чисел чекліста цього тижня на `POST /api/v1/coach`; Gemini повертає до 3 конкретних кроків для невиконаних цілей,
   кожен з оцінкою зекономленого CO₂ (англійською або українською, за мовою телефона).

## Технології

| Частина | Технологія |
|---|---|
| Мобільний застосунок | Kotlin, Jetpack Compose + Material 3, MVVM (ViewModel + Repository), Retrofit + OkHttp + kotlinx.serialization, **Room** (+ KSP) |
| Backend API | Python 3.12+, FastAPI, Pydantic, Uvicorn, httpx; шари: router → service → інтерфейс провайдера (фаза 5) |
| AI-компонент | Google Gemini API, `gemini-3.5-flash-lite` (безкоштовний тариф), викликається лише з backend |
| Конфігурація | Змінні середовища (`backend/.env`), `android/local.properties`; жоден із файлів не комітиться |
| Тести | pytest (**189** тестів backend, з них 40 контрактних HTTP-тестів), JUnit + MockWebServer (**93** unit-тести Android + шаблонний `ExampleUnitTest`), 5 instrumented-тестів Room |

## Структура репозиторію

```
android/                 проєкт Android Studio (відкривати цю папку в Android Studio)
  app/src/main/java/com/ecohabit/app/
    MainActivity.kt        нижні вкладки Analyze / History / Progress
    EcoHabitApp.kt         створює базу даних, репозиторій історії та спільний API-клієнт
    domain/                моделі застосунку, помилки, правила введення, інтерфейс HistoryRepository
      progress/            тижневий чекліст і бейджі (чистий Kotlin)
    data/                  мережевий репозиторій, репозиторій історії на Room
      remote/              Retrofit API, JSON DTO
      local/               сутність Room, DAO, база даних
    ui/analyze/            екран Analyze, ViewModel, стан UI
    ui/history/            список History, деталі, надсилання запитів, що очікують, ViewModel
    ui/progress/           вкладка Progress: чекліст і бейджі, ViewModel
    ui/common/             спільні тексти категорій і помилок
  app/src/test/            unit-тести (запускаються на ПК)
  app/src/androidTest/     тест Room DAO (запускається на телефоні)
backend/                 сервіс FastAPI (див. backend/README.md)
  app/                     api/ (маршрути, DI, обробники помилок), schemas/, domain/, services/,
                           infrastructure/providers/ (Gemini, Mock, Fallback), core/ (конфігурація, логування)
  tests/                   тести pytest
  evaluate_ai.py           скрипт оцінювання AI
  list_models.py           показує моделі Gemini, доступні для вашого ключа
docs/                    база знань (див. таблицю нижче)
  plans/                   плани фаз, плани з контекстом / без контексту та їх порівняння
ai-instructions.md       правила для AI-агентів (на нього посилається CLAUDE.md)
PROMPTS.md               усі промпти, надіслані AI-агенту під час розробки
```

## Запуск (Windows + телефон Android)

Покрокова інструкція (backend, мережа, брандмауер, застосунок, усунення проблем): [docs/integration.md](docs/integration.md).

1. **Backend:** у папці `backend` створити `.venv`, виконати `pip install -r requirements-dev.txt`, скопіювати
   `.env.example` у `.env`, задати `AI_MODE=gemini` і `GEMINI_API_KEY=<ваш ключ>` (або `AI_MODE=fake`), запустити `python -m app`.
2. **Мережа:** ПК і телефон в одній Wi-Fi мережі; порт 8000 дозволено в брандмауері Windows;
   `http://<PC_IP>:8000/health` відкривається в браузері телефона.
3. **Застосунок:** додати `backend.url=http://<PC_IP>:8000/` в `android/local.properties`, відкрити `android` в Android Studio,
   підключити телефон і натиснути **Run ▶**.

## Перевірка

| Що | Як | Очікувано |
|---|---|---|
| Тести backend | `python -m pytest` у `backend` (venv активовано) | 189 пройдено |
| Лише контракт backend | `python -m pytest tests/test_contract.py` | 40 пройдено |
| Fallback-провайдер | `.env`: `AI_FALLBACK_ENABLED=true`, `TEST_SCENARIO=ai_error` → Analyze | `200`, `"source": "fallback"` |
| Unit-тести Android | Android Studio: ПКМ на `app/src/test/java` → **Run 'All Tests'** | 94 пройдено (93 + шаблонний `ExampleUnitTest`) |
| Тести Room DAO | ПКМ на `app/src/androidTest/.../HistoryDaoTest` → **Run** (телефон підключено) | 5 пройдено |
| API вручну | Swagger UI → `POST /api/v1/analyze`, приклади в [backend/README.md](backend/README.md) | Відповіді як в [api-spec.md](docs/api-spec.md) |
| Якість AI | Друге вікно: `.venv\Scripts\python evaluate_ai.py` (backend працює з `AI_MODE=gemini`) | Записує [docs/ai-evaluation.md](docs/ai-evaluation.md) |
| Якість коуча | `.venv\Scripts\python evaluate_coach.py` (`AI_MODE=gemini`, сервер не потрібен) | Записує [docs/coach-evaluation.md](docs/coach-evaluation.md); усі 7 критеріїв приймання виконано |
| Weekly Eco Coach у застосунку | Перевірки C1–C8 у [test-report.md](docs/test-report.md#phase-6-weekly-eco-coach) | Усі пройдено |
| Основний сценарій | 6 обов'язкових перевірок у [test-report.md](docs/test-report.md) | Усі пройдено |
| Поле відстані | Рядки Swagger у [backend/README.md](backend/README.md); «Phase 3» у [test-report.md](docs/test-report.md#phase-3-distance-field) | Поле має пріоритет над текстом |
| Історія | Перевірки H1–H11 у [test-report.md](docs/test-report.md#phase-4-local-history) | Усі пройдено, також після перезапуску |
| Progress і бейджі | Перевірки P1–P8 у [test-report.md](docs/test-report.md#progress-weekly-checklist-and-badges) | Усі пройдено |
| Запити, що очікують | Перевірки W1–W9 у [test-report.md](docs/test-report.md#phase-4-advanced-waiting-requests) | Усі пройдено |
| Фінальна збірка (ЛР7) | Перевірки F1–F8 у [lab7-report.md](docs/lab7-report.md) | Усі пройдено |

## Документація (база знань)

| Документ | Зміст |
|---|---|
| [Вимоги](docs/requirements.md) | Функціональні вимоги зі статусом реалізації, нефункціональні вимоги та вимоги безпеки |
| [Архітектура](docs/architecture.md) | Діаграма компонентів, потік даних, файли кожного компонента |
| [AI-компонент](docs/ai-component.md) | Обидві AI-функції (аналіз, Weekly Eco Coach): модель, параметри, промпти, конвеєри, якість |
| [Базова лінія фази 6](docs/baseline-phase6.md) | Версія, результати й обмеження до Weekly Eco Coach |
| [Специфікація API](docs/api-spec.md) | Сценарій, endpoints, моделі (зокрема `distance_km`), помилки, тайм-аути, приклади, конфігурація |
| [Повна інтеграція](docs/integration.md) | Запуск телефон + backend, використана адреса, усунення проблем |
| [Тестування](docs/testing.md) | Команди запуску тестів, обов'язкові сценарії |
| [Звіт про тестування](docs/test-report.md) | Обов'язкові перевірки (фаза 2), поле відстані (фаза 3), історія (фаза 4), автотести |
| [Оцінювання AI](docs/ai-evaluation.md) | Тестові входи: очікуваний і фактичний результат, час, висновки |
| [Оцінювання коуча](docs/coach-evaluation.md) | Weekly Eco Coach: 8 сценаріїв проти критеріїв приймання, висновки |
| [Звіт ЛР7](docs/lab7-report.md) | [Фінальний сценарій](docs/final-scenario.md), інтеграція, поведінка інтерфейсу, [перевірка AI](docs/lab7-ai-check.md), функціональні перевірки F1–F8 |
| [Перевірка безпеки](docs/security.md) | Секрети, персональні дані, збережені дані та як їх видалити, обмеження |
| [Відомі обмеження](docs/known-limitations.md) | Обмеження, технічний борг, ризики |
| [Рішення](docs/decisions.md) | Ключові рішення проєкту та їх причини |
| [Плани](docs/plans/) | [План без контексту](docs/plans/plan-a-without-context.md), [план з базою знань](docs/plans/plan-b-with-knowledge-base.md), [порівняння](docs/plans/comparison.md), [фаза 4](docs/plans/phase4-history-plan.md), [фаза 4 Advanced](docs/plans/phase4-advanced-plan.md), [фаза 5](docs/plans/phase5-backend-refactoring-plan.md), [Progress](docs/plans/progress-badges-plan.md), [фаза 6](docs/plans/phase6-eco-coach-plan.md) |
| [Чекліст вимог](docs/requirements-checklist.md) | Де виконано кожну вимогу завдання |
| [Інструкції для AI](ai-instructions.md) | Правила для AI-агентів у цьому репозиторії |
| [Звіт про промпти](PROMPTS.md) | Усі промпти, надіслані AI-агенту, з рішеннями та результатами |

<a id="status"></a>
## Стан

- [x] Фаза 1: ідея, вимоги, архітектура, репозиторій
- [x] Фаза 2: MVP (застосунок → backend → AI → застосунок), перевірено на фізичному пристрої
- [x] Фаза 3: база знань, плани з контекстом / без контексту, необов'язкове поле відстані
- [x] Фаза 4: локальна історія (Basic): збереження, список, деталі, видалення / очищення, зберігається після перезапуску
- [x] Фаза 4 Advanced: запити «Waiting» без зв'язку, ручне надсилання, захист від подвійного надсилання
- [x] Фаза 5: рефакторинг архітектури, **варіант B: backend FastAPI**, сценарій **«Проаналізувати еко-дію»**
  (`POST /api/v1/analyze`): router → service → інтерфейс `AnalysisProvider` → провайдери Gemini / Mock, composition root,
  центральне відображення помилок; розширення: **fallback-провайдер**. Без регресії: контрактні тести
  (`backend/tests/test_contract.py`) під час рефакторингу не змінювалися.
- [x] Додатково: вкладка **Progress** з тижневим чеклістом і бейджами, вид транспорту від AI, схема Room v3.
- [x] Фаза 6, варіант B: **Weekly Eco Coach**, друга AI-функція (`POST /api/v1/coach`, prepare → invoke → transform),
  базова лінія [docs/baseline-phase6.md](docs/baseline-phase6.md).
- [x] ЛР7: фінальна збірка, інтеграція, перевірка AI, функціональні перевірки F1–F8 ([звіт](docs/lab7-report.md)).
