// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.driver

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

enum class ExternalLibraryKind(val displayName: String) {
    RENDERER("MobileGL 渲染器"),
    SFPEW("SFPEW 包装器"),
    UNKNOWN("未识别"),
}

/**
 * A separately imported native library.
 *
 * Every file has a unique storage name and its own metadata sidecar. That allows multiple
 * builds with the same original filename to coexist and keeps the import timestamp and
 * validation result stable even if the file's mtime changes.
 */
data class ExternalLibrary(
    val name: String,
    val file: File,
    val sharedFile: File?,
    val size: Long,
    val sha256: String,
    val importedAt: Long,
    val abi: String = "arm64-v8a",
    val kind: ExternalLibraryKind = ExternalLibraryKind.UNKNOWN,
    val version: String? = null,
    val commit: String? = null,
    val validation: String = "AArch64 ELF",
) {
    fun isRenderer(): Boolean = kind == ExternalLibraryKind.RENDERER
    fun isSfpew(): Boolean = kind == ExternalLibraryKind.SFPEW
    fun gameLoadPath(): String? = sharedFile?.takeIf { it.isFile }?.absolutePath
    fun canBeActivated(): Boolean = isRenderer() && gameLoadPath() != null
    fun matchesRuntimePath(path: String?): Boolean =
        path != null && (gameLoadPath() == path || file.absolutePath == path)
}

class ExternalLibraryRepository(private val context: Context) {
    private val root = File(context.filesDir, "libraries")
    private val sharedRoot = File(Environment.getExternalStorageDirectory(), "MobileGL/libs")

    fun sharedDir(): File = sharedRoot

    fun list(): List<ExternalLibrary> {
        root.mkdirs()
        return (root.listFiles() ?: emptyArray())
            .asSequence()
            .filter { it.isFile && it.name.endsWith(".so", ignoreCase = true) }
            .mapNotNull { file -> readMetadata(file) ?: legacyMetadata(file) }
            .sortedByDescending { it.importedAt }
            .toList()
    }

    fun updateBuildInfo(
        library: ExternalLibrary,
        version: String?,
        commit: String?,
    ): ExternalLibrary {
        val normalizedVersion = version?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedCommit = commit?.trim()?.takeIf { it.isNotEmpty() }
        if (normalizedVersion == null && normalizedCommit == null) return library
        val updated = library.copy(
            version = normalizedVersion ?: library.version,
            commit = normalizedCommit ?: library.commit,
        )
        saveMetadata(updated)
        return updated
    }

    suspend fun import(uri: Uri): Result<ExternalLibrary> = withContext(Dispatchers.IO) {
        runCatching { importBlocking(uri) }
    }

    /**
     * Ensures the launcher process can access this library through shared storage.
     * App-private copies are useful for self-testing, but cannot be opened by the
     * launcher UID when the renderer proxy runs inside the game process.
     */
    suspend fun prepareForActivation(library: ExternalLibrary): Result<ExternalLibrary> =
        withContext(Dispatchers.IO) {
            runCatching { prepareForActivationBlocking(library) }
        }

