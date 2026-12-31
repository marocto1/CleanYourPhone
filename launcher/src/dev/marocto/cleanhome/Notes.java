package dev.marocto.cleanhome;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.HashMap;
import java.util.Map;

/** Сколько уведомлений у каждого приложения. Тексты не читаются и не хранятся. */
public final class Notes extends NotificationListenerService {
    static volatile Map<String, Integer> counts = new HashMap<>();
    @Override public void onListenerConnected() { count(); Home.ui.post(() -> { if (Home.it != null) Home.it.phone.music(); }); }
    @Override public void onListenerDisconnected() { counts = new HashMap<>(); tell(); }
    @Override public void onNotificationPosted(StatusBarNotification n) { count(); } @Override public void onNotificationRemoved(StatusBarNotification n) { count(); }
    private void count() { Map<String, Integer> m = new HashMap<>(); try { for (StatusBarNotification n : getActiveNotifications()) { if (n.isOngoing() || (n.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue; Integer k = m.get(n.getPackageName()); m.put(n.getPackageName(), (k == null ? 0 : k) + Math.max(1, n.getNotification().number > 0 && n.getNotification().number < 100 ? n.getNotification().number : 1)); } } catch (RuntimeException e) { return; } if (!m.equals(counts)) { counts = m; tell(); } }
    private static void tell() { Home.ui.post(() -> { if (Home.it != null && Home.it.visible) Home.it.desk.notes(); }); }
}
