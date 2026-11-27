#!/usr/bin/env python3
"""
Генератор моделі Ретузіка: геометрія (GeckoLib .geo.json), текстура (.png),
анімації (.animation.json) і попередній перегляд (PNG) без Blockbench.

Модель — як у гравця (Стів, 64x64 скін), плюс котячі вуха, хвіст і обʼємні очі.
Скін береться з tools/model/skin.png (скін від авторки), текстура = скін + кілька
службових кольорів у невикористаних кутах.

Запуск:
    python3 tools/model/retuzik_model.py build      # пише файли в src/main/resources
    python3 tools/model/retuzik_model.py preview    # пише кадри в build/preview

Система координат — як у Blockbench/Bedrock (JSON-простір):
    +Y вгору, обличчя дивиться на -Z (north). Права рука гравця — на -X.
Знаки обертань у JSON (як їх читає GeckoLib 4):
    rot X > 0  — верх кістки нахиляється вперед: голова опускається, рука/нога йде назад.
    Для хвоста (росте назад, +Z) rot X > 0 піднімає його. У ХВОСТОВИХ keyframes
    нижче я пишу «додатне = опустити», а інверсія робиться автоматично.
"""
import json
import math
import os
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
RES = os.path.join(ROOT, "src", "main", "resources", "assets", "retuzik")
SKIN = os.path.join(HERE, "skin.png")
TEX_W, TEX_H = 64, 64

# ---------------------------------------------------------------- службові кольори (у вільних кутах скіна)
EYE_GREEN = (86, 204, 70)      # суцільний плаский зелений, як жовті очі в референсі
PUPIL = (34, 20, 30)           # темна зіниця (у референсі — темно-бордова)
FUR = (0, 0, 0)                # чорний як у скіні
SHINE = (255, 255, 255)        # відблиски в зіницях (як у референсі «милота»)
PINK = (224, 133, 190)         # як у скіні
MOUTH = (92, 30, 46)

SWATCH = {  # колір -> (u, v) центр 2x2 клітинки в регіоні (0..8, 0..8), який у скіні порожній
    EYE_GREEN: (1, 1), PUPIL: (3, 1), FUR: (5, 1), SHINE: (7, 1),
    PINK: (1, 3), MOUTH: (3, 3),
}
# хвіст і вуха з «хутром» — регіон (56..64, 16..32) теж порожній у скіні
TAIL_REGION = (56, 16)


def solid_uv(color):
    u, v = SWATCH[color]
    return {f: {"uv": [u - 0.5, v - 0.5], "uv_size": [1, 1]} for f in
            ("north", "south", "east", "west", "up", "down")}


def build_texture():
    skin = Image.open(SKIN).convert("RGBA")
    img = skin.copy()
    # прибрати намальований на спині хвіст: тепер хвіст обʼємний
    for (x0, y0, w, h) in ((32, 20, 8, 12), (32, 36, 8, 12)):
        for y in range(y0, y0 + h):
            for x in range(x0, x0 + w):
                r, g, b, a = img.getpixel((x, y))
                if a and (r, g, b) != (0, 0, 0):
                    img.putpixel((x, y), (0, 0, 0, 255) if y0 == 20 else (0, 0, 0, 0))
    # намальовані на обличчі «вушка» (сірі квадратики з рожевим) прибираємо — тепер вуха обʼємні
    for (fx, fy) in ((8, 8), (40, 8)):
        for y in range(fy, fy + 2):
            for x in range(fx, fx + 8):
                r, g, b, a = img.getpixel((x, y))
                if a and (r, g, b) != (0, 0, 0):
                    img.putpixel((x, y), (0, 0, 0, 255))
    # намальовані очі на обличчі (фіолетові з білим) прибираємо, щоб не стирчали з-під обʼємних
    for (fx, fy) in ((8, 8), (40, 8)):
        for y in range(fy + 3, fy + 6):
            for x in range(fx, fx + 8):
                r, g, b, a = img.getpixel((x, y))
                if a and (r, g, b) != (0, 0, 0):
                    img.putpixel((x, y), (0, 0, 0, 255))
    for color, (u, v) in SWATCH.items():
        for dy in (-1, 0):
            for dx in (-1, 0):
                img.putpixel((u + dx, v + dy), (*color, 255))
    # хвіст: чорне хутро з ледь помітними світлішими волосинками
    tx, ty = TAIL_REGION
    for y in range(ty, ty + 16):
        for x in range(tx, tx + 8):
            n = (x * 7 + y * 13) % 11
            img.putpixel((x, y), (20, 19, 24, 255) if n == 0 else (0, 0, 0, 255))
    # вуха: зовні чорні, всередині рожеві (рядок 30..32 регіону)
    for y in range(28, 32):
        for x in range(56, 64):
            img.putpixel((x, y), (*PINK, 255) if (y >= 30 and 57 <= x <= 58) or (y >= 30 and 61 <= x <= 62)
                         else (0, 0, 0, 255))
    return img


# ---------------------------------------------------------------- геометрія
BONES = []


def bone(name, parent, pivot, rotation=None, cubes=None):
    b = {"name": name, "parent": parent, "pivot": list(pivot), "rotation": list(rotation or [0, 0, 0]),
         "cubes": cubes or []}
    BONES.append(b)
    return b


def box(origin, size, uv, inflate=None):
    """Куб з box-UV, як у стандартній моделі гравця."""
    c = {"origin": list(origin), "size": list(size), "uv": list(uv)}
    if inflate:
        c["inflate"] = inflate
    return c


def faced(origin, size, faces, inflate=None):
    c = {"origin": list(origin), "size": list(size), "uv": faces}
    if inflate:
        c["inflate"] = inflate
    return c


def region_faces(u0, v0, size, color_front=None):
    """Грані з хутряного регіону хвоста (кожна грань бере свій шматок 2x? текселів)."""
    w, h, d = [max(1, int(math.ceil(s))) for s in size]
    f = {}
    u = u0
    for name, (fw, fh) in (("north", (w, h)), ("south", (w, h)), ("east", (d, h)), ("west", (d, h)),
                           ("up", (w, d)), ("down", (w, d))):
        f[name] = {"uv": [u0, v0], "uv_size": [min(fw, 8), min(fh, 16)]}
    return f


def mirror_x(origin, size):
    return [-(origin[0] + size[0]), origin[1], origin[2]]


# очі: трохи більші за попередні, виходять за край голови (як у референсі)
EYE_INNER, EYE_OUTER = 0.9, 5.0     # по X від центру голови (для лівого ока; праве — дзеркально)
EYE_Y0, EYE_H = 26.25, 3.5
EYE_ROWS = 14
ROW_H = EYE_H / EYE_ROWS


