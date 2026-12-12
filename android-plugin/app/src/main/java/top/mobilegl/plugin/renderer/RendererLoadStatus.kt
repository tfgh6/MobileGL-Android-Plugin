// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.renderer

import android.os.Environment
import org.json.JSONObject
import java.io.File

data class RendererLoadStatus(
    val ok: Boolean,
    val requestedMode: String,
    val requestedLibrary: String?,
    val expectedSha256: String?,
    val resolvedLibraryKind: String,
    val resolvedLibrary: String?,
    val externalSelected: Boolean,
    val externalLoaded: Boolean,
    val fallbackUsed: Boolean,
    val missingSymbols: Int,
    val error: String?,
    val writtenAt: Long,
)

object RendererLoadStatusRepository {
    fun read(): RendererLoadStatus? {
        val file = File(
            Environment.getExternalStorageDirectory(),
            "MobileGL/renderer-status.json",
        )
        if (!file.isFile) return null
        return runCatching {
            parseRendererLoadStatus(file.readText())
        }.getOrNull()
    }
}

internal fun parseRendererLoadStatus(raw: String): RendererLoadStatus {
    val root = JSONObject(raw)
    return RendererLoadStatus(
        ok = root.optBoolean("loaded", false),
        requestedMode = root.optString("requestedMode", "direct"),
        requestedLibrary = root.optString("requestedLibrary").takeUnless {
            it.isBlank() || it == "null"
        },
        expectedSha256 = root.optString("expectedSha256").takeUnless {
            it.isBlank() || it == "null"
        },
        resolvedLibraryKind = root.optString("resolvedLibraryKind", "none"),
        resolvedLibrary = root.optString("resolvedLibrary").takeUnless {
            it.isBlank() || it == "null"
        },
        externalSelected = root.optBoolean("externalSelected", false),
        externalLoaded = root.optBoolean("externalLoaded", false),
        fallbackUsed = root.optBoolean("fallbackUsed", false),
        missingSymbols = root.optInt("missingSymbols", 0),
        error = root.optString("error").takeUnless {
            it.isBlank() || it == "null"
        },
        writtenAt = root.optLong("writtenAt", 0L),
    )
}
