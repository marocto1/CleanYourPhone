#!/usr/bin/env python3
"""CleanYourPhone: безопасная обёртка над adb. Только стандартная библиотека.

Всё, что меняет телефон, сначала пишется в журнал ~/.cleanyourphone/<серийник телефона>.json.
shortcut: только основной пользователь (--user 0); рабочий профиль не трогаем.
"""
import argparse, base64, json, re, shutil, subprocess, sys, time, urllib.request
from pathlib import Path

HOME = Path.home() / ".cleanyourphone"
UAD_URL = ("https://raw.githubusercontent.com/Universal-Debloater-Alliance/"
           "universal-android-debloater-next-generation/main/resources/assets/uad_lists.json")
DNS_HOST = "dns.adguard-dns.com"
ADDR = re.compile(r"(localhost|\d{1,3}(\.\d{1,3}){3}):\d{1,5}")
PKG = re.compile(r"[A-Za-z0-9_]+(\.[A-Za-z0-9_]+)*")

# Не отключаются никогда, даже если список считает иначе.
PROTECTED = set("""android com.android.shell com.android.systemui com.android.settings
com.android.phone com.android.server.telecom com.android.providers.telephony
com.android.providers.settings com.android.providers.media com.android.providers.downloads
com.android.packageinstaller com.google.android.packageinstaller
com.android.permissioncontroller com.google.android.permissioncontroller
com.google.android.gms com.google.android.gsf com.android.vending com.google.android.webview
com.wssyncmldm com.sec.android.soagent com.google.android.modulemetadata
com.android.modulemetadata com.android.location.fused android.ext.services android.ext.shared
com.android.providers.media.module com.google.android.providers.media.module
com.sec.android.diagmonagent com.sec.android.app.wlantest com.google.mainline.adservices
com.sec.android.app.launcher com.google.android.apps.nexuslauncher""".split())
# diagmonagent: без него система перезапускает его каждую секунду, телефон греется; wlantest: ошибка на значке Wi-Fi (по UAD-ng).
# Семейства, без которых Android может не загрузиться (по опыту cleanyourtv, #884 и #2803).
PROTECTED_RE = re.compile(r"com\.(google\.)?android\.(ext\.(services|shared)|sdksandbox|overlay\.modules\..+)")


class Stop(Exception):
    pass


def adb():
    """adb из PATH или из папки platform-tools рядом с проектом."""
    near = Path(__file__).resolve().parent.parent / "platform-tools"
    found = shutil.which("adb") or shutil.which("adb", path=str(near))
    if not found:
        raise Stop(f"Не найден adb. Распакуйте Android platform-tools сюда: {near}")
    return found


class Phone:
    def __init__(self, serial):
        self.serial = serial

    def raw(self, *args):
        return subprocess.run([adb(), "-s", self.serial, *args], capture_output=True, timeout=120)

    def sh(self, cmd):
        r = self.raw("shell", cmd)
        return r.returncode, (r.stdout + r.stderr).decode("utf-8", "replace").strip()


def wait(phone, seconds=90):
    """Кабель мог отойти, пока человек читал вопрос: ждём телефон, а не сыплем ошибками."""
    if phone.sh("echo ok")[1] == "ok":
        return
    print(f"Телефон отключился. Жду до {seconds} с: поправьте кабель, разблокируйте экран, нажмите «Разрешить».")
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        time.sleep(2)
        if phone.sh("echo ok")[1] == "ok":
            print("Телефон снова на связи.")
            return
    raise Stop("Телефон не вернулся. Повторите команду: уже удалённое будет пропущено.")


def parse_devices(text):
    """Строки «серийник<TAB>состояние»; заголовок и сообщения о запуске adb пропускаем."""
    return [l.strip().split("\t")[:2] for l in text.splitlines() if "\t" in l.strip()]


