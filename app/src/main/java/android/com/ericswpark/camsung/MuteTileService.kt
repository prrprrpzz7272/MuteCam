package android.com.ericswpark.camsung

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi

/**
 * Quick Settings tile that toggles the Samsung camera shutter sound.
 *
 * The mute state is never cached here: every refresh reads the real system value
 * through [CameraHelper.isCameraMuted], so the tile always matches the main screen.
 * Long-pressing the tile opens [MainActivity] (ACTION_QS_TILE_PREFERENCES in the manifest).
 */
@RequiresApi(Build.VERSION_CODES.N)
class MuteTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        // Upgrades from older versions: an existing mute is kept after restarts from now on.
        BootMuteGuard.adoptCurrentMuteState(applicationContext)
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        BootMuteGuard.storeFingerprintIfMissing(applicationContext)

        if (!Settings.System.canWrite(applicationContext)) {
            // No WRITE_SETTINGS grant yet: open the app, which shows the permission dialog.
            if (isLocked) {
                unlockAndRun { openMainActivity() }
            } else {
                openMainActivity()
            }
            return
        }

        val muted = CameraHelper.isCameraMuted(contentResolver)
        if (!CameraHelper.setMuted(applicationContext, !muted)) {
            // Write refused (permission revoked in the meantime): send the user to the app.
            if (isLocked) unlockAndRun { openMainActivity() } else openMainActivity()
        }
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val muted = CameraHelper.isCameraMuted(contentResolver)

        tile.state = if (muted) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        // Same bubble-camera icon in both states; the tile colour shows on/off.
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile_mute_camera)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                if (muted) R.string.tile_subtitle_on else R.string.tile_subtitle_off
            )
        }
        tile.contentDescription = getString(
            if (muted) R.string.main_activity_mute_enabled else R.string.main_activity_mute_disabled
        )
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
