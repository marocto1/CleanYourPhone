#!/usr/bin/env python3
"""Из table/*.txt делает: S.java (таблица для кода), Res.java и strings.xml (4 языка), keys.json, THEME-GUIDE.md."""
import json, re, sys
from pathlib import Path

LANGS = ['en', 'ru', 'uz', 'uk']
PLURAL = {'en': ['one', 'other'], 'ru': ['one', 'few', 'many'], 'uz': ['other'], 'uk': ['one', 'few', 'many']}

def fail(msg): sys.exit('table: ' + msg)
def rows(p):
    for n, l in enumerate(p.read_text('utf-8').splitlines(), 1):
        l = l.strip()
        if l and not l.startswith(';'): yield n, l
def cells(l): return [c.strip() for c in l.split('|')]

def load(root):
    t = root / 'table'
    macros, cur = {}, None
    for n, l in rows(t / 'macros.txt'):
        if l[0] == '%': cur = macros.setdefault(l[1:], []); continue
        c = cells(l); c += [''] * (9 - len(c)); cur.append(c)
    enums, sections, keys, strs, plurals, lists = {}, [], [], {}, {}, {}
    def say(i, four):
        if len(four) != 4 or not all(four): fail(f'нет перевода у {i}: {four}')
        if i in strs and strs[i] != four: fail(f'строка {i} записана дважды по-разному')
        strs[i] = four
    def add(key, typ, d, scopes, flags, group, title, words):
        kind, *r = typ.split(':')
        if any(k['key'] == key for k in keys): fail('повтор ключа ' + key)
        k = dict(key=key, kind=kind, d=d, scopes=scopes, group=group, title=title, words=words, section=len(sections) - 1, min=0, max=1, step=1, unit='', enum='', cond='', flags='')
        if kind == 'n':
            k.update(min=float(r[0]), max=float(r[1]), step=float(r[2]), unit=r[3])
            if not k['min'] <= float(d) <= k['max']: fail(f'{key}: значение {d} вне границ')
        if kind == 'e':
            k['enum'] = r[0]
            if d not in [o for o, _ in enums[r[0]]]: fail(f'{key}: нет варианта {d}')
        for f in filter(None, (x.strip() for x in flags.split(','))):
            if f.startswith('if:'): k['cond'] = f[3:]
            else: k['flags'] += f
        keys.append(k)
    for n, l in rows(t / 'settings.txt'):
        if l[0] == '=':
            name, *opts = cells(l[1:]); enums[name] = []
            for o in opts:
                i, *four = o.split(':'); enums[name].append((i, four)); say(f'e_{name}_{i}', four)
        elif l[0] == '#':
            i, *four = cells(l[1:]); sections.append(i); say('sec_' + i, four[:4])
        elif l[0] == '@':
            c = cells(l); mac, pre = c[0][1:].split()
            over = dict(x.split('=') for x in c[1].split()); four = c[4:8]
            say('g_' + pre, four)
            conds = [f for f in c[3].split(',') if f.strip()]
            when = over.pop('round', '').replace(':', '=')  # углы действуют только при этой форме
            if 'r' in over:
                r = over.pop('r'); over.update({f'r{i}': r for i in range(1, 5)})
            for mk, typ, d, flags, *tr in macros[mac]:
                say(f'm_{mac}_{mk}', tr[:4])
                fl = ','.join(conds + [flags.replace('if:.', 'if:' + pre + '.')] if 'if:' in flags else conds + [flags])
                if 'if:' in flags: fl = ','.join([f for f in conds if not f.strip().startswith('if:')] + [flags.replace('if:.', 'if:' + pre + '.')])
                if when and mk in ('r1', 'r2', 'r3', 'r4'): fl = 'if:' + when
                add(f'{pre}.{mk}', typ, over.get(mk, d), c[2], fl, 'g_' + pre, f'm_{mac}_{mk}', tr[4])
        else:
            c = cells(l); c += [''] * (10 - len(c))
            if len(c) != 10: fail(f'строка {n}: {len(c)} столбцов вместо 10')
            say('s_' + c[0].replace('.', '_'), c[5:9]); add(*c[:5], '', 's_' + c[0].replace('.', '_'), c[9])
    names = {k['key'] for k in keys}
    for k in keys:
        if k['cond'] and re.split('!=|=|>', k['cond'])[0] not in names: fail(f"{k['key']}: условие про неизвестный ключ {k['cond']}")
    for f in ('actions.txt', 'text.txt'):
        if not (t / f).exists(): continue
        for n, l in rows(t / f):
            c = cells(l)
            if len(c) != 5: fail(f'{f}, строка {n}: {len(c)} столбцов вместо 5: {l[:60]}')
            if c[0].endswith('+'):
                forms = [x.split(';') for x in c[1:]]
                for lg, fo in zip(LANGS, forms):
                    if len(fo) != len(PLURAL[lg]): fail(f'{c[0]}: у {lg} должно быть форм: {len(PLURAL[lg])}')
                plurals[c[0][:-1]] = forms
            elif c[0].endswith('[]'):
                lists[c[0][:-2]] = [x.split(';') for x in c[1:]]
                if len({len(x) for x in lists[c[0][:-2]]}) != 1: fail(f'{c[0]}: в языках разное число строк')
            else: say(c[0], c[1:])
    ask = []
    if (t / 'questions.txt').exists():
        for n, l in rows(t / 'questions.txt'):
            c = cells(l)
            if l[0] == '*': say('t_' + c[0][1:].strip(), c[1:5]); topic = c[0][1:].strip()
            elif l[0] == '?':
                if len(c) != 9: fail(f'questions.txt, строка {n}: {len(c)} столбцов вместо 9')
                q = dict(id=c[0][1:].strip(), mode=c[1], topic=topic, keys=c[2].split(), multi='m' in c[3], when=c[4], opts=[]); ask.append(q); say('q_' + q['id'], c[5:9])
                for x in q['keys']:
                    if x not in names and not x.startswith('@'): fail(f"вопрос {q['id']}: нет настройки {x}")
            elif l[0] == '-':
                i = c[0][1:].strip(); [fail(f"вопрос {ask[-1]['id']}: нет настройки {x}") for x in c[1].split() if x.split('=')[0] not in names]; ask[-1]['opts'].append(dict(id=i, set=c[1], pic=c[2])); say(f"q_{ask[-1]['id']}_{i}", c[3:7])
    return dict(enums=enums, sections=sections, keys=keys, strs=strs, plurals=plurals, lists=lists, ask=ask)

