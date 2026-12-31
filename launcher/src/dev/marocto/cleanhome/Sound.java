package dev.marocto.cleanhome;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import java.util.HashMap;
import java.util.Map;

/** Короткие звуки касаний. Выключены: ничего не загружено. Беззвучный режим уважается. */
final class Sound {
    private final Home h; private SoundPool pool; private final Map<String, Integer> ids = new HashMap<>(); Sound(Home h) { this.h = h; }
    void refresh() { if (!h.cfg.root.on(S.sound_on)) { if (pool != null) { pool.release(); pool = null; ids.clear(); } return; } if (pool == null) pool = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build(); for (int k : new int[]{S.sound_tap, S.sound_page, S.sound_folder, S.sound_launch}) load(k); }
    private String name(int k) { int file = k == S.sound_tap ? S.sound_tapfile : k == S.sound_page ? S.sound_pagefile : k == S.sound_folder ? S.sound_folderfile : S.sound_launchfile; String f = h.cfg.root.s(file); return !f.isEmpty() ? f : S.ENUMS[Cfg.ENUM[k]][1 + h.cfg.root.e(k)]; }
    private int load(int k) { String n = name(k); if (n.equals("none")) return 0; Integer i = ids.get(n); if (i == null) { int id = 0; try { id = n.startsWith("sounds/") ? pool.load(Home.file(n).getPath(), 1) : pool.load(h, h.getResources().getIdentifier("s_" + n, "raw", h.getPackageName()), 1); } catch (RuntimeException e) { } ids.put(n, i = id); } return i; }
    void play(int k) { if (pool == null) return; AudioManager a = (AudioManager) h.getSystemService(Context.AUDIO_SERVICE); if (a.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) return; int id = load(k); float v = h.cfg.root.n(S.sound_volume) / 100; if (id != 0) pool.play(id, v, v, 1, 0, 1); }
}
