package android.com.ericswpark.camsung

import android.com.ericswpark.camsung.faq.FAQActivity
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.view.Menu
import android.view.MenuItem
import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.preference.PreferenceManager
import com.google.android.material.materialswitch.MaterialSwitch


class MainActivity : AppCompatActivity() {
    private val sharedPrefKey = "android.com.ericswpark.camsung.PREFERENCES"

    private lateinit var switchBtn: MaterialSwitch
    private lateinit var lockBtn: ImageView
    private lateinit var muteIcon: ImageView
    private lateinit var muteStatus: TextView
    private lateinit var bootStatus: TextView
    private lateinit var bootCard: View
    private lateinit var permissionCard: View

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        switchBtn = findViewById(R.id.main_activity_switch)
        lockBtn = findViewById(R.id.main_activity_boot_lock)
        muteIcon = findViewById(R.id.main_activity_mute_icon)
        muteStatus = findViewById(R.id.main_activity_mute_status)
        bootStatus = findViewById(R.id.main_activity_boot_status)
        bootCard = findViewById(R.id.main_activity_boot_card)
        permissionCard = findViewById(R.id.main_activity_permission_card)

        setOnClickListeners()

        // Initial update views
        updateToggle()
        updateBootToggle()
        updatePermissionCard()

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
        updateToggle()
        updateBootToggle()
        updatePermissionCard()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun setOnClickListeners() {
        switchBtn.setOnClickListener {
            toggleMuteClicked()
        }
        // The whole "keep after restart" card acts as the lock button.
        bootCard.setOnClickListener {
            bootLockClicked()
        }
        findViewById<View>(R.id.main_activity_permission_button).setOnClickListener {
            openWriteSettings()
        }
        findViewById<View>(R.id.main_activity_faq_button).setOnClickListener {
            launchFAQ()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_faq -> launchFAQ()
            R.id.action_settings -> launchSettings()
        }
        return super.onOptionsItemSelected(item)
    }

    private fun launchFAQ() {
        val intent = Intent(this, FAQActivity::class.java)
        startActivity(intent)
    }

    private fun launchSettings() {
        val intent = Intent(this, SettingsActivity::class.java)
        startActivity(intent)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun handleIntents(intent: Intent) {
        val data = intent.data?.toString()

        var isShortcutCalled = false

        when (data) {
            "app://mute" -> {
                isShortcutCalled = true
                muteCamera()
            }
            "app://unmute" -> {
                isShortcutCalled = true
                unmuteCamera()
            }
        }

        // Exit activity if app shortcut was used
        if (isShortcutCalled) {
            finish()
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    fun toggleMuteClicked() {
        if (!isPermissionGranted()) {
            showPermissionDialog()
            updateToggle()
            return
        }

        if (CameraHelper.isCameraMuted(contentResolver)) {
            unmuteCamera()
        } else {
            muteCamera()
        }

        // Check if camera auto-launch is enabled
        val sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this)
        val autoLaunch = sharedPreferences.getBoolean("camera_auto_launch", false)

        if (autoLaunch) {
            launchCamera()
        }
    }

    private fun launchCamera() {
        val imageCaptureIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        val info = packageManager.resolveActivity(imageCaptureIntent, 0)

        if (info != null) {
            val packageName = info.activityInfo.packageName
            val className = info.activityInfo.name

            val cameraAppIntent = Intent(Intent.ACTION_MAIN)
            cameraAppIntent.component = ComponentName(packageName, className)
            cameraAppIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            Toast.makeText(this, R.string.auto_launching_camera, Toast.LENGTH_SHORT).show()
            startActivity(cameraAppIntent)
        } else {
            Toast.makeText(
                this,
                R.string.auto_launch_camera_failed_no_camera,
                Toast.LENGTH_LONG
            ).show()
            return
        }
    }

    private fun updateToggle() {
        val muted = CameraHelper.isCameraMuted(contentResolver)
        switchBtn.isChecked = muted
        muteStatus.setText(if (muted) R.string.main_mute_status_on else R.string.main_mute_status_off)
        muteIcon.setImageResource(if (muted) R.drawable.ic_tile_camera_muted else R.drawable.ic_tile_camera)
        styleIconBubble(muteIcon, muted)
    }

    private fun updateBootToggle() {
        val enabled = isBootEnabled()
        lockBtn.setImageResource(
            if (enabled) R.drawable.ic_baseline_lock_24 else R.drawable.ic_baseline_lock_open_24
        )
        bootStatus.setText(if (enabled) R.string.main_boot_status_on else R.string.main_boot_status_off)
        styleIconBubble(lockBtn, enabled)
    }

    /** Accent bubble when the feature is on, neutral grey when it is off. */
    private fun styleIconBubble(view: ImageView, active: Boolean) {
        val bubble = if (active) R.color.compass_primary_soft else R.color.compass_track_off
        val tint = if (active) R.color.compass_primary else R.color.compass_muted_foreground
        view.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, bubble))
        view.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, tint))
    }

    private fun updatePermissionCard() {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.System.canWrite(applicationContext)
        permissionCard.visibility = if (granted) View.GONE else View.VISIBLE
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun muteCamera() {
        if (!isPermissionGranted()) {
            Toast.makeText(this, R.string.error_no_permissions, Toast.LENGTH_SHORT).show()
            return
        }

        val ok = CameraHelper.setMuted(this, true)
        Toast.makeText(
            this,
            if (ok) R.string.main_activity_mute_enabled else R.string.error_no_permissions,
            Toast.LENGTH_SHORT
        ).show()
        updateToggle()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun unmuteCamera() {
        if (!isPermissionGranted()) {
            Toast.makeText(this, R.string.error_no_permissions, Toast.LENGTH_SHORT).show()
            return
        }

        val ok = CameraHelper.setMuted(this, false)
        Toast.makeText(
            this,
            if (ok) R.string.main_activity_mute_disabled else R.string.error_no_permissions,
            Toast.LENGTH_SHORT
        ).show()
        updateToggle()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    fun bootLockClicked() {
        if (!isPermissionGranted()) {
            showPermissionDialog()
            return
        }

        val sharedPref = getSharedPreferences(sharedPrefKey, MODE_PRIVATE)

        if (!isBootEnabled())  {
            sharedPref.edit {
                putInt("start_at_boot", 1)
            }
            Toast.makeText(this, R.string.main_activity_boot_enabled, Toast.LENGTH_SHORT).show()
        } else {
            sharedPref.edit {
                putInt("start_at_boot", 0)
            }
            Toast.makeText(this, R.string.main_activity_boot_disabled, Toast.LENGTH_SHORT).show()
        }

        updateBootToggle()
    }

    private fun isBootEnabled(): Boolean {
        val sharedPref = getSharedPreferences(sharedPrefKey, MODE_PRIVATE)
        return sharedPref.getInt("start_at_boot", 0) == 1
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun isPermissionGranted(): Boolean {
        return Settings.System.canWrite(applicationContext)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun showPermissionDialog() {
        val dialogBuilder = AlertDialog.Builder(this)
        dialogBuilder
            .setTitle(R.string.main_activity_write_settings_permission_title)
            .setMessage(R.string.main_activity_write_settings_permission_message)
            .setPositiveButton(R.string.main_permission_button) { _, _ -> openWriteSettings() }
            .setNegativeButton(R.string.main_permission_later) { dialog, _ -> dialog.cancel() }

        val dialog = dialogBuilder.create()
        dialog.show()
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun openWriteSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:$packageName".toUri())
        startActivity(intent)
    }

}