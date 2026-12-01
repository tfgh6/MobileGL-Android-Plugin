// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import top.mobilegl.plugin.selftest.SelfTestResult
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Writes the self-test report to an app-private cache file and shares that file
 * through FileProvider. The JSON is never placed in EXTRA_TEXT.
 */
internal fun shareSelfTestReportFile(
    context: Context,
    report: SelfTestResult?,
): String? {
    if (report?.rawJson.isNullOrBlank()) {
        return "没有可分享的自检报告"
    }

    return runCatching {
        val uri = createSelfTestReportUri(context, report)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "MobileGL 驱动自检报告")
            clipData = ClipData.newUri(
                context.contentResolver,
                "MobileGL 驱动自检报告",
                uri,
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(sendIntent, "分享自检报告").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
        )
        null
    }.getOrElse { error ->
        error.message ?: error.toString()
    }
}

internal fun createSelfTestReportUri(
    context: Context,
    report: SelfTestResult?,
): Uri {
    val json = requireNotNull(report?.rawJson?.takeIf { it.isNotBlank() }) {
        "没有可分享的自检报告"
    }
    return run {
        val reportsDir = File(context.cacheDir, "self-test-reports").apply {
            mkdirs()
        }
        val timestamp = SimpleDateFormat(
            "yyyyMMdd-HHmmss",
            Locale.US,
        ).format(Date(report?.finishedAt ?: System.currentTimeMillis()))
        val reportFile = File(reportsDir, "MobileGL-SelfTest-$timestamp.json")
        reportFile.writeText(json, Charsets.UTF_8)

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            reportFile,
        )
    }
}