def build_geometry():
    BONES.clear()
    bone("root", None, [0, 0, 0])
    bone("body", "root", [0, 12, 0], cubes=[
        box([-4, 12, -2], [8, 12, 4], [16, 16]),
        box([-4, 12, -2], [8, 12, 4], [16, 32], inflate=0.25),   # «куртка»: нашийник і дзвіночок
    ])
    bone("head", "body", [0, 24, 0], cubes=[
        box([-4, 24, -4], [8, 8, 8], [0, 0]),
        box([-4, 24, -4], [8, 8, 8], [32, 0], inflate=0.5),       # шар «капелюха»
    ])

    for side, sgn in (("l", 1), ("r", -1)):
        def X(o, s):
            return o if sgn > 0 else mirror_x(o, s)
        # Око — маленький «піксельний екран» із EYE_ROWS рядків. Кожен рядок (зелений) і
        # шматок зіниці в ньому — окремі кістки, які FaceAnimator обрізає й зсуває.
        # Так змінюється ФОРМА самого ока (злий скіс, прищур, закриті очі) — без брів і повік.
        ecx = sgn * (EYE_INNER + EYE_OUTER) / 2
        bone(f"eye_{side}", "head", [ecx, EYE_Y0 + EYE_H / 2, -4.5])
        for r in range(EYE_ROWS):
            y0 = EYE_Y0 + r * ROW_H
            ro, rs = [EYE_INNER, y0, -5.0], [EYE_OUTER - EYE_INNER, ROW_H, 1.0]
            bone(f"eyerow_{side}{r}", f"eye_{side}", [ecx, y0 + ROW_H / 2, -4.5],
                 cubes=[faced(X(ro, rs), rs, solid_uv(EYE_GREEN))])
            po, ps = [EYE_INNER, y0, -5.06], [EYE_OUTER - EYE_INNER, ROW_H, 0.06]
            bone(f"pupilrow_{side}{r}", f"eye_{side}", [ecx, y0 + ROW_H / 2, -5.03],
                 cubes=[faced(X(po, ps), ps, solid_uv(PUPIL))])
        for nm, sz in (("shine_big", 0.9), ("shine_small", 0.5)):
            # відблиск — «хрестик» із двох брусків, тож виглядає круглим, а не квадратним
            cxm, cym = (EYE_INNER + EYE_OUTER) / 2, EYE_Y0 + EYE_H / 2
            k = sz * 0.62
            a_o, a_s = [cxm - sz / 2, cym - k / 2, -5.11], [sz, k, 0.05]
            b_o, b_s = [cxm - k / 2, cym - sz / 2, -5.11], [k, sz, 0.05]
            bone(f"{nm}_{side}", f"eye_{side}", [ecx, cym, -5.09],
                 cubes=[faced(X(a_o, a_s), a_s, solid_uv(SHINE)), faced(X(b_o, b_s), b_s, solid_uv(SHINE))])
        # котячі вуха на маківці
        ear_u = 56 if sgn > 0 else 60
        bo, bs = [1.0, 32.0, -1.5], [3.0, 2.0, 1.0]
        to, ts = [2.0, 34.0, -1.5], [1.75, 1.25, 1.0]
        ear_faces = {f: {"uv": [ear_u, 28], "uv_size": [3, 2]} for f in ("south", "east", "west", "up", "down")}
        ear_faces["north"] = {"uv": [ear_u, 30], "uv_size": [4, 2]}
        tip_faces = {f: {"uv": [ear_u, 28], "uv_size": [2, 1]} for f in ("north", "south", "east", "west", "up", "down")}
        bone(f"ear_{side}", "head", [sgn * 2.5, 32.0, -1.0], rotation=[0, 0, sgn * 10], cubes=[
            faced(X(bo, bs), bs, ear_faces), faced(X(to, ts), ts, tip_faces)])

    bone("mouth", "head", [0, 25.2, -4.6], cubes=[
        faced([-1.0, 24.3, -4.62], [2.0, 0.9, 0.1], solid_uv(MOUTH))])

    # руки та ноги — точно як у гравця (права — на -X)
    bone("arm_r", "body", [-5, 22, 0], cubes=[box([-8, 12, -2], [4, 12, 4], [40, 16]),
                                               box([-8, 12, -2], [4, 12, 4], [40, 32], inflate=0.25)])
    bone("arm_l", "body", [5, 22, 0], cubes=[box([4, 12, -2], [4, 12, 4], [32, 48]),
                                              box([4, 12, -2], [4, 12, 4], [48, 48], inflate=0.25)])
    bone("leg_r", "root", [-1.9, 12, 0], cubes=[box([-3.9, 0, -2], [4, 12, 4], [0, 16]),
                                                 box([-3.9, 0, -2], [4, 12, 4], [0, 32], inflate=0.25)])
    bone("leg_l", "root", [1.9, 12, 0], cubes=[box([-0.1, 0, -2], [4, 12, 4], [16, 48]),
                                                box([-0.1, 0, -2], [4, 12, 4], [0, 48], inflate=0.25)])

    # хвіст: виходить з поперека, спершу вниз-назад, потім закручується вгору
    tf = {f: {"uv": [56, 16], "uv_size": [2, 8]} for f in ("north", "south", "east", "west", "up", "down")}
    bone("tail1", "body", [0, 13.5, 2], rotation=[-40, 0, 0], cubes=[faced([-1, 12.5, 1.5], [2, 2, 5], tf)])
    bone("tail2", "tail1", [0, 13.5, 6.25], rotation=[65, 0, 0], cubes=[faced([-0.9, 12.6, 6.0], [1.8, 1.8, 4.5], tf)])
    bone("tail3", "tail2", [0, 13.5, 10.25], rotation=[50, 0, 0], cubes=[faced([-0.8, 12.7, 10.0], [1.6, 1.6, 3.5], tf)])

    # керуюча «порожня» кістка: анімації передають через неї параметри обличчя
    # ctrl_face.position = [закриття очей 0..1, відкриття рота 0..1, зміна зіниць -1..1]
    bone("ctrl_face", "root", [0, 0, 0])
    return BONES


def geo_json(bones):
    out_bones = []
    for b in bones:
        ob = {"name": b["name"], "pivot": b["pivot"]}
        if b["parent"]:
            ob["parent"] = b["parent"]
        if any(b["rotation"]):
            ob["rotation"] = b["rotation"]
        if b["cubes"]:
            ob["cubes"] = []
            for c in b["cubes"]:
                oc = {"origin": [round(v, 4) for v in c["origin"]], "size": [round(v, 4) for v in c["size"]],
                      "uv": c["uv"]}
                if c.get("inflate"):
                    oc["inflate"] = c["inflate"]
                ob["cubes"].append(oc)
        out_bones.append(ob)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": "geometry.retuzik",
                "texture_width": TEX_W, "texture_height": TEX_H,
                "visible_bounds_width": 3, "visible_bounds_height": 3,
                "visible_bounds_offset": [0, 1.25, 0],
            },
            "bones": out_bones,
        }],
    }