def esc(s):
    s = s.replace('&', '&amp;').replace('<', '&lt;').replace("'", "\\'").replace('"', '\\"')
    return '\\' + s if s[:1] in '@?' else s
def jstr(s): return json.dumps(s, ensure_ascii=False)
def num(x): return repr(int(x)) if x == int(x) else repr(x)

def main(root, out):
    D = load(root); keys = D['keys']; src = out / 'src/dev/marocto/cleanhome'; src.mkdir(parents=True, exist_ok=True); (out / 'assets').mkdir(exist_ok=True)
    ids = {k['key']: i for i, k in enumerate(keys)}
    line = lambda k: '\t'.join([k['key'], k['kind'], num(k['min']), num(k['max']), num(k['step']), k['unit'], k['enum'], k['d'], k['scopes'], k['flags'], k['cond'], str(k['section'])])
    blob = [line(k) for k in keys]; parts, cur = [], ''
    for b in blob:
        if len((cur + b).encode()) > 30000: parts.append(cur); cur = ''
        cur += b + '\n'
    parts.append(cur)
    j = ['package dev.marocto.cleanhome;', '/** Создано tools/gen.py из table/settings.txt. Руками не менять. */', 'public final class S {']
    j += [f"    public static final int {k['key'].replace('.', '_')} = {i};" for i, k in enumerate(keys)]
    j += [f'    public static final int COUNT = {len(keys)};', f"    static final String[] SECTIONS = {{{', '.join(map(jstr, D['sections']))}}};", f"    static final String[] TABLE = {{{', '.join(map(jstr, parts))}}};"]
    j += [f'    static final int {n}_{o} = {i};' for n, os in D['enums'].items() for i, (o, _) in enumerate(os)]
    j += [f"    static final String[][] ENUMS = {{{', '.join('{' + ', '.join(jstr(x) for x in [n] + [o for o, _ in os]) + '}' for n, os in D['enums'].items())}}};", '}']
    (src / 'S.java').write_text('\n'.join(j), 'utf-8', newline='\n')
    r = lambda n: 'R.string.' + n
    j = ['package dev.marocto.cleanhome;', '/** Создано tools/gen.py: названия настроек в ресурсах. */', 'final class Res {']
    j += ['    static final int[] TITLE = {' + ', '.join(r(k['title']) for k in keys) + '};', '    static final int[] GROUP = {' + ', '.join(r(k['group']) if k['group'] else '0' for k in keys) + '};']
    j += ['    static final int[] SECTION = {' + ', '.join(r('sec_' + s) for s in D['sections']) + '};']
    j += ['    static final int[][] OPTION = {' + ', '.join('{0, ' + ', '.join(r(f'e_{n}_{o}') for o, _ in os) + '}' for n, os in D['enums'].items()) + '};']
    acts = [s[4:] for s in D['strs'] if s.startswith('act_')]
    j += ['    static final String[] ACTS = {' + ', '.join(map(jstr, acts)) + '};', '    static final int[] ACT = {' + ', '.join(r('act_' + a) for a in acts) + '};']
    qs = D['ask']; topics = list(dict.fromkeys(q['topic'] for q in qs))
    j += ['    static final String[] TOPICS = {' + ', '.join(map(jstr, topics)) + '};', '    static final int[] TOPIC = {' + ', '.join(r('t_' + t) for t in topics) + '};']
    j += ['    static final int[] ASK = {' + ', '.join(r('q_' + q['id']) for q in qs) + '};', '    static final int[][] ASKOPT = {' + ', '.join('{' + ', '.join(r(f"q_{q['id']}_{o['id']}") for o in q['opts']) + '}' for q in qs) + '};', '}']
    (src / 'Res.java').write_text('\n'.join(j), 'utf-8', newline='\n')
    # Слова для поиска по настройкам не показываются, но понимают их все языки.
    (out / 'assets/words.txt').write_text('\n'.join(k['words'] for k in keys), 'utf-8', newline='\n')
    (out / 'assets/questions.txt').write_text('\n'.join('\t'.join([q['id'], q['mode'], q['topic'], ' '.join(q['keys']), 'm' if q['multi'] else '', q['when']] + [f"{o['id']}~{o['set']}~{o['pic']}" for o in q['opts']]) for q in qs), 'utf-8', newline='\n')
    for n, lg in enumerate(LANGS):
        d = out / 'res' / ('values' if lg == 'en' else 'values-' + lg); d.mkdir(parents=True, exist_ok=True)
        x = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>'] + [f'<string name="{i}" formatted="false">{esc(v[n])}</string>' for i, v in D['strs'].items()]
        for i, f in D['plurals'].items():
            q = PLURAL[lg]; items = dict(zip(q, f[n])); items.setdefault('other', items.get('few', f[n][-1]))
            x += [f'<plurals name="{i}">'] + [f'<item quantity="{a}">{esc(b)}</item>' for a, b in items.items()] + ['</plurals>']
        for i, f in D['lists'].items(): x += [f'<string-array name="{i}">'] + [f'<item>{esc(b.strip())}</item>' for b in f[n]] + ['</string-array>']
        (d / 'strings.xml').write_text('\n'.join(x + ['</resources>']), 'utf-8', newline='\n')
    js = {k['key']: {a: b for a, b in dict(type={'n': 'number', 'b': 'bool', 'e': 'enum', 'c': 'color', 't': 'text', 'a': 'action', 'f': 'font', 'p': 'file'}[k['kind']], min=k['min'] if k['kind'] == 'n' else None, max=k['max'] if k['kind'] == 'n' else None,
        options=[o for o, _ in D['enums'][k['enum']]] if k['enum'] else None, default=k['d'], levels=k['scopes'], heavy=True if 'h' in k['flags'] else None).items() if b is not None} for k in keys}
    (root / 'tools/keys.json').write_text(json.dumps(dict(settings=js, actions=acts), ensure_ascii=False, indent=0, separators=(',', ':')), 'utf-8', newline='\n')
    sounds(out / 'res/raw'); guide(root, D)
    print(f"Таблица: настроек {len(keys)}, разделов {len(D['sections'])}, строк {len(D['strs'])} на 4 языках, вопросов {len(qs)}")
    return D

