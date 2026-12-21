package android.com.ericswpark.camsung

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.TileService

class CameraHelper {
    companion object {
        @Suppress("SpellCheckingInspection")
        private const val PROP_STRING = "csc_pref_camera_forced_shuttersound_key"

        fun isCameraMuted(contentResolver: ContentResolver): Boolean {
            return try {
                val propValue = Settings.System.getInt(contentResolver, PROP_STRING)
                propValue == 0
            } catch (_: Settings.SettingNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }

        fun setCameraMute(contentResolver: ContentResolver): Boolean =
            cameraSetting(contentResolver, 0)

        fun setCameraUnmute(contentResolver: ContentResolver): Boolean =
            cameraSetting(contentResolver, 1)

        /** Returns false instead of crashing when the write is refused (permission revoked, etc.). */
        private fun cameraSetting(contentResolver: ContentResolver, value: Int): Boolean = try {
            Settings.System.putInt(contentResolver, PROP_STRING, value)
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }

        /**
         * Single entry point for every UI (app screen, Quick Settings tile, shortcuts, receiver).
         * Writes the system value - which stays the only source of truth for the mute state -,
         * remembers the choice so it is re-applied after reboots, and then tells the Quick
         * Settings tile to refresh itself.
         */
        fun setMuted(context: Context, muted: Boolean): Boolean {
            val written = if (muted) {
                setCameraMute(context.contentResolver)
            } else {
                setCameraUnmute(context.contentResolver)
            }
            if (written) BootMuteGuard.rememberChoice(context, muted)
            notifyStateChanged(context)     // refresh the tile either way (shows the real value)
            return written
        }

        fun notifyStateChanged(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                try {
                    TileService.requestListeningState(
                        context,
                        ComponentName(context, MuteTileService::class.java)
                    )
                } catch (_: Exception) {
                    // Tile not added / system UI not ready: it will refresh on next onStartListening.
                }
            }
        }
    }
}