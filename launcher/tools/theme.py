#!/usr/bin/env python3
"""Темы CleanHome на компьютере. Нужен только Python 3.8+ и adb.

  python theme.py check  ПАПКА|ФАЙЛ        проверить тему и понятно сказать, что не так
  python theme.py pack   ПАПКА [ФАЙЛ]      собрать .cleantheme, картинки ужать без потерь
  python theme.py install ПАПКА|ФАЙЛ       поставить на телефон (--layout: вместе с местами значков)
  python theme.py pull   ПАПКА             забрать нынешнюю тему (--full: вместе со списком приложений)
  python theme.py shot   КАРТИНКА.png      снимок рабочего стола, других экранов не видит
  python theme.py set    ключ=значение     поменять одну настройку: «часы левее», «темнее»
  python theme.py undo                     вернуть прежний вид
  python theme.py info                     размер экрана и силы телефона
"""
import argparse, io, json, os, re, shlex, shutil, struct, subprocess, sys, zipfile, zlib
from pathlib import Path

APP, URI, EXT = 'dev.marocto.cleanhome', 'content://dev.marocto.cleanhome.tool', '.cleantheme'
TABLE = json.loads((Path(__file__).resolve().parent / 'keys.json').read_text('utf-8')); KEYS = TABLE['settings']
STYLES = ('black', 'soft', 'clean', 'glass'); LEVELS = ('min', 'low', 'mid', 'high', 'ultra')
TYPES = ('app', 'folder', 'widget', 'stack', 'clock', 'text', 'image', 'shape', 'line', 'button', 'ring', 'bar', 'music', 'contact', 'search', 'custom')
ONE = r'(#[0-9a-fA-F]{6}|#[0-9a-fA-F]{8}|accent|text|surface|wall[123]|none)(/\d{1,3})?'
COLOR = re.compile(rf'{ONE}(\s*>\s*{ONE})?(@-?\d{{1,3}})?')
SAFE = re.compile(r'(images|video|fonts|icons|sounds)/[\w ._()-]+(/[\w ._()-]+)?')
FONT = re.compile(r'[a-z][a-z0-9 -]{0,40}')
MAX_ZIP, MAX_ALL, MAX_PIXELS = 250 << 20, 500 << 20, 100_000_000
FOLDERS = {'images': ('.png', '.jpg', '.jpeg', '.webp', '.gif'), 'icons': ('.png', '.webp', '.jpg', '.jpeg', '.gif'), 'video': ('.mp4', '.webm', '.gif', '.webp', '.png', '.jpg', '.jpeg', '.mkv', '.3gp'), 'fonts': ('.ttf', '.otf'), 'sounds': ('.wav', '.ogg', '.mp3', '.m4a')}

class Stop(Exception): pass

# ---------- чтение ----------
def read(src):
    """Тема из папки, архива или голого theme.json: словарь и файлы {имя: байты}."""
    src = Path(src)
    if src.is_dir(): files = {p.relative_to(src).as_posix(): p.read_bytes() for p in sorted(src.rglob('*')) if p.is_file() and not p.name.startswith('.') and p.suffix != EXT}
    elif not src.exists(): raise Stop(f'Нет такого файла или папки: {src}')
    elif zipfile.is_zipfile(src):
        with zipfile.ZipFile(src) as z:
            if sum(i.file_size for i in z.infolist()) > MAX_ALL: raise Stop('Внутри больше 500 МБ. Телефон такую тему не примет.')
            files = {i.filename: z.read(i) for i in z.infolist() if not i.is_dir()}
    else: files = {'theme.json': src.read_bytes()}
    if 'theme.json' not in files: raise Stop('Внутри нет theme.json. Он должен лежать прямо в папке темы, не глубже.')
    text = files.pop('theme.json').decode('utf-8-sig', 'replace')
    try: theme = json.loads(text)
    except json.JSONDecodeError as e:
        line = text.splitlines()[e.lineno - 1].strip()[:80] if text else ''
        raise Stop(f'Ошибка в theme.json, строка {e.lineno}, место {e.colno}: {e.msg}\n  {line}\nЧаще всего это лишняя запятая перед скобкой или забытая кавычка.')
    if not isinstance(theme, dict): raise Stop('theme.json должен начинаться со скобки {')
    return theme, files

