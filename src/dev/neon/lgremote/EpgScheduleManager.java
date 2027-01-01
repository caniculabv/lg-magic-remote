package dev.neon.lgremote;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Persists two-phase EPG auto-wake schedules (START + optional END) and arms Doze-safe exact alarms. */
public final class EpgScheduleManager {
    private static final String TAG = "LGRemote";
    private static final String PREFS_NAME = "lg_remote_prefs";
    private static final String PREF_SCHEDULES = "epg_scheduled_watches_v1";

    public static final String ACTION_WAKE_WATCH = "dev.neon.lgremote.ACTION_EPG_WAKE_WATCH";
    public static final String ACTION_SCHEDULES_CHANGED = "dev.neon.lgremote.ACTION_EPG_SCHEDULES_CHANGED";
    public static final String EXTRA_SCHEDULE_ID = "schedule_id";
    public static final String EXTRA_PHASE = "phase";

    public static final String PHASE_START = "START";
    public static final String PHASE_END = "END";

    public static final String END_NONE = "NONE";
    public static final String END_SCREEN_OFF = "SCREEN_OFF";
    public static final String END_POWER_OFF = "POWER_OFF";

    /** Wake TV 45s before programme start to cover LG webOS standby boot + SSAP handshake. */
    public static final long LEAD_TIME_MS = 45_000L;
    private static final long MIN_TRIGGER_DELAY_MS = 3_000L;
    private static final long EXPIRED_GRACE_MS = 5L * 60_000L;

    private static final Object LOCK = new Object();

    private EpgScheduleManager() {}

    public static final class ScheduledWatch {
        public final String id;
        public final String channelId;
        public final String channelNumber;
        public final String channelName;
        public final String programmeTitle;
        public final long startMs;
        public final long endMs;
        public final long startTriggerAtMs;
        public final String endAction;
        public final long endTriggerAtMs;
        public final boolean startExecuted;

        public ScheduledWatch(String id, String channelId, String channelNumber, String channelName,
                              String programmeTitle, long startMs, long endMs, long startTriggerAtMs,
                              String endAction, long endTriggerAtMs, boolean startExecuted) {
            this.id = id != null ? id : "";
            this.channelId = channelId != null ? channelId : "";
            this.channelNumber = channelNumber != null ? channelNumber : "";
            this.channelName = channelName != null ? channelName : "";
            this.programmeTitle = programmeTitle != null ? programmeTitle : "";
            this.startMs = startMs;
            this.endMs = endMs;
            this.startTriggerAtMs = startTriggerAtMs;
            String normalizedEnd = normalizeEndAction(endAction);
            if (!END_NONE.equals(normalizedEnd) && endMs <= startMs) {
                normalizedEnd = END_NONE;
            }
            this.endAction = normalizedEnd;
            this.endTriggerAtMs = END_NONE.equals(normalizedEnd) ? 0L : (endTriggerAtMs > 0L ? endTriggerAtMs : endMs);
            this.startExecuted = startExecuted;
        }

        public static ScheduledWatch create(String channelId, String channelNumber, String channelName,
                                            String programmeTitle, long startMs, long endMs, String endAction) {
            String safeId = makeId(channelId, channelName, startMs);
            long startTrigger = computeStartTriggerAtMs(startMs);
            String normEnd = normalizeEndAction(endAction);
            long endTrigger = (!END_NONE.equals(normEnd) && endMs > startMs) ? endMs : 0L;
            return new ScheduledWatch(safeId, channelId, channelNumber, channelName,
                    programmeTitle, startMs, endMs, startTrigger, normEnd, endTrigger, false);
        }

        public static ScheduledWatch create(String channelId, String channelNumber, String channelName,
                                            String programmeTitle, long startMs, long endMs) {
            return create(channelId, channelNumber, channelName, programmeTitle, startMs, endMs, END_NONE);
        }

        public ScheduledWatch withEndAction(String newEndAction) {
            String normEnd = normalizeEndAction(newEndAction);
            long endTrigger = (!END_NONE.equals(normEnd) && endMs > startMs) ? endMs : 0L;
            return new ScheduledWatch(id, channelId, channelNumber, channelName,
                    programmeTitle, startMs, endMs, startTriggerAtMs, normEnd, endTrigger, startExecuted);
        }

        public ScheduledWatch withStartExecuted(boolean executed) {
            return new ScheduledWatch(id, channelId, channelNumber, channelName,
                    programmeTitle, startMs, endMs, startTriggerAtMs, endAction, endTriggerAtMs, executed);
        }