# ---------------------------------------------------------------- анімації
S = math.sin
PI2 = math.pi * 2


def sample_loop(length, fn, steps):
    tracks = {}
    for i in range(steps + 1):
        t = length * i / steps
        for bn, chans in fn(t).items():
            for ch, vec in chans.items():
                tracks.setdefault(bn, {}).setdefault(ch, {})[f"{round(t, 4)}"] = [round(v, 3) for v in vec]
    return tracks


def keys(*frames, easing="easeinoutsine"):
    return {f"{round(t, 4)}": {"vector": [round(x, 3) for x in v], "easing": easing} for t, v in frames}


def hold(*bones_vals):
    """Статична поза: {bone: {channel: vec}} -> keyframes з одним кадром."""
    out = {}
    for bn, chans in bones_vals[0].items():
        out[bn] = {ch: {"0.0": v} for ch, v in chans.items()}
    return out


def anim_defs():
    A = {}

    # ---- idle: дихання, ледь помітне похитування рук і хвоста
    L = 4.0
    A["idle"] = dict(loop=True, length=L, bones=sample_loop(L, lambda t: {
        "body": {"scale": [1 + 0.006 * S(PI2 * t / 2), 1 + 0.008 * S(PI2 * t / 2), 1 + 0.01 * S(PI2 * t / 2)]},
        "arm_r": {"rotation": [1.5 * S(PI2 * t / L), 0, 2.5 + 1.5 * S(PI2 * t / L)]},
        "arm_l": {"rotation": [-1.5 * S(PI2 * t / L), 0, -2.5 - 1.5 * S(PI2 * t / L)]},
        "tail1": {"rotation": [3 * S(PI2 * t / L), 10 * S(PI2 * t / L), 0]},
        "tail2": {"rotation": [0, 9 * S(PI2 * t / L - 0.9), 0]},
        "tail3": {"rotation": [4 * S(PI2 * t / L * 2), 12 * S(PI2 * t / L - 1.8), 0]},
    }, 16))

    # ---- walk
    L = 1.0
    def walk(t):
        p = PI2 * t / L
        a = 30
        return {
            "leg_r": {"rotation": [-a * S(p), 0, 0]},
            "leg_l": {"rotation": [a * S(p), 0, 0]},
            "arm_r": {"rotation": [a * 0.8 * S(p), 0, 3]},
            "arm_l": {"rotation": [-a * 0.8 * S(p), 0, -3]},
            "body": {"position": [0, 0.3 * abs(S(p)), 0], "rotation": [0, 3 * S(p), 0]},
            "head": {"rotation": [1.5 * S(2 * p), -3 * S(p), 0]},
            "tail1": {"rotation": [0, 12 * S(p), 0]},
            "tail2": {"rotation": [0, 10 * S(p - 0.8), 0]},
            "tail3": {"rotation": [0, 10 * S(p - 1.6), 0]},
        }
    A["walk"] = dict(loop=True, length=L, bones=sample_loop(L, walk, 16))

    # ---- run
    L = 0.6
    def run(t):
        p = PI2 * t / L
        a = 55
        return {
            "leg_r": {"rotation": [-a * S(p), 0, 0]},
            "leg_l": {"rotation": [a * S(p), 0, 0]},
            "arm_r": {"rotation": [a * 0.9 * S(p), 0, 6]},
            "arm_l": {"rotation": [-a * 0.9 * S(p), 0, -6]},
            "body": {"position": [0, 0.6 * abs(S(p)), 0], "rotation": [8, 4 * S(p), 0]},
            "head": {"rotation": [-8, -4 * S(p), 0]},
            "tail1": {"rotation": [-25, 8 * S(p), 0]},
            "tail2": {"rotation": [-20, 6 * S(p - 1), 0]},
            "tail3": {"rotation": [-15, 6 * S(p - 2), 0]},
            "ear_l": {"rotation": [-15, 0, 6]},
            "ear_r": {"rotation": [-15, 0, -6]},
        }
    A["run"] = dict(loop=True, length=L, bones=sample_loop(L, run, 16))

    # ---- sit: сидить на землі, ноги вперед, руки на колінах
    L = 3.0
    def sit(t):
        b = 0.008 * S(PI2 * t / 1.5)
        return {
            "root": {"position": [0, -10.5, 0]},
            "body": {"scale": [1 + b, 1 + b, 1 + b]},
            "leg_r": {"rotation": [-88, 9, 0]},
            "leg_l": {"rotation": [-88, -9, 0]},
            "arm_r": {"rotation": [-38, 10, 2]},
            "arm_l": {"rotation": [-38, -10, -2]},
            "tail1": {"rotation": [42, 30 + 4 * S(PI2 * t / L), 0]},
            "tail2": {"rotation": [-30, 35, 0]},
            "tail3": {"rotation": [-25, 30 + 6 * S(PI2 * t / L - 1), 0]},
        }
    A["sit"] = dict(loop=True, length=L, bones=sample_loop(L, sit, 12))

    # ---- lie: лежить на животі, підпер голову руками, теліпає ногами
    L = 3.2
    def lie(t):
        p = PI2 * t / L
        return {
            "root": {"rotation": [88, 0, 0], "position": [0, 2.2, 11]},
            "head": {"rotation": [-72, 0, 0]},
            "arm_r": {"rotation": [-150, 18, 0]},
            "arm_l": {"rotation": [-150, -18, 0]},
            "leg_r": {"rotation": [55 + 30 * S(p), 0, 0]},
            "leg_l": {"rotation": [55 - 30 * S(p), 0, 0]},
            "tail1": {"rotation": [-10, 15 * S(p / 2), 0]},
            "tail2": {"rotation": [-20, 10 * S(p / 2 - 1), 0]},
        }
    A["lie"] = dict(loop=True, length=L, bones=sample_loop(L, lie, 16))

    # ---- sleep: згорнувся калачиком на боці
    L = 5.0
    def sleep(t):
        b = 0.015 * S(PI2 * t / 2.5)
        return {
            "root": {"rotation": [0, 0, 90], "position": [-12.5, 4.2, 0]},
            "body": {"rotation": [14, 0, 0], "scale": [1 + b, 1 + b, 1 + 1.5 * b]},
            "head": {"rotation": [22, 0, 0]},
            "arm_r": {"rotation": [-70, 0, 10]},
            "arm_l": {"rotation": [-60, 0, -6]},
            "leg_r": {"rotation": [-75, 0, 0]},
            "leg_l": {"rotation": [-65, 0, 0]},
            "tail1": {"rotation": [0, 60, 0]},
            "tail2": {"rotation": [-30, 60, 0]},
            "tail3": {"rotation": [-20, 50 + 4 * S(PI2 * t / L), 0]},
            "ear_l": {"rotation": [-10, 0, 12]},
            "ear_r": {"rotation": [-10, 0, -12]},
        }
    A["sleep"] = dict(loop=True, length=L, bones=sample_loop(L, sleep, 16))

    # ---- swim: «по-котячому», голова над водою
    L = 0.7
    def swim(t):
        p = PI2 * t / L
        return {
            "body": {"rotation": [18, 0, 0]},
            "head": {"rotation": [-22, 0, 0]},
            "arm_r": {"rotation": [-80 + 30 * S(p), 0, 8]},
            "arm_l": {"rotation": [-80 - 30 * S(p), 0, -8]},
            "leg_r": {"rotation": [20 + 30 * S(p), 0, 0]},
            "leg_l": {"rotation": [20 - 30 * S(p), 0, 0]},
            "tail1": {"rotation": [-20, 12 * S(p), 0]},
            "ear_l": {"rotation": [-10, 0, 12]},
            "ear_r": {"rotation": [-10, 0, -12]},
        }
    A["swim"] = dict(loop=True, length=L, bones=sample_loop(L, swim, 12))

    A["jump"] = dict(loop=True, length=1.0, bones=hold({
        "arm_r": {"rotation": [-35, 0, 18]}, "arm_l": {"rotation": [-35, 0, -18]},
        "leg_r": {"rotation": [-30, 0, 0]}, "leg_l": {"rotation": [20, 0, 0]},
        "tail1": {"rotation": [-20, 0, 0]},
    }))
    A["fall"] = dict(loop=True, length=1.0, bones=hold({
        "arm_r": {"rotation": [-15, 0, 40]}, "arm_l": {"rotation": [-15, 0, -40]},
        "leg_r": {"rotation": [-12, 0, 6]}, "leg_l": {"rotation": [-6, 0, -6]},
        "tail1": {"rotation": [-35, 0, 0]},
        "ear_l": {"rotation": [-12, 0, 0]}, "ear_r": {"rotation": [-12, 0, 0]},
        "ctrl_face": {"position": [0, 0.2, 0.4]},
    }))

    # ---------------- одноразові дії
    A["yawn"] = dict(loop=False, length=2.4, bones={
        "head": {"rotation": keys((0, [0, 0, 0]), (0.6, [-22, 0, 0]), (1.6, [-24, 0, 3]), (2.4, [0, 0, 0]))},
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.7, [-165, 0, -12]), (1.6, [-170, 0, -14]), (2.4, [0, 0, 0]))},
        "arm_l": {"rotation": keys((0, [0, 0, 0]), (0.7, [-165, 0, 12]), (1.6, [-170, 0, 14]), (2.4, [0, 0, 0]))},
        "body": {"rotation": keys((0, [0, 0, 0]), (0.7, [-6, 0, 0]), (1.6, [-6, 0, 0]), (2.4, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.7, [-22, 0, 10]), (1.6, [-22, 0, 10]), (2.4, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.7, [-22, 0, -10]), (1.6, [-22, 0, -10]), (2.4, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.6, [1, 1, 0]), (1.6, [1, 1, 0]), (2.4, [0, 0, 0]))},
    })
    A["stretch"] = dict(loop=False, length=2.4, bones={
        "body": {"rotation": keys((0, [0, 0, 0]), (0.8, [-10, 0, 0]), (1.6, [-10, 0, 0]), (2.4, [0, 0, 0]))},
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.8, [-120, 0, -45]), (1.6, [-125, 0, -50]), (2.4, [0, 0, 0]))},
        "arm_l": {"rotation": keys((0, [0, 0, 0]), (0.8, [-120, 0, 45]), (1.6, [-125, 0, 50]), (2.4, [0, 0, 0]))},
        "head": {"rotation": keys((0, [0, 0, 0]), (0.8, [-14, 0, 0]), (1.6, [-14, 0, 0]), (2.4, [0, 0, 0]))},
        "tail1": {"rotation": keys((0, [0, 0, 0]), (0.8, [-30, 0, 0]), (1.6, [-30, 0, 0]), (2.4, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.8, [0.85, 0.35, 0]), (1.6, [0.85, 0.35, 0]), (2.4, [0, 0, 0]))},
    })
    A["startle"] = dict(loop=False, length=1.0, bones={
        "root": {"position": keys((0, [0, 0, 0]), (0.15, [0, 3.5, 1.5]), (0.35, [0, 0, 2]), (1.0, [0, 0, 0]),
                                  easing="easeoutquad")},
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.15, [-100, 0, 35]), (0.7, [-90, 0, 30]), (1.0, [0, 0, 0]))},
        "arm_l": {"rotation": keys((0, [0, 0, 0]), (0.15, [-100, 0, -35]), (0.7, [-90, 0, -30]), (1.0, [0, 0, 0]))},
        "tail1": {"rotation": keys((0, [0, 0, 0]), (0.15, [-60, 0, 0]), (0.7, [-60, 0, 0]), (1.0, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.12, [-35, 0, 22]), (0.7, [-35, 0, 22]), (1.0, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.12, [-35, 0, -22]), (0.7, [-35, 0, -22]), (1.0, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.1, [0, 0.3, -0.8]), (0.7, [0, 0.1, -0.6]), (1.0, [0, 0, 0]))},
    })
    A["happy_hop"] = dict(loop=False, length=0.9, bones={
        "root": {"position": keys((0, [0, 0, 0]), (0.25, [0, 3, 0]), (0.5, [0, 0, 0]), (0.9, [0, 0, 0]))},
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.25, [-160, 0, -20]), (0.6, [-150, 0, -15]), (0.9, [0, 0, 0]))},
        "arm_l": {"rotation": keys((0, [0, 0, 0]), (0.25, [-160, 0, 20]), (0.6, [-150, 0, 15]), (0.9, [0, 0, 0]))},
        "leg_r": {"rotation": keys((0, [0, 0, 0]), (0.25, [10, 0, 6]), (0.5, [0, 0, 0]))},
        "leg_l": {"rotation": keys((0, [0, 0, 0]), (0.25, [10, 0, -6]), (0.5, [0, 0, 0]))},
        "tail1": {"rotation": keys((0, [0, 0, 0]), (0.25, [-25, 15, 0]), (0.45, [-25, -15, 0]), (0.65, [-25, 10, 0]), (0.9, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.2, [0.4, 0.35, 0.3]), (0.7, [0.4, 0.2, 0.3]), (0.9, [0, 0, 0]))},
    })
    L = 1.3
    def shake(t):
        decay = max(0.0, 1 - t / L)
        w = S(PI2 * t * 7) * decay
        return {
            "body": {"rotation": [0, 18 * w, 5 * w]},
            "head": {"rotation": [0, -26 * w, -12 * w]},
            "arm_r": {"rotation": [0, 0, 20 * abs(w)]},
            "arm_l": {"rotation": [0, 0, -20 * abs(w)]},
            "ear_l": {"rotation": [0, 0, 25 * abs(w)]},
            "ear_r": {"rotation": [0, 0, -25 * abs(w)]},
            "tail1": {"rotation": [0, 30 * w, 0]},
            "ctrl_face": {"position": [min(1.0, 4 * decay), 0, 0]},
        }
    A["shake"] = dict(loop=False, length=L, bones=sample_loop(L, shake, 26))
    L = 1.8
    def sniff(t):
        env = S(math.pi * t / L)
        return {
            "body": {"rotation": [22 * env, 0, 0]},
            "head": {"rotation": [18 * env + 3 * S(PI2 * t * 5) * env, 0, 0]},
            "arm_r": {"rotation": [-12 * env, 0, 4]},
            "arm_l": {"rotation": [-12 * env, 0, -4]},
            "ear_l": {"rotation": [12 * env, 0, 0]},
            "ear_r": {"rotation": [12 * env, 0, 0]},
        }
    A["sniff"] = dict(loop=False, length=L, bones=sample_loop(L, sniff, 24))
    A["paw_swipe"] = dict(loop=False, length=0.6, bones={
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.15, [-150, -10, 0]), (0.3, [-30, 10, 0]), (0.6, [0, 0, 0]), easing="easeoutquad")},
        "body": {"rotation": keys((0, [0, 0, 0]), (0.15, [0, 12, 0]), (0.3, [6, -14, 0]), (0.6, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.1, [-30, 0, 18]), (0.45, [-30, 0, 18]), (0.6, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.1, [-30, 0, -18]), (0.45, [-30, 0, -18]), (0.6, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.12, [0.3, 0.6, -0.5]), (0.45, [0.3, 0.3, -0.5]), (0.6, [0, 0, 0]))},
    })
    L = 1.8
    def eat(t):
        env = min(1.0, t / 0.3, (L - t) / 0.3)
        return {
            "arm_r": {"rotation": [-95 * env, -35 * env, 0]},
            "head": {"rotation": [8 * env + 4 * S(PI2 * t * 3) * env, 0, 0]},
            "ctrl_face": {"position": [0.35 * env, (0.3 + 0.3 * S(PI2 * t * 3)) * env, 0]},
        }
    A["eat"] = dict(loop=False, length=L, bones=sample_loop(L, eat, 24))
    # копає / рубає (як гравець, що добуває блок)
    L = 0.45
    def dig(t):
        p = PI2 * t / L
        return {
            "arm_r": {"rotation": [-70 - 45 * S(p), 0, 0]},
            "body": {"rotation": [6, 6 * S(p), 0]},
            "head": {"rotation": [12, 0, 0]},
        }
    A["dig"] = dict(loop=True, length=L, bones=sample_loop(L, dig, 12))
    A["look_around"] = dict(loop=False, length=2.6, bones={
        "head": {"rotation": keys((0, [0, 0, 0]), (0.6, [0, -45, 6]), (1.3, [0, -45, 6]), (1.8, [0, 42, -6]), (2.2, [0, 42, -6]), (2.6, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.7, [8, -15, 0]), (1.8, [8, 15, 0]), (2.6, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.7, [8, -15, 0]), (1.8, [8, 15, 0]), (2.6, [0, 0, 0]))},
    })
    A["meow"] = dict(loop=False, length=0.9, bones={
        "head": {"rotation": keys((0, [0, 0, 0]), (0.25, [-12, 0, 0]), (0.6, [-8, 0, 0]), (0.9, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.25, [10, 0, 0]), (0.9, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.25, [10, 0, 0]), (0.9, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.2, [0.1, 0.9, 0]), (0.55, [0.1, 0.6, 0]), (0.9, [0, 0, 0]))},
    })
    A["nuzzle"] = dict(loop=False, length=1.6, bones={
        "body": {"rotation": keys((0, [0, 0, 0]), (0.4, [12, 0, 0]), (1.2, [12, 0, 0]), (1.6, [0, 0, 0]))},
        "head": {"rotation": keys((0, [0, 0, 0]), (0.4, [6, 0, -22]), (0.8, [6, 0, 18]), (1.2, [4, 0, -14]), (1.6, [0, 0, 0]))},
        "tail1": {"rotation": keys((0, [0, 0, 0]), (0.4, [-30, 0, 0]), (1.2, [-30, 0, 0]), (1.6, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.3, [0.9, 0, 0]), (1.3, [0.9, 0, 0]), (1.6, [0, 0, 0]))},
    })
    A["hurt"] = dict(loop=False, length=0.6, bones={
        "body": {"rotation": keys((0, [0, 0, 0]), (0.1, [-10, 0, 0]), (0.6, [0, 0, 0]), easing="easeoutquad")},
        "head": {"rotation": keys((0, [0, 0, 0]), (0.1, [-14, 0, 6]), (0.6, [0, 0, 0]))},
        "arm_r": {"rotation": keys((0, [0, 0, 0]), (0.1, [-40, 0, 25]), (0.6, [0, 0, 0]))},
        "arm_l": {"rotation": keys((0, [0, 0, 0]), (0.1, [-40, 0, -25]), (0.6, [0, 0, 0]))},
        "ear_l": {"rotation": keys((0, [0, 0, 0]), (0.1, [-40, 0, 28]), (0.6, [0, 0, 0]))},
        "ear_r": {"rotation": keys((0, [0, 0, 0]), (0.1, [-40, 0, -28]), (0.6, [0, 0, 0]))},
        "ctrl_face": {"position": keys((0, [0, 0, 0]), (0.08, [0.85, 0.5, 0]), (0.45, [0.6, 0.2, 0]), (0.6, [0, 0, 0]))},
    })
    # махає лапою (привітання)
    L = 1.6
    def wave(t):
        env = min(1.0, t / 0.3, (L - t) / 0.3)
        return {
            "arm_r": {"rotation": [-165 * env, 0, (-15 + 22 * S(PI2 * t * 2.2)) * env]},
            "head": {"rotation": [0, 0, 6 * env]},
            "tail1": {"rotation": [-20 * env, 12 * S(PI2 * t), 0]},
            "ctrl_face": {"position": [0.3 * env, 0.25 * env, 0.2 * env]},
        }
    A["wave"] = dict(loop=False, length=L, bones=sample_loop(L, wave, 24))

    # для хвоста я пишу «додатне X = опустити»; у JSON навпаки, тож інвертуємо
    for d in A.values():
        for bn in ("tail1", "tail2", "tail3"):
            tr = d["bones"].get(bn, {}).get("rotation")
            if not tr:
                continue
            for k, v in tr.items():
                if isinstance(v, dict):
                    v["vector"][0] = -v["vector"][0]
                else:
                    v[0] = -v[0]
    return A


