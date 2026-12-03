# API-контракт (коротко)

Версія `v1`, JSON (UTF-8), імена полів у snake_case. Базова адреса: `http://<IP ПК у локальній мережі>:8000`.
Повна специфікація з прикладами (англійською): [api-spec.md](api-spec.md). Swagger UI: `/docs`.

Контракт зафіксовано тестами `backend/tests/test_contract.py` (40 тестів), і він має збігатися з
`backend/app/schemas/*` та `android/.../data/remote/*Dtos.kt`.

## Endpoints

| Метод | Шлях | Призначення |
|---|---|---|
| `GET` | `/health` | Перевірка сервера: `{"status": "ok", "version": "0.1.0", "ai_configured": true}` |
| `POST` | `/api/v1/analyze` | Основний сценарій: аналіз еко-дії |
| `POST` | `/api/v1/coach` | Weekly Eco Coach: план для невиконаних цілей тижня (фаза 6) |

## `POST /api/v1/analyze`

**Запит**

| Поле | Тип | Обов'язкове | Правила |
|---|---|---|---|
| `text` | string | так | 3–500 символів після обрізання пробілів |
| `distance_km` | number \| null | ні | 0 < d ≤ 200, скінченне число (не рядок) |

Інші поля заборонені (`422`). Поле відстані має пріоритет над відстанню в тексті.

**Відповідь `200`**

| Поле | Тип | Опис |
|---|---|---|
| `category` | enum | `transport`, `waste`, `water`, `energy`, `food`, `other` |
| `is_eco_action` | boolean | чи це екологічна дія |
| `co2_saved_kg` | number | 0–100, оцінка (у застосунку «≈») |
| `tip` | string | порада ≤ 200 символів мовою запиту |
| `transport_mode` | enum \| null | `bicycle`, `walking`, `public_transport`, `carpool`, `other`; лише для transport |
| `source` | enum | `ai` або `fallback` |
| `processing_time_ms` | integer | час обробки на сервері |

## `POST /api/v1/coach`

**Запит**: `goals` — рівно 5 цілей, кожна один раз (`cycle_or_walk_km`, `plant_meals`, `recycle`, `save_water`,
`save_co2_kg`) з `current` (0–10 000) і `target` (0 < t ≤ 1 000); `language` — `en` (типово) або `uk`.
Тексти дій та історія **не** надсилаються.

**Відповідь `200`**: `suggestions` (0–3: `goal`, `title` ≤ 60, `action` ≤ 200, `estimated_co2_kg` 0–20), `summary`
(≤ 200), `all_goals_done`, `source` (`ai` / `fallback` / `rules`), `processing_time_ms`. Поради лише для
невиконаних цілей; якщо все виконано — `source: "rules"`, AI не викликається.

## Помилки

Єдиний формат для всіх помилок, без stack trace і без «сирих» помилок Gemini:

```json
{"error": {"code": "VALIDATION_ERROR", "message": "Text must be between 3 and 500 characters.",
           "details": [{"field": "text", "issue": "too_short"}]}}
```

| HTTP | `code` | Коли |
|---|---|---|
| 400 | `INVALID_JSON` | тіло запиту — не JSON |
| 422 | `VALIDATION_ERROR` | порушено правила полів, невідоме поле |
| 404 / 405 | `NOT_FOUND` / `METHOD_NOT_ALLOWED` | невідомий шлях / метод |
| 502 | `AI_BAD_RESPONSE` | відповідь AI не пройшла перевірки |
| 502 | `AI_ERROR` | помилка сервісу AI (напр. невірний ключ) |
| 503 | `AI_NOT_CONFIGURED` / `AI_RATE_LIMITED` / `AI_BUSY` | немає ключа / вичерпано квоту / модель перевантажена |
| 504 | `AI_TIMEOUT` | AI не відповів за 20 с |
| 500 | `INTERNAL_ERROR` | будь-яка інша помилка, загальне повідомлення |

З `AI_FALLBACK_ENABLED=true` помилки `AI_*` замінюються відповіддю `200` з `source: "fallback"`.

**Помилки на стороні застосунку** (`AnalysisError`): `EmptyInput`, `TooLong`, `InvalidDistance` (перевірка до
надсилання), `NoConnection`, `Timeout` (30 с), `Server` (код і повідомлення з відповіді), `InvalidResponse`,
`Unknown`. Кожна показується зрозумілим текстом; мережеві та серверні — з кнопкою Retry.

## Тайм-аути

| Де | Значення | Результат при перевищенні |
|---|---|---|
| Застосунок → backend, з'єднання | 10 с | `NoConnection` |
| Застосунок → backend, читання | 30 с | `Timeout` |
| Backend → Gemini | 20 с (`AI_TIMEOUT_SECONDS`), один повтор на 503 | `504 AI_TIMEOUT` |

Перевірку узгодженості DTO застосунку зі схемами backend (ЛР7) див. у [lab7-report.md](lab7-report.md#2-інтеграція).
