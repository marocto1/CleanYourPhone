#!/usr/bin/env python3
"""Сборка CleanHome без Gradle: таблицы -> код -> APK. Нужны JDK 17 и Android SDK (платформа 35+ и build-tools)."""
import argparse, os, re, shutil, subprocess, sys, zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent
sys.path.insert(0, str(ROOT / 'tools'))
import gen

def newest(folder, need):
    have = [p for p in folder.glob('*') if (p / need).exists()] if folder.exists() else []
    return max(have, key=lambda p: [int(x) for x in re.findall(r'\d+', p.name)]) if have else None

def find_sdk(given):
    for s in (given, os.environ.get('ANDROID_HOME'), os.environ.get('ANDROID_SDK_ROOT'), os.path.expandvars(r'%LOCALAPPDATA%\Android\Sdk')):
        if s and newest(Path(s) / 'platforms', 'android.jar') and newest(Path(s) / 'build-tools', 'zipalign.exe' if os.name == 'nt' else 'zipalign'):
            return Path(s)
    sys.exit('Не нашёл Android SDK. Укажи папку: python build.py --sdk ПУТЬ')

def run(*cmd):
    r = subprocess.run([str(c) for c in cmd], capture_output=True, text=True, encoding='utf-8', errors='replace')
    if r.returncode: sys.exit((r.stdout + r.stderr)[-6000:])
    return r.stdout + r.stderr

def main():
    a = argparse.ArgumentParser()
    a.add_argument('--sdk'); a.add_argument('--out', default=str(ROOT / 'build')); a.add_argument('--key', default=str(ROOT.parent / 'key'))
    a.add_argument('--code', type=int); a.add_argument('--gen-only', action='store_true'); a.add_argument('--test', action='store_true', help='добавить самопроверку настроек')
    o = a.parse_args()
    out = Path(o.out); out.mkdir(parents=True, exist_ok=True)
    g = out / 'gen'; shutil.rmtree(g, ignore_errors=True)
    gen.main(ROOT, g)
    if o.gen_only: return
    sdk = find_sdk(o.sdk); bt = newest(sdk / 'build-tools', 'lib/d8.jar'); jar = newest(sdk / 'platforms', 'android.jar') / 'android.jar'
    exe = '.exe' if os.name == 'nt' else ''
    java = Path(os.environ['JAVA_HOME']) / 'bin' if os.environ.get('JAVA_HOME') else Path(shutil.which('javac')).parent
    aapt = bt / ('aapt2' + exe)
    def compiled(src, name):
        z = out / name; run(aapt, 'compile', '--dir', src, '-o', z); return z
    with ThreadPoolExecutor() as ex:
        res = list(ex.map(lambda t: compiled(*t), [(ROOT / 'res', 'res.zip'), (g / 'res', 'res2.zip')]))
    link = [aapt, 'link', '-I', jar, '--manifest', ROOT / 'AndroidManifest.xml', '--java', g / 'src', '-A', ROOT / 'assets', '-A', g / 'assets', '-o', out / 'base.apk', '--auto-add-overlay']
    if o.code: link += ['--version-code', str(o.code), '--replace-version']
    run(*link, *res)
    cls = out / 'classes'; shutil.rmtree(cls, ignore_errors=True); cls.mkdir()
    files = [str(p) for d in (ROOT / 'src', g / 'src') for p in d.rglob('*.java')] + ([str(ROOT / 'test/SelfTest.java')] if o.test else [])
    (out / 'files.txt').write_text('\n'.join('"' + f.replace('\\', '/') + '"' for f in files), 'utf-8')
    msg = run(java / ('javac' + exe), '-encoding', 'UTF-8', '-source', '8', '-target', '8', '-nowarn', '-Xlint:-options', '-bootclasspath',
        str(jar) + os.pathsep + str(bt / 'core-lambda-stubs.jar'), '-d', cls, '@' + str(out / 'files.txt'))
    with zipfile.ZipFile(out / 'classes.jar', 'w') as z:
        for p in cls.rglob('*.class'): z.write(p, p.relative_to(cls).as_posix())
    run(java / ('java' + exe), '-cp', bt / 'lib/d8.jar', 'com.android.tools.r8.D8', '--release', '--min-api', '21', '--lib', jar, '--output', out, out / 'classes.jar')
    with zipfile.ZipFile(out / 'base.apk', 'a', zipfile.ZIP_DEFLATED) as z: z.write(out / 'classes.dex', 'classes.dex')
    run(bt / ('zipalign' + exe), '-f', '-p', '4', out / 'base.apk', out / 'aligned.apk')
    key = Path(o.key) / 'cleanhome.jks'; pw = Path(o.key) / 'password.txt'
    if not key.exists():
        key.parent.mkdir(parents=True, exist_ok=True)
        import secrets
        pw.write_text(secrets.token_urlsafe(18), 'ascii')
        run(java / ('keytool' + exe), '-genkeypair', '-keystore', key, '-storepass:file', pw, '-alias', 'cleanhome', '-keyalg', 'RSA', '-keysize', '4096', '-validity', '20000', '-dname', 'CN=CleanHome')
    apk = out / 'CleanHome.apk'
    run(java / ('java' + exe), '-jar', bt / 'lib/apksigner.jar', 'sign', '--ks', key, '--ks-pass', 'file:' + str(pw), '--out', apk, out / 'aligned.apk')
    print(f'Готово{" (с самопроверкой)" if o.test else ""}: {apk} ({apk.stat().st_size // 1024} КБ)', [l for l in msg.splitlines() if 'warning' in l][:3] or '')

if __name__ == '__main__': main()
