package dev.marocto.cleanhome;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Вход для помощника на компьютере. Нужно право DUMP: оно есть у adb и нет у обычных приложений. */
public final class Tool extends ContentProvider {
    private void guard() { getContext().enforceCallingPermission(Manifest.permission.DUMP, "CleanHome"); }
    private File in() { return new File(getContext().getCacheDir(), "in.cleantheme"); }
    private interface Job<T> { T on(Home h) throws Exception; }
    private static Object loose(String s) { if (s.equals("true") || s.equals("false")) return s.equals("true"); try { return Double.valueOf(s); } catch (NumberFormatException e) { return s; } }
    private static <T> T ui(Job<T> j) throws Exception { Home h = Home.it; if (h == null || h.desk == null || h.desk.W == 0) throw new IOException("Open CleanHome on the phone first"); FutureTask<T> f = new FutureTask<>(() -> j.on(h)); Home.ui.post(f); try { return f.get(20, TimeUnit.SECONDS); } catch (java.util.concurrent.ExecutionException e) { throw e.getCause() instanceof Exception ? (Exception) e.getCause() : e; } }

    /** Сколько тем сейчас пишется: установка ждёт, пока файл дойдёт целиком. */
    private final java.util.concurrent.atomic.AtomicInteger writing = new java.util.concurrent.atomic.AtomicInteger();
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        guard(); String n = String.valueOf(u.getLastPathSegment()); try {
            if (n.equals("theme") && mode.startsWith("w")) { writing.incrementAndGet(); try { return ParcelFileDescriptor.open(in(), ParcelFileDescriptor.MODE_WRITE_ONLY | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE, Home.ui, e -> writing.decrementAndGet()); } catch (IOException e) { writing.decrementAndGet(); throw e; } } if (!mode.equals("r")) throw new FileNotFoundException(n); File f = new File(getContext().getCacheDir(), "tool.out");
            if (n.equals("theme") || n.equals("full")) { Object[] r = ui(h -> { Map<String, Object> m = h.themes.out(n.equals("full")); return new Object[]{h, m, Mini.now(h, 540)}; }); @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) r[1]; try (FileOutputStream o = new FileOutputStream(f)) { ((Home) r[0]).themes.zip(o, m, (Bitmap) r[2]); } }
            else if (n.equals("shot")) { Bitmap b = ui(h -> Mini.now(h, h.desk.W)); if (b == null) throw new IOException("no picture"); try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } } else throw new FileNotFoundException(n);
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (FileNotFoundException e) { throw e; } catch (Exception e) { throw new FileNotFoundException(String.valueOf(e.getMessage())); }
    }
    @Override public Bundle call(String method, String arg, Bundle x) {
        guard(); Bundle b = new Bundle(); try {
            switch (method) {
                case "info": b.putString("json", Json.write(ui(h -> passport(h, false)))); break;
                case "undo": ui(h -> { if (h.locked()) throw new IOException(h.getString(R.string.locked)); if (!h.model.undoable()) throw new IOException(h.getString(R.string.undo_none)); h.undo(false); return null; }); break;
                case "install": { for (int i = 0; writing.get() > 0 && i < 600; i++) android.os.SystemClock.sleep(50); File f = in(); if (!f.isFile() && Build.VERSION.SDK_INT < 28) f = new File(getContext().getExternalFilesDir(null), "in.cleantheme"); final Home at = Home.it; if (at == null) throw new IOException("Open CleanHome on the phone first"); Themes.Pack p; try (FileInputStream i = new FileInputStream(f)) { p = at.themes.open(i); } catch (Themes.Bad e) { throw new IOException(Home.words().getString(e.why)); } final int parts = arg == null || arg.isEmpty() ? Themes.LOOK : Integer.parseInt(arg); StringBuilder s = new StringBuilder(); for (String n : p.notes) s.append(n).append('\n'); ui(h -> { if (h.locked()) throw new IOException(h.getString(R.string.locked)); h.closeAll(); h.themes.install(p, parts); return null; }); f.delete(); b.putString("notes", s.toString()); break; }
                case "set": { int c = arg == null ? -1 : arg.indexOf('='); int k = c < 0 ? -1 : Cfg.index(arg.substring(0, c)); if (k < 0) throw new IOException("no such setting"); Object v = Cfg.clean(k, loose(arg.substring(c + 1))); if (v == null) throw new IOException("bad value"); ui(h -> { if (h.locked()) throw new IOException(h.getString(R.string.locked)); h.before("tool"); h.set(h.cfg.root, k, v); return null; }); break; }
                case "act": ui(h -> { h.act(arg, null); return null; }); break;
                case "test": { Object r = Class.forName("dev.marocto.cleanhome.SelfTest").getMethod("run", String.class).invoke(null, arg == null ? "" : arg); b.putString("result", String.valueOf(r)); break; }
                default: throw new IOException("no such command");
            }
            b.putBoolean("ok", true);
        } catch (Exception e) { Throwable t = e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null ? e.getCause() : e; b.putBoolean("ok", false); b.putString("error", String.valueOf(t.getMessage() == null ? t : t.getMessage())); android.util.Log.w(Home.LOG, "tool " + method, t); } return b;
    }
    /** Паспорт телефона для помощника: размеры и силы. Модель только с согласия хозяина. */
    static Map<String, Object> passport(Home h, boolean model) {
        Map<String, Object> m = new LinkedHashMap<>(); float d = Look.dp; m.put("width_dp", Math.round(h.desk.W / d)); m.put("height_dp", Math.round(h.desk.H / d)); m.put("width_px", h.desk.W); m.put("height_px", h.desk.H); m.put("top_dp", Math.round(h.desk.inT / d)); m.put("bottom_dp", Math.round(h.desk.inB / d)); m.put("android", Build.VERSION.SDK_INT); m.put("ram_gb", Math.round(h.gfx.ram / 1.074e9f)); m.put("hz", Math.round(h.gfx.max)); m.put("level", S.ENUMS[Cfg.ENUM[S.gfx_level]][h.gfx.level + 2]); m.put("format", Model.FORMAT); if (model) m.put("model", Build.MODEL); return m;
    }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { guard(); return null; } @Override public String getType(Uri u) { return "application/octet-stream"; } @Override public Uri insert(Uri u, ContentValues v) { guard(); return null; } @Override public int delete(Uri u, String s, String[] a) { guard(); return 0; } @Override public int update(Uri u, ContentValues v, String s, String[] a) { guard(); return 0; }
}
