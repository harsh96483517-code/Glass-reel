#!/usr/bin/env python3
"""Size breakdown of an APK (and optional before/after comparison). Pure standard library.

usage: apk_size_report.py OPTIMIZED.apk [--baseline BASELINE.apk]   -> Markdown on stdout
"""
import argparse
import os
import zipfile


def category(name: str) -> str:
    if name.endswith('.dex'):
        return 'DEX (code)'
    if name.startswith('lib/'):
        return 'Native libraries (.so)'
    if name == 'resources.arsc':
        return 'resources.arsc'
    if name.startswith('assets/'):
        return 'assets/ (incl. SF symbols)'
    if name.startswith('res/'):
        return 'res/ (images, layouts, ...)'
    if name.startswith('META-INF/'):
        return 'META-INF (signature, metadata)'
    return 'other'


def scan(path):
    cats, entries = {}, []
    with zipfile.ZipFile(path) as z:
        for i in z.infolist():
            if i.is_dir():
                continue
            c = category(i.filename)
            comp, raw = cats.get(c, (0, 0))
            cats[c] = (comp + i.compress_size, raw + i.file_size)
            entries.append((i.compress_size, i.file_size, i.filename))
    return os.path.getsize(path), cats, sorted(entries, reverse=True)


def mb(n):
    return f'{n / 1048576:.2f} MB'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('apk')
    ap.add_argument('--baseline')
    a = ap.parse_args()
    size, cats, entries = scan(a.apk)
    out = [f'# APK size report', '', f'**{os.path.basename(a.apk)}: {mb(size)}** ({size:,} bytes)', '']
    base = scan(a.baseline) if a.baseline and os.path.exists(a.baseline) else None
    if base:
        bsize, bcats, _ = base
        saved = bsize - size
        out += [f'**Baseline (R8 off, all ABIs, full symbol catalog): {mb(bsize)}**',
                f'**Saved: {mb(saved)} = {saved / bsize * 100:.1f}% smaller**', '',
                '| Part | Baseline | Optimized | Saved |', '|---|---:|---:|---:|']
        for c in sorted(set(cats) | set(bcats), key=lambda k: -bcats.get(k, (0, 0))[0]):
            b, o = bcats.get(c, (0, 0))[0], cats.get(c, (0, 0))[0]
            out.append(f'| {c} | {mb(b)} | {mb(o)} | {mb(b - o)} |')
        out.append(f'| **Whole APK file** | **{mb(bsize)}** | **{mb(size)}** | **{mb(bsize - size)}** |')
    else:
        out += ['| Part | Compressed | Uncompressed |', '|---|---:|---:|']
        for c, (comp, raw) in sorted(cats.items(), key=lambda kv: -kv[1][0]):
            out.append(f'| {c} | {mb(comp)} | {mb(raw)} |')
    out += ['', '## 15 largest entries (compressed)', '', '| Entry | Compressed | Uncompressed |', '|---|---:|---:|']
    for comp, raw, name in entries[:15]:
        out.append(f'| `{name}` | {comp:,} B | {raw:,} B |')
    libs = sorted({n.split('/')[1] for _, _, n in entries if n.startswith('lib/')})
    out += ['', f'Native ABIs packaged: {", ".join(libs) or "none"}']
    print('\n'.join(out))


if __name__ == '__main__':
    main()
