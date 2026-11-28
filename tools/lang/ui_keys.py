# -*- coding: utf-8 -*-
"""Ключі інтерфейсу (меню, навички, перки, доручення) для uk_ua / ru_ru / en_us.
Запуск: python3 tools/lang/ui_keys.py — дописує/оновлює ключі в assets/retuzik/lang/*.json."""
import json, os, collections

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'retuzik', 'lang')

# key: (uk, ru, en)
K = collections.OrderedDict()
def k(key, uk, ru, en): K[key] = (uk, ru, en)

# ---- вкладки й загальне
k('retuzik.ui.tab.orders', 'Доручення', 'Поручения', 'Orders')
k('retuzik.ui.tab.status', 'Стан', 'Состояние', 'Status')
k('retuzik.ui.tab.skills', 'Навички', 'Навыки', 'Skills')
k('retuzik.ui.tab.knowledge', 'Знання', 'Знания', 'Knowledge')
k('retuzik.ui.tab.inventory', 'Інвентар', 'Инвентарь', 'Inventory')
k('retuzik.ui.tab.journal', 'Журнал', 'Журнал', 'Journal')
k('retuzik.ui.talk', 'Поговорити', 'Поговорить', 'Talk')
k('retuzik.ui.backpack', 'Рюкзак', 'Рюкзак', 'Backpack')
k('retuzik.ui.inventory', 'Інвентар', 'Инвентарь', 'Inventory')
k('retuzik.ui.open_backpack', 'Відкрити рюкзак', 'Открыть рюкзак', 'Open backpack')
k('retuzik.ui.equipment', 'Спорядження', 'Снаряжение', 'Equipment')
k('retuzik.ui.slots_used', 'Зайнято: %s / %s', 'Занято: %s / %s', 'Used: %s / %s')
k('retuzik.ui.food_count', 'Їжі: %s', 'Еды: %s', 'Food: %s')
k('retuzik.ui.give_hint', 'Хочеш щось дати — викинь річ поруч із ним (Q). Він підбере.',
  'Хочешь что-то дать — выброси вещь рядом с ним (Q). Он подберёт.',
  'Want to give him something? Drop it next to him (Q) and he will pick it up.')
k('retuzik.ui.slot.head', 'Голова', 'Голова', 'Head')
k('retuzik.ui.slot.chest', 'Тіло', 'Тело', 'Chest')
k('retuzik.ui.slot.legs', 'Ноги', 'Ноги', 'Legs')
k('retuzik.ui.slot.feet', 'Лапи', 'Лапы', 'Feet')
k('retuzik.ui.slot.mainhand', 'Права лапа', 'Правая лапа', 'Main paw')
k('retuzik.ui.slot.offhand', 'Ліва лапа', 'Левая лапа', 'Off paw')
k('retuzik.ui.current_order', 'Зараз доручено:', 'Сейчас поручено:', 'Current order:')
k('retuzik.ui.silent', 'Поки мовчить…', 'Пока молчит…', 'Quiet for now…')
k('retuzik.ui.muted', 'мовчить', 'молчит', 'muted')
k('retuzik.ui.offended', 'ображений', 'обижен', 'offended')
k('retuzik.ui.needs', 'Потреби', 'Потребности', 'Needs')
k('retuzik.ui.relation', 'Ставлення до тебе', 'Отношение к тебе', 'Towards you')
k('retuzik.ui.emotions', 'Емоції', 'Эмоции', 'Emotions')
k('retuzik.ui.traits', 'Характер', 'Характер', 'Personality')
k('retuzik.ui.health', 'Здоровʼя', 'Здоровье', 'Health')
k('retuzik.ui.satiety', 'Ситість', 'Сытость', 'Satiety')
k('retuzik.ui.energy', 'Бадьорість', 'Бодрость', 'Energy')
k('retuzik.ui.company', 'Компанія', 'Общество', 'Company')
k('retuzik.ui.trust', 'Довіра', 'Доверие', 'Trust')
k('retuzik.ui.attachment', 'Прихильність', 'Привязанность', 'Attachment')
k('retuzik.ui.level_of', 'Рівень %s / %s', 'Уровень %s / %s', 'Level %s / %s')
k('retuzik.ui.perk_open', '✔ Відкрито', '✔ Открыто', '✔ Unlocked')
k('retuzik.ui.perk_locked', 'Відкриється на рівні %s', 'Откроется на уровне %s', 'Unlocks at level %s')
k('retuzik.ui.perks_open', 'Відкрито %s з %s', 'Открыто %s из %s', '%s of %s unlocked')
k('retuzik.ui.known_label', 'речей знає', 'вещей знает', 'things known')
k('retuzik.ui.know_categories', 'Категорії', 'Категории', 'Categories')
k('retuzik.ui.recipes_tab', 'Рецепти', 'Рецепты', 'Recipes')
k('retuzik.ui.discoveries', 'Відкриття', 'Открытия', 'Discoveries')
k('retuzik.ui.know_count', 'Знає: %s', 'Знает: %s', 'Knows: %s')
k('retuzik.ui.no_discoveries', 'Ще нічого не відкрив — вирушайте разом у мандри!', 'Ещё ничего не открыл — отправляйтесь вместе в путь!', 'No discoveries yet — go on an adventure together!')
k('retuzik.ui.no_recipes', 'Поки нічого — покажи йому, як крафтити', 'Пока ничего — покажи ему, как крафтить', 'Nothing yet — show him how to craft')
k('retuzik.ui.day_short', 'д. %s', 'д. %s', 'd. %s')
k('retuzik.ui.day', 'День %s', 'День %s', 'Day %s')
k('retuzik.ui.now', 'Зараз: %s', 'Сейчас: %s', 'Now: %s')
k('retuzik.ui.loading', 'Завантаження…', 'Загрузка…', 'Loading…')
k('retuzik.ui.journal_empty', 'Журнал поки порожній', 'Журнал пока пуст', 'The journal is empty so far')
k('retuzik.ui.home_yes', 'Дім: %s бл.', 'Дом: %s бл.', 'Home: %s bl.')
k('retuzik.ui.home_far', 'Дім в іншому вимірі', 'Дом в другом измерении', 'Home in another dimension')
k('retuzik.ui.home_no', 'Дому ще немає', 'Дома ещё нет', 'No home yet')