    private fun importBlocking(uri: Uri): ExternalLibrary {
        root.mkdirs()
        val temp = File.createTempFile("mobilegl-import-", ".so", context.cacheDir)
        var installedFile: File? = null
        var installedShared: File? = null
        var committed = false
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> copyLimited(input, output, MAX_LIBRARY_BYTES) }
            } ?: error("无法读取所选文件")
            if (temp.length() <= 0L) error("所选文件为空")

            validateArm64SharedObject(temp)
            val inspection = inspectBinary(temp)
            val kind = classifyExternalLibrary(inspection)
                ?: error("不是可识别的 MobileGL 渲染器或 SFPEW 包装器")
            val digest = sha256(temp)
            if (list().any { it.sha256.equals(digest, ignoreCase = true) }) {
                error("已导入相同 SHA-256 的库")
            }

            val displayName = queryDisplayName(uri)
            val sanitized = sanitizeLibraryName(displayName)
            val storageName = System.currentTimeMillis().toString() + "-" +
                digest.take(8) + "-" + sanitized
            val target = File(root, storageName)
            installedFile = target
            try {
                temp.copyTo(target, overwrite = false)
            } catch (failure: Throwable) {
                target.delete()
                throw failure
            }

            val shared = runCatching {
                sharedRoot.mkdirs()
                val out = File(sharedRoot, storageName)
                target.copyTo(out, overwrite = true)
                out
            }.getOrNull()
            installedShared = shared

            val library = ExternalLibrary(
                name = displayName,
                file = target,
                sharedFile = shared,
                size = target.length(),
                sha256 = digest,
                importedAt = System.currentTimeMillis(),
                abi = "arm64-v8a",
                kind = kind,
                version = inspection.version,
                commit = inspection.commit,
                validation = validationLabel(kind),
            )
            saveMetadata(library)
            committed = true
            return library
        } finally {
            temp.delete()
            if (!committed) {
                installedShared?.delete()
                installedFile?.delete()
            }
        }
    }

    fun delete(library: ExternalLibrary): Boolean {
        val canonicalRoot = root.canonicalPath + File.separator
        if (!library.file.canonicalPath.startsWith(canonicalRoot)) return false
        metadataFile(library.file).delete()
        runCatching {
            val canonicalSharedRoot = sharedRoot.canonicalPath + File.separator
            if (library.sharedFile?.canonicalPath?.startsWith(canonicalSharedRoot) == true) {
                library.sharedFile.delete()
            }
        }
        return library.file.delete()
    }

    private fun prepareForActivationBlocking(library: ExternalLibrary): ExternalLibrary {
        if (!library.isRenderer()) error("只能启用 MobileGL 渲染器")
        val source = library.file
        if (!source.isFile) error("外部库文件已不存在")

        val canonicalRoot = root.canonicalPath + File.separator
        if (!source.canonicalPath.startsWith(canonicalRoot)) {
            error("外部库文件不在受管目录中")
        }
        if (!sharedRoot.mkdirs() && !sharedRoot.isDirectory) {
            error("无法创建共享库目录：${sharedRoot.absolutePath}")
        }

        val target = File(sharedRoot, source.name)
        val existingMatches =
            target.isFile &&
                target.length() == library.size &&
                sha256(target).equals(library.sha256, ignoreCase = true)
        if (existingMatches) {
            return library.copy(sharedFile = target)
        }

        val temp = File(sharedRoot, ".${target.name}.${System.nanoTime()}.tmp")
        try {
            source.copyTo(temp, overwrite = true)
            if (temp.length() != source.length()) {
                error("共享副本大小校验失败")
            }
            if (!sha256(temp).equals(library.sha256, ignoreCase = true)) {
                error("共享副本 SHA-256 校验失败")
            }
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                }
            }
            if (!target.isFile || target.length() != library.size) {
                error("共享副本写入不完整")
            }
            return library.copy(sharedFile = target)
        } finally {
            temp.delete()
        }
    }

    private fun readMetadata(file: File): ExternalLibrary? = runCatching {
        val json = JSONObject(metadataFile(file).readText())
        val storageName = file.name
        val kind = runCatching {
            ExternalLibraryKind.valueOf(json.optString("kind", ExternalLibraryKind.UNKNOWN.name))
        }.getOrDefault(ExternalLibraryKind.UNKNOWN)
        val storedHash = json.optString("sha256")
        ExternalLibrary(
            name = json.optString("name", file.name),
            file = file,
            sharedFile = File(sharedRoot, storageName).takeIf { it.isFile },
            size = file.length(),
            sha256 = storedHash.ifBlank { sha256(file) },
            importedAt = json.optLong("importedAt", file.lastModified()),
            abi = json.optString("abi", "arm64-v8a"),
            kind = kind,
            version = json.optString("version").takeUnless { it.isBlank() || it == "null" },
            commit = json.optString("commit").takeUnless { it.isBlank() || it == "null" },
            validation = json.optString("validation", validationLabel(kind)),
        )
    }.getOrNull()

    private fun legacyMetadata(file: File): ExternalLibrary? = runCatching {
        val inspection = inspectBinary(file)
        val kind = classifyExternalLibrary(inspection) ?: ExternalLibraryKind.UNKNOWN
        ExternalLibrary(
            name = file.name,
            file = file,
            sharedFile = File(sharedRoot, file.name).takeIf { it.isFile },
            size = file.length(),
            sha256 = sha256(file),
            importedAt = file.lastModified(),
            kind = kind,
            version = inspection.version,
            commit = inspection.commit,
            validation = validationLabel(kind),
        )
    }.getOrNull()

    private fun saveMetadata(library: ExternalLibrary) {
        val out = metadataFile(library.file)
        val temp = File(out.parentFile, out.name + ".tmp")
        val json = JSONObject()
            .put("schemaVersion", 1)
            .put("name", library.name)
            .put("sha256", library.sha256)
            .put("importedAt", library.importedAt)
            .put("abi", library.abi)
            .put("kind", library.kind.name)
            .put("version", library.version ?: JSONObject.NULL)
            .put("commit", library.commit ?: JSONObject.NULL)
            .put("validation", library.validation)
        temp.writeText(json.toString(2))
        if (!temp.renameTo(out)) {
            out.writeText(json.toString(2))
            temp.delete()
        }
    }

    private fun metadataFile(file: File): File = File(file.parentFile, file.name + ".json")

    private fun queryDisplayName(uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return sanitizeLibraryName(
            fromProvider?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "imported.so",
        )
    }

    private fun sanitizeLibraryName(name: String): String {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(96)
            .ifBlank { "imported.so" }
        return if (safe.endsWith(".so", ignoreCase = true)) safe else safe + ".so"
    }

    private fun validationLabel(kind: ExternalLibraryKind): String =
        externalLibraryValidationLabel(kind)

    private fun copyLimited(input: InputStream, output: OutputStream, limit: Long) {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) error("文件超过 ${limit / 1024 / 1024} MiB")
            output.write(buffer, 0, read)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_LIBRARY_BYTES = 128L * 1024 * 1024
    }
}

