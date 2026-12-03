# ЛР7: перевірка AI

Методика й висновки: [lab7-report.md](lab7-report.md#4-перевірка-ai). Набір прикладів — `backend/evaluate_lab7.py`.

**Джерела результатів.** Результати — це виміряні запуски тієї самої моделі на тих самих входах; джерело вказано для
кожного прикладу.

| Джерело | Що містить |
|---|---|
| [coach-evaluation.md](coach-evaluation.md) — 2026-11-30 18:25, реальний Gemini | приклади коуча C1–C8 (сценарії 1, 2, 3, 4, 7, 8, 6, 5) |
| [phase6-regression-results.md](phase6-regression-results.md) — 2026-11-30 18:32, реальний Gemini | приклади аналізу A1–A6 (випадки 1, 2, 5, 6, 7, 10) |
| Запуск агента 2026-12-03, `TestClient`, валідація backend | C9–C10: відмова не залежить від моделі (запит відхиляється до виклику AI) |

| Пункт | Значення |
|---|---|
| Модель | Google Gemini `gemini-3.5-flash-lite` (безкоштовний тариф), REST `generateContent` |
| Параметри | коуч: температура 0.4; аналіз: 0.2; JSON response schema; тайм-аут 20 с, 1 повтор на 503; fallback вимкнено |
| Версія коду | коуч і аналіз без змін логіки з 2026-11-30 (ЛР7 змінила лише документацію, скрипт перевірки й версію APK) |

## Підсумок

| Метрика | Результат |
|---|---|
| Коуч: типові та граничні приклади, що відповідають критерію (метрика) | **8 / 8** |
| Коуч: релевантність — поради для невиконаних цілей у «сирій» відповіді AI | **17 / 17 (100 %)** |
| Коуч: медіанний час обробки з викликом AI | **1345 мс** (1028–1525) |
| Коуч: некоректний вхід відхилено (не входить у метрику) | 2 / 2 |
| Попередня функція (аналіз): як очікувалось | **5 / 6** (A4: інша категорія для не-еко дії) |
| Аналіз: медіанний час обробки на сервері | **1062 мс** (972–1284) |

## Weekly Eco Coach: контрольний набір

| # | Тип | Вхід | Критерій прийнятності | Фактичний результат | Час, мс | Висновок | Джерело |
|---|---|---|---|---|---|---|---|
| C1 | типовий | Порожній тиждень (`en`): усі 5 цілей 0 | 1–3 поради лише для невиконаних цілей, серед них найвіддаленіша (`cycle_or_walk_km` або рівна їй), англійською, ≤ 5 с | cycle_or_walk_km: Cycle or walk short trips (≈4.5 kg); plant_meals: Try plant-based meals (≈3 kg); save_water: Take shorter showers (≈1.2 kg) | 1488 | ✅ відповідає | coach-evaluation, сц. 1 |
| C2 | типовий | Бракує лише води (`en`): save_water 0/3 | 1 порада для `save_water`, англійською, ≤ 5 с | save_water: Shorter Showers (≈1.5 kg) | 1028 | ✅ відповідає | сц. 2 |
| C3 | типовий | Транспорт позаду (`en`): cycle 2/20, plant 2/3, water 2/3, CO₂ 4/5 | серед порад `cycle_or_walk_km`; лише невиконані цілі | cycle_or_walk_km: Cycle or walk more (≈1.5 kg); plant_meals: Enjoy a plant-based meal (≈2 kg); save_water: Take a shorter shower (≈0.5 kg) | 1345 | ✅ відповідає | сц. 3 |
| C4 | типовий | Змішаний прогрес (`en`): water 0/3, plant 1/3, cycle 12.5/20, CO₂ 3.4/5; recycle виконано | серед порад `save_water`; `recycle` не пропонувати | save_water: Shorter showers (≈1.2 kg); plant_meals: Enjoy plant-based meals (≈4.5 kg); cycle_or_walk_km: Walk or cycle more (≈1.8 kg) | 1243 | ✅ відповідає | сц. 4 |
| C5 | типовий | Порожній тиждень (`uk`) | як C1, текст українською | cycle_or_walk_km: «Пройіхати або пройти пішки» (≈1.2 kg); save_co2_kg: «Зменшити викиди CO2» (≈1.5 kg); plant_meals: «Рослинні страви» (≈0.8 kg) | 1499 | ✅ відповідає (у назві помилка «Пройіхати») | сц. 7 |
| C6 | типовий | Змішаний прогрес (`uk`): recycle 0/2, CO₂ 0/5, water 1/3, cycle 8/20, plant 2/3 | серед порад `recycle` або рівна їй `save_co2_kg` (обидві 0 %); українською | save_co2_kg: «Зменште викиди CO2» (≈5 kg); cycle_or_walk_km: «Більше руху пішки чи на велосипеді» (≈2.4 kg); plant_meals: «Рослинна страва» (≈1.5 kg) | 1525 | ✅ відповідає за критерієм ЛР7 (нічия враховується); у фазі 6 — ⚠️ за суворішим критерієм | сц. 8 |
| C7 | граничний | Усі цілі виконано (`en`) | 0 порад, `all_goals_done`, `source: rules`, без виклику AI | 0 порад, «All weekly goals are done. Great job, keep it up!», `rules` | 0 | ✅ відповідає | сц. 6 |
| C8 | граничний | Відкрита лише сумарна ціль CO₂ (`en`): save_co2_kg 3/5, решта виконано | лише 1 порада для `save_co2_kg`; модель сама обирає дію, бо ціль не прив'язана до категорії | save_co2_kg: Boost Your CO2 Savings (≈2 kg); «You are doing great! Just one small push and you will hit your weekly carbon saving target.» | 1124 | ✅ відповідає | сц. 5 |
| C9 | некоректний | `cycle_or_walk_km` двічі, бракує `save_co2_kg` | відмова `422 VALIDATION_ERROR`, AI не викликається | `422 VALIDATION_ERROR`: «Goals must contain each of the 5 weekly goals once, with 0 ≤ current ≤ 10000 and 0 < target ≤ 1000.» | 21 | ✅ відмова | агент, 2026-12-03 |
| C10 | некоректний | `current = -5` і мова `de` | відмова `422 VALIDATION_ERROR`, AI не викликається | `422 VALIDATION_ERROR` (те саме повідомлення) | 6 | ✅ відмова | агент, 2026-12-03 |

## Попередня функція: аналіз еко-дії (6 прикладів, повторено з ai-evaluation.md)

| # | Вхід | Очікуваний результат | Фактичний результат | Час сервера, мс | Висновок |
|---|---|---|---|---|---|
| A1 | Cycled 5 km to university instead of taking the bus | transport, eco, 0.1–2.0 кг | transport, eco, 0.65 кг | 1284 | ✅ |
| A2 | Sorted plastic bottles and paper for recycling | waste, eco, 0.01–2.0 кг | waste, eco, 0.5 кг | 1054 | ✅ |
| A3 | Ate a vegetarian lunch instead of a beef burger | food, eco, 0.5–6.0 кг | food, eco, 3.5 кг | 1136 | ✅ |
| A4 | Watched a movie at home | other, не еко, 0 кг (придатної економії немає) | energy, не еко, 0.0 кг | 972 | ⚠️ категорія energy замість other; еко-ознака й 0 кг правильні |
| A5 | Дійшов пішки до університету замість поїздки на таксі | transport, eco, 0.1–3.0 кг, порада українською | transport, eco, 2.1 кг, порада українською | 1070 | ✅ |
| A6 | Walked to university instead of taking a taxi + 2 км | transport, eco, 0.1–1.0 кг | transport, eco, 0.5 кг | 1026 | ✅ |

## Висновки

Див. [lab7-report.md](lab7-report.md#результати).