# ---- групи доручень
k('retuzik.group.move', 'Рух', 'Движение', 'Movement')
k('retuzik.group.work', 'Робота', 'Работа', 'Work')
k('retuzik.group.defend', 'Захист', 'Защита', 'Defence')
k('retuzik.group.care', 'Турбота', 'Забота', 'Care')

# ---- доручення: назва + опис
orders = {
 'free': (('Роби, що хочеш', 'Скасовує доручення: живе своїм життям.'), ('Делай, что хочешь', 'Отменяет поручение: живёт своей жизнью.'), ('Do as you like', 'Cancels the order: he lives his own life.')),
 'come': (('Підійди', 'Підбігає до тебе.'), ('Подойди', 'Подбегает к тебе.'), ('Come here', 'Runs up to you.')),
 'follow': (('За мною', 'Ходить слідом, поки не скажеш інакше.'), ('За мной', 'Ходит следом, пока не скажешь иначе.'), ('Follow me', 'Follows you until told otherwise.')),
 'stay': (('Стій тут', 'Чекає на місці.'), ('Стой здесь', 'Ждёт на месте.'), ('Stay', 'Waits in place.')),
 'home': (('Додому', 'Іде додому й чекає там.'), ('Домой', 'Идёт домой и ждёт там.'), ('Go home', 'Goes home and waits there.')),
 'explore': (('Досліди', 'Обходить околиці й знайомиться зі світом.'), ('Исследуй', 'Обходит окрестности и знакомится с миром.'), ('Explore', 'Wanders around and learns about the world.')),
 'scout': (('Роззирнися', 'Озирається й розповідає: вороги, руда, лава, дорога додому.'), ('Осмотрись', 'Осматривается и рассказывает: враги, руда, лава, дорога домой.'), ('Scout', 'Looks around and reports enemies, ore, lava, the way home.')),
 'gather_wood': (('Нарубай дерева', 'Рубає дерева поблизу (потрібна сокира або лапи).'), ('Наруби дерева', 'Рубит деревья поблизости.'), ('Chop wood', 'Chops nearby trees.')),
 'gather_ore': (('Добудь руду', 'Шукає й добуває руду, яку вміє (залежить від кирки й навички).'), ('Добудь руду', 'Ищет и добывает руду, которую умеет (зависит от кирки и навыка).'), ('Mine ore', 'Finds and mines ore he can handle (pickaxe and skill).')),
 'gather_food': (('Збери їжі', 'Збирає ягоди, гриби, полює й ловить рибу про запас.'), ('Собери еды', 'Собирает ягоды, грибы, охотится и ловит рыбу про запас.'), ('Gather food', 'Collects berries, mushrooms, hunts and fishes for a stock.')),
 'fish': (('Налови риби', 'Ловить рибу лапами у воді поруч.'), ('Налови рыбы', 'Ловит рыбу лапами в воде рядом.'), ('Catch fish', 'Catches fish with his paws in nearby water.')),
 'hunt': (('Полюй', 'Полює на тварин заради їжі.'), ('Охоться', 'Охотится на животных ради еды.'), ('Hunt', 'Hunts animals for food.')),
 'craft': (('Зроби інструмент', 'Майструє собі інструменти з того, що має й уміє.'), ('Сделай инструмент', 'Мастерит себе инструменты из того, что есть и что умеет.'), ('Craft a tool', 'Crafts himself tools from what he has and knows.')),
 'deposit': (('Склади речі', 'Відносить здобич у сундук удома.'), ('Сложи вещи', 'Относит добычу в сундук дома.'), ('Store items', 'Carries his loot to the chest at home.')),
 'guard': (('Допоможи в бою', 'Захищає тебе від ворогів, яких може здолати.'), ('Помоги в бою', 'Защищает тебя от врагов, которых может одолеть.'), ('Help me fight', 'Protects you from enemies he can handle.')),
 'guard_home': (('Охороняй дім', 'Лишається вдома й проганяє чудовиськ.'), ('Охраняй дом', 'Остаётся дома и прогоняет чудищ.'), ('Guard home', 'Stays home and chases monsters away.')),
 'give_food': (('Дай їжі', 'Ділиться з тобою їжею зі свого рюкзака.'), ('Дай еды', 'Делится с тобой едой из своего рюкзака.'), ('Give me food', 'Shares food from his backpack.')),
 'give_all': (('Віддай усе', 'Викладає тобі все з рюкзака.'), ('Отдай всё', 'Выкладывает тебе всё из рюкзака.'), ('Give me everything', 'Hands you everything from his backpack.')),
 'rest': (('Відпочинь', 'Сідає перепочити й набратися сил.'), ('Отдохни', 'Отдыхает и набирается сил.'), ('Rest', 'Takes a break to recover.')),
 'quiet': (('Помовч', 'Говорить лише найважливіше.'), ('Помолчи', 'Говорит только самое важное.'), ('Be quiet', 'Only says the most important things.')),
 'speak': (('Можеш говорити', 'Знову балакає, як завжди.'), ('Можешь говорить', 'Снова болтает, как обычно.'), ('You may talk', 'Chats as usual again.')),
}
for key, (uk, ru, en) in orders.items():
    k('retuzik.order.' + key, uk[0], ru[0], en[0])
    k('retuzik.order.' + key + '.desc', uk[1], ru[1], en[1])