def sounds(raw):
    """Звуки нажатий считаем сами: чужих записей в лаунчере нет."""
    import math, random, struct, wave
    raw.mkdir(parents=True, exist_ok=True); R = 32000; rnd = random.Random(7)
    def smooth(n, k):
        v, out = 0.0, []
        for _ in range(n): v += (rnd.uniform(-1, 1) - v) * k; out.append(v)
        return out
    def tone(ms, f0, f1, fall, extra=0.0):
        n = R * ms // 1000; ph = 0.0; out = []
        for i in range(n):
            t = i / n; ph += 2 * math.pi * (f0 + (f1 - f0) * t) / R
            out.append((math.sin(ph) + extra * math.sin(ph * 2.76)) * math.exp(-fall * t) * min(1, i / 24))
        return out
    n1, n2 = smooth(R * 14 // 1000, .7), smooth(R * 130 // 1000, .35)
    made = dict(
        click=[a * math.exp(-9 * i / len(n1)) + b * .5 for i, (a, b) in enumerate(zip(n1, tone(14, 2600, 2200, 7)))],
        pop=tone(70, 320, 760, 5), wood=tone(95, 520, 430, 9, .6),
        paper=[a * 2.2 * math.sin(math.pi * i / len(n2)) ** 2 * (.6 + .4 * math.sin(i / 160)) for i, a in enumerate(n2)],
        drop=tone(150, 1250, 520, 6))
    for name, v in made.items():
        top = max(map(abs, v)); k = min(len(v), 96)
        v = [x / top * .55 * min(1, (len(v) - i) / k) for i, x in enumerate(v)]
        with wave.open(str(raw / f's_{name}.wav'), 'wb') as w: w.setparams((1, 2, R, 0, 'NONE', '')); w.writeframes(b''.join(struct.pack('<h', int(x * 32767)) for x in v))

def guide(root, D):
    f = root / 'table/guide.md'
    if not f.exists(): return
    ru = lambda i: D['strs'][i][1]
    out = []; last = None
    for k in D['keys']:
        s = D['sections'][k['section']]
        if s != last: out += ['', '### ' + ru('sec_' + s), '', '| Ключ | Что это | Значения | По умолчанию | Уровни |', '|---|---|---|---|---|']; last = s
        v = {'n': f"{num(k['min'])}…{num(k['max'])} {k['unit']}", 'b': 'true / false', 'c': 'цвет', 't': 'текст', 'a': 'действие', 'f': 'шрифт', 'p': 'файл'}.get(k['kind']) or ', '.join(f'`{o}`' for o, _ in D['enums'][k['enum']])
        d = {'b': {'0': 'false', '1': 'true'}}.get(k['kind'], {}).get(k['d'], k['d'])
        name = (ru(k['group']) + ': ' + ru(k['title']).lower() if k['group'] else ru(k['title'])) + (' (тяжёлая)' if 'h' in k['flags'] else '')
        out.append(f"| `{k['key']}` | {name} | {v.strip()} | {('`' + d + '`') if d else 'нет'} | {k['scopes']} |")
    q = []; topic = None
    for a in D['ask']:
        if a['topic'] != topic: topic = a['topic']; q += ['', '**' + ru('t_' + topic) + '**', '']
        mode = {'fast': 'быстро', 'normal': 'обычно', 'deep': 'подробно'}[a['mode']]
        q.append(f"- ({mode}) {ru('q_' + a['id'])} " + ('Варианты: ' + '; '.join(ru(f"q_{a['id']}_{o['id']}").lower() for o in a['opts']) + '. ' if a['opts'] else '') + ('Меняет: ' + ', '.join(f'`{x}`' for x in a['keys']) if a['keys'] else ''))
    acts = ', '.join(f"`{s[4:]}` ({D['strs'][s][1].lower()})" for s in D['strs'] if s.startswith('act_'))
    t = f.read_text('utf-8').replace('{{KEYS}}', '\n'.join(out)).replace('{{QUESTIONS}}', '\n'.join(q)).replace('{{ACTIONS}}', acts).replace('{{COUNT}}', str(len(D['keys'])))
    (root / 'THEME-GUIDE.md').write_text(t, 'utf-8', newline='\n')

if __name__ == '__main__': main(Path(__file__).resolve().parent.parent, Path(sys.argv[1]))