# ---------- проверка ----------
def size_of(b):
    """Размер картинки по заголовку. None, если это не картинка."""
    try:
        if b[:8] == b'\x89PNG\r\n\x1a\n': return struct.unpack('>II', b[16:24])
        if b[:3] == b'GIF': return struct.unpack('<HH', b[6:10])
        if b[:4] == b'RIFF' and b[8:12] == b'WEBP':
            if b[12:16] == b'VP8X': return 1 + int.from_bytes(b[24:27], 'little'), 1 + int.from_bytes(b[27:30], 'little')
            if b[12:16] == b'VP8L': n = int.from_bytes(b[21:25], 'little'); return (n & 0x3FFF) + 1, ((n >> 14) & 0x3FFF) + 1
            w, h = struct.unpack('<HH', b[26:30]); return w & 0x3FFF, h & 0x3FFF
        if b[:2] == b'\xff\xd8':
            i = 2
            while i < len(b) - 9:
                if b[i] != 0xFF: i += 1; continue
                m = b[i + 1]
                if m in (0xC0, 0xC1, 0xC2, 0xC3): h, w = struct.unpack('>HH', b[i + 5:i + 9]); return w, h
                i += 2 if m in (0xFF, 0x01) or 0xD0 <= m <= 0xD8 else 2 + struct.unpack('>H', b[i + 2:i + 4])[0]
    except (struct.error, IndexError): pass
    return None

def value_error(key, v):
    k = KEYS[key]; t = k['type']
    if t == 'number':
        if isinstance(v, bool) or not isinstance(v, (int, float)): return 'нужно число без кавычек'
        if not k['min'] <= v <= k['max']: return f"можно от {k['min']:g} до {k['max']:g}, а стоит {v:g}"
    elif t == 'bool':
        if not isinstance(v, bool): return 'нужно true или false без кавычек'
    elif not isinstance(v, str): return 'нужен текст в кавычках'
    elif t == 'enum' and v not in k['options']: return f"нет варианта «{v}». Есть: {', '.join(k['options'])}"
    elif t == 'color' and not COLOR.fullmatch(v): return f'непонятный цвет «{v}». Примеры: #C8102E, accent, text/50, #000000>#40104A@90'
    elif t == 'file' and v and not SAFE.fullmatch(v): return f'файл «{v}» должен лежать в images, video, fonts, icons или sounds'
    elif t == 'font' and v and not (FONT.fullmatch(v) or SAFE.fullmatch(v)): return f'непонятный шрифт «{v}»'
    elif t == 'action' and v and v.split(':')[0] not in TABLE['actions'] and v.split(':')[0] not in ('app', 'page', 'style', 'theme', 'mode'): return f'нет действия «{v}»'

def near(key):
    import difflib
    m = difflib.get_close_matches(key, KEYS, 1, .6); return f'. Может быть, {m[0]}?' if m else ''

def luma(c):
    v = [int(c[i:i + 2], 16) / 255 for i in (1, 3, 5)]; v = [x / 12.92 if x <= .03928 else ((x + .055) / 1.055) ** 2.4 for x in v]
    return .2126 * v[0] + .7152 * v[1] + .0722 * v[2]

