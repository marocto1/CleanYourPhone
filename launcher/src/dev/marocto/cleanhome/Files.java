package dev.marocto.cleanhome;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.SparseArray;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

/** Свои картинки, видео, шрифты и темы. Файл выбирает хозяин в системном окне, доступ ко всей галерее не нужен. */
final class Files {
    interface Got { void on(int result, Intent d); } interface Out { void write(OutputStream o) throws IOException; }
    private final Home h; private final SparseArray<Got> waits = new SparseArray<>(); private int next = 200; Files(Home h) { this.h = h; }
    void wait(Intent i, Got g) { int c = next++; waits.put(c, g); try { h.startActivityForResult(i, c); } catch (RuntimeException e) { waits.remove(c); h.toast(R.string.no_picker); } }
    void result(int code, int r, Intent d) { Got g = waits.get(code); waits.remove(code); if (g != null) g.on(r, d); }

    static void copy(InputStream i, OutputStream o, long max) throws IOException { byte[] b = new byte[65536]; long all = 0; for (int n; (n = i.read(b)) > 0; ) { all += n; if (all > max) throw new IOException("big"); o.write(b, 0, n); } }
    static byte[] bytes(InputStream i, long max) throws IOException { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); try { copy(i, o, max); } finally { i.close(); } return o.toByteArray(); }
    static String text(File f) { try { return new String(bytes(new FileInputStream(f), 32 << 20), "UTF-8"); } catch (IOException e) { return null; } }
    static void wipe(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) wipe(x); f.delete(); }
    static String hash(File f) { try (InputStream i = new FileInputStream(f)) { MessageDigest m = MessageDigest.getInstance("SHA-1"); byte[] b = new byte[65536]; for (int n; (n = i.read(b)) > 0; ) m.update(b, 0, n); StringBuilder s = new StringBuilder(); byte[] d = m.digest(); for (int n = 0; n < 5; n++) s.append(String.format("%02x", d[n])); return s.toString(); } catch (Exception e) { return "0"; } }
    /** Тип по содержимому, а не по имени. */
    static String kind(File f) {
        byte[] b = new byte[16]; try (InputStream i = new FileInputStream(f)) { if (i.read(b) < 12) return ""; } catch (IOException e) { return ""; } String s = new String(b, 0, 16, java.nio.charset.StandardCharsets.ISO_8859_1);
        if (s.startsWith("\u0089PNG")) return "png"; if (s.startsWith("\u00ff\u00d8")) return "jpg"; if (s.startsWith("GIF8")) return "gif"; if (s.startsWith("RIFF")) return s.startsWith("WEBP", 8) ? "webp" : s.startsWith("WAVE", 8) ? "wav" : ""; if (s.startsWith("ftyp", 4)) { String m = s.substring(8, 12); return m.equals("heic") || m.equals("mif1") || m.equals("heix") ? "heic" : m.equals("avif") ? "avif" : m.startsWith("M4A") ? "m4a" : "mp4"; } if (s.startsWith("\u001aE\u00df\u00a3")) return "webm"; if (s.startsWith("OggS")) return "ogg"; if (s.startsWith("ID3") || (b[0] & 255) == 255 && (b[1] & 0xE0) == 0xE0) return "mp3"; if (s.startsWith("\0\1\0\0") || s.startsWith("true")) return "ttf"; if (s.startsWith("OTTO")) return "otf"; if (s.startsWith("ttcf")) return "ttc"; if (s.startsWith("PK")) return "zip"; return "";
    }
    static String folder(String kind) { switch (kind) { case "png": case "jpg": case "gif": case "webp": case "heic": case "avif": return "images"; case "mp4": case "webm": return "video"; case "ttf": case "otf": return "fonts"; case "ogg": case "mp3": case "wav": case "m4a": return "sounds"; default: return ""; } }

    /** what: images, video, fonts, sounds. Возвращает путь внутри папки тем. */
    void pick(String what, Ui.Str done) {
        Intent i; boolean pic = what.equals("images"), vid = what.equals("video"); if (Build.VERSION.SDK_INT >= 33 && (pic || vid)) { i = new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES); if (vid) i.setType("video/*"); else i.setType("image/*"); } else i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pic ? "image/*" : vid ? "video/*" : what.equals("sounds") ? "audio/*" : "*/*");
        if (vid && Build.VERSION.SDK_INT < 33) i.setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"video/*", "image/gif", "image/webp"}); wait(i, (r, d) -> { if (r == Activity.RESULT_OK && d != null && d.getData() != null) take(d.getData(), what, done); });
    }
    void take(Uri u, String what, Ui.Str done) {
        h.toast(R.string.copying); new Thread(() -> {
            String res = null; int bad = R.string.file_bad; File t = new File(h.getCacheDir(), "take" + System.nanoTime()); try (InputStream i = h.getContentResolver().openInputStream(u); OutputStream o = new FileOutputStream(t)) { copy(i, o, 300L << 20); } catch (Exception e) { bad = R.string.file_big; }
            String k = kind(t), dir = folder(k); boolean ok = dir.equals(what) || what.equals("video") && (k.equals("gif") || k.equals("webp")); if (ok) { String n = dir + "/" + hash(t) + "." + k; File to = Home.file(n); if (to.exists() || t.renameTo(to)) res = n; } t.delete(); final String f = res; final int why = bad;
            Home.ui.post(() -> { if (f == null) h.toast(why); else if (f.startsWith("video/")) weigh(f, done); else done.on(f); });
        }, "take").start();
    }
    /** Проверить видео до того, как ставить его фоном. */
    private void weigh(String f, Ui.Str done) { new Thread(() -> { int[] v = Video.check(Home.file(f).getPath()); Home.ui.post(() -> { if (v == null || v[2] == 0) { Home.file(f).delete(); h.toast(R.string.video_no); return; } long px = (long) v[0] * v[1], screen = (long) h.desk.W * h.desk.H; if (px > screen * 2.2 || h.gfx.level == 0) Ui.ask(h, h.getString(R.string.video_heavy), h.getString(R.string.video_heavy_why, v[0] + "×" + v[1], h.desk.W + "×" + h.desk.H), h.getString(R.string.video_anyway), false, () -> done.on(f)); else done.on(f); }); }, "video").start(); }

    /** Сохранить файл туда, куда укажет хозяин. */
    void save(String name, String mime, Out o) { wait(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE, name), (r, d) -> { if (r != Activity.RESULT_OK || d == null || d.getData() == null) return; new Thread(() -> { boolean ok; try (OutputStream s = h.getContentResolver().openOutputStream(d.getData())) { o.write(s); ok = true; } catch (Exception e) { ok = false; } final boolean k = ok; Home.ui.post(() -> h.toast(k ? R.string.saved : R.string.save_no)); }, "save").start(); }); }
    void document(DocGot g) { wait(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), (r, d) -> { if (r == Activity.RESULT_OK && d != null && d.getData() != null) g.on(d.getData()); }); } interface DocGot { void on(Uri u); }
    void share(File f, String mime, String text) { Intent i = new Intent(Intent.ACTION_SEND).setType(mime); if (f != null) { Uri u = Uri.parse("content://" + h.getPackageName() + ".give/" + Uri.encode(f.getName())); i.putExtra(Intent.EXTRA_STREAM, u).setClipData(android.content.ClipData.newRawUri("", u)); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); } if (text != null) i.putExtra(Intent.EXTRA_TEXT, text); try { h.startActivity(Intent.createChooser(i, null)); } catch (RuntimeException e) { h.toast(R.string.app_no); } }
    void copyText(String s) { ((android.content.ClipboardManager) h.getSystemService(Activity.CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("CleanHome", s)); if (Build.VERSION.SDK_INT < 33) h.toast(R.string.copied); }
    String paste() { android.content.ClipData c = ((android.content.ClipboardManager) h.getSystemService(Activity.CLIPBOARD_SERVICE)).getPrimaryClip(); return c == null || c.getItemCount() == 0 ? "" : String.valueOf(c.getItemAt(0).coerceToText(h)); }
}