def anim_json(defs):
    out = {"format_version": "1.8.0", "animations": {}}
    for name, d in defs.items():
        a = {"animation_length": d["length"], "bones": d["bones"]}
        if d["loop"]:
            a["loop"] = True
        out["animations"][f"animation.retuzik.{name}"] = a
    return out


# ---------------------------------------------------------------- вирази (дзеркало Java Expression / FaceAnimator)
# Форма ока задається по рядках (0 — нижній). u: 0 — край біля носа, 1 — зовнішній край.
#   lo[r], hi[r] — «характер» форми (скоси, арки); кути заокруглює суперeліпс у eye_bones().
#   vb..vt — видима висота (0..1);  pupil = (cx, cy, w, h) — овал;  shine — відблиски.
N = EYE_ROWS
CLOSED_SLIT = 2.0 / N
EYE_ROUND = 2.8
PUPIL_ROUND = 2.2


def rc(r):
    return (r + 0.5) / N


def cl01(v):
    return max(0.0, min(1.0, v))


def shape(lo=None, hi=None, vb=0.0, vt=1.0, pupil=(0.36, 0.58, 0.40, 0.52), shine=0.0, eye_scale=1.0):
    return dict(lo=lo or [0.0] * N, hi=hi or [1.0] * N, vb=vb, vt=vt, pupil=pupil, shine=shine, eye_scale=eye_scale)