def check(theme, files):
    """Ошибки (телефон это пропустит или не поставит) и советы."""
    bad, tip = [], []; used = set()
    def layer(m, where):
        if m is None: return
        if not isinstance(m, dict): bad.append(f'{where}: здесь нужны скобки {{ }} с настройками'); return
        for key, v in m.items():
            if key not in KEYS: bad.append(f'{where}: нет настройки {key}{near(key)}'); continue
            e = value_error(key, v)
            if e: bad.append(f'{where}: {key}: {e}'); continue
            if isinstance(v, str): used.update(x.strip() for x in v.split(',') if SAFE.fullmatch(x.strip()))
    def items(l, where, cols=0, rows=0, depth=0):
        if l is None: return
        if not isinstance(l, list): bad.append(f'{where}: здесь нужен список в скобках [ ]'); return
        taken = {}
        for n, i in enumerate(l, 1):
            at = f'{where}, вещь {n}'
            if not isinstance(i, dict): bad.append(f'{at}: нужны скобки {{ }}'); continue
            t = i.get('type', 'app')
            if t not in TYPES: bad.append(f'{at}: нет вида «{t}». Есть: {", ".join(TYPES)}'); continue
            if t == 'app' and not i.get('app'): bad.append(f'{at}: не сказано, какое приложение ("app": "@phone")')
            free = i.get('free') or depth and where.endswith('custom')
            pos = [i.get(k, d) for k, d in (('x', 0), ('y', 0), ('w', .3 if free else 1), ('h', .2 if free else 1))]
            if any(isinstance(p, bool) or not isinstance(p, (int, float)) for p in pos): bad.append(f'{at}: x, y, w, h должны быть числами')
            elif free and (pos[2] > 3 or pos[3] > 3): bad.append(f'{at}: у свободной вещи размер это доля экрана от 0 до 1, а стоит {pos[2]:g} × {pos[3]:g}')
            elif not free and not depth and cols:
                x, y, w, h = pos
                if x + w > cols or y + h > rows: tip.append(f'{at} ({t}): не помещается, на странице {cols:g} × {rows:g}. Телефон подвинет её сам')
                for cx in range(int(x), int(x + w + .99)):
                    for cy in range(int(y), int(y + h + .99)):
                        if (cx, cy) in taken: tip.append(f'{at} ({t}): стоит на месте вещи {taken[cx, cy]}'); break
                        taken[cx, cy] = n
                    else: continue
                    break
            layer(i.get('settings'), f'{at} ({t})'); layer(i.get('inside'), f'{at}, внутри папки'); items(i.get('items'), f'{at}, {t}', depth=depth + 1)
    if theme.get('format', 1) != 1: bad.append(f"format: лаунчер понимает 1, а стоит {theme.get('format')}")
    base = theme.get('base', 'black')
    if base not in STYLES: bad.append(f"base: нет стиля «{base}». Есть: {', '.join(STYLES)}")
    if not (theme.get('about') or {}).get('name'): tip.append('about.name: у темы нет названия')
    for part in ('settings', 'light', 'dock', 'list', 'folder'): layer(theme.get(part), part)
    for l, m in (theme.get('levels') or {}).items():
        if l not in LEVELS: bad.append(f'levels: нет уровня «{l}». Есть: {", ".join(LEVELS)}')
        else: layer(m, f'levels.{l}')
    for a, m in (theme.get('icons') or {}).items(): layer(m, f'icons.{a}')
    s = theme.get('settings') if isinstance(theme.get('settings'), dict) else {}
    pages = theme.get('pages') or []
    if not isinstance(pages, list): bad.append('pages: здесь нужен список в скобках [ ]'); pages = []
    for n, p in enumerate(pages, 1):
        if not isinstance(p, dict): bad.append(f'страница {n}: нужны скобки {{ }}'); continue
        ps = p.get('settings') or {}; layer(ps, f'страница {n}'); num = lambda k, d: v if isinstance(v := {**s, **ps}.get(k, d), (int, float)) else d
        items(p.get('items'), f'страница {n}', num('grid.cols', 4), num('grid.rows', 6))
    items(theme.get('dockitems'), 'нижний ряд')
    total = 0
    for name, b in files.items():
        total += len(b)
        if name in ('LICENSE', 'LICENSE.txt', 'README.md') or re.fullmatch(r'preview\.(png|webp|jpg)', name): continue
        if '..' in name or name.startswith('/') or ':' in name: bad.append(f'{name}: путь выходит из папки темы, телефон откажется от всей темы'); continue
        if re.fullmatch(r'wallpaper\.\w+', name): name = 'images/' + name
        if not SAFE.fullmatch(name): bad.append(f'{name}: лишний файл. Можно только в папках images, video, fonts, icons, sounds и без странных знаков'); continue
        top, ext = name.split('/')[0], Path(name).suffix.lower()
        if ext not in FOLDERS[top]: bad.append(f'{name}: в папке {top} такие файлы не нужны. Подходят: {" ".join(FOLDERS[top])}'); continue
        if ext in ('.png', '.jpg', '.jpeg', '.webp', '.gif'):
            wh = size_of(b)
            if not wh or not wh[0] * wh[1]: bad.append(f'{name}: файл испорчен или это не картинка'); continue
            if wh[0] * wh[1] > MAX_PIXELS: bad.append(f'{name}: слишком большая, {wh[0]} × {wh[1]}')
            elif max(wh) > 3000: tip.append(f'{name}: {wh[0]} × {wh[1]}. Экрану столько не нужно, телефон уменьшит сам')
        if ext in ('.ttf', '.otf') and b[:4] not in (b'\0\1\0\0', b'OTTO', b'true', b'ttcf'): bad.append(f'{name}: файл испорчен или это не шрифт')
        if name not in used and not name.startswith('images/wallpaper.'): tip.append(f'{name}: в теме не используется')
    for f in sorted(used):
        if f not in files and not (f.startswith('images/wallpaper.') and f[7:] in files): bad.append(f'{f}: тема его просит, а файла нет')
    if total > MAX_ALL: bad.append('тема больше 500 МБ, телефон её не примет')
    flat = lambda k: (m.group(1) if (m := re.match(r'(#[0-9a-fA-F]{6})', s.get(k, '') if isinstance(s.get(k), str) else '')) else None)
    for a, b, what in (('color.text', 'color.surface', 'буквы на карточках'), ('color.text', 'wall.fill', 'буквы на фоне'), ('icon.monofg', 'icon.monobg', 'значки')):
        if a in s and b in s and flat(a) and flat(b) and (what != 'буквы на фоне' or s.get('wall.kind') == 'color'):
            x, y = sorted((luma(flat(a)), luma(flat(b)))); c = (y + .05) / (x + .05)
            if c < 4.5: tip.append(f'{what} плохо видны: {a} {flat(a)} на {b} {flat(b)}. Сделай один цвет светлее, другой темнее')
    heavy = [k for k, v in s.items() if v in ('glass', 'video') or k == 'fx.count' and isinstance(v, (int, float)) and v > 250]
    if heavy: tip.append('тяжёлое лучше держать в levels.high, чтобы слабые телефоны не тормозили: ' + ', '.join(heavy))
    return bad, tip

