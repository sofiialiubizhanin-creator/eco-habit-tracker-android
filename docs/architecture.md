# Архітектура: EcoHabit (поточна реалізація)

Система складається з трьох компонентів: **Android-застосунку** (Kotlin, Compose, MVVM) з **локальною базою Room**,
**FastAPI-backend** на ПК і **AI-компонента** (Google Gemini API), до якого звертається лише backend.
Ключ API ніколи не залишає backend. Історія зберігається лише на телефоні.

```mermaid
flowchart LR
    User((Користувач))

    subgraph Mobile["Android-застосунок (Kotlin, Jetpack Compose, MVVM)"]
        Tabs["MainActivity<br/>вкладки: Analyze / History / Progress"]
        ProgressUI["ProgressScreen + ProgressViewModel<br/>тижневий чекліст, бейджі<br/>(domain/progress: чистий Kotlin),<br/>картка Weekly Eco Coach"]
        CoachRepo["NetworkCoachRepository<br/>5 чисел цілей + мова → JSON,<br/>JSON → CoachPlan"]
        AnalyzeUI["AnalyzeScreen<br/>текст, необов'язкова відстань (км),<br/>Analyze, результат / помилка + Retry"]
        AnalyzeVM["AnalyzeViewModel<br/>Idle / Loading / Success / Error"]
        Repo["NetworkEcoRepository<br/>перевіряє введення, JSON → домен,<br/>винятки → AnalysisError"]
        Http["Retrofit + OkHttp<br/>BACKEND_URL з local.properties"]
        HistoryUI["HistoryScreen + HistoryDetailScreen<br/>список, деталі, видалення / очищення (з підтвердженням),<br/>Send now для записів WAITING"]
        HistoryVM["HistoryViewModel<br/>Loading / Empty / Content,<br/>захист від подвійного надсилання"]
        HistoryRepo["RoomHistoryRepository"]
        DB[("Room: ecohabit.db (схема v3)<br/>таблиця history_records<br/>COMPLETE / WAITING, transport_mode")]
    end

    subgraph Backend["Backend (Python, FastAPI) на ПК"]
        Health["GET /health"]
        Analyze["api/routes/analyze.py<br/>POST /api/v1/analyze<br/>схеми: text, distance_km"]
        Deps["api/dependencies.py<br/>composition root"]
        Service["services/AnalysisService<br/>перевіряє відповідь AI,<br/>перераховує CO₂ під поле відстані"]
        Port["domain/AnalysisProvider<br/>(інтерфейс)"]
        Clients["infrastructure/providers<br/>Gemini · Mock · Fallback ·<br/>NotConfigured · Failing"]
        Config["core/config.py<br/>GEMINI_API_KEY, GEMINI_MODEL, AI_MODE,<br/>AI_TIMEOUT_SECONDS, AI_FALLBACK_ENABLED,<br/>TEST_SCENARIO"]
    end

    subgraph AI["AI-компонент"]
        Gemini["Google Gemini API, безкоштовний тариф<br/>gemini-3.5-flash-lite<br/>категорія, еко?, CO₂, порада, використана відстань"]
    end

    User --> Tabs
    Tabs --> AnalyzeUI
    Tabs --> HistoryUI
    Tabs --> ProgressUI
    ProgressUI -- "спостерігає" --> HistoryRepo
    ProgressUI -- "Get my eco plan" --> CoachRepo --> Http
    Http -- "POST /api/v1/coach" --> CoachRoute["api/routes/coach.py"] --> CoachSvc["services/CoachService<br/>prepare → invoke → transform"]
    CoachSvc --> CoachPort["domain/CoachProvider<br/>(інтерфейс)"] --> Clients
    AnalyzeUI <--> AnalyzeVM
    AnalyzeVM --> Repo --> Http
    Http -- "HTTP JSON через Wi-Fi<br/>http://&lt;IP ПК&gt;:8000" --> Analyze
    Http -.-> Health
    Analyze --> Service --> Port --> Clients
    Deps -. "створює" .-> Service
    Deps -. "обирає" .-> Clients
    Deps --> Config
    Clients -- "HTTPS, ключ у заголовку" --> Gemini
    Gemini -- JSON --> Clients
    Service -- "AnalyzeResponse / JSON помилки" --> Http
    AnalyzeVM -- "зберігає при успіху;<br/>WAITING через Save for later" --> HistoryRepo
    HistoryVM -- "Send now" --> Repo
    HistoryUI <--> HistoryVM --> HistoryRepo --> DB
```