def connect(serial=None):
    # Байты, а не text=True: на русской Windows adb пишет не в UTF-8.
    out = subprocess.run([adb(), "devices"], capture_output=True, timeout=60).stdout
    rows = parse_devices(out.decode("utf-8", "replace"))
    ready = [r[0] for r in rows if r[1] == "device"]
    if serial:
        if serial not in ready:
            raise Stop(f"Устройство {serial} не готово: {rows}")
        return Phone(serial)
    if not ready and any(r[1] == "unauthorized" for r in rows):
        raise Stop("Телефон виден, но не дал доступ. Разблокируйте его и нажмите «Разрешить» "
                   "в окне «Разрешить отладку по USB?», затем повторите команду.")
    # Беспроводной телефон adb может показать дважды: как localhost:порт и как adb-..._adb-tls-connect.
    if len(ready) > 1 and len({device_id(Phone(r)) for r in ready}) == 1:
        ready = ready[:1]
    if len(ready) != 1:
        raise Stop(f"Нужен ровно один готовый телефон (или --serial). adb видит: {rows or 'ничего'}. "
                   "Проверьте кабель, отладку по USB и окно «Разрешить отладку?» на телефоне.")
    return Phone(ready[0])


def load_uad():
    path = HOME / "uad_lists.json"
    if not path.exists():
        HOME.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(UAD_URL, timeout=60) as r:
            data = r.read()
        json.loads(data)  # битую загрузку не сохраняем
        path.write_bytes(data)
    return json.loads(path.read_text(encoding="utf-8"))


def parse_mdns(text):
    """Адреса телефонов с включённой беспроводной отладкой из `adb mdns services`."""
    return sorted({l.split()[-1] for l in text.splitlines()
                   if "_adb-tls-connect._tcp" in l and ADDR.fullmatch(l.split()[-1])})


def wifi(addr, pair):
    """shortcut: только Android 11+ (шифрованная отладка); порт 5555 нарочно не открываем."""
    for a in filter(None, (addr, pair)):
        if not ADDR.fullmatch(a):
            raise Stop(f"Нужен адрес вида 192.168.1.5:37001, а не {a!r}")
    if pair and subprocess.run([adb(), "pair", pair], timeout=300).returncode:  # код спросит сам adb
        raise Stop("Сопряжение не удалось. Окно с кодом на телефоне должно быть открыто; у каждого окна новый порт.")
    if not addr:
        r = subprocess.run([adb(), "mdns", "services"], capture_output=True, timeout=60)
        found = parse_mdns(r.stdout.decode("utf-8", "replace"))
        if len(found) != 1:
            raise Stop(f"Телефон сам не нашёлся (вижу: {found or 'ничего'}). Возьмите IP-адрес и порт с главного "
                       "экрана «Беспроводной отладки» и запустите: phone.py wifi IP:ПОРТ")
        addr = found[0]
    r = subprocess.run([adb(), "connect", addr], capture_output=True, timeout=60)
    out = (r.stdout + r.stderr).decode("utf-8", "replace").strip()
    if "connected to" not in out:  # adb возвращает 0 и при неудаче
        raise Stop(f"Не подключились к {addr}: {out}. Первый раз нужен --pair IP:ПОРТ из окна с кодом.")
    print("Подключено:", addr)


def device_id(phone):
    """Настоящий серийник: адрес беспроводной отладки меняется, и откат бы потерялся."""
    code, out = phone.sh("getprop ro.serialno")
    return out if code == 0 and re.fullmatch(r"[A-Za-z0-9._-]+", out) else phone.serial


def journal_path(phone):
    if not hasattr(phone, "id"):
        phone.id = device_id(phone)
    return HOME / (re.sub(r"[^A-Za-z0-9._-]", "_", phone.id) + ".json")


# Копия журнала на самом телефоне: папка доступна только adb, приложения её не подменят.
PHONE_COPY = "/data/local/tmp/cleanyourphone.json"


def find_journal(phone):
    """Журнал с ПК, а если его стёрли, то копия с телефона. None, если нет нигде."""
    p = journal_path(phone)
    if p.exists():
        # Повреждённый журнал — это ошибка, а не повод начать заново и потерять откат.
        return json.loads(p.read_text(encoding="utf-8"))
    code, out = phone.sh(f"cat {PHONE_COPY} 2>/dev/null")
    if code or not out.startswith("{"):
        return None
    j = json.loads(out)
    print("Журнал на компьютере пропал, взял копию с телефона.")
    write_local(phone, j)
    return j


def load_journal(phone):
    return find_journal(phone) or {"disabled": [], "dns": None}


def need_journal(phone):
    j = find_journal(phone)
    if j is None:
        raise Stop("Журнала отката нет ни на компьютере, ни на телефоне, поэтому неизвестно, что отключали мы. "
                   "Восстановите его: python tools/phone.py repair")
    return j


def write_local(phone, j):
    HOME.mkdir(parents=True, exist_ok=True)
    tmp = journal_path(phone).with_suffix(".tmp")
    tmp.write_text(json.dumps(j, indent=2), encoding="utf-8")
    tmp.replace(journal_path(phone))