def report(theme, files, quiet=False):
    bad, tip = check(theme, files)
    for x in bad: print('  ошибка:', x)
    if not quiet:
        for x in tip: print('  совет:', x)
    if not bad: print(f"Тема «{(theme.get('about') or {}).get('name') or 'без названия'}» в порядке. Файлов: {len(files)}.")
    return not bad

# ---------- сборка ----------
def slim(name, b):
    """Без потерь: пиксели те же, из PNG и JPEG уходит лишнее, в том числе место съёмки."""
    try:
        if b[:8] == b'\x89PNG\r\n\x1a\n':
            i, keep, data = 8, [], b''
            while i < len(b):
                n, = struct.unpack('>I', b[i:i + 4]); t, d = b[i + 4:i + 8], b[i + 8:i + 8 + n]; i += 12 + n
                if t in (b'acTL', b'fdAT'): return b
                if t == b'IDAT': data += d; keep += [] if (t, None) in keep else [(t, None)]
                elif t not in (b'tEXt', b'zTXt', b'iTXt', b'tIME', b'eXIf'): keep.append((t, d))
            raw = zlib.decompress(data); best = data
            for strat in (zlib.Z_DEFAULT_STRATEGY, zlib.Z_FILTERED):
                z = zlib.compressobj(9, zlib.DEFLATED, 15, 9, strat); c = z.compress(raw) + z.flush(); best = min(best, c, key=len)
            o = b[:8]
            for t, d in keep: d = best if d is None else d; o += struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
            return min(o, b, key=len)
        if b[:2] == b'\xff\xd8':
            i, o, turn = 2, b[:2], False
            while b[i] == 0xFF and b[i + 1] != 0xDA:
                n = struct.unpack('>H', b[i + 2:i + 4])[0]; seg = b[i:i + 2 + n]
                if b[i + 1] == 0xE1 and seg[4:8] == b'Exif':
                    e = '<' if seg[10:12] == b'II' else '>'; at = 10 + struct.unpack(e + 'I', seg[14:18])[0]
                    for k in range(struct.unpack(e + 'H', seg[at:at + 2])[0]):
                        q = seg[at + 2 + 12 * k:]
                        if struct.unpack(e + 'H', q[:2])[0] == 0x112: turn |= struct.unpack(e + 'H', q[8:10])[0] > 1
                    if turn: print(f'  {name}: фото повёрнуто отметкой, данные съёмки оставлены. Пересохрани его, если не хочешь отдавать место съёмки'); return b
                elif b[i + 1] != 0xFE and not (b[i + 1] == 0xE1): o += seg
                i += 2 + n
            return o + b[i:]
    except (struct.error, IndexError, zlib.error): pass
    return b