def slant(v0, v1, k, outer):
    out = []
    for r in range(N):
        t = cl01((rc(r) - v0) / (v1 - v0)) * k
        out.append(1 - t if outer else t)
    return out


def happy_shape():
    lo, hi = [0.0] * N, [1.0] * N
    for r in range(N):
        v = rc(r)
        if v > 0.6:
            c = ((v - 0.6) / 0.4) ** 1.6 * 0.34
            lo[r], hi[r] = c, 1 - c
    return shape(lo, hi, vb=0.30, pupil=(0.5, 0.62, 0.5, 0.46), shine=0.7)


def tired_shape():
    hi = [1 - cl01((rc(r) - 0.3) / 0.2) * 0.1 for r in range(N)]
    return shape(hi=hi, vt=0.5, pupil=(0.5, 0.3, 0.42, 0.4))


#  (форма ока,  вуха вперед°, вуха вбік°, нахил голови°, хвіст вниз°, рот)
EXPRESSIONS = {
    "neutral":   (shape(), 0, 0, 0, 0, 0),
    "cute":      (shape(pupil=(0.5, 0.58, 0.80, 0.80), shine=1.0), 6, -4, 8, -12, 0),
    "happy":     (happy_shape(), 4, -6, 0, -18, 0.15),
    "calm":      (shape(vt=0.6, pupil=(0.45, 0.38, 0.42, 0.5)), 0, 10, 0, 0, 0),
    "curious":   (shape(pupil=(0.5, 0.55, 0.6, 0.66), shine=0.8, eye_scale=1.05), 14, -6, 14, -10, 0),
    "scared":    (shape(pupil=(0.5, 0.55, 0.22, 0.3), shine=0.3, eye_scale=1.08), -45, 35, 0, 60, 0.2),
    "angry":     (shape(lo=slant(0.14, 0.93, 0.78, False), pupil=(0.32, 0.32, 0.36, 0.42)), -30, 22, 0, 10, 0.25),
    "sad":       (shape(hi=slant(0.28, 0.93, 0.7, True), pupil=(0.5, 0.42, 0.5, 0.55), shine=0.6), -12, 30, -6, 45, 0),
    "tired":     (tired_shape(), -6, 20, 0, 25, 0),
    "surprised": (shape(pupil=(0.5, 0.55, 0.3, 0.38), shine=0.4, eye_scale=1.12), 15, -12, 0, -20, 0.5),
    "annoyed":   (shape(vt=0.55, pupil=(0.32, 0.3, 0.36, 0.42)), -14, 14, 0, 10, 0),
    "sleeping":  (shape(vt=CLOSED_SLIT, pupil=(0.5, 0.5, 0.0, 0.0)), -8, 18, 0, 30, 0),
}
EYE_W = EYE_OUTER - EYE_INNER


