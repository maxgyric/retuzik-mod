# Ретузік — кіт-компаньйон для Minecraft 1.21.1

Мод для **Minecraft Java Edition 1.21.1** на **NeoForge**. Ретузік — самостійний кіт-компаньйон,
який поступово знайомиться зі світом Minecraft, памʼятає пригоди і звикає до гравця.
Працює повністю офлайн, без жодних нейромереж і API.

> Зараз готово: **етапи 1–2** (проєкт, сутність, модель, анімації, міміка). Що саме працює і
> чого ще немає — у [docs/STATUS.md](docs/STATUS.md).

## Встановлення

1. Встанови **NeoForge 21.1.x** для Minecraft 1.21.1 (інсталер з <https://neoforged.net>).
   В офіційному лаунчері або Prism Launcher зʼявиться профіль NeoForge.
2. Завантаж `retuzik-x.y.z.jar`: вкладка **Actions** цього репозиторію → останній зелений запуск →
   **Artifacts → retuzik-mod-jar** (це zip, усередині jar).
3. Поклади jar у папку `mods` профілю NeoForge. GeckoLib уже вбудований у jar, окремо ставити не треба.
4. Запусти гру з профілем NeoForge.

## Як покликати Ретузіка

- Творчий режим → вкладка **Яйця виклику** → «Яйце виклику Ретузіка».
- Або командою: `/summon retuzik:retuzik`.

## Команди для перевірки (потрібні чити)

| Команда | Що робить |
|---|---|
| `/retuzik expression <вираз>` | показати емоцію: `neutral cute happy calm curious scared angry sad tired surprised annoyed sleeping`, або `auto` |
| `/retuzik pose <поза>` | `stand sit lie sleep` |
| `/retuzik anim <дія>` | `yawn stretch startle happy_hop shake sniff paw_swipe eat meow nuzzle hurt look_around dig wave` |
| `/retuzik info` | стан найближчого Ретузіка |

## Для розробки

- Збірка: `./gradlew build` (потрібен JDK 21). Готовий jar — у `build/libs/`.
- GitHub Actions збирає мод на кожен push.
- Модель, текстура й анімації генеруються скриптом:
  `python3 tools/model/retuzik_model.py build` (а `preview` малює кадри в `build/preview/`).
  Скін лежить у `tools/model/skin.png`.
- Архітектура: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). Перевірка: [docs/TESTING.md](docs/TESTING.md).