def pack(src, dst=None):
    theme, files = read(src)
    if not report(theme, files): raise Stop('Сначала исправь ошибки, потом собирай.')
    dst = Path(dst) if dst else Path(str(Path(src)).rstrip('/\\')).with_suffix(EXT); before = after = 0
    with zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        z.writestr('theme.json', json.dumps(theme, ensure_ascii=False, separators=(',', ':')))
        for n, b in files.items():
            c = slim(n, b); before += len(b); after += len(c)
            z.writestr(n, c, zipfile.ZIP_DEFLATED if Path(n).suffix.lower() in ('.ttf', '.otf', '.wav', '.txt') else zipfile.ZIP_STORED)
    print(f'Собрано: {dst} ({dst.stat().st_size / 1024:.0f} КБ' + (f', картинки меньше на {100 - after * 100 // before} %' if before and after < before * .99 else '') + ')')
    return dst

# ---------- телефон ----------
def find_adb(given):
    exe = 'adb.exe' if os.name == 'nt' else 'adb'; home = Path.home()
    for p in (given, os.environ.get('ADB'), shutil.which('adb'), *(Path(r) / 'platform-tools' / exe for r in (os.environ.get('ANDROID_HOME', ''), os.environ.get('ANDROID_SDK_ROOT', ''), home / 'AndroidADB', home / 'AppData/Local/Android/Sdk', home / 'Android/Sdk', home / 'Library/Android/sdk') if str(r))):
        if p and Path(p).is_file(): return str(p)
    raise Stop('Не нашёл adb. Поставь platform-tools от Google или укажи путь: --adb ПУТЬ')

class Phone:
    def __init__(s, adb, device=None):
        s.adb = find_adb(adb); on = [l.split('\t') for l in s.run(['devices']).decode('utf-8', 'replace').splitlines()[1:] if '\t' in l]
        ready = [d for d, st in on if st.strip() == 'device']
        if any(st.strip() == 'unauthorized' for _, st in on) and not ready: raise Stop('Телефон виден, но не доверяет компьютеру. Разблокируй его и нажми «Разрешить отладку».')
        if device: ready = [d for d in ready if d == device]
        if not ready: raise Stop('Телефон не виден. Подключи кабель и включи «Отладка по USB». Для Wi-Fi: Android 11+, «Отладка по Wi-Fi», потом adb pair и adb connect.')
        if len(ready) > 1: raise Stop('Подключено несколько телефонов. Выбери один: --device НОМЕР (номера покажет adb devices).')
        s.id = ready[0]
    def run(s, args, data=None, stdin=None):
        r = subprocess.run([s.adb, *args], input=data, stdin=stdin, capture_output=True, timeout=180)
        if r.returncode: raise Stop((r.stderr or r.stdout).decode('utf-8', 'replace').strip() or 'adb не справился')
        return r.stdout
    def sh(s, *cmd): return s.run(['-s', s.id, 'shell', ' '.join(shlex.quote(c) for c in cmd)]).decode('utf-8', 'replace')
    def wake(s): s.sh('am', 'start', '-n', f'{APP}/.Home')
    def call(s, method, arg=None):
        out = s.sh('content', 'call', '--uri', URI, '--method', method, *(['--arg', arg] if arg is not None else []))
        if 'ok=true' in out: return out
        m = re.search(r'error=(.*?)(?:, \w+=|\}\])', out, re.S)
        raise Stop('Лаунчер отказал: ' + (m.group(1) if m else 'он не установлен или старый. ' + out.strip()[-300:]))
    def get(s, name):
        r = subprocess.run([s.adb, '-s', s.id, 'exec-out', f'content read --uri {URI}/{name}'], capture_output=True, timeout=60)
        if len(r.stdout) < 100 or r.stdout[:5] == b'Error': raise Stop('Лаунчер не отдал данные. Открой на телефоне рабочий стол CleanHome и повтори. ' + (r.stdout + r.stderr).decode('utf-8', 'replace').strip()[-200:])
        return r.stdout
    def install(s, file, parts):
        api = int(s.sh('getprop', 'ro.build.version.sdk').strip() or 0); s.wake()
        if api >= 28:
            # Через файл: прямая отправка (exec-in) не ждёт конца записи, и тема доходит обрезанной.
            tmp = f'/data/local/tmp/in{EXT}'; s.run(['-s', s.id, 'push', str(file), tmp])
            s.run(['-s', s.id, 'shell', f'content write --uri {URI}/theme < {tmp}; r=$?; rm -f {tmp}; exit $r'])
        else: s.run(['-s', s.id, 'push', str(file), f'/sdcard/Android/data/{APP}/files/in{EXT}'])
        m = re.search(r'notes=(.*?)(?:, ok=|\}\])', s.call('install', str(parts)), re.S)
        for n in (m.group(1).strip().splitlines() if m else []): print('  телефон:', n)

