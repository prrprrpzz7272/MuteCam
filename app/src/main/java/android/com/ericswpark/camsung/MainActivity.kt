package android.com.ericswpark.camsung

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.dialog.MaterialAlertDialogBuilder


class MainActivity : AppCompatActivity() {

    private lateinit var muteButton: RingToggleButton
    private lateinit var status: TextView
    private lateinit var permissionBadge: View

    /** False until the first state is shown, so the ring doesn't animate on launch. */
    private var shown = false

    @RequiresApi(Build.VERSION_CODES.M)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Shortcuts ("app://mute" / "app://unmute") act and close without showing the screen.
        if (handleShortcut(intent)) return

        setContentView(R.layout.activity_main)
        setUpEdgeToEdge()

        muteButton = findViewById(R.id.main_mute_button)
        status = findViewById(R.id.main_status)
        permissionBadge = findViewById(R.id.main_permission_badge)

        muteButton.setOnClickListener { toggleMuteClicked(it) }
        permissionBadge.setOnClickListener { openWriteSettings() }
        findViewById<View>(R.id.main_row_tile).setOnClickListener { requestAddTile() }
        findViewById<View>(R.id.main_row_battery).setOnClickListener { openAppDetails() }
        findViewById<TextView>(R.id.main_footer).text = getString(R.string.main_footer, versionName())
        findViewById<View>(R.id.main_footer_about).setOnClickListener { showAbout() }

        // Keeping the mute after a restart follows the mute state itself. Users of older versions
        // who were already muted keep it from now on.
        BootMuteGuard.adoptCurrentMuteState(this)

        updateViews()

        if (!isPermissionGranted()) {
            showPermissionDialog()
        }

        // "Last run" fingerprint for OS-update detection. Only fills a missing value: replacing a
        // changed one is left to the boot receiver, so opening the app right after an update
        // (before BOOT_COMPLETED arrives) cannot hide the update.
        BootMuteGuard.storeFingerprintIfMissing(this)
    }

    override fun onResume() {
        super.onResume()
        // State may have been changed from the Quick Settings tile while we were in background.
        if (shown) updateViews()
    }

    /** Edge-to-edge: draw behind the bars, pad the content by the system bar insets. */
    private fun setUpEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        val night = resources.getBoolean(R.bool.mc_light_system_bars).not()
        // Before Android 8.1 the navigation bar icons are always light: keep a dark bar there.
        window.navigationBarColor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 || night) {
            Color.TRANSPARENT
        } else {
            Color.BLACK
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        val root = findViewById<View>(R.id.main_root)
        val header = findViewById<View>(R.id.main_header)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            // Expanded One UI header: the title centre lands at about 17.5 % of the screen height
            // (never smaller than the 124dp minimum, never more than 216dp).
            val density = resources.displayMetrics.density
            val screen = resources.displayMetrics.heightPixels
            val wanted = (screen * 0.175f - bars.top) * 2f
            header.minimumHeight = wanted.coerceIn(124 * density, 216 * density).toInt()
            insets
        }
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun handleShortcut(intent: Intent): Boolean {
        val muted = when (intent.data?.toString()) {
            "app://mute" -> true
            "app://unmute" -> false
            else -> return false
        }
        val message = when {
            !isPermissionGranted() -> R.string.error_no_permissions
            !CameraHelper.setMuted(this, muted) -> R.string.error_no_permissions
            muted -> R.string.main_activity_mute_enabled
            else -> R.string.main_activity_mute_disabled
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
        return true
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun toggleMuteClicked(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (!isPermissionGranted()) {
            showPermissionDialog()
            return
        }
        val muted = CameraHelper.isCameraMuted(contentResolver)
        // Also stores (or clears) the keep-after-restart flag and cancels pending re-checks
        // when turning the mute off. See BootMuteGuard.rememberChoice.
        if (!CameraHelper.setMuted(this, !muted)) {
            Toast.makeText(this, R.string.error_no_permissions, Toast.LENGTH_SHORT).show()
        }
        // Always show the real system value: a failed write leaves the ring as it was.
        updateViews()
    }

    private fun updateViews() {
        val muted = CameraHelper.isCameraMuted(contentResolver)
        muteButton.setMuted(muted, animate = shown)
        muteButton.contentDescription = getString(
            if (muted) R.string.main_button_description_on else R.string.main_button_description_off
        )
        status.setText(if (muted) R.string.main_status_on else R.string.main_status_off)
        status.setTextColor(
            ContextCompat.getColor(this, if (muted) R.color.mc_accent else R.color.mc_text_secondary)
        )
        shown = true

        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
            Settings.System.canWrite(applicationContext)
        permissionBadge.visibility = if (granted) View.GONE else View.VISIBLE
    }

    /** Android 13+: the system "add tile" prompt. Older versions: a short how-to toast. */
    @SuppressLint("WrongConstant")
    private fun requestAddTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.tile_add_manual, Toast.LENGTH_LONG).show()
            return
        }
        val manager = getSystemService(StatusBarManager::class.java)
        if (manager == null) {
            Toast.makeText(this, R.string.tile_add_manual, Toast.LENGTH_LONG).show()
            return
        }
        try {
            manager.requestAddTileService(
                ComponentName(this, MuteTileService::class.java),
                getString(R.string.tile_label),
                Icon.createWithResource(this, R.drawable.ic_tile_mute_camera),
                ContextCompat.getMainExecutor(this),
            ) { result ->
                val message = when (result) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.tile_added
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.tile_already_added
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
                    else -> R.string.tile_add_manual
                }
                message?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
            }
        } catch (_: RuntimeException) {
            Toast.makeText(this, R.string.tile_add_manual, Toast.LENGTH_LONG).show()
        }
    }

    private fun openAppDetails() {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri())
        )
    }

    private fun showAbout() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.about_title)
            .setMessage(getString(R.string.about_message, versionName()))
            .setPositiveButton(R.string.about_close, null)
            .show()
    }

    private fun versionName(): String =
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

    @RequiresApi(Build.VERSION_CODES.M)
    private fun isPermissionGranted(): Boolean {
        return Settings.System.canWrite(applicationContext)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun showPermissionDialog() {
        MaterialAlertDialogBuilder(this)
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
