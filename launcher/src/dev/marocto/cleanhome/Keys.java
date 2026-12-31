package dev.marocto.cleanhome;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** Специальные возможности: только чтобы погасить экран и открыть шторку по жесту. События не читает. */
public final class Keys extends AccessibilityService {
    static Keys it;
    @Override protected void onServiceConnected() { it = this; } @Override public void onDestroy() { it = null; super.onDestroy(); } @Override public void onAccessibilityEvent(AccessibilityEvent e) { } @Override public void onInterrupt() { }
    static boolean on() { return it != null; }
    static boolean press(int action) { return it != null && it.performGlobalAction(action); }
}