def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument('what', choices=('check', 'pack', 'install', 'pull', 'shot', 'set', 'undo', 'info')); a.add_argument('path', nargs='?'); a.add_argument('out', nargs='?')
    a.add_argument('--adb'); a.add_argument('--device'); a.add_argument('--layout', action='store_true', help='поставить и места значков'); a.add_argument('--full', action='store_true', help='забрать вместе со списком своих приложений')
    o = a.parse_args()
    if o.what not in ('undo', 'info') and not o.path: raise Stop('Чего-то не хватает. Примеры: python theme.py --help')
    if o.what == 'check':
        if not report(*read(o.path)): sys.exit(1)
        return
    if o.what == 'pack': pack(o.path, o.out); return
    ph = Phone(o.adb, o.device)
    if o.what == 'install':
        src = Path(o.path); file = src
        if src.is_dir(): file = pack(src)
        elif not report(*read(src), quiet=True): raise Stop('Сначала исправь ошибки.')
        ph.install(file, 31 if o.layout else 23); print('Стоит на телефоне. Вернуть прежний вид: python theme.py undo')
    elif o.what == 'pull':
        dst = Path(o.path)
        if dst.exists() and any(dst.iterdir()): raise Stop(f'Папка {dst} не пустая. Возьми новую, чтобы ничего не затереть.')
        ph.wake(); dst.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(io.BytesIO(ph.get('full' if o.full else 'theme'))) as z:
            for i in z.infolist():
                if i.filename != 'theme.json' and not i.filename.startswith('preview.') and not SAFE.fullmatch(i.filename): continue
                p = dst / i.filename; p.parent.mkdir(parents=True, exist_ok=True); b = z.read(i)
                p.write_bytes(json.dumps(json.loads(b), ensure_ascii=False, indent=1).encode() if i.filename == 'theme.json' else b)
        print(f'Тема лежит в {dst}.' + (' Внутри есть список твоих приложений, чужим не отдавай.' if o.full else ''))
    elif o.what == 'shot': ph.wake(); Path(o.path).write_bytes(ph.get('shot')); print(f'Снимок стола: {o.path}. На нём могут быть личные данные.')
    elif o.what == 'set':
        k, _, v = o.path.partition('=')
        if k not in KEYS: raise Stop(f'Нет настройки {k}{near(k)}')
        t = KEYS[k]['type']
        try: val = {'number': float, 'bool': lambda x: {'true': True, 'false': False}[x]}.get(t, str)(v)
        except (ValueError, KeyError): raise Stop(f'{k}: ' + ('нужно число' if t == 'number' else 'нужно true или false'))
        e = value_error(k, val)
        if e: raise Stop(f'{k}: {e}')
        ph.call('set', o.path); print(f'{k} = {v}')
    elif o.what == 'undo': ph.call('undo'); print('Прежний вид вернулся.')
    else: print(re.search(r'json=(\{.*\})', ph.call('info')).group(1))

if __name__ == '__main__':
    if hasattr(sys.stdout, 'reconfigure'): sys.stdout.reconfigure(encoding='utf-8', errors='replace')
    try: main()
    except Stop as e: sys.exit(str(e))
    except subprocess.TimeoutExpired: sys.exit('Телефон не ответил. Проверь кабель и повтори.')
