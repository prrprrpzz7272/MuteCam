package android.com.ericswpark.camsung

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.RequiresApi

const val ACTION_SET_CAMERA = "android.com.ericswpark.camsung.ACTION_SET_CAMERA"

class Receiver : BroadcastReceiver() {

    private fun muteCamera(context: Context) {
        val ok = CameraHelper.setMuted(context, true)
        Toast.makeText(
            context,
            if (ok) R.string.main_activity_mute_enabled else R.string.error_no_permissions,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun unmuteCamera(context: Context) {
        val ok = CameraHelper.setMuted(context, false)
        Toast.makeText(
            context,
            if (ok) R.string.main_activity_mute_disabled else R.string.error_no_permissions,
            Toast.LENGTH_SHORT
        ).show()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED -> {

                val sharedPref = context.getSharedPreferences("android.com.ericswpark.camsung.PREFERENCES",
                    Context.MODE_PRIVATE)
                val startBootEnabled = (sharedPref.getInt("start_at_boot", 0) == 1)
                // Always record the build fingerprint, even with the lock off.
                val osUpdated = BootMuteGuard.consumeOsUpdated(context)

                if (startBootEnabled) {
                    if (Settings.System.canWrite(context)) {
                        muteCamera(context)
                        // Samsung may reset the value shortly after boot (especially after an
                        // OS update): re-check later with JobScheduler.
                        BootMuteGuard.scheduleRechecks(context, osUpdated)
                    } else {
                        Toast.makeText(context, R.string.error_no_permissions, Toast.LENGTH_SHORT)
                            .show()
                    }
                }
            }
            ACTION_SET_CAMERA -> {
                val data = intent?.data?.toString()

                when (data) {

                    "app://mute" -> {
                        muteCamera(context)
                    }
                    "app://unmute" -> {
                        unmuteCamera(context)
                    }
                }
            }
        }
    }
}