def super_half(t, p):
    a = min(1.0, abs(t))
    return (1 - a ** p) ** (1 / p)


def eye_bones(sh, sgn, side, blink=0.0, gaze=(0.0, 0.0), pupil_mul=1.0):
    """Точно та сама математика, що в Java FaceAnimator.applyEye()."""
    f = {}
    vt = min(sh["vt"], 1 - blink * (1 - CLOSED_SLIT))
    vb = min(sh["vb"], vt - 1 / N)
    cx, cy, pw, ph = sh["pupil"]
    cx += sgn * gaze[0]
    cy += gaze[1]
    pw *= pupil_mul
    ph *= pupil_mul
    win = max(1e-3, vt - vb)
    for r in range(N):
        bot, top = max(vb, r / N), min(vt, (r + 1) / N)
        frac = (top - bot) * N
        vc = (bot + top) / 2
        m = super_half((vc - vb) / win * 2 - 1, EYE_ROUND)
        lo, hi = max(sh["lo"][r], 0.5 - 0.5 * m), min(sh["hi"][r], 0.5 + 0.5 * m)
        w = hi - lo
        if frac < 0.02 or w < 0.01:
            f[f"eyerow_{side}{r}"] = {"hide": True}
            f[f"pupilrow_{side}{r}"] = {"hide": True}
            continue
        f[f"eyerow_{side}{r}"] = {"sx": w, "px": sgn * ((lo + hi) / 2 - 0.5) * EYE_W, "sy": frac,
                                  "py": (vc - rc(r)) * EYE_H}
        v0, v1 = max(bot, cy - ph / 2), min(top, cy + ph / 2)
        if v1 - v0 < 0.005 or pw < 0.01:
            f[f"pupilrow_{side}{r}"] = {"hide": True}
            continue
        pvc = (v0 + v1) / 2
        half = pw / 2 * super_half((pvc - cy) / (ph / 2), PUPIL_ROUND)
        u0, u1 = max(lo, cx - half), min(hi, cx + half)
        if u1 - u0 < 0.01:
            f[f"pupilrow_{side}{r}"] = {"hide": True}
        else:
            f[f"pupilrow_{side}{r}"] = {"sx": u1 - u0, "px": sgn * ((u0 + u1) / 2 - 0.5) * EYE_W,
                                        "sy": (v1 - v0) * N, "py": (pvc - rc(r)) * EYE_H}
    for nm, du, dv, k in (("shine_big", 0.2, 0.2, 1.0), ("shine_small", -0.22, -0.24, 0.8)):
        u, v = cx + pw * du, cy + ph * dv
        sc = sh["shine"] * k * min(1.0, pw / 0.5)
        r = min(N - 1, max(0, int(v * N)))
        m = super_half((v - vb) / win * 2 - 1, EYE_ROUND)
        lo, hi = max(sh["lo"][r], 0.5 - 0.5 * m) + 0.06, min(sh["hi"][r], 0.5 + 0.5 * m) - 0.06
        if sc < 0.05 or not (vb + 0.05 <= v <= vt - 0.05 and lo <= u <= hi):
            f[f"{nm}_{side}"] = {"hide": True}
        else:
            f[f"{nm}_{side}"] = {"sx": sc, "sy": sc, "px": sgn * (u - 0.5) * EYE_W, "py": (v - 0.5) * EYE_H}
    f[f"eye_{side}"] = {"sx": sh["eye_scale"], "sy": sh["eye_scale"]}
    return f


