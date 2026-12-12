// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import top.mobilegl.plugin.BuildConfig
import top.mobilegl.plugin.NativeEnv
import top.mobilegl.plugin.config.ConfigStore
import top.mobilegl.plugin.storage.AllFilesAccess
import top.mobilegl.plugin.storage.StoragePermissionRequester

/**
 * Configuration UI of the MobileGL renderer plugin. The renderer itself is loaded by the
 * Minecraft launcher; this activity only edits MobileGL's configuration and runs the existing
 * Driver POST for diagnostics.
 */
class MainActivity : ComponentActivity(), StoragePermissionRequester {
    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true) {
            getSharedPreferences(AllFilesAccess.PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putBoolean(AllFilesAccess.KEY_AWAITING_RESTART, false)
                .apply()
            recreate()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ColorOS-style edge-to-edge canvas. The Compose theme updates the icon
        // appearance again when the system light/dark mode changes.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val darkTheme = resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
        val store = ConfigStore(this)
        val config = store.load()
        // Apply before libMobileGL.so can be loaded by the self-test screen.
        NativeEnv.apply(config)
        // Debug build: load the renderer proxy once so logcat shows that the
        // dispatcher and its backend resolve; harmless for the self-test process.
        if (BuildConfig.DEBUG) {
            runCatching { System.loadLibrary("RendererProxy") }
        }
        setContent { MobileGlPluginApp() }
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(AllFilesAccess.PREFS_NAME, MODE_PRIVATE)
        val granted = AllFilesAccess.isGranted(this)
        if (granted && prefs.getBoolean(AllFilesAccess.KEY_AWAITING_RESTART, false)) {
            prefs.edit().putBoolean(AllFilesAccess.KEY_AWAITING_RESTART, false).apply()
            recreate()
        }
    }

    override fun requestStoragePermissions() {
        storagePermissionLauncher.launch(
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ),
        )
    }
}