# ---- розділи
k('retuzik.section.survival', 'Виживання', 'Выживание', 'Survival')
k('retuzik.section.work', 'Робота', 'Работа', 'Work')
k('retuzik.section.combat', 'Бій', 'Бой', 'Combat')
k('retuzik.section.travel', 'Мандри', 'Странствия', 'Travel')
k('retuzik.section.heart', 'Характер', 'Характер', 'Heart')

# ---- навички
skills = {
 'survival': (('Виживання', 'Дбає про себе: їсть, ховається, тримається дому.'), ('Выживание', 'Заботится о себе: ест, прячется, держится дома.'), ('Survival', 'Takes care of himself: eats, shelters, keeps home.')),
 'foraging': (('Збиральництво', 'Збирає ягоди, гриби й робить запаси.'), ('Собирательство', 'Собирает ягоды, грибы и делает запасы.'), ('Foraging', 'Gathers berries, mushrooms and keeps a stock.')),
 'hunting': (('Полювання', 'Ловить дичину, коли голодний.'), ('Охота', 'Ловит дичь, когда голоден.'), ('Hunting', 'Catches game when hungry.')),
 'fishing': (('Риболовля', 'Ловить рибу лапами.'), ('Рыбалка', 'Ловит рыбу лапами.'), ('Fishing', 'Catches fish with his paws.')),
 'gathering': (('Видобуток', 'Рубає й копає швидше, береться за міцнішу руду.'), ('Добыча', 'Рубит и копает быстрее, берётся за крепкую руду.'), ('Gathering', 'Chops and mines faster, handles harder ore.')),
 'crafting': (('Майстерність', 'Майструє вивчені речі, а згодом і здогадується сам.'), ('Мастерство', 'Мастерит изученные вещи, а потом догадывается сам.'), ('Crafting', 'Crafts learned things and later figures out new ones.')),
 'independence': (('Самостійність', 'Працює сам, без доручень, і наводить лад.'), ('Самостоятельность', 'Работает сам, без поручений, и наводит порядок.'), ('Independence', 'Works on his own and keeps things tidy.')),
 'combat': (('Бій', 'Б’ється сильніше й розумніше.'), ('Бой', 'Дерётся сильнее и умнее.'), ('Combat', 'Fights harder and smarter.')),
 'stealth': (('Скритність', 'Ходить тихо, ховається від чужих очей.'), ('Скрытность', 'Ходит тихо, прячется от чужих глаз.'), ('Stealth', 'Walks quietly and hides from prying eyes.')),
 'navigation': (('Навігація', 'Швидше ходить і рідше застрягає.'), ('Навигация', 'Быстрее ходит и реже застревает.'), ('Navigation', 'Walks faster and gets stuck less.')),
 'swimming': (('Плавання', 'Плаває впевнено й довго не задихається.'), ('Плавание', 'Плавает уверенно и долго не задыхается.'), ('Swimming', 'Swims confidently and holds breath long.')),
 'exploration': (('Дослідження', 'Відходить далі й помічає більше.'), ('Исследование', 'Уходит дальше и замечает больше.'), ('Exploration', 'Goes farther and notices more.')),
 'perception': (('Уважність', 'Першим помічає небезпеку й скарби.'), ('Внимательность', 'Первым замечает опасность и сокровища.'), ('Perception', 'Spots danger and treasure first.')),
 'friendship': (('Дружба', 'Довіряє тобі й дбає про тебе.'), ('Дружба', 'Доверяет тебе и заботится о тебе.'), ('Friendship', 'Trusts you and looks after you.')),
}
for key, (uk, ru, en) in skills.items():
    k('retuzik.skill.' + key, uk[0], ru[0], en[0])
    k('retuzik.skill.' + key + '.desc', uk[1], ru[1], en[1])

