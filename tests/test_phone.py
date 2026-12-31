import base64, re, shutil, sys, tempfile, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).parent.parent / "tools"))
import phone as P

UAD = {"com.x.bloat": {"removal": "Recommended"}, "com.x.expert": {"removal": "Expert"},
       "com.x.core": {"removal": "Unsafe"}, "com.x.home": {"removal": "Recommended"}}


class Fake:
    serial = "TEST:1"

    def __init__(self):
        self.all = set(UAD) | {"com.me.game", "com.android.shell"}
        self.off, self.log, self.refuse = set(), [], set()
        self.glob = {}
        self.gone, self.copy = 0, ""
        self.homes = "1 activities found:\n  Activity #0:\n    priority=0 preferredOrder=0\n    com.x.home/.Main"

    def sh(self, c):
        self.log.append(c)
        w = c.split()
        if c.startswith("cat " + P.PHONE_COPY):
            return (0, self.copy) if self.copy else (1, "")
        if c.endswith(P.PHONE_COPY):
            self.copy = base64.b64decode(w[1]).decode()
            return 0, ""
        if c == "echo ok":
            self.gone -= 1
            return (1, "device not found") if self.gone >= 0 else (0, "ok")
        if c.startswith("pm list packages"):
            s = self.off if "-d" in w else {"com.me.game"} & self.all if "-3" in w else self.all - {"com.me.game"} if "-s" in w else self.all
            return 0, "\n".join("package:" + p for p in s)
        if c.startswith("pm disable-user"):
            if w[-1] in self.refuse:
                return 255, "SecurityException"
            self.off.add(w[-1]); return 0, f"Package {w[-1]} new state: disabled-user"
        if c.startswith("pm uninstall"):
            self.all.discard(w[-1]); return 0, "Success"
        if c.startswith("pm enable"):
            self.off.discard(w[-1]); return 0, f"Package {w[-1]} new state: enabled"
        if "query-activities" in c:
            return 0, self.homes
        if "resolve-activity" in c:
            return 0, "priority=0\ncom.x.home/.Main"
        if c.startswith("settings get global"):
            return 0, self.glob.get(w[-1], "null")
        if c.startswith("settings put global"):
            self.glob[w[-2]] = w[-1]
        if c.startswith("settings delete global"):
            self.glob.pop(w[-1], None)
        if c == "cat /proc/meminfo":
            return 0, "MemTotal: 4000000 kB\nMemAvailable:    2048000 kB"
        if c == "cat /proc/uptime":
            return 0, "600.12 1000.0"
        if c.startswith("ps "):
            return 0, "PID\n1\n2"
        if c == "getprop ro.serialno":
            return 0, "RF8TEST"
        if c.startswith("getprop"):
            return 0, "34"
        return 0, ""


