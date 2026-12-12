// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.storage

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.annotation.RequiresApi

interface StoragePermissionRequester {
    fun requestStoragePermissions()
}

object AllFilesAccess {
    const val PREFS_NAME = "mobilegl_plugin"
    const val KEY_PERMISSION_PROMPTED = "permission_prompted"
    const val KEY_AWAITING_RESTART = "awaiting_restart"

    fun isGranted(context: Context): Boolean = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    ) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun openSettings(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AWAITING_RESTART, true)
            .apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            openSettingsApi30(context)
        } else {
            requestLegacyStorage(context)
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun openSettingsApi30(context: Context) {
        val packageUri = Uri.parse("package:${context.packageName}")
        val opened = runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    packageUri,
                ),
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestLegacyStorage(context: Context) {
        val activity = context.findActivity()
        if (activity is StoragePermissionRequester) {
            activity.requestStoragePermissions()
            return
        }
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is android.content.ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