# ---- перки: skill.perk -> (uk name, uk desc, ru name, ru desc, en name, en desc)
P = {
 'survival.own_food': ('Свій запас', 'Їсть їжу зі свого рюкзака, коли голодний.', 'Свой запас', 'Ест еду из своего рюкзака, когда голоден.', 'Own stash', 'Eats food from his backpack when hungry.'),
 'survival.shelter': ('Сховок', 'Ховається від дощу й грози.', 'Укрытие', 'Прячется от дождя и грозы.', 'Shelter', 'Hides from rain and storms.'),
 'survival.chest_food': ('Хатня комора', 'Бере поїсти із сундука вдома.', 'Домашняя кладовая', 'Берёт поесть из сундука дома.', 'Pantry', 'Takes food from the chest at home.'),
 'survival.home_night': ('Нічліг', 'На ніч повертається додому.', 'Ночлег', 'На ночь возвращается домой.', 'Night at home', 'Goes home for the night.'),
 'survival.armor_self': ('Сам вдягається', 'Сам одягає кращу броню з рюкзака.', 'Сам одевается', 'Сам надевает лучшую броню из рюкзака.', 'Dresses himself', 'Puts on the best armor from his backpack.'),
 'survival.tough': ('Міцний', '+3 серця здоровʼя.', 'Крепкий', '+3 сердца здоровья.', 'Tough', '+3 hearts of health.'),
 'foraging.berries': ('Ягідки', 'Збирає солодкі ягоди з кущів.', 'Ягодки', 'Собирает сладкие ягоды с кустов.', 'Berries', 'Picks sweet berries from bushes.'),
 'foraging.stock': ('Запасливий', 'Збирає їжу про запас, навіть коли ситий.', 'Запасливый', 'Собирает еду про запас, даже когда сыт.', 'Hoarder', 'Gathers food for later even when full.'),
 'foraging.cave_berries': ('Світні ягоди', 'Зриває світні ягоди в печерах.', 'Светящиеся ягоды', 'Срывает светящиеся ягоды в пещерах.', 'Glow berries', 'Picks glow berries in caves.'),
 'foraging.mushrooms': ('Грибник', 'Збирає гриби й варить грибний суп.', 'Грибник', 'Собирает грибы и варит грибной суп.', 'Mushroomer', 'Picks mushrooms and cooks stew.'),
 'foraging.generous': ('Щедрий', 'Ділиться їжею, коли ти голодний.', 'Щедрый', 'Делится едой, когда ты голоден.', 'Generous', 'Shares food when you are hungry.'),
 'hunting.small_game': ('Дрібна дичина', 'Полює на курей і кроликів.', 'Мелкая дичь', 'Охотится на кур и кроликов.', 'Small game', 'Hunts chickens and rabbits.'),
 'hunting.big_game': ('Велика дичина', 'Полює на свиней, овець і корів.', 'Крупная дичь', 'Охотится на свиней, овец и коров.', 'Big game', 'Hunts pigs, sheep and cows.'),
 'hunting.stalker': ('Мисливець', 'Іде на полювання раніше, ще до сильного голоду.', 'Охотник', 'Выходит на охоту раньше, до сильного голода.', 'Stalker', 'Goes hunting before getting really hungry.'),
 'hunting.predator': ('Хижак', 'Сильніше бʼє здобич.', 'Хищник', 'Сильнее бьёт добычу.', 'Predator', 'Hits prey harder.'),
 'fishing.paws': ('Лапки', 'Ловить тріску лапами.', 'Лапки', 'Ловит треску лапами.', 'Paws', 'Catches cod with his paws.'),
 'fishing.salmon': ('Лосось', 'Ловить і лосося.', 'Лосось', 'Ловит и лосося.', 'Salmon', 'Catches salmon too.'),
 'fishing.quick_paws': ('Швидкі лапи', 'Ганяється за рибою швидше.', 'Быстрые лапы', 'Гоняется за рыбой быстрее.', 'Quick paws', 'Chases fish faster.'),
 'fishing.master_fisher': ('Рибалка', 'Іде рибалити раніше, ще до сильного голоду.', 'Рыбак', 'Идёт рыбачить раньше, до сильного голода.', 'Master fisher', 'Goes fishing before getting really hungry.'),
 'gathering.wood': ('Деревина', 'Рубає дерева.', 'Древесина', 'Рубит деревья.', 'Wood', 'Chops trees.'),
 'gathering.stone': ('Камінь і вугілля', 'Копає камінь і вугілля.', 'Камень и уголь', 'Копает камень и уголь.', 'Stone & coal', 'Mines stone and coal.'),
 'gathering.iron': ('Залізо', 'Добуває залізну й мідну руду.', 'Железо', 'Добывает железную и медную руду.', 'Iron', 'Mines iron and copper ore.'),
 'gathering.whole_tree': ('Ціле дерево', 'Зрубує дерево до кінця, а не 3 колоди.', 'Целое дерево', 'Срубает дерево целиком, а не 3 бревна.', 'Whole tree', 'Fells the whole tree, not just 3 logs.'),
 'gathering.diamond': ('Алмази', 'Добуває золото, редстоун, лазурит і алмази.', 'Алмазы', 'Добывает золото, редстоун, лазурит и алмазы.', 'Diamonds', 'Mines gold, redstone, lapis and diamonds.'),
 'gathering.emerald': ('Смарагди', 'Добуває смарагди й незерські руди.', 'Изумруды', 'Добывает изумруды и незерские руды.', 'Emeralds', 'Mines emeralds and Nether ores.'),
 'gathering.swift': ('Спритні лапи', 'Ламає блоки на 20% швидше.', 'Ловкие лапы', 'Ломает блоки на 20% быстрее.', 'Swift', 'Breaks blocks 20% faster.'),
 'crafting.small': ('Дрібниці', 'Майструє в лапах: палиці, дошки, факели.', 'Мелочи', 'Мастерит в лапах: палки, доски, факелы.', 'Small things', 'Crafts by paw: sticks, planks, torches.'),
 'crafting.table': ('Верстак', 'Майструє за верстаком (3×3).', 'Верстак', 'Мастерит за верстаком (3×3).', 'Crafting table', 'Crafts at a table (3×3).'),
 'crafting.quick_learn': ('Тямущий', 'Швидше вчиться, дивлячись на тебе.', 'Смышлёный', 'Быстрее учится, глядя на тебя.', 'Quick learner', 'Learns faster by watching you.'),
 'crafting.figure_out': ('Здогадливий', 'Сам здогадується, як зробити просту річ.', 'Догадливый', 'Сам догадывается, как сделать простую вещь.', 'Figures it out', 'Works out simple recipes himself.'),
 'crafting.master': ('Майстер', 'Майструє майже миттєво.', 'Мастер', 'Мастерит почти мгновенно.', 'Master', 'Crafts almost instantly.'),
 'independence.own_work': ('Сам до роботи', 'Сам рубає й копає без доручень.', 'Сам за работу', 'Сам рубит и копает без поручений.', 'Self-starter', 'Chops and mines without orders.'),
 'independence.own_craft': ('Сам майструє', 'Сам робить собі інструменти.', 'Сам мастерит', 'Сам делает себе инструменты.', 'Own tools', 'Makes himself tools.'),
 'independence.tidy': ('Охайний', 'Сам відносить здобич у сундук.', 'Аккуратный', 'Сам относит добычу в сундук.', 'Tidy', 'Stores loot in the chest himself.'),
 'independence.trusted': ('Довірений', 'Працює далі від тебе (до 40 блоків).', 'Доверенный', 'Работает дальше от тебя (до 40 блоков).', 'Trusted', 'Works farther from you (up to 40 blocks).'),
 'combat.first_blow': ('Перший удар', 'Бʼє слабких ворогів поруч із тобою.', 'Первый удар', 'Бьёт слабых врагов рядом с тобой.', 'First blow', 'Attacks weak foes near you.'),
 'combat.archers': ('Проти лучників', 'Не боїться скелетів.', 'Против лучников', 'Не боится скелетов.', 'Archers', 'Not afraid of skeletons.'),
 'combat.retreat': ('Вчасно відступити', 'Відходить, коли поранений.', 'Вовремя отступить', 'Отходит, когда ранен.', 'Retreat', 'Backs off when wounded.'),
 'combat.alone': ('Сам у бій', 'Бʼється й без твого доручення.', 'Сам в бой', 'Дерётся и без твоего поручения.', 'On his own', 'Fights without being told.'),
 'combat.nether_foes': ('Незерські вороги', 'Бʼється з мешканцями Незеру.', 'Враги Незера', 'Сражается с обитателями Незера.', 'Nether foes', 'Fights Nether creatures.'),
 'combat.blade_master': ('Майстер клинка', '+2 до сили удару.', 'Мастер клинка', '+2 к силе удара.', 'Blade master', '+2 attack damage.'),
 'stealth.soft_paws': ('Мʼякі лапки', 'Тихо ступає в Глибокій темряві.', 'Мягкие лапки', 'Тихо ступает в Глубокой тьме.', 'Soft paws', 'Treads softly in the Deep Dark.'),
 'stealth.sneak_sculk': ('Повз скалк', 'Пригинається біля скалкових датчиків.', 'Мимо скалка', 'Пригибается возле скалковых датчиков.', 'Past the sculk', 'Crouches near sculk sensors.'),
 'stealth.unseen': ('Непомітний', 'Вороги помічають його вдвічі гірше.', 'Незаметный', 'Враги замечают его вдвое хуже.', 'Unseen', 'Enemies notice him half as well.'),
 'navigation.steady': ('Упевнений крок', 'Ходить швидше.', 'Уверенный шаг', 'Ходит быстрее.', 'Steady step', 'Walks faster.'),
 'navigation.unstuck': ('Стрибун', 'Не боїться трохи вищих стрибків.', 'Прыгун', 'Не боится прыжков чуть выше.', 'Jumper', 'Not afraid of slightly higher drops.'),
 'navigation.pathfinder': ('Шукач шляху', 'Знаходить довші й хитріші шляхи.', 'Следопыт', 'Находит более длинные и хитрые пути.', 'Pathfinder', 'Finds longer, trickier routes.'),
 'navigation.runner': ('Бігун', 'Бігає ще швидше.', 'Бегун', 'Бегает ещё быстрее.', 'Runner', 'Runs even faster.'),
 'swimming.floats': ('Тримається на воді', 'Не тоне й випливає.', 'Держится на воде', 'Не тонет и выплывает.', 'Floats', 'Stays afloat.'),
 'swimming.swimmer': ('Плавець', 'Охоче прокладає шлях через воду.', 'Пловец', 'Охотно прокладывает путь через воду.', 'Swimmer', 'Happily routes through water.'),
 'swimming.fish_like': ('Як риба', 'Утричі довше не задихається під водою.', 'Как рыба', 'Втрое дольше не задыхается под водой.', 'Like a fish', 'Holds breath three times longer.'),
 'exploration.wander': ('Мандрівник', 'Охоче досліджує околиці.', 'Странник', 'Охотно исследует окрестности.', 'Wanderer', 'Happily explores around.'),
 'exploration.caves': ('Печери', 'Обходить ширше коло, заглядає в печери.', 'Пещеры', 'Обходит более широкий круг, заглядывает в пещеры.', 'Caves', 'Explores a wider circle, peeks into caves.'),
 'exploration.far': ('Далекі краї', 'Відходить на 10 блоків далі.', 'Дальние края', 'Уходит на 10 блоков дальше.', 'Far lands', 'Goes 10 blocks farther.'),
 'exploration.explorer': ('Дослідник', 'Помічає споруди здалеку.', 'Исследователь', 'Замечает сооружения издалека.', 'Explorer', 'Spots structures from afar.'),
 'perception.alert': ('Насторожі', 'Попереджає про ворогів поблизу.', 'Настороже', 'Предупреждает о врагах поблизости.', 'Alert', 'Warns about nearby enemies.'),
 'perception.ore_eye': ('Око на руду', 'Майже завжди помічає руду поруч.', 'Глаз на руду', 'Почти всегда замечает руду рядом.', 'Ore eye', 'Almost always spots nearby ore.'),
 'perception.danger_sense': ('Чуття небезпеки', 'Попереджає про лаву поруч.', 'Чутьё опасности', 'Предупреждает о лаве рядом.', 'Danger sense', 'Warns about lava nearby.'),
 'perception.eagle_eye': ('Орлине око', 'Бачить предмети вдвічі далі.', 'Орлиный глаз', 'Видит предметы вдвое дальше.', 'Eagle eye', 'Sees things twice as far.'),
 'friendship.trust': ('Довіра', 'Охочіше погоджується на доручення.', 'Доверие', 'Охотнее соглашается на поручения.', 'Trust', 'More willing to take orders.'),
 'friendship.listens': ('Слухняний', 'Ще охочіше виконує доручення.', 'Послушный', 'Ещё охотнее выполняет поручения.', 'Listens', 'Even more willing to take orders.'),
 'friendship.presents': ('Подарунки', 'Іноді дарує тобі щось із рюкзака.', 'Подарки', 'Иногда дарит тебе что-нибудь из рюкзака.', 'Presents', 'Sometimes gives you gifts.'),
 'friendship.devoted': ('Відданий', 'Поруч із тобою швидше загоює рани.', 'Преданный', 'Рядом с тобой быстрее заживляет раны.', 'Devoted', 'Heals faster near you.'),
 'friendship.best_friend': ('Найкращий друг', 'Майже завжди погоджується й пробачає швидше.', 'Лучший друг', 'Почти всегда соглашается и прощает быстрее.', 'Best friend', 'Almost always agrees and forgives faster.'),
}
for key, v in P.items():
    k('retuzik.perk.' + key, v[0], v[2], v[4])
    k('retuzik.perk.' + key + '.desc', v[1], v[3], v[5])