class T(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        P.HOME, self.f = Path(self.tmp.name), Fake()

    def tearDown(self):
        self.tmp.cleanup()

    def test_stock_launcher_stays_protected(self):
        """Главный экран уже другой, а заводской лаунчер всё равно не отключить: это запасной выход."""
        self.f.all |= {"com.y.stock", "com.sec.android.app.launcher"}
        self.f.homes += "\n    com.y.stock/.Home\n    com.me.game/.Home"
        for p in ("com.y.stock", "com.sec.android.app.launcher"):
            self.assertEqual(len(P.disable(self.f, [p], UAD, allow_risky=True)), 1, p)
        self.f.homes = ""   # старый Android не ответил: Samsung и Pixel защищены списком
        self.assertEqual(len(P.disable(self.f, ["com.sec.android.app.launcher"], UAD, allow_risky=True)), 1)
        self.assertEqual(self.f.off, set())
        self.f.homes = "com.me.game/.Home"   # свой скачанный лаунчер, не выбранный главным, убирать можно
        self.assertNotIn("com.me.game", P.in_use(self.f, self.f.all))

    def test_safety_rules(self):
        bad = ["com.x.core", "com.x.home", "com.android.shell", "com.x.expert", "a; reboot", "com.no"]
        self.assertEqual(len(P.disable(self.f, bad, UAD)), len(bad))
        self.assertEqual(self.f.off, set())
        self.assertFalse(any("reboot" in c for c in self.f.log))
        self.assertEqual(P.disable(self.f, ["com.x.expert"], UAD, allow_risky=True), [])

    def test_boot_critical_never(self):
        boot = ["com.android.location.fused", "com.google.android.providers.media.module",
                "com.google.android.overlay.modules.permissioncontroller", "com.android.ext.services"]
        self.f.all |= set(boot)
        uad = {p: {"removal": "Recommended"} for p in boot}
        self.assertEqual(len(P.disable(self.f, boot, uad, allow_risky=True)), len(boot))
        self.assertEqual(self.f.off, set())

    def test_restore_only_ours(self):
        self.f.off.add("com.x.expert")  # отключено до нас
        P.disable(self.f, ["com.x.bloat", "com.me.game", "com.x.expert"], UAD, allow_risky=True)
        self.assertEqual(P.restore(self.f), [])
        self.assertEqual(self.f.off, {"com.x.expert"})
        self.assertEqual(P.load_journal(self.f)["disabled"], [])

    def test_refused_is_not_journaled(self):
        self.f.refuse.add("com.x.bloat")
        self.assertEqual(len(P.disable(self.f, ["com.x.bloat"], UAD)), 1)
        self.assertEqual(P.load_journal(self.f)["disabled"], [])

    def test_dns_roundtrip(self):
        self.f.glob = {"private_dns_mode": "opportunistic"}
        P.dns(self.f, True); P.dns(self.f, True)
        self.assertEqual(self.f.glob["private_dns_mode"], "hostname")
        P.restore(self.f)
        self.assertEqual(self.f.glob, {"private_dns_mode": "opportunistic"})

    def test_report(self):
        out = Path(self.tmp.name) / "r.md"
        with self.assertRaises(P.Stop):
            P.report(self.f, UAD, out)
        P.scan(self.f, UAD, Path(self.tmp.name) / "s.txt")
        P.disable(self.f, ["com.x.bloat"], UAD)
        P.scan(self.f, UAD)  # второй scan не затирает «до»
        P.report(self.f, UAD, out)
        text = out.read_text(encoding="utf-8")
        self.assertIn("| Включённых приложений | 6 | 5 |", text)
        self.assertIn("| Свободно памяти, МБ | 2000 | 2000 |", text)
        self.assertIn("- `com.x.bloat`", text)
        self.assertIn("можно сравнивать", text)
        j = P.load_journal(self.f)
        j["before"]["uptime_min"] = 3489
        P.save_journal(self.f, j)
        P.report(self.f, UAD, out)
        self.assertIn("сравнивать нельзя", out.read_text(encoding="utf-8"))

    def test_parse_devices(self):
        text = "* daemon started \ufffd\r\nList of devices attached\r\nRF8\tunauthorized\r\n\r\n"
        self.assertEqual(P.parse_devices(text), [["RF8", "unauthorized"]])

    def test_restore_after_port_change(self):
        self.f.serial = "localhost:37001"
        P.disable(self.f, ["com.x.bloat"], UAD)
        later = Fake()
        later.serial, later.off = "localhost:41999", self.f.off
        self.assertEqual(P.restore(later), [])
        self.assertEqual(later.off, set())

    def test_wifi_addresses(self):
        text = ("List of discovered mdns services\nadb-RF8-x\t_adb-tls-connect._tcp\t192.168.1.5:37001\n"
                "adb-RF8-x\t_adb-tls-pairing._tcp\t192.168.1.5:40000\n")
        self.assertEqual(P.parse_mdns(text), ["192.168.1.5:37001"])
        with self.assertRaises(P.Stop):
            P.wifi("--help", None)

    def test_groups(self):
        g = P.load_groups()
        for k, v in g.items():
            self.assertIn(v["default"], ("yes", "ask", "keep"), k)
            for p in v["packages"]:
                self.assertTrue(P.PKG.fullmatch(p) and p not in P.PROTECTED, p)
        self.assertEqual(P.expand(["+meet", "com.a.b"], g, {"com.google.android.apps.tachyon"}),
                         ["com.google.android.apps.tachyon", "com.a.b"])
        with self.assertRaises(P.Stop):
            P.expand(["+nope"], g, set())

    def test_restore_one(self):
        self.f.glob = {"private_dns_mode": "off"}
        P.dns(self.f, True)
        P.disable(self.f, ["com.x.bloat", "com.me.game"], UAD)
        self.assertEqual(P.restore(self.f, ["com.me.game"]), [])
        self.assertEqual(self.f.off, {"com.x.bloat"})
        self.assertEqual(self.f.glob["private_dns_mode"], "hostname")  # DNS не тронут
        self.assertEqual(len(P.restore(self.f, ["com.x.expert"])), 1)
        self.assertEqual(P.restore(self.f), [])
        self.assertEqual((self.f.off, self.f.glob), (set(), {"private_dns_mode": "off"}))

    def test_audit(self):
        disk = 'Package Names: ["a.b","c.d"]\nApp Sizes: [1,5]\nApp Data Sizes: [2,5]\nCache Sizes: [0,1]\n'
        self.assertEqual(P.parse_sizes(disk), [(11, 1, "c.d"), (3, 0, "a.b")])
        self.assertEqual(P.parse_sizes('Package Names: ["a"]'), [])
        mem = "Total RSS by process:\n  900,000K: no (pid 1)\n\nTotal PSS by process:\n    412,672K: system (pid 1)\n     20,480K: com.a.b:x (pid 2 / activities)\n\nTotal PSS by OOM:\n  9K: Native\n"
        self.assertEqual(P.parse_memory(mem), [(403, "system"), (20, "com.a.b:x")])
        dpm = ("Current Device Policy Manager state:\n  Enabled Device Admins (User 0, provisioningState: 0):\n"
               "    com.bad/.Admin:\n      uid=10\n      policies:\n        wipe-data\n  mPasswordOwner=-1\n    com.good/.X:\n")
        self.assertEqual(P.parse_admins(dpm), "com.bad")
        P.audit(self.f, None)
        self.assertFalse(any(re.search(r"disable|enable |put |delete", c) for c in self.f.log))

    def test_remove(self):
        P.disable(self.f, ["com.me.game"], UAD)
        with self.assertRaises(P.Stop):
            P.remove(self.f, ["com.me.game"], UAD, ask=lambda _: "да")
        self.assertIn("com.me.game", self.f.all)
        names = ["com.me.game", "com.x.bloat", "com.x.home", "a; reboot"]
        self.assertEqual(len(P.remove(self.f, names, UAD, ask=lambda _: "удалить")), 2)
        self.assertNotIn("com.me.game", self.f.all)
        self.assertEqual([c for c in self.f.log if "uninstall" in c], ["pm uninstall --user 0 com.me.game"])
        self.assertEqual(P.load_journal(self.f)["disabled"], [])

    def test_remove_waits_for_phone(self):
        self.f.gone, sleep = 2, P.time.sleep
        P.time.sleep = lambda _: None
        try:
            self.assertEqual(P.remove(self.f, ["com.me.game"], UAD, ask=lambda _: "УДАЛИТЬ"), [])
        finally:
            P.time.sleep = sleep
        self.assertNotIn("com.me.game", self.f.all)

    def test_clean(self):
        listing = {"data": "com.me.game\ncom.gone.app\nMy Photos\n.nomedia\na;reboot.x", "obb": "com.gone.app", "media": ""}
        real = self.f.sh

        def sh(c):
            if c.startswith("ls -1"):
                self.f.log.append(c)
                return 0, listing[c.rsplit("/", 1)[1]]
            if c.startswith("du -sk"):
                return 0, "2048\t/x"
            if c.startswith("df"):
                return 0, "/dev/block/dm-5 100000000 5000000 4096000 6% /data"
            return real(c)
        self.f.sh = sh
        self.assertEqual(P.clean(self.f, ask=lambda _: ""), [])
        self.assertFalse(any(c.startswith("rm") for c in self.f.log))
        self.assertFalse(any("trim-caches" in c for c in self.f.log))  # живых не трогаем
        P.clean(self.f, ask=lambda _: "УДАЛИТЬ", cache=True)
        self.assertTrue(any("trim-caches" in c for c in self.f.log))
        self.assertEqual(sorted(c for c in self.f.log if c.startswith("rm")),
                         ["rm -rf /sdcard/Android/data/com.gone.app", "rm -rf /sdcard/Android/obb/com.gone.app"])

    def test_lost_journal(self):
        P.disable(self.f, ["com.x.bloat"], UAD)
        shutil.rmtree(P.HOME)  # стёрли папку на компьютере: выручает копия на телефоне
        self.assertEqual(P.restore(self.f), [])
        self.assertEqual(self.f.off, set())
        P.disable(self.f, ["com.x.bloat"], UAD)
        shutil.rmtree(P.HOME)
        self.f.copy = ""  # нет нигде: не врём, что всё хорошо
        for call in (lambda: P.restore(self.f), lambda: P.check(self.f, UAD, False)):
            with self.assertRaises(P.Stop):
                call()
        self.f.off.add("com.x.expert")  # отключил сам владелец
        P.repair(self.f, {"g": {"packages": ["com.x.bloat", "com.no"]}})
        self.assertEqual(P.load_journal(self.f)["disabled"], ["com.x.bloat"])
        self.assertEqual(P.restore(self.f), [])
        self.assertEqual(self.f.off, {"com.x.expert"})

    def test_check_fix(self):
        P.disable(self.f, ["com.x.bloat"], UAD)
        self.f.off.clear()  # «обновление прошивки»
        P.check(self.f, UAD, True)
        self.assertEqual(self.f.off, {"com.x.bloat"})


if __name__ == "__main__":
    unittest.main()
