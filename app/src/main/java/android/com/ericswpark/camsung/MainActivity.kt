package android.com.ericswpark.camsung

import android.com.ericswpark.camsung.faq.FAQActivity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri


class MainActivity : AppCompatActivity() {

    private lateinit var muteButton: NeuMuteButton
    private lateinit var caption: TextView
    private lateinit var permissionCard: View

    /** False until the first state is shown, so the glow doesn't animate on launch. */
    private var shown = false

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        muteButton = findViewById(R.id.main_activity_mute_button)
        caption = findViewById(R.id.main_activity_caption)
        permissionCard = findViewById(R.id.main_activity_permission_card)

        muteButton.setOnClickListener { toggleMuteClicked() }
        findViewById<View>(R.id.main_activity_permission_button).setOnClickListener { openWriteSettings() }
        findViewById<View>(R.id.main_activity_more_button).setOnClickListener {
            startActivity(Intent(this, FAQActivity::class.java))
        }

        // Keeping the mute after a restart is no longer a separate switch: it follows the
        // last choice. Users of older versions who muted without the lock keep their mute.
        BootMuteGuard.adoptCurrentMuteState(this)

        updateViews()

        if (!isPermissionGranted()) {
            showPermissionDialog()
        }

        handleIntents(intent)

        // "Last run" fingerprint for OS-update detection. Only fills a missing value: replacing a
        // changed one is left to the boot receiver, so opening the app right after an update
        // (before BOOT_COMPLETED arrives) cannot hide the update.
        BootMuteGuard.storeFingerprintIfMissing(this)
    }

    override fun onResume() {
        super.onResume()
        // State may have been changed from the Quick Settings tile while we were in background.
        updateViews()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun handleIntents(intent: Intent) {
        when (intent.data?.toString()) {
            "app://mute" -> muteCamera()
            "app://unmute" -> unmuteCamera()
            else -> return
        }
        // Exit activity if app shortcut was used
        finish()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun toggleMuteClicked() {
        if (!isPermissionGranted()) {
            showPermissionDialog()
            return
        }
        if (CameraHelper.isCameraMuted(contentResolver)) unmuteCamera() else muteCamera()
    }

    private fun updateViews() {
        val muted = CameraHelper.isCameraMuted(contentResolver)
        muteButton.setState(
            muted,
            getString(if (muted) R.string.main_state_on else R.string.main_state_off),
            animate = shown,
        )
        muteButton.contentDescription = getString(
            if (muted) R.string.main_button_description_on else R.string.main_button_description_off
        )
        caption.setText(if (muted) R.string.main_caption_on else R.string.main_caption_off)
        shown = true

        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.System.canWrite(applicationContext)
        permissionCard.visibility = if (granted) View.GONE else View.VISIBLE
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun muteCamera() = setMuted(true)

    @RequiresApi(Build.VERSION_CODES.M)
    private fun unmuteCamera() = setMuted(false)

    @RequiresApi(Build.VERSION_CODES.M)
    private fun setMuted(muted: Boolean) {
        if (!isPermissionGranted()) {
            Toast.makeText(this, R.string.error_no_permissions, Toast.LENGTH_SHORT).show()
            return
        }
        // Also remembers the choice, so it is re-applied after a restart or OS update.
        if (!CameraHelper.setMuted(this, muted)) {
            Toast.makeText(this, R.string.error_no_permissions, Toast.LENGTH_SHORT).show()
        }
        updateViews()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun isPermissionGranted(): Boolean {
        return Settings.System.canWrite(applicationContext)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun showPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.main_activity_write_settings_permission_title)
            .setMessage(R.string.main_activity_write_settings_permission_message)
            .setPositiveButton(R.string.main_permission_button) { _, _ -> openWriteSettings() }
            .setNegativeButton(R.string.main_permission_later) { dialog, _ -> dialog.cancel() }
            .show()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun openWriteSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:$packageName".toUri())
        startActivity(intent)
    }
}