# ---- настрої й емоції
moods = {'neutral': ('звичайний', 'обычный', 'neutral'), 'cute': ('милий', 'милый', 'cute'), 'happy': ('радісний', 'радостный', 'happy'),
         'calm': ('спокійний', 'спокойный', 'calm'), 'curious': ('цікавий', 'любопытный', 'curious'), 'scared': ('наляканий', 'испуганный', 'scared'),
         'angry': ('злий', 'злой', 'angry'), 'sad': ('сумний', 'грустный', 'sad'), 'tired': ('втомлений', 'уставший', 'tired'),
         'surprised': ('здивований', 'удивлённый', 'surprised'), 'annoyed': ('роздратований', 'раздражённый', 'annoyed'), 'sleeping': ('спить', 'спит', 'asleep'),
         'hurt': ('болить', 'больно', 'hurt'), 'love': ('закоханий', 'влюблённый', 'in love'), 'offended': ('ображений', 'обиженный', 'offended'),
         'excited': ('у захваті', 'в восторге', 'excited')}
for key, (uk, ru, en) in moods.items(): k('retuzik.mood.' + key, uk, ru, en)
emos = {'joy': ('радість', 'радость', 'joy'), 'fear': ('страх', 'страх', 'fear'), 'anger': ('злість', 'злость', 'anger'), 'sadness': ('сум', 'грусть', 'sadness'),
        'curiosity': ('цікавість', 'любопытство', 'curiosity'), 'surprise': ('подив', 'удивление', 'surprise'), 'irritation': ('роздратування', 'раздражение', 'irritation'),
        'contentment': ('задоволення', 'довольство', 'contentment'), 'affection': ('ніжність', 'нежность', 'affection')}
