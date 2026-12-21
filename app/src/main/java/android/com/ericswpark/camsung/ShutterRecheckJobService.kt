package android.com.ericswpark.camsung

import android.app.job.JobParameters
import android.app.job.JobService

/**
 * Delayed re-check scheduled by [BootMuteGuard] after boot. If something (e.g. Samsung's CSC
 * finalisation after an update) reverted the shutter-sound value, re-apply the mute and refresh
 * the Quick Settings tile, then finish immediately. Runs synchronously on the main thread:
 * a single Settings.System read/write is cheap.
 */
class ShutterRecheckJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val context = applicationContext
        if (BootMuteGuard.isLockEnabled(context) &&
            BootMuteGuard.canWriteSettings(context) &&
            !CameraHelper.isCameraMuted(contentResolver)
        ) {
            CameraHelper.setMuted(context, true)    // writes 0 and syncs the tile
        }
        return false    // work is done, nothing left running
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