def save_journal(phone, j):
    write_local(phone, j)
    data = base64.b64encode(json.dumps(j).encode()).decode()
    code, out = phone.sh(f"echo {data} | base64 -d > {PHONE_COPY}")
    if code:
        print(f"Внимание: копия журнала на телефон не записалась ({out[:120]})", file=sys.stderr)


def repair(phone, groups):
    """Собирает журнал заново: отключённые сейчас пакеты, которые есть в наших группах."""
    j, off = load_journal(phone), packages(phone, "-d")
    ours = {p for g in groups.values() for p in g["packages"]}
    new = sorted((ours & off) - set(j["disabled"]))
    j["disabled"] += new
    save_journal(phone, j)
    print("\n".join("  " + n for n in new))
    print(f"Добавлено в журнал: {len(new)}. Всего в журнале: {len(j['disabled'])}.")
    rest = sorted(off - set(j["disabled"]))
    if rest:
        print("Отключены, но не из наших групп (не трогаем):", ", ".join(rest))


def packages(phone, flag=""):
    code, out = phone.sh(f"pm list packages --user 0 {flag}".strip())
    found = {l[8:].strip() for l in out.splitlines() if l.startswith("package:")}
    if code or (not found and flag in ("", "-u")):
        raise Stop(f"Не удалось получить список приложений: {out}")
    return found


def in_use(phone, installed):
    """Пакеты, которые сейчас служат домашним экраном, клавиатурой, звонилкой, SMS, и все заводские лаунчеры."""
    cmds = ["cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
            "settings get secure default_input_method",
            "settings get secure sms_default_application",
            "settings get secure dialer_default_application",
            "telecom get-default-dialer",
            "cmd role get-role-holders android.app.role.HOME",
            "cmd role get-role-holders android.app.role.DIALER",
            "cmd role get-role-holders android.app.role.SMS"]
    text = "\n".join(phone.sh(c)[1] for c in cmds)
    names = lambda t: set(re.findall(PKG.pattern.replace("(", "(?:"), t)) & installed
    # Заводской лаунчер это запасной выход: бережём его, даже когда главным стал другой.
    homes = names(phone.sh("cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME")[1])
    return names(text) | (homes & packages(phone, "-s") if homes else homes)


def level(pkg, uad, system, busy):
    if pkg in PROTECTED or PROTECTED_RE.fullmatch(pkg) or pkg in busy or uad.get(pkg, {}).get("removal") == "Unsafe":
        return "Protected"
    if pkg not in system:
        return "User"
    return uad.get(pkg, {}).get("removal", "Unknown")


def load_groups():
    """groups/*.json: default yes = предлагать, ask = только по выбору человека, keep = лучше оставить."""
    folder = Path(__file__).resolve().parent.parent / "groups"
    return {k: v for f in sorted(folder.glob("*.json")) for k, v in json.loads(f.read_text(encoding="utf-8")).items()}


def expand(names, groups, installed):
    """+группа (не @: PowerShell его съедает) -> её установленные пакеты; обычные имена остаются как есть."""
    out = []
    for n in names:
        if n.startswith("+") and n[1:] not in groups:
            raise Stop(f"Нет группы {n}. Есть: " + ", ".join("+" + g for g in groups))
        out += [p for p in groups[n[1:]]["packages"] if p in installed] if n.startswith("+") else [n]
    return list(dict.fromkeys(out))


STORES = {"com.android.vending", "com.sec.android.app.samsungapps"}


def parse_sizes(text):
    """dumpsys diskstats -> [(байты всего, байты кэша, пакет)], большие первыми."""
    def row(key):
        m = re.search(r"^" + key + r": (\[.*\])\s*$", text, re.M)
        return json.loads(m[1]) if m else []
    names, app, data, cache = map(row, ("Package Names", "App Sizes", "App Data Sizes", "Cache Sizes"))
    if not names or not len(names) == len(app) == len(data) == len(cache):
        return []
    return sorted(((a + d + c, c, n) for n, a, d, c in zip(names, app, data, cache)), reverse=True)


