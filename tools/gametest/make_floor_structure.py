#!/usr/bin/env python3
"""Шаблони для GameTest: кам'яна підлога, решта — повітря (floor5 — 5x4x5, arena16 — 16x7x16)."""
import gzip, os, struct

def s(x): b = x.encode(); return struct.pack('>H', len(b)) + b
def tag_int(name, v): return b'\x03' + s(name) + struct.pack('>i', v)
def tag_str(name, v): return b'\x08' + s(name) + s(v)
def list_int(name, vals): return b'\x09' + s(name) + b'\x03' + struct.pack('>i', len(vals)) + b''.join(struct.pack('>i', v) for v in vals)
def list_comp(name, comps):
    return b'\x09' + s(name) + (b'\x0a' if comps else b'\x00') + struct.pack('>i', len(comps)) + b''.join(c + b'\x00' for c in comps)

def make(name, W, H, D):
    blocks = [list_int('pos', [x, 0, z]) + tag_int('state', 0) for x in range(W) for z in range(D)]
    blocks += [list_int('pos', [x, y, z]) + tag_int('state', 1) for x in range(W) for y in range(1, H) for z in range(D)]
    root = (b'\x0a' + s('') + tag_int('DataVersion', 3955) + list_int('size', [W, H, D])
            + list_comp('palette', [tag_str('Name', 'minecraft:stone'), tag_str('Name', 'minecraft:air')])
            + list_comp('blocks', blocks) + list_comp('entities', []) + b'\x00')
    out = os.path.join(os.path.dirname(__file__), '..', '..', f'src/main/resources/data/retuzik/structure/{name}.nbt')
    with gzip.open(out, 'wb') as f:
        f.write(root)
    print('wrote', os.path.abspath(out))

make('floor5', 5, 4, 5)
make('arena16', 16, 7, 16)
