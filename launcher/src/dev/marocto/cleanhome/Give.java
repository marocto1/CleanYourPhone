package dev.marocto.cleanhome;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Отдаёт в «Поделиться» один файл из папки out. Читать может только тот, кого выбрал хозяин. */
public final class Give extends ContentProvider {
    private File file(Uri u) throws FileNotFoundException { String n = u.getLastPathSegment(); File f = new File(new File(getContext().getCacheDir(), "out"), n == null ? "" : new File(n).getName()); if (!f.isFile()) throw new FileNotFoundException(); return f; }
    @Override public boolean onCreate() { return true; }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException { if (!mode.equals("r")) throw new FileNotFoundException(); return ParcelFileDescriptor.open(file(u), ParcelFileDescriptor.MODE_READ_ONLY); }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { try { File f = file(u); MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}); c.addRow(new Object[]{f.getName(), f.length()}); return c; } catch (FileNotFoundException e) { return null; } }
    @Override public String getType(Uri u) { return "application/octet-stream"; } @Override public Uri insert(Uri u, ContentValues v) { return null; } @Override public int delete(Uri u, String s, String[] a) { return 0; } @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
