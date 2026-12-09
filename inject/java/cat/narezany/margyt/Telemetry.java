package cat.narezany.margyt;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Blocks TikTok's own analytics, behavioral event logging (AppLog V3),
 * APM performance/SLA reporting (MonitorTool / ApmAgentServiceImpl),
 * and AppLog broadcast collection without touching device registration,
 * login, feeds, or direct messages.
 */
public final class Telemetry {

    private Telemetry() {}

    static final String KEY = "block_telemetry";
    private static final AtomicLong BLOCKED = new AtomicLong(0L);
    private static volatile Boolean cached;

    public static boolean isEnabled() {
        Boolean hit = cached;
        if (hit != null) return hit.booleanValue();
        try {
            Context context = Margy.context();
            if (context == null) return true;
            SharedPreferences prefs = context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE);
            boolean on = prefs.getBoolean(KEY, true);
            cached = Boolean.valueOf(on);
            return on;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(boolean on) {
        cached = Boolean.valueOf(on);
        try {
            Context context = Margy.context();
            if (context != null) {
                context.getSharedPreferences(Margy.PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY, on).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called directly from bytecode hooks on TikTok's AppLog / APM / Collector methods. */
    public static boolean block() {
        if (!isEnabled()) return false;
        BLOCKED.incrementAndGet();
        return true;
    }

    public static long blockedCount() {
        return BLOCKED.get();
    }
}