def face_overrides(expr, blink=0.0, gaze=(0.0, 0.0), ctrl=(0, 0, 0)):
    sh, earx, earz, htilt, tail, mouth = EXPRESSIONS[expr]
    eye_close, mouth_c, pupil_c = ctrl
    blink = min(1.0, max(blink, eye_close))
    mouth = max(mouth, mouth_c)
    f = {}
    for side, sgn in (("l", 1), ("r", -1)):
        f.update(eye_bones(sh, sgn, side, blink, gaze, 1 + 0.5 * pupil_c))
        f[f"ear_{side}"] = {"rx": -math.radians(earx), "rz": sgn * math.radians(earz)}
    f["mouth"] = {"sy": max(0.001, mouth), "hide": mouth < 0.02}
    f["head"] = {"rz": math.radians(htilt)}
    f["tail1"] = {"rx": math.radians(tail)}
    return f


# ---------------------------------------------------------------- попередній перегляд (математика GeckoLib 4)
import numpy as np


def rot_matrix(rx, ry, rz):
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    Rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    Rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return Rz @ Ry @ Rx


def mat4(R=None, t=None, s=None):
    M = np.eye(4)
    if R is not None:
        M[:3, :3] = R
    if s is not None:
        M[:3, :3] = M[:3, :3] @ np.diag(s)
    if t is not None:
        M[:3, 3] = t
    return M


def T(v):
    return mat4(t=np.array(v, dtype=float))


