#!/usr/bin/env python3
"""Trim Glasmio SF Symbol assets using an allowlist.

Usage:
  python3 tools/trim_symbols.py --assets-dir <merged-assets-dir> --allowlist tools/used-symbols.txt [--verify-only]

Reads/writes:
  <assets-dir>/glasmio/sfcompose/index.sfc
  <assets-dir>/glasmio/sfcompose/names.sfc
  <assets-dir>/glasmio/sfcompose/<n>.sfc

Never hand-edit symbol assets. Re-run this script.
"""
from __future__ import annotations
import argparse, gzip, os, re, sys

LOCALE_PARTS = {
    'ar','he','hi','ja','ko','th','zh','el','ru','uk','bn','gu','kn','ml','mr','or','pa','ta','te','ur','fa',
    'km','my','lo','si','ka','hy','am','ne','as','sat','mni','mai','doi','kok','sd','ks','ms','id','tr','vi',
    'pl','cs','sk','hu','ro','hr','sl','fr','de','it','es','pt','nl','sv','da','nb','nn','fi','is','ca','eu',
    'gl','cy','ga','gd','br','lb','mt','sq','mk','bs','sr','bg','kk','uz','az','et','lv','lt','be','tg','tk',
    'mn','sw','af','zu','xh','st','tn','ss','ve','ts','nr','nso','rw','rn','so','ha','yo','ig','om','ti',
    'ln','sg','wo','ff','bm','ee','tw','ak','sn','ny','mg','eo','la','jv','su','ceb','fil','tl','haw','mi',
    'sm','to','fj','yue','nan','wuu','hsb','dsb','fo','kl','se','sa','chr','iu','oj','cr','lkt','moh','nv',
}


def base_symbol_from_path(path: str) -> str:
    name = path
    if name.startswith('symbols/'):
        name = name[len('symbols/'):]
    if name.endswith('.json'):
        name = name[:-5]
    parts = name.split('.')
    while len(parts) > 1 and parts[-1] in LOCALE_PARTS:
        parts.pop()
    return '.'.join(parts)


def load_allowlist(path: str) -> set[str]:
    out = set()
    for line in open(path, encoding='utf-8'):
        s = line.strip()
        if not s or s.startswith('#'):
            continue
        out.add(s)
    return out


def read_names(names_path: str) -> dict[str, str]:
    out = {}
    with gzip.open(names_path, 'rt', encoding='utf-8') as f:
        for line in f:
            line = line.rstrip('\n')
            if not line:
                continue
            if '\t' in line:
                a, b = line.split('\t', 1)
                out[a] = b
            else:
                out[line] = line
    return out


def read_index(index_path: str) -> list[tuple[str, int, int, int]]:
    entries = []
    with gzip.open(index_path, 'rt', encoding='utf-8') as f:
        header = f.readline().rstrip('\n')
        if header != 'GSFC1':
            raise SystemExit(f'Bad index header: {header!r}')
        for line in f:
            line = line.rstrip('\n')
            if not line:
                continue
            path, shard, off, ln = line.split('\t')
            entries.append((path, int(shard), int(off), int(ln)))
    return entries


