package android.com.ericswpark.camsung

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit

/**
 * Keeps the mute alive across reboots and OS / security updates.
 *
 * There is no separate "lock" switch any more: whatever the user last chose (mute on or off,
 * from the app, the tile or a shortcut) is remembered and re-applied at boot. See [rememberChoice].
 *
 * After a Samsung firmware update the CSC finalisation step can rewrite
 * csc_pref_camera_forced_shuttersound_key back to 1 *after* BOOT_COMPLETED, so a single write at
 * boot may be lost. We therefore re-check the value a few minutes later with the platform
 * JobScheduler (no WorkManager, no extra dependencies; works with targetSdk 22).
 */
object BootMuteGuard {
    // Same file / key the original camsung uses for the lock.
    private const val PREFS = "android.com.ericswpark.camsung.PREFERENCES"
    private const val KEY_START_AT_BOOT = "start_at_boot"
    private const val KEY_LAST_FINGERPRINT = "last_build_fingerprint"

    /** Re-check delays. A normal reboot gets one safety check, an OS update gets all three. */
    private val DELAYS_AFTER_NORMAL_BOOT_MS = longArrayOf(60_000L)
    private val DELAYS_AFTER_OS_UPDATE_MS = longArrayOf(60_000L, 180_000L, 300_000L)

    /** Job ids 7301..7303 are reserved for these re-checks. */
    private const val JOB_ID_BASE = 7301

    fun isLockEnabled(context: Context): Boolean =
        prefs(context).getInt(KEY_START_AT_BOOT, 0) == 1

    /**
     * Remembers the user's last choice; called by [CameraHelper.setMuted] after a successful write.
     * Mute on: keep it after restarts and make sure a build fingerprint is stored.
     * Mute off: stop keeping it and cancel pending re-checks, so a delayed job cannot turn the
     * mute the user just switched off back on.
     */
    fun rememberChoice(context: Context, muted: Boolean) {
        prefs(context).edit { putInt(KEY_START_AT_BOOT, if (muted) 1 else 0) }
        if (muted) {
            storeFingerprintIfMissing(context)
        } else {
            cancelRechecks(context)
        }
    }

    /** Cancels all re-check jobs (7301..7303). */
    fun cancelRechecks(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        for (i in DELAYS_AFTER_OS_UPDATE_MS.indices) scheduler.cancel(JOB_ID_BASE + i)
    }

    /**
     * Migration for installs from before the lock switch was removed: if the camera is muted
     * right now but the lock was off, keep it muted after reboots from now on. Never turns the
     * lock off - after an OS update the system value may have been reset to "sound on" without
     * the user asking for it.
     */
    fun adoptCurrentMuteState(context: Context) {
        if (CameraHelper.isCameraMuted(context.contentResolver) && !isLockEnabled(context)) {
            rememberChoice(context, true)
        }
    }

    fun canWriteSettings(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.System.canWrite(context)

    /**
     * Compares the current Build.FINGERPRINT with the one stored on the previous run and stores
     * the current one. Returns true when the OS build changed (OS or security update).
     * The very first run (nothing stored yet) is not treated as an update.
     */
    fun consumeOsUpdated(context: Context): Boolean {
        val prefs = prefs(context)
        val previous = prefs.getString(KEY_LAST_FINGERPRINT, null)
        val current = Build.FINGERPRINT
        if (previous != current) {
            prefs.edit { putString(KEY_LAST_FINGERPRINT, current) }
        }
        return previous != null && previous != current
    }

    /**
     * Called from the app screen and the Quick Settings tile: stores the current build only if
     * nothing was stored yet. A *changed* fingerprint is replaced exclusively by the boot receiver
     * ([consumeOsUpdated]); otherwise a tile tap right after unlocking - before the delayed
     * BOOT_COMPLETED broadcast arrives - would make the update invisible to the receiver.
     */
    fun storeFingerprintIfMissing(context: Context) {
        val prefs = prefs(context)
        if (prefs.getString(KEY_LAST_FINGERPRINT, null) == null) {
            prefs.edit { putString(KEY_LAST_FINGERPRINT, Build.FINGERPRINT) }
        }
    }

    /**
     * Each delay gets its own job id (JOB_ID_BASE + index: 7301, 7302, 7303), so scheduling one
     * never replaces another. setOverrideDeadline (+30 s) forces the job to run even if the
     * system would otherwise batch/defer it.
     */
    fun scheduleRechecks(context: Context, osUpdated: Boolean) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        val component = ComponentName(context, ShutterRecheckJobService::class.java)
        val delays = if (osUpdated) DELAYS_AFTER_OS_UPDATE_MS else DELAYS_AFTER_NORMAL_BOOT_MS

        try {
            // Drop leftovers from a previous boot, then schedule the new set.
            for (i in DELAYS_AFTER_OS_UPDATE_MS.indices) scheduler.cancel(JOB_ID_BASE + i)
            delays.forEachIndexed { i, delay ->
                val job = JobInfo.Builder(JOB_ID_BASE + i, component)
                    .setMinimumLatency(delay)
                    .setOverrideDeadline(delay + 30_000L)   // run close to the intended time
                    .build()
                scheduler.schedule(job)
            }
        } catch (_: RuntimeException) {
            // IllegalArgumentException / IllegalStateException (e.g. job quota): the immediate
            // mute at boot has already been applied, so just skip the re-checks.
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
