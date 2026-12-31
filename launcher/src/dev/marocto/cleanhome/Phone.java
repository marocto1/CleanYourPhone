package dev.marocto.cleanhome;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** Что происходит с телефоном: заряд, наклон, наушники, музыка, уведомления. Слушает, только пока стол на экране. */
final class Phone implements SensorEventListener {
    private final Home h; int battery = 100; boolean charging, saving, hot, headphones, wifi, playing; float tx, ty; String title = "", artist = ""; Bitmap art; int c1 = 0xFF303038; private boolean on, known, tilt; private float bx, by; private MediaController media; private long memAt; private float mem;
    private final MediaController.Callback song = new MediaController.Callback() { @Override public void onMetadataChanged(MediaMetadata m) { read(); } @Override public void onPlaybackStateChanged(PlaybackState s) { read(); } @Override public void onSessionDestroyed() { music(); } };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = l -> pick(l); private Object heat;
    private final BroadcastReceiver ear = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction(); if (Intent.ACTION_BATTERY_CHANGED.equals(a)) battery(i); else if (PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(a)) { saving = power().isPowerSaveMode(); h.gfx.calm(); h.back.resume(); sensors(); } else if (Intent.ACTION_HEADSET_PLUG.equals(a)) { headphones = i.getIntExtra("state", 0) == 1 || ears(); h.rules.check(); }
        else { if (Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_TIME_TICK.equals(a)) { wifi = net(); h.minute(); } } } };
    Phone(Home h) { this.h = h; }
    private PowerManager power() { return (PowerManager) h.getApplicationContext().getSystemService(Context.POWER_SERVICE); }

    void start() {
        if (on) return; on = true; IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED); for (String s : new String[]{PowerManager.ACTION_POWER_SAVE_MODE_CHANGED, Intent.ACTION_HEADSET_PLUG, Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED}) f.addAction(s); h.registerReceiver(ear, f);
        saving = power().isPowerSaveMode(); headphones = ears(); wifi = net(); if (Build.VERSION.SDK_INT >= 29) { PowerManager.OnThermalStatusChangedListener l = s -> { Home x = Home.it; if (x != null && x.phone != null) x.phone.heat(s >= PowerManager.THERMAL_STATUS_MODERATE); }; heat = l; try { power().addThermalStatusListener(l); } catch (RuntimeException e) { heat = null; } } music(); sensors();
    }
    private void heat(boolean x) { if (on && x != hot) { hot = x; h.gfx.calm(); h.back.resume(); } }
    void stop() { if (!on) return; on = false; h.unregisterReceiver(ear); if (Build.VERSION.SDK_INT >= 29 && heat != null) power().removeThermalStatusListener((PowerManager.OnThermalStatusChangedListener) heat); if (tilt) { ((SensorManager) h.getSystemService(Context.SENSOR_SERVICE)).unregisterListener(this); tilt = false; } if (media != null) { media.unregisterCallback(song); media = null; } try { sessionsOf().removeOnActiveSessionsChangedListener(sessions); } catch (RuntimeException e) { } }
    private void battery(Intent i) {
        int b = Math.round(100f * i.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) / Math.max(1, i.getIntExtra(BatteryManager.EXTRA_SCALE, 100))); boolean ch = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0, first = !known, flip = ch != charging, diff = b != battery; battery = b; charging = ch; known = true; if (flip && ch && !first) h.desk.charge(); if (flip || diff) { h.desk.low(); h.desk.refresh(); h.back.media(); h.back.parts(); h.rules.check(); }
    }
    private boolean ears() { AudioManager a = (AudioManager) h.getSystemService(Context.AUDIO_SERVICE); if (Build.VERSION.SDK_INT < 23) return a.isWiredHeadsetOn() || a.isBluetoothA2dpOn(); for (AudioDeviceInfo d : a.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) { int t = d.getType(); if (t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == 22 || t == 26) return true; } return false; }
    @SuppressWarnings("deprecation") private boolean net() { try { ConnectivityManager c = (ConnectivityManager) h.getSystemService(Context.CONNECTIVITY_SERVICE); if (Build.VERSION.SDK_INT >= 23) { NetworkCapabilities n = c.getNetworkCapabilities(c.getActiveNetwork()); return n != null && n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI); } android.net.NetworkInfo n = c.getActiveNetworkInfo(); return n != null && n.getType() == ConnectivityManager.TYPE_WIFI; } catch (RuntimeException e) { return false; } }

    // ---------- наклон ----------
    boolean tilting() { return tilt; }
    void sensors() {
        boolean want = on && h.visible && h.cfg.root.n(S.tilt_power) > 0 && h.gfx.layers() > 1 && !h.calm() && !h.gfx.saver(); if (want == tilt) return; SensorManager m = (SensorManager) h.getSystemService(Context.SENSOR_SERVICE); if (!want) { m.unregisterListener(this); tilt = false; tx = ty = 0; h.desk.tilt(); return; }
        Sensor s = m.getDefaultSensor(Sensor.TYPE_GRAVITY); if (s == null) s = m.getDefaultSensor(Sensor.TYPE_ACCELEROMETER); if (s != null) { tilt = m.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME); bx = 99; }
    }
    @Override public void onSensorChanged(SensorEvent e) { float x = e.values[0] / 9.81f, y = e.values[1] / 9.81f; if (bx == 99) { bx = x; by = y; } bx += (x - bx) * .006f; by += (y - by) * .006f; float nx = Fill.clamp((x - bx) * 2.4f, -1, 1), ny = Fill.clamp((y - by) * 2.4f, -1, 1); aimX += (nx - aimX) * .1f; aimY += (ny - aimY) * .1f; float far = Math.abs(aimX - tx) + Math.abs(aimY - ty); if (far < (swing ? .006f : .03f)) { swing = false; return; } swing = true; tx += (aimX - tx) * .22f; ty += (aimY - ty) * .22f; h.desk.tilt(); }
    /** Датчик шумит и на столе. Слои трогаются только от заметного наклона, иначе экран рисовался бы без остановки. */
    private float aimX, aimY; private boolean swing;
    @Override public void onAccuracyChanged(Sensor s, int a) { }

    // ---------- уведомления ----------
    boolean canNotes() { String s = android.provider.Settings.Secure.getString(h.getContentResolver(), "enabled_notification_listeners"); return s != null && s.contains(h.getPackageName() + "/"); }
    int notes(Model.Item i) { if (!i.is("app") || i.scope.e(S.note_kind) == S.note_off) return 0; int s = i.app.indexOf('/'); String p = s < 0 ? i.app : i.app.substring(0, s); Integer n = Notes.counts.get(p); if (n == null) return 0; for (String x : h.cfg.root.s(S.note_skip).split(",")) if (x.trim().equals(p)) return 0; return n; }
    int notes(List<Model.Item> l) { int n = 0; for (Model.Item i : l) n += notes(i); return n; }

    // ---------- музыка ----------
    private MediaSessionManager sessionsOf() { return (MediaSessionManager) h.getApplicationContext().getSystemService(Context.MEDIA_SESSION_SERVICE); }
    void music() { if (!on || !canNotes()) return; try { ComponentName c = new ComponentName(h, Notes.class); sessionsOf().removeOnActiveSessionsChangedListener(sessions); sessionsOf().addOnActiveSessionsChangedListener(sessions, c); pick(sessionsOf().getActiveSessions(c)); } catch (RuntimeException e) { } }
    private void pick(List<MediaController> l) { MediaController best = null; if (l != null) for (MediaController c : l) if (best == null || c.getPlaybackState() != null && c.getPlaybackState().getState() == PlaybackState.STATE_PLAYING && !(best.getPlaybackState() != null && best.getPlaybackState().getState() == PlaybackState.STATE_PLAYING)) best = c; if (media != null) media.unregisterCallback(song); media = best; if (media != null) media.registerCallback(song); read(); }
    private void read() {
        MediaMetadata m = media == null ? null : media.getMetadata(); String t = m == null ? "" : str(m, MediaMetadata.METADATA_KEY_TITLE); boolean same = t.equals(title) && art != null; title = t; artist = m == null ? "" : str(m, MediaMetadata.METADATA_KEY_ARTIST); playing = media != null && media.getPlaybackState() != null && media.getPlaybackState().getState() == PlaybackState.STATE_PLAYING;
        if (!same) { Bitmap b = m == null ? null : m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART); if (b == null && m != null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART); try { if (b != null) { if (Build.VERSION.SDK_INT >= 26 && b.getConfig() == Bitmap.Config.HARDWARE) b = b.copy(Bitmap.Config.ARGB_8888, false); art = Pics.scale(b, Math.min(512, b.getWidth()), Math.min(512, b.getHeight())); c1 = Pics.colors(art)[0]; } else art = null; } catch (RuntimeException e) { art = null; } } h.desk.refresh();
    }
    private static String str(MediaMetadata m, String k) { CharSequence s = m.getText(k); return s == null ? "" : s.toString(); }
    void key(int part) {
        if (!canNotes()) { h.askNotes(); return; } if (media == null || part == 3) { if (media != null && media.getSessionActivity() != null) { h.send(media.getSessionActivity()); return; } String a = h.apps.roles.get("music"); if (a != null) h.launch(a, null, null); else h.toast(R.string.music_none); return; } MediaController.TransportControls c = media.getTransportControls(); if (part == 0) c.skipToPrevious(); else if (part == 2) c.skipToNext(); else if (playing) c.pause(); else c.play();
    }

    // ---------- значения и шаблоны ----------
    int tick(String role) { if ("@clock".equals(role) && h.cfg.root.on(S.live_clock)) return (int) (System.currentTimeMillis() / 60000); if ("@calendar".equals(role) && h.cfg.root.on(S.live_calendar)) return Calendar.getInstance().get(Calendar.DAY_OF_YEAR); return 0; }
    float value(int k) {
        Calendar c = Calendar.getInstance(); float hour = (c.get(Calendar.MINUTE) + c.get(Calendar.SECOND) / 60f) / 60, day = (c.get(Calendar.HOUR_OF_DAY) + hour) / 24;
        switch (k) { case S.value_memory: { long t = android.os.SystemClock.uptimeMillis(); if (t - memAt > 4000) { memAt = t; ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) h.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m); mem = 1 - (float) m.availMem / m.totalMem; } return mem; } case S.value_storage: try { StatFs f = new StatFs(Environment.getDataDirectory().getPath()); return 1 - (float) f.getAvailableBytes() / f.getTotalBytes(); } catch (RuntimeException e) { return 0; } case S.value_day: return day; case S.value_hour: return hour; case S.value_week: return ((c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + day) / 7; case S.value_year: return (c.get(Calendar.DAY_OF_YEAR) - 1 + day) / c.getActualMaximum(Calendar.DAY_OF_YEAR); default: return battery / 100f; }
    }
    private static final String[] NAMES = {"battery", "memory", "storage", "day", "hour", "week", "year"}; private static final int[] KINDS = {S.value_charge, S.value_memory, S.value_storage, S.value_day, S.value_hour, S.value_week, S.value_year};
    /** Ближайший будильник словами телефона: «пт 07:30». Нет будильника: пусто. */
    private String alarm() { android.app.AlarmManager m = (android.app.AlarmManager) h.getSystemService(Context.ALARM_SERVICE); android.app.AlarmManager.AlarmClockInfo i = m == null ? null : m.getNextAlarmClock(); if (i == null) return ""; Date d = new Date(i.getTriggerTime()); return new java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(d) + " " + android.text.format.DateFormat.getTimeFormat(h).format(d); }
    /** {time} {date} {alarm} {battery} {song} {artist} и любой шаблон даты: {EEEE}, {d MMMM}. */
    String fill(String t) {
        int a = t.indexOf('{'); if (a < 0) return t; StringBuilder b = new StringBuilder(); int from = 0;
        while (a >= 0) { int z = t.indexOf('}', a); if (z < 0) break; b.append(t, from, a); String n = t.substring(a + 1, z), v = null; if (n.equals("alarm")) v = alarm(); else if (n.equals("time")) v = Elem.time(h, h.cfg.root); else if (n.equals("date")) v = Elem.date(h.cfg.root); else if (n.equals("song")) v = title; else if (n.equals("artist")) v = artist; else if (n.equals("words")) v = Words.time(new Date()); for (int i = 0; i < NAMES.length && v == null; i++) if (NAMES[i].equals(n)) v = String.valueOf(Math.round(value(KINDS[i]) * 100)); b.append(v != null ? v : Elem.format(n, new Date())); from = z + 1; a = t.indexOf('{', from); } return b.append(t.substring(from)).toString();
    }
}