## Основний потік даних

1. Користувач вводить опис, за бажанням відстань у км, і натискає **Analyze**. ViewModel переходить у стан **Loading**.
2. `NetworkEcoRepository` перевіряє введення локально (текст 3–500 символів; відстань порожня або 0 < d ≤ 200,
   кома чи крапка). Неправильне введення → одразу **Error**, запит не надсилається.
3. Retrofit надсилає `POST /api/v1/analyze` з `{"text": "...", "distance_km": 5}` (відстань — лише якщо введено).
4. FastAPI перевіряє тіло запиту за допомогою Pydantic. Помилка → `422 VALIDATION_ERROR` у спільному форматі помилок.
5. Router викликає `AnalysisService`, який звертається до провайдера через інтерфейс `AnalysisProvider`. З реальним AI
   це `GeminiProvider`: він надсилає текст і, окремою частиною, відстань, з JSON-схемою відповіді;
   один автоматичний повтор, якщо Gemini відповідає 503. (З `AI_FALLBACK_ENABLED=true` його обгортає `FallbackProvider`.)
6. Сервіс робить поле відстані пріоритетним (якщо Gemini використав іншу відстань, CO₂ перераховується),
   перевіряє відповідь (відома категорія, CO₂ 0–100 кг, непорожня порада) і повертає доменний `Analysis`; router
   перетворює його на `200 AnalyzeResponse` (`source: "ai"` або `"fallback"`). Збої AI — це доменні помилки, які
   `api/error_handlers.py` перетворює на контрольовані `502` / `503` / `504` з безпечними повідомленнями (або на
   fallback-відповідь, якщо її ввімкнено).
7. Застосунок перетворює JSON на `EcoAnalysis` і показує **Success**. **Лише тоді** результат зберігається в локальній
   історії (текст, відстань, результат, час отримання, статус `COMPLETE`). Будь-який збій → **Error** + Retry, нічого
   не зберігається.
8. Якщо backend недоступний (`NoConnection`), картка помилки також пропонує **Save for later**: надісланий текст і
   відстань зберігаються зі статусом `WAITING` без результату (однаковий запит, що очікує, не зберігається двічі).
9. Вкладка History спостерігає за базою: найновіші зверху, оновлюється автоматично, деталі лише для читання.
   Запис `WAITING` має кнопку **Send now**: у разі успіху він отримує результат, стає `COMPLETE` і переміщується нагору;
   у разі збою залишається `WAITING`. Подвійне надсилання блокується у ViewModel (ID запитів у процесі) і в базі
   (`completeWaiting` оновлює лише рядки, що досі `WAITING`).
   Видалення одного запису чи очищення всієї історії потребує підтвердження.

<a id="weekly-eco-coach-data-flow-phase-6"></a>
### Потік даних Weekly Eco Coach (фаза 6)

1. Вкладка Progress → **Get my eco plan**: `ProgressViewModel` бере поточний `WeeklyChecklist` (стан Loading).
2. `NetworkCoachRepository` готує запит: лише 5 чисел цілей і `en`/`uk` → `POST /api/v1/coach`.
3. `CoachService.prepare_goals` перевіряє їх і сортує невиконані цілі; якщо все виконано → `source: "rules"`, без виклику AI.
4. `CoachProvider.plan` (Gemini, температура 0.4, JSON-схема) пропонує дії для невиконаних цілей.
5. `transform_plan` залишає лише коректні поради для невиконаних цілей (не більше 3) → `CoachResponse`.
6. Застосунок показує картки плану, «усе виконано» або помилку з Retry (ті самі категорії помилок, що й в аналізі).