def parse_memory(text):
    """dumpsys meminfo -> [(МБ, процесс)] из раздела Total PSS by process."""
    part = text.split("Total PSS by process:", 1)
    if len(part) < 2:
        return []
    block = re.split(r"\n\s*\n", part[1], maxsplit=1)[0]
    return [(int(k.replace(",", "")) // 1024, n) for k, n in re.findall(r"^\s*([\d,]+)K: (\S+)", block, re.M)]


def parse_admins(text):
    """Только раздел Enabled Device Admins: dumpsys device_policy перечисляет и все остальные пакеты."""
    found, inside = [], False
    for line in text.splitlines():
        if "Enabled Device Admins" in line:
            inside, indent = True, len(line) - len(line.lstrip())
        elif inside and line.strip() and len(line) - len(line.lstrip()) <= indent:
            inside = False
        elif inside:
            m = re.fullmatch(r"\s+([\w.]+)/[\w.$]+:?", line)
            found += [m[1]] if m else []
    return "\n".join(found)


def audit(phone, path):
    """Только чтение: место, память, опасные права, установка не из магазина."""
    third, on = packages(phone, "-3"), packages(phone) - packages(phone, "-d")
    names = lambda text, among: sorted(set(re.findall(PKG.pattern.replace("(", "(?:"), text)) & among)
    out = ["# Что ещё есть на телефоне", "", "## Больше всего места (МБ всего / кэш)"]
    out += [f"{t >> 20}\t{c >> 20}\t{n}" for t, c, n in parse_sizes(phone.sh("dumpsys diskstats")[1])[:25]] or ["нет данных"]
    out += ["", "## Больше всего памяти сейчас (МБ)"]
    out += [f"{m}\t{n}" for m, n in parse_memory(phone.sh("dumpsys meminfo")[1])[:25]] or ["нет данных"]
    out += ["", "## Поставлено не из Play и Galaxy Store"]
    for line in phone.sh("pm list packages -3 -i --user 0")[1].splitlines():
        m = re.match(r"package:(\S+)\s+installer=(\S+)", line)
        if m and m[2] not in STORES:
            out.append(f"{m[1]}\tустановил: {m[2]}")
    checks = [("Полный контроль экрана (спец. возможности)", "settings get secure enabled_accessibility_services"),
              ("Читают все уведомления", "settings get secure enabled_notification_listeners"),
              ("Администраторы телефона", "dumpsys device_policy"),
              ("Рисуют поверх других окон", "cmd appops query-op --user 0 SYSTEM_ALERT_WINDOW allow"),
              ("Могут ставить приложения", "cmd appops query-op --user 0 REQUEST_INSTALL_PACKAGES allow"),
              ("Видят, чем ты пользуешься", "cmd appops query-op --user 0 GET_USAGE_STATS allow"),
              ("Доступ ко всем файлам", "cmd appops query-op --user 0 MANAGE_EXTERNAL_STORAGE allow")]
    for title, cmd in checks:
        code, text = phone.sh(cmd)
        text = parse_admins(text) if "device_policy" in cmd else text
        out += ["", "## " + title] + (["не удалось проверить"] if code else names(text, third & on) or ["никто из твоих приложений"])
    text = "\n".join(out) + "\n"
    print(text)
    if path:
        Path(path).write_text(text, encoding="utf-8")


def show_groups(phone, groups):
    active = packages(phone) - packages(phone, "-d")
    mark = {"yes": "советую", "ask": "на выбор", "keep": "лучше оставить"}
    for key, g in groups.items():
        n = len(active & set(g["packages"]))
        if n:
            print(f"+{key}\t{mark[g['default']]}\t{g['title']}\tвключено: {n}\tпропадёт: {g['loss']}")


def disable(phone, names, uad, allow_risky=False):
    installed, system = packages(phone), packages(phone, "-s")
    busy = in_use(phone, installed)
    j, failed = load_journal(phone), []
    for name in names:
        if not PKG.fullmatch(name) or name not in installed:
            failed.append(f"{name}: нет такого приложения")
            continue
        lv = level(name, uad, system, busy)
        if lv == "Protected":
            failed.append(f"{name}: защищён, не отключаем")
            continue
        if lv not in ("Recommended", "User") and not allow_risky:
            failed.append(f"{name}: уровень {lv}, нужно согласие человека и --allow-risky")
            continue
        if name in packages(phone, "-d"):
            print(f"{name}: уже отключён, не трогаем")
            continue
        added = name not in j["disabled"]
        if added:
            j["disabled"].append(name)
            save_journal(phone, j)  # сначала запись, потом действие
        code, out = phone.sh(f"pm disable-user --user 0 {name}")
        if code == 0 and "new state: disabled" in out:
            print(f"{name}: отключён")
        else:
            if added and name not in packages(phone, "-d"):
                j["disabled"].remove(name)
                save_journal(phone, j)
            failed.append(f"{name}: прошивка не дала отключить ({out[:200]})")
    return failed


def remove(phone, names, uad, ask=input):
    """Настоящее удаление вместе с данными. Только обычные приложения, системные — через disable."""
    installed, third = packages(phone), packages(phone, "-3")
    system, busy = packages(phone, "-s"), in_use(phone, installed)
    failed, todo = [], []
    for n in dict.fromkeys(names):
        if n not in installed:
            print(f"{n}: уже нет на телефоне")
        elif n not in third or level(n, uad, system, busy) != "User":
            failed.append(f"{n}: системное или сейчас используется, не удаляем")
        else:
            todo.append(n)
    if not todo:
        return failed
    print(f"\nБудет УДАЛЕНО вместе с данными, restore это не вернёт ({len(todo)}):")
    print("\n".join("  " + n for n in todo))
    if ask("Напишите УДАЛИТЬ, чтобы продолжить: ").strip().upper() != "УДАЛИТЬ":
        raise Stop("Отменено, ничего не удалено.")
    j = load_journal(phone)
    for n in todo:
        wait(phone)
        code, out = phone.sh(f"pm uninstall --user 0 {n}")
        if code == 0 and "Success" in out:
            print(f"{n}: удалён")
            if n in j["disabled"]:
                j["disabled"].remove(n)
                save_journal(phone, j)
        else:
            failed.append(f"{n}: не удалился ({out[:200]})")
    return failed


def free_mb(phone):
    m = re.search(r"^\S+\s+\d+\s+\d+\s+(\d+)\s", phone.sh("df -k /data | tail -n 1")[1])
    return int(m[1]) // 1024 if m else None


def leftovers(phone):
    """[(КБ, путь)] папок Android/data|obb|media, чьих приложений больше нет."""
    installed, found = packages(phone), []
    for kind in ("data", "obb", "media"):
        base = f"/sdcard/Android/{kind}"
        code, out = phone.sh(f"ls -1 {base}")
        for name in out.splitlines() if code == 0 else []:
            name = name.strip()
            # Только имена, похожие на пакет: всё прочее может быть чем угодно.
            if "." in name and PKG.fullmatch(name) and name not in installed:
                size = re.match(r"(\d+)", phone.sh(f"du -sk {base}/{name}")[1])
                found.append((int(size[1]) if size else 0, f"{base}/{name}"))
    return sorted(found, reverse=True)


def clean(phone, ask=input, cache=False):
    """Папки уже удалённых приложений; с cache=True ещё и кэш всех установленных. Данные живых не трогает."""
    before, failed = free_mb(phone), []
    if cache:
        print("Чищу кэш всех установленных приложений...")
        code, out = phone.sh("pm trim-caches 1000G")
        if code:
            failed.append(f"кэш не очистился ({out[:200]})")
    found = leftovers(phone)
    if found:
        print(f"\nПапки удалённых приложений ({sum(k for k, _ in found) >> 10} МБ). В media могут быть скачанные фото и видео:")
        for kb, path in found:
            print(f"  {kb >> 10} МБ\t{path}")
        if ask("Напишите УДАЛИТЬ, чтобы стереть эти папки, или Enter, чтобы оставить: ").strip().upper() == "УДАЛИТЬ":
            for _, path in found:
                wait(phone)
                code, out = phone.sh(f"rm -rf {path}")
                print(f"{path}: " + ("стёрта" if code == 0 else "ошибка"))
                if code:
                    failed.append(f"{path}: {out[:200]}")
        else:
            print("Папки оставлены.")
    else:
        print("Папок удалённых приложений нет.")
    after = free_mb(phone)
    if before is not None and after is not None:
        print(f"Свободно: было {before} МБ, стало {after} МБ ({after - before:+} МБ)")
    return failed


def setting(phone, key):
    code, out = phone.sh(f"settings get global {key}")
    if code:
        raise Stop(f"Не читается настройка {key}: {out}")
    return None if out == "null" else out


def put_setting(phone, key, value):
    if value is not None and not re.fullmatch(r"[A-Za-z0-9._-]+", value):
        raise Stop(f"Странное значение {key}: {value!r}")
    cmd = f"settings delete global {key}" if value is None else f"settings put global {key} {value}"
    code, out = phone.sh(cmd)
    if code:
        raise Stop(f"Не меняется настройка {key}: {out}")


def dns(phone, on):
    sdk = phone.sh("getprop ro.build.version.sdk")[1]
    if not sdk.isdigit() or int(sdk) < 28:
        raise Stop("Частный DNS есть только с Android 9.")
    j = load_journal(phone)
    if on:
        if j["dns"] is None:
            j["dns"] = {k: setting(phone, k) for k in ("private_dns_specifier", "private_dns_mode")}
            save_journal(phone, j)
        put_setting(phone, "private_dns_specifier", DNS_HOST)
        put_setting(phone, "private_dns_mode", "hostname")
    elif j["dns"] is not None:
        for k, v in j["dns"].items():
            put_setting(phone, k, v)
        j["dns"] = None
        save_journal(phone, j)


def restore(phone, names=None):
    """Без имён возвращает всё, включая DNS; с именами — только эти приложения из журнала."""
    j, failed = need_journal(phone), []
    failed += [f"{n}: мы это не отключали" for n in names or [] if n not in j["disabled"]]
    installed_all = packages(phone, "-u")
    for name in [n for n in j["disabled"] if not names or n in names]:
        if not PKG.fullmatch(name):
            raise Stop(f"Повреждённый журнал: {name!r}")
        code, out = phone.sh(f"pm enable --user 0 {name}")
        if (code == 0 and "new state: enabled" in out) or name not in installed_all:
            j["disabled"].remove(name)
            save_journal(phone, j)
            print(f"{name}: включён")
        else:
            failed.append(f"{name}: не включился ({out[:200]})")
    if not names and j["dns"] is not None:
        dns(phone, False)  # сам очистит "dns" в журнале
    return failed


def check(phone, uad, fix):
    """После обновления прошивки часть приложений может включиться обратно."""
    j = need_journal(phone)
    back = sorted((set(j["disabled"]) & packages(phone)) - packages(phone, "-d"))
    print(f"Проверено пакетов: {len(j['disabled'])}. Снова включены:", ", ".join(back) or "ничего")
    return disable(phone, back, uad, allow_risky=True) if fix else []


def measure(phone):
    """Снимок состояния для отчёта. Память сравнима только при похожем времени после включения."""
    def num(cmd, pattern):
        m = re.search(pattern, phone.sh(cmd)[1])
        return int(m[1]) if m else None
    kb = num("cat /proc/meminfo", r"MemAvailable:\s+(\d+)")
    up = num("cat /proc/uptime", r"^(\d+)")
    return {"time": time.strftime("%Y-%m-%d %H:%M"),
            "apps_on": len(packages(phone) - packages(phone, "-d")),
            "processes": len(phone.sh("ps -A -o PID")[1].splitlines()) - 1,
            "ram_free_mb": kb and kb // 1024, "uptime_min": up and up // 60}


def report(phone, uad, path):
    j, now = need_journal(phone), measure(phone)
    was, off = j.get("before"), packages(phone, "-d")
    if not was:
        raise Stop("Нет замера «до». Он делается командой scan до первого отключения.")
    model = " ".join(phone.sh("getprop ro.product." + k)[1] for k in ("manufacturer", "model"))
    rows = [("Когда", "time"), ("Включённых приложений", "apps_on"), ("Процессов", "processes"),
            ("Свободно памяти, МБ", "ram_free_mb"), ("Минут после включения", "uptime_min")]
    out = [f"# Отчёт CleanYourPhone: {model}", "", "| | До | После |", "|---|---|---|"]
    out += [f"| {t} | {was.get(k, '?')} | {now[k]} |" for t, k in rows]
    up = [was.get("uptime_min"), now["uptime_min"]]
    fair = None not in up and min(up) >= 10 and max(up) <= 1.5 * min(up)
    note = ("Замеры сняты при похожем времени работы, память и процессы можно сравнивать." if fair else
            "**Память и процессы здесь сравнивать нельзя:** телефон проработал разное время. "
            "Сразу после включения он занят загрузкой. Повторите report при похожем времени работы.")
    out += ["", note, "",
            f"## Отключено: {len(set(j['disabled']) & off)}", ""]
    for name in j["disabled"]:
        text = uad.get(name, {}).get("description", "").strip().splitlines()
        state = "" if name in off else " (СНОВА ВКЛЮЧЕНО, запустите check --fix)"
        out.append(f"- `{name}`{state}" + (f": {text[0][:120]}" if text else ""))
    out += ["", f"Частный DNS: {setting(phone, 'private_dns_mode')} {setting(phone, 'private_dns_specifier') or ''}",
            "", "Вернуть всё: `python tools/phone.py restore`", ""]
    Path(path).write_text("\n".join(out), encoding="utf-8")
    print("Отчёт:", Path(path).resolve())


def scan(phone, uad, path=None):
    j = load_journal(phone)
    if "before" not in j and not j["disabled"]:
        j["before"] = measure(phone)
        save_journal(phone, j)
    installed, system, off = packages(phone), packages(phone, "-s"), packages(phone, "-d")
    busy = in_use(phone, installed)
    out = [f"# {prop}={phone.sh('getprop ' + prop)[1]}" for prop in
           ("ro.product.manufacturer", "ro.product.model", "ro.build.version.release")]
    rows = sorted((level(p, uad, system, busy), p) for p in installed)
    for lv, p in rows:
        lines = uad.get(p, {}).get("description", "").strip().splitlines()
        out.append("\t".join((lv, p, "off" if p in off else "on", lines[0][:100] if lines else "")))
    print("\n".join(out))
    if path:
        Path(path).write_text("\n".join(out) + "\n", encoding="utf-8")


def main(argv=None):
    for s in (sys.stdout, sys.stderr):
        s.reconfigure(encoding="utf-8", errors="replace")  # консоль Windows
    ap = argparse.ArgumentParser(description="CleanYourPhone")
    ap.add_argument("--serial")
    sub = ap.add_subparsers(dest="cmd", required=True)
    sub.add_parser("scan").add_argument("--out")
    sub.add_parser("report").add_argument("file", nargs="?", default="report.md")
    d = sub.add_parser("disable")
    d.add_argument("names", nargs="+")
    d.add_argument("--allow-risky", action="store_true")
    sub.add_parser("remove").add_argument("names", nargs="+")
    sub.add_parser("dns").add_argument("state", choices=["on", "off"])
    sub.add_parser("check").add_argument("--fix", action="store_true")
    sub.add_parser("restore").add_argument("names", nargs="*")
    sub.add_parser("groups")
    sub.add_parser("repair")
    sub.add_parser("clean").add_argument("--cache", action="store_true")
    sub.add_parser("audit").add_argument("--out")
    w = sub.add_parser("wifi")
    w.add_argument("addr", nargs="?")
    w.add_argument("--pair")
    sub.add_parser("shot").add_argument("file")
    a = ap.parse_args(argv)
    try:
        if a.cmd == "wifi":
            wifi(a.addr, a.pair)
            return 0
        phone, failed = connect(a.serial), []
        if a.cmd == "scan":
            scan(phone, load_uad(), a.out)
        elif a.cmd == "report":
            report(phone, load_uad(), a.file)
        elif a.cmd == "disable":
            failed = disable(phone, expand(a.names, load_groups(), packages(phone)), load_uad(), a.allow_risky)
        elif a.cmd == "remove":
            failed = remove(phone, a.names, load_uad())
        elif a.cmd == "repair":
            repair(phone, load_groups())
        elif a.cmd == "clean":
            failed = clean(phone, cache=a.cache)
        elif a.cmd == "audit":
            audit(phone, a.out)
        elif a.cmd == "groups":
            show_groups(phone, load_groups())
        elif a.cmd == "dns":
            dns(phone, a.state == "on")
            print("DNS:", setting(phone, "private_dns_mode"), setting(phone, "private_dns_specifier"))
        elif a.cmd == "check":
            failed = check(phone, load_uad(), a.fix)
        elif a.cmd == "restore":
            names = expand(a.names, load_groups(), set(need_journal(phone)["disabled"]))
            if a.names and not names:
                raise Stop("Из этого ничего не отключено, возвращать нечего.")
            failed = restore(phone, names)
        else:
            r = phone.raw("exec-out", "screencap", "-p")
            if r.returncode or not r.stdout.startswith(b"\x89PNG"):
                raise Stop("Снимок экрана не получился")
            Path(a.file).write_bytes(r.stdout)
        for f in failed:
            print("ОШИБКА", f, file=sys.stderr)
        return 1 if failed else 0
    except (Stop, OSError, ValueError, subprocess.TimeoutExpired) as e:
        print("ОШИБКА", e, file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