internal fun classifyExternalLibrary(inspection: BinaryInspection): ExternalLibraryKind? = when {
    inspection.hasSfpewMarker && inspection.hasEglEntryPoints -> ExternalLibraryKind.SFPEW
    inspection.hasMobileGlMarker &&
        (inspection.hasDriverPostEntryPoint || inspection.hasEglEntryPoints) ->
        ExternalLibraryKind.RENDERER
    else -> null
}

internal fun externalLibraryValidationLabel(kind: ExternalLibraryKind): String = when (kind) {
    ExternalLibraryKind.RENDERER -> "AArch64 ELF · MobileGL 渲染器符号校验通过"
    ExternalLibraryKind.SFPEW -> "AArch64 ELF · SFPEW 符号校验通过"
    ExternalLibraryKind.UNKNOWN -> "AArch64 ELF · 未识别库类型"
}

internal fun validateArm64SharedObject(file: File) {
    val header = ByteArray(64)
    val read = file.inputStream().use { it.read(header) }
    if (read < 52) error("不是有效的 ELF 文件")
    if (header[0] != 0x7F.toByte() || header[1] != 'E'.code.toByte() ||
        header[2] != 'L'.code.toByte() || header[3] != 'F'.code.toByte()
    ) error("不是 ELF 文件")
    if (header[4].toInt() != 2) error("不是 64 位 ELF")
    if (header[5].toInt() != 1) error("不是小端 ELF")
    val type = unsignedShortLE(header, 16)
    if (type != 3) error("不是共享库（ELF type=$type，需要 ET_DYN）")
    val machine = unsignedShortLE(header, 18)
    if (machine != 0xB7) error("不是 AArch64 共享库（e_machine=$machine）")
}

private fun unsignedShortLE(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 8)