### Тайм-аути та адреса (перевірено в ЛР7)

Адреса backend вшивається в застосунок під час збирання (`backend.url` з `android/local.properties` →
`BuildConfig.BACKEND_URL`). Тайм-аути: застосунок 10 с на з'єднання і 30 с на читання; backend → Gemini 20 с з одним
повтором на 503. Перевірку всього ланцюжка описано в [lab7-report.md](lab7-report.md#2-інтеграція).

## Компоненти та файли

| Компонент | Файли | Відповідальність |
|---|---|---|
| Навігація | `MainActivity.kt` | Нижні вкладки, системна кнопка «Назад» закриває деталі, створює ViewModel |
| Контейнер залежностей | `EcoHabitApp.kt` | Один раз створює базу Room, `HistoryRepository` і спільний `EcoApi` |
| UI аналізу | `ui/analyze/AnalyzeScreen.kt`, `AnalyzeUiState.kt`, `AnalyzeViewModel.kt` | Введення, 4 стани, Retry, збереження успішних результатів |
| Weekly Eco Coach (фаза 6) | застосунок: `data/NetworkCoachRepository.kt`, `domain/CoachPlan.kt`, `ui/progress/*`; backend: `api/routes/coach.py`, `schemas/coach.py`, `domain/coach.py`, `services/coach_service.py`, `infrastructure/providers/gemini_coach.py`, `mock_coach.py`, `fallback.py` | Друга AI-функція: план для невиконаних цілей тижня ([ai-component.md](ai-component.md#2-weekly-eco-coach)) |
| Progress | `domain/progress/Progress.kt`, `ui/progress/ProgressScreen.kt`, `ProgressViewModel.kt` | Тижневий чекліст і бейджі, обчислені із записів `COMPLETE`; виявлення «нового бейджа» в `AnalyzeViewModel` |
| UI історії | `ui/history/HistoryScreen.kt`, `HistoryDetailScreen.kt`, `SendUi.kt`, `HistoryViewModel.kt`, `HistoryUiState.kt` | Список, стани «порожньо / завантаження», деталі, видалення / очищення з підтвердженням, надсилання запитів, що очікують |
| Спільний UI | `ui/common/CategoryUi.kt`, `ErrorUi.kt` | Назви та емодзі категорій, тексти помилок |
| Домен | `domain/EcoAnalysis.kt`, `AnalysisError.kt`, `HistoryRecord.kt` | Моделі застосунку, типи помилок, правила введення, інтерфейс `HistoryRepository` |
| Мережа | `data/EcoRepository.kt`, `data/remote/EcoApi.kt`, `AnalyzeDtos.kt` | Валідація, HTTP, JSON ↔ домен, відображення помилок |
| Локальне сховище | `data/RoomHistoryRepository.kt`, `data/local/HistoryEntity.kt`, `HistoryDao.kt`, `EcoDatabase.kt` | Таблиця Room (схема v3, міграції 1 → 2 → 3), запити, рядок ↔ запис |
| API backend | `backend/app/main.py`, `api/routes/*`, `api/error_handlers.py`, `schemas/analyze.py` | Тонкі маршрути, центральне відображення помилок, схеми Pydantic |
| Зв'язування backend | `backend/app/api/dependencies.py` | Composition root: налаштування → провайдер → сервіс |
| Логіка backend | `backend/app/services/analysis_service.py`, `domain/*` | Use case, доменні моделі, помилки, інтерфейс провайдера |
| AI-провайдери | `backend/app/infrastructure/providers/gemini.py`, `mock.py`, `fallback.py`, `unavailable.py` | Реальний Gemini, mock, fallback, тестові провайдери |
| Конфігурація | `backend/app/core/config.py`, `backend/.env` (не в git), `android/local.properties` (не в git) | Ключі, модель, режим, тайм-аути, fallback, адреса backend |

<a id="backend-layers"></a>
## Шари backend

Починаючи з фази 5 (варіант B), backend побудовано за схемою **router → сервіс → інтерфейс провайдера → реалізація провайдера**:

| Шар | Пакет | Знає | Не повинен знати |
|---|---|---|---|
| API | `app/api/`, `app/schemas/` | FastAPI, Pydantic, HTTP-коди | Gemini, бізнес-правила |
| Composition root | `app/api/dependencies.py` | якого провайдера створити за налаштуваннями | — |
| Застосунковий (application) | `app/services/` | доменні моделі, інтерфейс провайдера | HTTP, Pydantic, Gemini |
| Домен | `app/domain/` | моделі, правила, помилки, `AnalysisProvider` | усе зовнішнє |
| Інфраструктура | `app/infrastructure/providers/` | REST API Gemini, httpx | HTTP-коди нашого API |
| Core | `app/core/` | налаштування (`.env`), логування | — |

Доменні помилки відображаються на HTTP в **одній таблиці** (`DOMAIN_ERRORS` в `api/error_handlers.py`). План і причини:
[plans/phase5-backend-refactoring-plan.md](plans/phase5-backend-refactoring-plan.md).

## Локальна база даних (Room, версія схеми 3)

Таблиця `history_records` у `ecohabit.db` (приватне сховище застосунку):

| Стовпець | Тип | Примітки |
|---|---|---|
| `id` | INTEGER, auto | локальний ID |
| `created_at` | INTEGER (epoch ms) | коли створено запис (отримано результат або збережено запит на потім) |
| `input_text` | TEXT | опис у тому вигляді, як надіслано (обрізаний, 3–500 символів) |
| `distance_km` | REAL, nullable | необов'язкова відстань |
| `category`, `is_eco_action`, `co2_saved_kg`, `tip`, `processing_time_ms` | nullable | результат; `NULL`, поки `WAITING` |
| `status` | TEXT | `COMPLETE` або `WAITING` |
| `completed_at` | INTEGER, nullable | коли отримано результат; порядок списку = `COALESCE(completed_at, created_at)`, найновіші зверху |
| `transport_mode` | TEXT, nullable | схема v3: `bicycle`, `walking`, `public_transport`, `carpool`, `other` для транспортних результатів; `NULL` для інших і для старих записів |

Міграція 1 → 2 (фаза 4 Advanced) перебудовує таблицю й зберігає всі наявні записи; міграція 2 → 3 (функція Progress)
додає nullable-стовпець `transport_mode`. Рядок показується як завершений, лише якщо його статус `COMPLETE` **і**
він має повний результат.

Детальні контракти: [api-spec.md](api-spec.md) (коротко — [api-contract.md](api-contract.md)). Як усе запустити:
[integration.md](integration.md). Дизайн історії: [plans/phase4-history-plan.md](plans/phase4-history-plan.md),
[plans/phase4-advanced-plan.md](plans/phase4-advanced-plan.md).

<a id="not-implemented-possible-extensions"></a>
## Не реалізовано (можливі розширення)

- Статистика CO₂ за день і місяць (є лише підсумок цього тижня та загальний підсумок: тижневий чекліст і
  бейдж CO₂ Hero), лічильник серій (streak), щоденні нагадування та власні тижневі цілі користувача (чекліст фіксований)
  ([requirements.md](requirements.md), ФВ 7–8 «частково»).
- Автентифікація, HTTPS і rate limiting для backend ([security.md](security.md), відомі обмеження;
  [known-limitations.md](known-limitations.md)).