for key, (uk, ru, en) in emos.items(): k('retuzik.emotion.' + key, uk, ru, en)

traits = {'courage': ('Сміливість', 'Смелость', 'Courage'), 'curiosity': ('Допитливість', 'Любопытство', 'Curiosity'), 'sociability': ('Товариськість', 'Общительность', 'Sociability'),
          'independence': ('Самостійність', 'Самостоятельность', 'Independence'), 'caution': ('Обережність', 'Осторожность', 'Caution'), 'playfulness': ('Грайливість', 'Игривость', 'Playfulness'),
          'stubbornness': ('Впертість', 'Упрямство', 'Stubbornness'), 'patience': ('Терплячість', 'Терпение', 'Patience')}
for key, (uk, ru, en) in traits.items(): k('retuzik.trait.' + key, uk, ru, en)

def main():
    for i, lang in enumerate(['uk_ua', 'ru_ru', 'en_us']):
        p = os.path.join(ROOT, lang + '.json')
        d = json.load(open(p, encoding='utf-8'), object_pairs_hook=collections.OrderedDict)
        for key, vals in K.items(): d[key] = vals[i]
        json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
        print(lang, len(d))

# ---- заняття (що він зараз робить)
ACT = {'none': ('нічого', 'ничего', 'nothing'), 'idle': ('нічого не робить', 'ничего не делает', 'idling'),
       'boss_evade': ('ухиляється від боса', 'уворачивается от босса', 'dodging the boss'), 'collect': ('збирає речі', 'собирает вещи', 'picking things up'),
       'craft': ('майструє', 'мастерит', 'crafting'), 'deposit': ('складає речі в сундук', 'складывает вещи в сундук', 'storing items'),
       'explore': ('досліджує околиці', 'исследует окрестности', 'exploring'), 'fight': ('бʼється', 'дерётся', 'fighting'),
       'flee': ('тікає від небезпеки', 'убегает от опасности', 'running from danger'), 'follow': ('іде за тобою', 'идёт за тобой', 'following you'),
       'food': ('шукає їжу', 'ищет еду', 'looking for food'), 'forage': ('збирає їжу', 'собирает еду', 'foraging'),
       'home': ('іде додому', 'идёт домой', 'going home'), 'hunt': ('полює', 'охотится', 'hunting'),
       'investigate': ('роздивляється щось цікаве', 'разглядывает что-то интересное', 'investigating something'),
       'rest': ('відпочиває', 'отдыхает', 'resting'), 'shelter': ('ховається від дощу', 'прячется от дождя', 'sheltering from rain'),
       'socialize': ('шукає компанії', 'ищет компании', 'looking for company'), 'stay': ('чекає на місці', 'ждёт на месте', 'waiting'),
       'gather_wood': ('рубає дерево', 'рубит дерево', 'chopping wood'), 'gather_ore': ('добуває руду', 'добывает руду', 'mining ore')}
