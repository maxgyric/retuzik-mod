"""Збирає джерела реплік (*.py) у JSON-файли мода: data/retuzik/retuzik_dialogue/*.json."""
import json, os
import items_specific, items_generic, world, actions, orders, creatures, more, talk2, talk3, talk4, talk5

OUT = os.path.join(os.path.dirname(__file__), "../../src/main/resources/data/retuzik/retuzik_dialogue")

def clean(d):
    return {k: v for k, v in d.items() if v}

def dump(name, d, comment):
    d = clean(d)
    out = {"_comment": comment}
    out.update(d)
    with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)
    return sum(len(v) for v in d.values()), len(d)

items = {"item.first." + k: v for k, v in items_specific.D.items()}
items.update(items_generic.G)
o = dict(orders.O)
for e in o["recall"]:
    if isinstance(e, dict) and e.get("when", {}).get("journal") == "near_death:":
        e["when"] = {"memory": {"near_death": 1}}
total = 0
for name, d, c in [
    ("knowledge_items.json", items, "Реакції на предмети: перша зустріч, звʼязок із відомим, багато, знову, застаріле"),
    ("knowledge_world.json", world.W, "Блоки, руда, біоми, виміри, споруди, клімат"),
    ("knowledge_actions.json", actions.A, "Істоти, навчання, механіки, гравець, прогрес, підготовка, боси, події"),
    ("orders_life.json", o, "Доручення, відмови, інвентар, подарунки, розмова, навички, дім, робота, бій, крафт, їжа"),
    ("creatures.json", creatures.C, "Перші зустрічі з усіма істотами 1.21.1"),
    ("more.json", more.M, "Додаткові варіанти для базових категорій"),
    ("talk2.json", talk2.T, "Образа, сон, смерть гравця, нові доручення, їжа, перки, розмови з контексту"),
    ("talk4.json", talk4.T, "Прощання, жарти, поразка, дорога, відпочинок, Край, створення візера"),
    ("talk5.json", talk5.T, "Прогулянки, захоплення, будівництво, камінь, пошук, сон досхочу"),
    ("talk3.json", talk3.T, "Ліжко й сон, смерть, страхи, що робить гравець, справжні спостереження, вибачення, плани"),
]:
    n, k = dump(name, d, c)
    total += n
    print(f"{name}: {n} реплік у {k} категоріях")
print("нових разом:", total)
