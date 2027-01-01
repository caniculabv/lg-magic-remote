package dev.neon.lgremote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;
import android.util.Log;

/** Triggers headless two-phase foreground service when a scheduled EPG START or END alarm fires. */
public final class EpgWakeReceiver extends BroadcastReceiver {
    private static final String TAG = "LGRemote";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (!EpgScheduleManager.ACTION_WAKE_WATCH.equals(action)) return;

        String scheduleId = intent.getStringExtra(EpgScheduleManager.EXTRA_SCHEDULE_ID);
        if (scheduleId == null || scheduleId.isEmpty()) return;

        String phase = intent.getStringExtra(EpgScheduleManager.EXTRA_PHASE);
        if (!EpgScheduleManager.PHASE_END.equals(phase)) {
            phase = EpgScheduleManager.PHASE_START;
        }

        EpgScheduleManager.ScheduledWatch watch = EpgScheduleManager.findById(context, scheduleId);
        if (watch == null) {
            Log.d(TAG, "Alarm fired for missing/expired schedule: " + scheduleId + " (" + phase + ")");
            return;
        }
        if (EpgScheduleManager.PHASE_END.equals(phase) && !watch.hasEndAction()) {
            Log.d(TAG, "Ignoring END alarm with no end action: " + scheduleId);
            return;
        }
        if (EpgScheduleManager.PHASE_START.equals(phase) && watch.startExecuted) {
            Log.d(TAG, "Ignoring duplicate START alarm: " + scheduleId);
            return;
        }

        Intent svc = new Intent(context, EpgScheduleService.class);
        svc.putExtra(EpgScheduleManager.EXTRA_SCHEDULE_ID, scheduleId);
        svc.putExtra(EpgScheduleManager.EXTRA_PHASE, phase);
        try {
            context.startForegroundService(svc);
        } catch (Exception e) {
            Log.e(TAG, "Failed to start EpgScheduleService for " + scheduleId + " (" + phase + ")", e);
        }
    }

    /** Exported boot/package-update receiver that only re-registers alarms (never starts FGS). */
    public static final class BootReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (context == null || intent == null) return;
            String action = intent.getAction();
            if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                    && !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)
                    && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                return;
            }
            UserManager um = (UserManager) context.getSystemService(Context.USER_SERVICE);
            if (um != null && !um.isUserUnlocked()) {
                Log.d(TAG, "Skipping alarm reschedule before user unlock");
                return;
            }
            try {
                EpgScheduleManager.rescheduleAll(context);
            } catch (IllegalStateException e) {
                Log.d(TAG, "Credential-encrypted prefs unavailable yet", e);
            } catch (Exception e) {
                Log.w(TAG, "Error rescheduling EPG alarms", e);
            }
        }
    }
}