def resolve_name(name_map: dict[str, str], name: str) -> str | None:
    return name_map.get(name)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument('--assets-dir', required=True, help='Merged assets dir containing glasmio/sfcompose')
    ap.add_argument('--allowlist', required=True)
    ap.add_argument('--verify-only', action='store_true')
    args = ap.parse_args()

    sf_dir = os.path.join(args.assets_dir, 'glasmio', 'sfcompose')
    index_path = os.path.join(sf_dir, 'index.sfc')
    names_path = os.path.join(sf_dir, 'names.sfc')
    for p in (index_path, names_path):
        if not os.path.exists(p):
            print(f'MISSING: {p}', file=sys.stderr)
            return 2

    allow = load_allowlist(args.allowlist)
    names = read_names(names_path)
    entries = read_index(index_path)

    # Expand allowlist through alias resolution and variant retention.
    wanted = set()
    missing_from_names = []
    for name in allow:
        resolved = resolve_name(names, name)
        if resolved is None:
            missing_from_names.append(name)
            continue
        wanted.add(name)
        wanted.add(resolved)
    # Also keep any alias that resolves to a wanted canonical.
    for alias, canonical in names.items():
        if canonical in wanted or alias in wanted:
            wanted.add(alias)
            wanted.add(canonical)

    if missing_from_names:
        print('ALLOWLIST NAMES NOT FOUND IN names.sfc:', file=sys.stderr)
        for n in sorted(missing_from_names):
            print(f'  - {n}', file=sys.stderr)
        print(f'Total missing: {len(missing_from_names)}', file=sys.stderr)
        return 3

    selected = []
    for path, shard, off, ln in entries:
        base = base_symbol_from_path(path)
        if base in wanted:
            selected.append((path, shard, off, ln))
    if not selected:
        print('ERROR: no index entries selected; refusing to write empty assets', file=sys.stderr)
        return 4

    if args.verify_only:
        print(f'verify: {len(selected)}/{len(entries)} entries selected, {len(wanted)} names wanted, allowlist {len(allow)}')
        return 0

    # Read payloads.
    shard_cache: dict[int, bytes] = {}
    def read_payload(shard: int, off: int, ln: int) -> bytes:
        if shard not in shard_cache:
            with open(os.path.join(sf_dir, f'{shard}.sfc'), 'rb') as f:
                shard_cache[shard] = f.read()
        return shard_cache[shard][off:off+ln]

    MAX_SHARD = 1024 * 1024
    new_entries = []
    shards_out: dict[int, bytearray] = {0: bytearray()}
    current = 0
    for path, shard, off, ln in selected:
        payload = read_payload(shard, off, ln)
        if len(shards_out[current]) + len(payload) > MAX_SHARD and shards_out[current]:
            current += 1
            shards_out[current] = bytearray()
        start = len(shards_out[current])
        shards_out[current].extend(payload)
        new_entries.append((path, current, start, len(payload)))

    # Remove old shard files.
    for fn in os.listdir(sf_dir):
        if re.fullmatch(r'\d+\.sfc', fn):
            os.remove(os.path.join(sf_dir, fn))
    for shard_id, data in shards_out.items():
        with open(os.path.join(sf_dir, f'{shard_id}.sfc'), 'wb') as f:
            f.write(data)

    with gzip.open(index_path, 'wt', encoding='utf-8', newline='\n') as f:
        f.write('GSFC1\n')
        for path, shard, off, ln in new_entries:
            f.write(f'{path}\t{shard}\t{off}\t{ln}\n')

    kept_names = {a: b for a, b in names.items() if a in wanted or b in wanted}
    with gzip.open(names_path, 'wt', encoding='utf-8', newline='\n') as f:
        for a, b in sorted(kept_names.items()):
            if a == b:
                f.write(a + '\n')
            else:
                f.write(f'{a}\t{b}\n')

    # Post-write verification: every allowlisted name resolves and has index entries.
    names2 = read_names(names_path)
    entries2 = read_index(index_path)
    indexed_bases = {base_symbol_from_path(p) for p, _, _, _ in entries2}
    unresolved = []
    no_index = []
    for name in sorted(allow):
        resolved = resolve_name(names2, name)
        if resolved is None:
            unresolved.append(name)
            continue
        if resolved not in indexed_bases and name not in indexed_bases:
            no_index.append(name)
    if unresolved or no_index:
        print('POST-TRIM VERIFICATION FAILED', file=sys.stderr)
        for n in unresolved:
            print(f'  unresolved: {n}', file=sys.stderr)
        for n in no_index:
            print(f'  no index entry: {n}', file=sys.stderr)
        return 5

    print(f'trimmed: {len(new_entries)}/{len(entries)} index entries, {len(kept_names)} names, {len(shards_out)} shards')
    print(f'allowlist: {len(allow)} names, all resolved post-trim')
    return 0

if __name__ == '__main__':
    raise SystemExit(main())
