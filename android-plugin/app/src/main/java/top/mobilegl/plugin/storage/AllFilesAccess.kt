// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.annotation.RequiresApi

object AllFilesAccess {
    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
            Environment.isExternalStorageManager()

    fun openSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        openSettingsApi30(context)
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
}