def eval_track(track, t, length, loop):
    items = []
    for k, v in track.items():
        if isinstance(v, dict):
            items.append((float(k), v["vector"], v.get("easing", "linear")))
        else:
            items.append((float(k), v, "linear"))
    items.sort()
    if loop and length > 0:
        t = t % length
    if t <= items[0][0]:
        return items[0][1]
    for (t0, v0, _), (t1, v1, e1) in zip(items, items[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / (t1 - t0) if t1 > t0 else 1
            if e1 == "easeinoutsine":
                f = -(math.cos(math.pi * f) - 1) / 2
            elif e1 == "easeoutquad":
                f = 1 - (1 - f) * (1 - f)
            return [a + (b - a) * f for a, b in zip(v0, v1)]
    return items[-1][1]


def pose_from_anim(defs, name, t):
    d = defs[name]
    pose = {}
    for bn, chans in d["bones"].items():
        for ch, tr in chans.items():
            pose.setdefault(bn, {})[ch] = eval_track(tr, t, d["length"], d["loop"])
    return pose


def box_faces(c):
    u, v = c["uv"]
    w, h, d = [math.floor(s) for s in c["size"]]
    return {
        "west": ([u + d + w, v + d], [d, h]),
        "east": ([u, v + d], [d, h]),
        "north": ([u + d, v + d], [w, h]),
        "south": ([u + d + w + d, v + d], [w, h]),
        "up": ([u + d, v], [w, d]),
        "down": ([u + d + w, v + d], [w, -d]),
    }


def render(bones, img, pose, yaw_deg=30.0, pitch_deg=12.0, scale=10, size=(420, 520), face=None,
           focus=(0.0, 1.0), model_scale=0.875):
    tex = np.array(img.convert("RGBA"))
    W, H = size
    zbuf = np.full((H, W), np.inf)
    out = np.zeros((H, W, 4), dtype=np.uint8)
    out[..., :3] = (205, 222, 236)
    out[..., 3] = 255
    by_name = {b["name"]: b for b in bones}
    world = {}
    face = face or {}

    def bone_matrix(b):
        if b["name"] in world:
            return world[b["name"]]
        parent = bone_matrix(by_name[b["parent"]]) if b["parent"] else mat4(s=[model_scale] * 3)
        p = pose.get(b["name"], {})
        rx, ry, rz = [math.radians(v) for v in b["rotation"]]
        rx, ry = -rx, -ry
        if "rotation" in p:
            ax, ay, az = [math.radians(v) for v in p["rotation"]]
            rx, ry, rz = rx - ax, ry - ay, rz + az
        e = face.get(b["name"], {})
        rx += e.get("rx", 0)
        ry += e.get("ry", 0)
        rz += e.get("rz", 0)
        px, py, pz = p.get("position", [0, 0, 0])
        px += e.get("px", 0)
        py += e.get("py", 0)
        pz += e.get("pz", 0)
        sx, sy, sz = p.get("scale", [1, 1, 1])
        sx *= e.get("sx", 1)
        sy *= e.get("sy", 1)
        sz *= e.get("sz", 1)
        pv = np.array([-b["pivot"][0], b["pivot"][1], b["pivot"][2]]) / 16
        M = parent @ T(np.array([-px, py, pz]) / 16) @ T(pv) @ mat4(R=rot_matrix(rx, ry, rz)) \
            @ mat4(s=[sx, sy, sz]) @ T(-pv)
        world[b["name"]] = M
        return M

    V = mat4(R=rot_matrix(-math.radians(pitch_deg), 0, 0)) @ mat4(R=rot_matrix(0, math.radians(yaw_deg), 0))
    light = np.array([0.35, 0.85, -0.45])
    light /= np.linalg.norm(light)

    def hidden(b):
        while b:
            if face.get(b["name"], {}).get("hide"):
                return True
            b = by_name.get(b["parent"]) if b["parent"] else None
        return False

    quads = []
    for b in bones:
        if hidden(b):
            continue
        M = V @ bone_matrix(b)
        for c in b["cubes"]:
            o, s = c["origin"], c["size"]
            inf = c.get("inflate", 0) or 0
            x0, x1 = -(o[0] + s[0]) / 16 - inf / 16, -o[0] / 16 + inf / 16
            y0, y1 = o[1] / 16 - inf / 16, (o[1] + s[1]) / 16 + inf / 16
            z0, z1 = o[2] / 16 - inf / 16, (o[2] + s[2]) / 16 + inf / 16
            F = {
                "north": [(x0, y1, z0), (x1, y1, z0), (x1, y0, z0), (x0, y0, z0)],
                "south": [(x1, y1, z1), (x0, y1, z1), (x0, y0, z1), (x1, y0, z1)],
                "east": [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
                "west": [(x0, y1, z1), (x0, y1, z0), (x0, y0, z0), (x0, y0, z1)],
                "up": [(x0, y1, z1), (x1, y1, z1), (x1, y1, z0), (x0, y1, z0)],
                "down": [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
            }
            if isinstance(c["uv"], list):
                uvs = box_faces(c)
            else:
                uvs = {f: (c["uv"][f]["uv"], c["uv"][f]["uv_size"]) for f in c["uv"]}
            for f, verts in F.items():
                if f not in uvs:
                    continue
                (u, v), (uw, vh) = uvs[f]
                P = [(M @ np.array([*vv, 1.0]))[:3] for vv in verts]
                quads.append((P, (u + uw, v, u, v + vh)))

    for P, (uR, vT, uL, vB) in quads:
        p0, p1, p2, p3 = [np.array(p) for p in P]
        n = np.cross(p1 - p0, p3 - p0)
        nn = np.linalg.norm(n)
        if nn < 1e-12:
            continue
        n /= nn
        if n[2] > 0:
            n = -n
        shade = 0.55 + 0.45 * max(0.0, float(np.dot(n, light)))

        def scr(p):
            return np.array([W / 2 - (p[0] - focus[0]) * scale * 16, H * 0.5 - (p[1] - focus[1]) * scale * 16])
        s0, s1, s3 = scr(p0), scr(p1), scr(p3)
        e1, e2 = s1 - s0, s3 - s0
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-6:
            continue
        pts = np.array([scr(p) for p in (p0, p1, p2, p3)])
        xmin, ymin = np.floor(pts.min(0)).astype(int)
        xmax, ymax = np.ceil(pts.max(0)).astype(int)
        xmin, ymin = max(xmin, 0), max(ymin, 0)
        xmax, ymax = min(xmax, W - 1), min(ymax, H - 1)
        if xmax < xmin or ymax < ymin:
            continue
        ys, xs = np.mgrid[ymin:ymax + 1, xmin:xmax + 1]
        dx, dy = xs + 0.5 - s0[0], ys + 0.5 - s0[1]
        a = (dx * e2[1] - dy * e2[0]) / det
        bc = (e1[0] * dy - e1[1] * dx) / det
        inside = (a >= 0) & (a <= 1) & (bc >= 0) & (bc <= 1)
        if not inside.any():
            continue
        depth = p0[2] + a * (p1[2] - p0[2]) + bc * (p3[2] - p0[2])
        uu = uR + a * (uL - uR)
        vv = vT + bc * (vB - vT)
        tx = np.clip(np.floor(np.minimum(uu, np.maximum(uR, uL) - 1e-3)).astype(int), 0, TEX_W - 1)
        vlo, vhi = min(vT, vB), max(vT, vB)
        ty = np.clip(np.floor(np.clip(vv, vlo, vhi - 1e-3)).astype(int), 0, TEX_H - 1)
        col = tex[ty, tx]
        ok = inside & (col[..., 3] > 0)
        sub = zbuf[ymin:ymax + 1, xmin:xmax + 1]
        ok &= depth < sub - 1e-7
        sub[ok] = depth[ok]
        o = out[ymin:ymax + 1, xmin:xmax + 1]
        o[ok, :3] = np.clip(col[ok, :3] * shade + (1 - shade) * 0, 0, 255).astype(np.uint8)
    return Image.fromarray(out)


def cmd_build():
    bones = build_geometry()
    img = build_texture()
    for sub in ("textures/entity", "geo/entity", "animations/entity"):
        os.makedirs(os.path.join(RES, sub), exist_ok=True)
    img.save(os.path.join(RES, "textures", "entity", "retuzik.png"))
    with open(os.path.join(RES, "geo", "entity", "retuzik.geo.json"), "w") as f:
        json.dump(geo_json(bones), f, indent=1)
    with open(os.path.join(RES, "animations", "entity", "retuzik.animation.json"), "w") as f:
        json.dump(anim_json(anim_defs()), f, indent=1)
    print("built:", len(bones), "bones;", sum(len(b["cubes"]) for b in bones), "cubes")
    return bones, img


def cmd_preview(only=None):
    bones, img = cmd_build()
    defs = anim_defs()
    outdir = os.path.join(ROOT, "build", "preview")
    os.makedirs(outdir, exist_ok=True)
    from PIL import ImageDraw

    def label(im, text):
        d = ImageDraw.Draw(im)
        d.rectangle([0, 0, im.width, 18], fill=(255, 255, 255))
        d.text((6, 3), text, fill=(0, 0, 0))
        return im

    def sheet(tiles, cols, name):
        w, h = tiles[0].size
        rows = (len(tiles) + cols - 1) // cols
        S_ = Image.new("RGB", (w * cols, h * rows), (255, 255, 255))
        for i, t in enumerate(tiles):
            S_.paste(t, ((i % cols) * w, (i // cols) * h))
        S_.save(os.path.join(outdir, name))
        print("wrote", name)

    if only in (None, "views"):
        tiles = []
        for yaw, pitch, nm in ((0, 3, "front"), (35, 12, "3/4"), (90, 3, "side"), (155, 15, "back")):
            tiles.append(label(render(bones, img, {}, yaw, pitch, face=face_overrides("neutral")), nm))
        sheet(tiles, 4, "views.png")
    if only in (None, "faces"):
        tiles = []
        for e in EXPRESSIONS:
            tiles.append(label(render(bones, img, {}, 14, 6, scale=26, size=(330, 300),
                                      face=face_overrides(e), focus=(0.0, 1.66)), e))
        sheet(tiles, 4, "faces.png")
    if only in (None, "anims"):
        for name, d in defs.items():
            n = 6
            tiles = []
            for i in range(n):
                t = d["length"] * i / n if d["loop"] else d["length"] * i / (n - 1)
                pose = pose_from_anim(defs, name, t)
                ctrl = pose.get("ctrl_face", {}).get("position", [0, 0, 0])
                expr = "sleeping" if name == "sleep" else "neutral"
                tiles.append(label(render(bones, img, pose, 60, 10, scale=6, size=(260, 300), focus=(0, 0.85),
                                          face=face_overrides(expr, ctrl=ctrl)), f"{name} t={t:.2f}"))
            sheet(tiles, 6, f"anim_{name}.png")


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else "build"
    if cmd == "build":
        cmd_build()
    elif cmd == "preview":
        cmd_preview(sys.argv[2] if len(sys.argv) > 2 else None)
