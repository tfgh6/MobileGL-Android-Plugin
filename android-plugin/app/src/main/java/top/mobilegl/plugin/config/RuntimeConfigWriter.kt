// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.config

import android.content.Context
import android.os.Environment
import top.mobilegl.plugin.storage.AllFilesAccess
import java.io.File

/**
 * Writes the key=value file the native ConfigLoader reads before libMobileGL starts.
 *
 * The game process is the launcher's process, so the file has to live on shared storage:
 * /sdcard/MobileGL/runtime.conf. Android 11+ uses "all files access", while older
 * supported Android releases use the legacy storage permission. Without access we still
 * write a private copy and report the fallback path.
 *
 * The native side reads MOBILEGL_CONFIG_FILE first, then this default path. The proxy also
 * exports these values into the game process so the file stays authoritative for the plugin UI.
 */
class RuntimeConfigWriter(private val context: Context) {
    data class Status(
        val sharedPath: String,
        val sharedWritten: Boolean,
        val privatePath: String,
        val privateWritten: Boolean,
        val reason: String? = null,
        val pending: Boolean = false,
    )

    fun pendingStatus(): Status = Status(
        sharedPath = sharedFile().absolutePath,
        sharedWritten = false,
        privatePath = privateFile().absolutePath,
        privateWritten = false,
        reason = "正在检查共享配置",
        pending = true,
    )

    fun write(config: PluginConfig): Status {
        val text = RuntimeConfigText.render(config)

        val shared = sharedFile()
        var sharedWritten = false
        var reason: String? = null
        try {
            shared.parentFile?.mkdirs()
            writeAtomically(shared, text)
            sharedWritten = true
        } catch (t: Throwable) {
            reason = if (!hasSharedStorageAccess()) {
                "未授予共享存储访问权限，共享路径不可写"
            } else {
                t.message ?: t.toString()
            }
        }

        val private = privateFile()
        var privateWritten = false
        try {
            private.parentFile?.mkdirs()
            writeAtomically(private, text)
            privateWritten = true
        } catch (_: Throwable) {
        }

        return Status(
            sharedPath = shared.absolutePath,
            sharedWritten = sharedWritten,
            privatePath = private.absolutePath,
            privateWritten = privateWritten,
            reason = reason,
        )
    }

    fun readShared(): String? {
        val shared = sharedFile()
        return runCatching { if (shared.isFile) shared.readText() else null }.getOrNull()
    }

    fun readPrivate(): String? {
        val private = privateFile()
        return runCatching { if (private.isFile) private.readText() else null }.getOrNull()
    }

    fun writeRaw(text: String): Status {
        var sharedWritten = false
        var reason: String? = null
        val shared = sharedFile()
        try {
            shared.parentFile?.mkdirs()
            writeAtomically(shared, text)
            sharedWritten = true
        } catch (t: Throwable) {
            reason = if (!hasSharedStorageAccess()) "未授予共享存储访问权限，共享路径不可写" else t.message
        }
        val privateFile = privateFile()
        val privateWritten = runCatching {
            privateFile.parentFile?.mkdirs()
            writeAtomically(privateFile, text)
            true
        }.getOrDefault(false)
        return Status(shared.absolutePath, sharedWritten, privateFile.absolutePath, privateWritten, reason)
    }

    fun hasSharedStorageAccess(): Boolean {
        return AllFilesAccess.isGranted(context)
    }

    private fun sharedFile(): File = File(Environment.getExternalStorageDirectory(), "MobileGL/runtime.conf")

    private fun privateFile(): File = File(context.filesDir, "plugin/runtime.conf")

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            tmp.writeText(text)
            if (!tmp.renameTo(target)) {
                target.writeText(text)
            }
        } finally {
            tmp.delete()
        }
    }
}