        public boolean hasEndAction() {
            return !END_NONE.equals(endAction) && endTriggerAtMs > startMs;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("channelId", channelId);
                o.put("channelNumber", channelNumber);
                o.put("channelName", channelName);
                o.put("programmeTitle", programmeTitle);
                o.put("startMs", startMs);
                o.put("endMs", endMs);
                o.put("startTriggerAtMs", startTriggerAtMs);
                o.put("endAction", endAction);
                o.put("endTriggerAtMs", endTriggerAtMs);
                o.put("startExecuted", startExecuted);
            } catch (Exception ignored) {}
            return o;
        }

        public static ScheduledWatch fromJson(JSONObject o) {
            if (o == null) return null;
            String id = o.optString("id", "").trim();
            long startMs = o.optLong("startMs", 0L);
            if (id.isEmpty() || startMs <= 0L) return null;
            long endMs = o.optLong("endMs", 0L);
            long startTriggerAtMs = o.optLong("startTriggerAtMs", o.optLong("triggerAtMs", 0L));
            if (startTriggerAtMs <= 0L) startTriggerAtMs = computeStartTriggerAtMs(startMs);
            String endAction = normalizeEndAction(o.optString("endAction", END_NONE));
            long endTriggerAtMs = o.optLong("endTriggerAtMs", (!END_NONE.equals(endAction) && endMs > startMs) ? endMs : 0L);
            boolean startExecuted = o.optBoolean("startExecuted", false);
            return new ScheduledWatch(
                    id,
                    o.optString("channelId", ""),
                    o.optString("channelNumber", ""),
                    o.optString("channelName", ""),
                    o.optString("programmeTitle", ""),
                    startMs,
                    endMs,
                    startTriggerAtMs,
                    endAction,
                    endTriggerAtMs,
                    startExecuted);
        }
    }

    public static String normalizeEndAction(String endAction) {
        if (END_POWER_OFF.equals(endAction)) return END_POWER_OFF;
        if (END_SCREEN_OFF.equals(endAction)) return END_SCREEN_OFF;
        return END_NONE;
    }

    public static String makeId(String channelId, String channelName, long startMs) {
        String key = (channelId != null && !channelId.trim().isEmpty())
                ? channelId.trim()
                : (channelName != null ? channelName.trim() : "ch");
        return key + "_" + startMs;
    }

    public static String makeId(String channelId, long startMs) {
        return makeId(channelId, "", startMs);
    }

    public static long computeStartTriggerAtMs(long startMs) {
        return Math.max(System.currentTimeMillis() + MIN_TRIGGER_DELAY_MS, startMs - LEAD_TIME_MS);
    }

    public static boolean canScheduleExactAlarms(Context ctx) {
        if (Build.VERSION.SDK_INT < 31) return true;
        if (ctx == null) return false;
        AlarmManager am = (AlarmManager) ctx.getApplicationContext().getSystemService(Context.ALARM_SERVICE);
        return am != null && am.canScheduleExactAlarms();
    }

    public static boolean schedule(Context ctx, ScheduledWatch watch) {
        if (ctx == null || watch == null || watch.id.isEmpty()) return false;
        Context app = ctx.getApplicationContext();
        long now = System.currentTimeMillis();
        String normEnd = normalizeEndAction(watch.endAction);
        boolean isLiveNow = watch.startMs <= now && watch.endMs > now + 5_000L;
        if (isLiveNow && END_NONE.equals(normEnd)) {
            Log.w(TAG, "Rejecting live end-only schedule without POWER_OFF or SCREEN_OFF: " + watch.id);
            return false;
        }
        boolean startExecuted = watch.startExecuted || isLiveNow;
        long startTrigger = startExecuted ? watch.startTriggerAtMs : computeStartTriggerAtMs(watch.startMs);
        long endTrigger = (!END_NONE.equals(normEnd) && watch.endMs > watch.startMs) ? watch.endMs : 0L;
        ScheduledWatch normalized = new ScheduledWatch(
                watch.id, watch.channelId, watch.channelNumber, watch.channelName,
                watch.programmeTitle, watch.startMs, watch.endMs, startTrigger,
                normEnd, endTrigger, startExecuted);

        synchronized (LOCK) {
            List<ScheduledWatch> list = loadPrunedLocked(app);
            list.removeIf(w -> w.id.equals(normalized.id));
            if (!(normalized.startExecuted && (!normalized.hasEndAction() || normalized.endTriggerAtMs <= now))) {
                list.add(normalized);
                sortLocked(list);
            }
            saveLocked(app, list);
        }

        // Cancel both phases first so stale END alarms are removed when updating to NONE.
        cancelBothAlarms(app, normalized.id);
        boolean exact = true;
        if (!normalized.startExecuted) {
            exact = registerPhaseAlarm(app, normalized, PHASE_START, normalized.startTriggerAtMs);
        }
        if (normalized.hasEndAction() && normalized.endTriggerAtMs > now) {
            boolean endExact = registerPhaseAlarm(app, normalized, PHASE_END, normalized.endTriggerAtMs);
            exact = exact && endExact;
        }
        notifyChanged(app);
        return exact;
    }

    public static void cancel(Context ctx, String id) {
        if (ctx == null || id == null || id.isEmpty()) return;
        Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            List<ScheduledWatch> list = loadPrunedLocked(app);
            boolean removed = list.removeIf(w -> w.id.equals(id));
            if (removed) saveLocked(app, list);
        }
        cancelBothAlarms(app, id);
        notifyChanged(app);
    }

    public static void clearAll(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        List<ScheduledWatch> toCancel;
        synchronized (LOCK) {
            toCancel = loadRawLocked(app);
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit().remove(PREF_SCHEDULES).apply();
        }
        for (ScheduledWatch w : toCancel) {
            cancelBothAlarms(app, w.id);
        }
        notifyChanged(app);
    }

    public static void markStartExecuted(Context ctx, String id) {
        if (ctx == null || id == null || id.isEmpty()) return;
        Context app = ctx.getApplicationContext();
        long now = System.currentTimeMillis();
        ScheduledWatch keepForEnd = null;
        synchronized (LOCK) {
            List<ScheduledWatch> list = loadPrunedLocked(app);
            int idx = -1;
            for (int i = 0; i < list.size(); i++) {
                if (id.equals(list.get(i).id)) {
                    idx = i;
                    break;
                }
            }
            if (idx >= 0) {
                ScheduledWatch current = list.get(idx);
                if (!current.hasEndAction() || current.endTriggerAtMs <= now) {
                    list.remove(idx);
                } else {
                    keepForEnd = current.withStartExecuted(true);
                    list.set(idx, keepForEnd);
                    sortLocked(list);
                }
                saveLocked(app, list);
            }
        }
        cancelPhaseAlarm(app, id, PHASE_START);
        if (keepForEnd == null) {
            cancelPhaseAlarm(app, id, PHASE_END);
        } else {
            registerPhaseAlarm(app, keepForEnd, PHASE_END, keepForEnd.endTriggerAtMs);
        }
        notifyChanged(app);
    }

    public static ScheduledWatch findById(Context ctx, String id) {
        if (ctx == null || id == null || id.isEmpty()) return null;
        Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            List<ScheduledWatch> list = loadPrunedLocked(app);
            for (ScheduledWatch w : list) {
                if (id.equals(w.id)) return w;
            }
        }
        return null;
    }

    public static boolean isScheduled(Context ctx, String channelId, long startMs) {
        return isScheduled(ctx, channelId, "", startMs);
    }

    public static boolean isScheduled(Context ctx, String channelId, String channelName, long startMs) {
        if (ctx == null) return false;
        String id = makeId(channelId, channelName, startMs);
        synchronized (LOCK) {
            List<ScheduledWatch> list = loadPrunedLocked(ctx.getApplicationContext());
            for (ScheduledWatch w : list) {
                if (id.equals(w.id)) return true;
            }
        }
        return false;
    }

    public static List<ScheduledWatch> getActiveSchedules(Context ctx) {
        if (ctx == null) return Collections.emptyList();
        Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            return new ArrayList<>(loadPrunedLocked(app));
        }
    }

    public static void rescheduleAll(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        List<ScheduledWatch> active;
        synchronized (LOCK) {
            active = loadPrunedLocked(app);
        }
        long now = System.currentTimeMillis();
        for (ScheduledWatch w : active) {
            if (!w.startExecuted && w.startTriggerAtMs > now) {
                registerPhaseAlarm(app, w, PHASE_START, w.startTriggerAtMs);
            }
            if (w.hasEndAction() && w.endTriggerAtMs > now) {
                registerPhaseAlarm(app, w, PHASE_END, w.endTriggerAtMs);
            }
        }
    }

    public static void notifyChanged(Context ctx) {
        if (ctx == null) return;
        Context app = ctx.getApplicationContext();
        Intent intent = new Intent(ACTION_SCHEDULES_CHANGED);
        intent.setPackage(app.getPackageName());
        app.sendBroadcast(intent);
    }

    private static int requestCodeForPhase(String id, String phase) {
        String suffix = PHASE_END.equals(phase) ? "_end" : "_start";
        return (id + suffix).hashCode();
    }

    private static boolean registerPhaseAlarm(Context app, ScheduledWatch w, String phase, long triggerAtMs) {
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;

        int reqCode = requestCodeForPhase(w.id, phase);
        Intent fireIntent = new Intent(app, EpgWakeReceiver.class);
        fireIntent.setAction(ACTION_WAKE_WATCH);
        fireIntent.putExtra(EXTRA_SCHEDULE_ID, w.id);
        fireIntent.putExtra(EXTRA_PHASE, phase);
        PendingIntent firePi = PendingIntent.getBroadcast(
                app, reqCode, fireIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        if (canScheduleExactAlarms(app)) {
            try {
                Intent openIntent = new Intent(app, MainActivity.class);
                openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent showPi = PendingIntent.getActivity(
                        app, reqCode, openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(triggerAtMs, showPi), firePi);
                Log.d(TAG, "Scheduled exact " + phase + " alarmClock for " + w.channelName + " @ " + triggerAtMs);
                return true;
            } catch (SecurityException se) {
                Log.w(TAG, "Exact alarm denied for " + phase + ", falling back to setAndAllowWhileIdle", se);
            }
        }
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, firePi);
            Log.d(TAG, "Scheduled inexact Doze-safe " + phase + " alarm for " + w.channelName + " @ " + triggerAtMs);
        } catch (Exception e) {
            Log.w(TAG, "Failed to register " + phase + " alarm for " + w.id, e);
        }
        return false;
    }

    private static void cancelBothAlarms(Context app, String id) {
        cancelPhaseAlarm(app, id, PHASE_START);
        cancelPhaseAlarm(app, id, PHASE_END);
        // Clean up any legacy single-phase alarm from earlier builds.
        cancelAlarmByReqCode(app, id.hashCode());
    }

    private static void cancelPhaseAlarm(Context app, String id, String phase) {
        if (id == null || id.isEmpty()) return;
        cancelAlarmByReqCode(app, requestCodeForPhase(id, phase));
    }

    private static void cancelAlarmByReqCode(Context app, int reqCode) {
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent fireIntent = new Intent(app, EpgWakeReceiver.class);
        fireIntent.setAction(ACTION_WAKE_WATCH);
        PendingIntent firePi = PendingIntent.getBroadcast(
                app, reqCode, fireIntent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (firePi != null) {
            am.cancel(firePi);
            firePi.cancel();
        }
    }

    private static List<ScheduledWatch> loadRawLocked(Context app) {
        List<ScheduledWatch> out = new ArrayList<>();
        SharedPreferences prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(PREF_SCHEDULES, "");
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                ScheduledWatch w = ScheduledWatch.fromJson(arr.optJSONObject(i));
                if (w != null) out.add(w);
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static List<ScheduledWatch> loadPrunedLocked(Context app) {
        long cutoff = System.currentTimeMillis() - EXPIRED_GRACE_MS;
        List<ScheduledWatch> raw = loadRawLocked(app);
        List<ScheduledWatch> active = new ArrayList<>(raw.size());
        boolean pruned = false;
        for (ScheduledWatch w : raw) {
            boolean expired = END_NONE.equals(w.endAction)
                    ? (w.startMs < cutoff)
                    : ((w.endMs > 0L ? w.endMs : w.startMs) < cutoff);
            if (expired) {
                pruned = true;
                cancelBothAlarms(app, w.id);
            } else {
                active.add(w);
            }
        }
        sortLocked(active);
        if (pruned) {
            saveLocked(app, active);
        }
        return active;
    }

    private static void sortLocked(List<ScheduledWatch> list) {
        Collections.sort(list, Comparator.comparingLong(w -> w.startMs));
    }

    private static void saveLocked(Context app, List<ScheduledWatch> list) {
        JSONArray arr = new JSONArray();
        for (ScheduledWatch w : list) {
            arr.put(w.toJson());
        }
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putString(PREF_SCHEDULES, arr.toString()).apply();
    }
}