for key, (uk, ru, en) in ACT.items(): k('retuzik.activity.' + key, uk, ru, en)

# ---- англійські переклади ключів, що раніше були лише російською (uk/ru не чіпаємо)
EN_ONLY = {
 'retuzik.stage.0': 'the very beginning', 'retuzik.stage.1': 'stone age', 'retuzik.stage.2': 'iron', 'retuzik.stage.3': 'diamonds and the Nether',
 'retuzik.stage.4': 'fortresses and netherite', 'retuzik.stage.5': 'the End', 'retuzik.stage.6': 'after the dragon',
 'retuzik.knowledge.items': 'Items', 'retuzik.knowledge.blocks': 'Blocks', 'retuzik.knowledge.mobs': 'Creatures', 'retuzik.knowledge.biomes': 'Biomes',
 'retuzik.knowledge.dimensions': 'Dimensions', 'retuzik.knowledge.structures': 'Structures', 'retuzik.knowledge.recipes': 'Recipes',
 'retuzik.knowledge.tools': 'Tools', 'retuzik.knowledge.weapons': 'Weapons', 'retuzik.knowledge.armor': 'Armor', 'retuzik.knowledge.food': 'Food',
 'retuzik.knowledge.potions': 'Potions', 'retuzik.knowledge.enchantments': 'Enchantments', 'retuzik.knowledge.resources': 'Resources',
 'retuzik.knowledge.mechanics': 'Game mechanics', 'retuzik.knowledge.dangers': 'Dangers', 'retuzik.knowledge.bosses': 'Bosses',
 'retuzik.knowledge.transport': 'Transport', 'retuzik.knowledge.farming': 'Farming', 'retuzik.knowledge.trade': 'Trade', 'retuzik.knowledge.exploration': 'Exploration',
 'retuzik.journal.met_player': 'Met you', 'retuzik.journal.fed': 'You fed me for the first time', 'retuzik.journal.petted': 'You petted me for the first time',
 'retuzik.journal.hurt': 'Got hurt for the first time', 'retuzik.journal.hurt_by_player': 'You hit me…', 'retuzik.journal.fled': 'Ran away from',
 'retuzik.journal.saw_mob': 'Saw a dangerous creature', 'retuzik.journal.saw_animal': 'Watched', 'retuzik.journal.ate_found_food': 'Found and ate',
 'retuzik.journal.thunder': 'Survived the first thunderstorm', 'retuzik.journal.player_returned': 'You came back', 'retuzik.journal.player_hurt': 'You got hurt',
 'retuzik.journal.teleported': 'Caught up with you from afar', 'retuzik.journal.found_rare': 'First saw', 'retuzik.journal.new_item': 'Got to know',
 'retuzik.journal.new_block': 'Noticed a block', 'retuzik.journal.new_creature': 'First met', 'retuzik.journal.visited_biome': 'First visited',
 'retuzik.journal.entered_dimension': 'First entered', 'retuzik.journal.found_structure': 'Found a structure', 'retuzik.journal.learned_mechanic': 'Understood how this works',
 'retuzik.journal.learned_recipe': 'Learned to make', 'retuzik.journal.learned_mob': 'Understood how this creature behaves', 'retuzik.journal.progress': 'We moved on',
 'retuzik.journal.met_boss': 'Met a boss', 'retuzik.journal.boss_defeated': 'We defeated a boss', 'retuzik.journal.raid': 'Survived a raid',
 'retuzik.journal.home_found': 'Found a home', 'retuzik.journal.slept_in_bed': 'First slept at home by the bed', 'retuzik.journal.killed_mob': 'First defeated',
 'retuzik.journal.chopped_tree': 'Chopped a tree', 'retuzik.journal.mined_ore': 'Mined ore', 'retuzik.journal.crafted': 'First made by himself',
 'retuzik.journal.hunted': 'First caught prey', 'retuzik.journal.skill_up': 'Got better at', 'retuzik.journal.near_death': 'Nearly died',
 'retuzik.journal.got_gift': 'Got a precious gift', 'retuzik.journal.order_done': 'Completed an order', 'retuzik.journal.refused': 'Refused an order',
 'retuzik.journal.ate_from_chest': 'Took food from the chest',
 'retuzik.boss.dragon': 'the Ender Dragon', 'retuzik.boss.wither': 'the Wither', 'retuzik.boss.elder_guardian': 'the Elder Guardian', 'retuzik.boss.warden': 'the Warden',
 'retuzik.mech.crafting': 'crafting', 'retuzik.mech.crafting_table': 'crafting table', 'retuzik.mech.smelting': 'smelting', 'retuzik.mech.mining': 'mining ore',
 'retuzik.mech.chopping': 'chopping trees', 'retuzik.mech.tool_tiers': 'which tools mine what', 'retuzik.mech.redstone': 'redstone', 'retuzik.mech.farming': 'farming',
 'retuzik.mech.trading': 'trading with villagers', 'retuzik.mech.fishing': 'fishing', 'retuzik.mech.breeding': 'breeding animals', 'retuzik.mech.bed': 'bed',
 'retuzik.mech.enchanting': 'enchanting', 'retuzik.mech.anvil': 'anvil', 'retuzik.mech.taming': 'taming', 'retuzik.mech.elytra_flight': 'elytra flight',
 'retuzik.mech.shield': 'shield', 'retuzik.mech.boat': 'boat', 'retuzik.mech.minecart': 'minecart', 'retuzik.mech.riding': 'riding', 'retuzik.mech.armor': 'armor'}

def main2():
    main()
    p = os.path.join(ROOT, 'en_us.json')
    d = json.load(open(p, encoding='utf-8'), object_pairs_hook=collections.OrderedDict)
    d.update(EN_ONLY)
    json.dump(d, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)

if __name__ == '__main__':
    main2()
