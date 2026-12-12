// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.selftest

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import top.mobilegl.plugin.config.PluginConfig
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume

data class CheckItem(
    val name: String,
    val status: String,
    val detail: String,
)

data class DriverBug(
    val name: String,
    val verdict: String,
    val detail: String,
)

data class FormatRow(
    val name: String,
    val fullMask: Long,
    val caveatMask: Long,
)

data class FormatTarget(
    val name: String,
    val rows: List<FormatRow>,
)

data class FormatCapabilities(
    val capabilities: List<String>,
    val targets: List<FormatTarget>,
)

data class BackendReport(
    val backend: String,
    val available: Boolean,
    val verdict: String,
    val renderer: String,
    val checks: List<CheckItem>,
    val knownDriverBugs: List<DriverBug>,
    val formatCapabilities: FormatCapabilities?,
)

data class SelfTestResult(
    val ok: Boolean,
    val error: String?,
    val backends: List<BackendReport>,
    val rawJson: String,
    val finishedAt: Long,
    val identity: SelfTestIdentity? = null,
)

data class SelfTestIdentity(
    val libraryPath: String?,
    val librarySha256: String?,
    val configFingerprint: String,
)

data class MobileGlBuildInfo(
    val version: String?,
    val commit: String?,
)

fun extractMobileGlBuildInfo(result: SelfTestResult): MobileGlBuildInfo {
    val text = buildString {
        result.backends.forEach { backend ->
            appendLine(backend.renderer)
            backend.checks.forEach { check ->
                appendLine(check.name)
                appendLine(check.detail)
            }
        }
    }
    val version = Regex("MobileGL\\s+v?([0-9][0-9A-Za-z._+\\-]{0,40})")
        .find(text)
        ?.groupValues
        ?.getOrNull(1)
    val commit = Regex("GIT@([0-9a-fA-F]{6,40})")
        .find(text)
        ?.groupValues
        ?.getOrNull(1)
    return MobileGlBuildInfo(version, commit)
}

/**
 * Runs MobileGL's official Driver POST (same libMobileGL JNI entry the upstream
 * Action APK uses) and parses the full report: checks, known driver bugs and the
 * format capability matrix. This is the same JSON PostActivity renders upstream.
 */
class SelfTestRepository(private val context: Context) {
    private val dir = File(context.filesDir, "plugin")
    private val lastReport = File(dir, "last-post.json")
    private val lastReportMetadata = File(dir, "last-post.meta.json")
    private val runMutex = Mutex()

    @Volatile
    private var cached: SelfTestResult? = null

    suspend fun cachedFor(
        config: PluginConfig,
        libraryPath: String? = null,
    ): SelfTestResult? = withContext(Dispatchers.IO) {
        val identity = buildIdentity(config, libraryPath)
        val stored = cached ?: loadLast()
        stored?.takeIf { it.identity == identity }
    }

    suspend fun run(config: PluginConfig, libraryPath: String? = null): SelfTestResult =
        withContext(Dispatchers.IO) {
            runMutex.withLock {
                val identity = buildIdentity(config, libraryPath)
                val raw = try {
                    withTimeout(SELF_TEST_TIMEOUT_MS) {
                        runInWorker(config, libraryPath)
                    }
                } catch (timeout: TimeoutCancellationException) {
                    return@withLock failureResult(
                        timeout.message ?: "driver POST timed out",
                        identity,
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Throwable) {
                    return@withLock failureResult(
                        failure.message ?: failure.toString(),
                        identity,
                    )
                }
                val parsed = parse(raw)
                val result = parsed.copy(
                    finishedAt = System.currentTimeMillis(),
                    identity = identity,
                )
                cached = result
                save(result)
                result
            }
        }

    private suspend fun runInWorker(config: PluginConfig, libraryPath: String?): String =
        suspendCancellableCoroutine<String> { continuation ->
            val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
                override fun onReceiveResult(resultCode: Int, resultData: Bundle) {
                    if (!continuation.isActive) return
                    val error = resultData.getString(SelfTestWorkerService.EXTRA_ERROR)
                    val resultPath = resultData.getString(SelfTestWorkerService.EXTRA_RESULT_PATH)
                    if (
                        resultCode != SelfTestWorkerService.RESULT_OK ||
                        resultPath.isNullOrBlank()
                    ) {
                        continuation.resumeWith(
                            Result.failure(
                                IllegalStateException(
                                    "driver POST failed: ${error ?: "unknown worker error"}",
                                ),
                            ),
                        )
                        return
                    }
                    val raw = runCatching {
                        val file = File(resultPath)
                        try {
                            file.readText()
                        } finally {
                            file.delete()
                        }
                    }.getOrElse {
                        continuation.resumeWith(Result.failure(it))
                        return
                    }
                    continuation.resume(raw)
                }
            }
            val intent = Intent(context, SelfTestWorkerService::class.java).apply {
                putExtra(SelfTestWorkerService.EXTRA_CONFIG_JSON, config.toJson().toString())
                putExtra(SelfTestWorkerService.EXTRA_LIBRARY_PATH, libraryPath)
                putExtra(SelfTestWorkerService.EXTRA_RESULT_RECEIVER, receiver)
            }
            continuation.invokeOnCancellation {
                context.stopService(Intent(context, SelfTestWorkerService::class.java))
            }
            if (context.startService(intent) == null) {
                continuation.resumeWith(
                    Result.failure(
                        IllegalStateException("self-test worker service did not start"),
                    ),
                )
            }
        }

    private fun loadLast(): SelfTestResult? {
        if (!lastReport.isFile || !lastReportMetadata.isFile) return null
        return runCatching {
            val metadata = JSONObject(lastReportMetadata.readText())
            val storedRaw = lastReport.readText()
            if (metadata.optString("rawSha256") != sha256Text(storedRaw)) return null
            val identity = SelfTestIdentity(
                libraryPath = metadata.optString("libraryPath").takeUnless {
                    it.isBlank() || it == "null"
                },
                librarySha256 = metadata.optString("librarySha256").takeUnless {
                    it.isBlank() || it == "null"
                },
                configFingerprint = metadata.getString("configFingerprint"),
            )
            parse(storedRaw).copy(
                finishedAt = metadata.optLong("finishedAt", lastReport.lastModified()),
                identity = identity,
            )
        }.getOrNull()
    }

    private fun failureResult(message: String, identity: SelfTestIdentity): SelfTestResult {
        val raw = JSONObject().put("error", message).toString()
        val result = SelfTestResult(
            ok = false,
            error = message,
            backends = emptyList(),
            rawJson = raw,
            finishedAt = System.currentTimeMillis(),
            identity = identity,
        )
        cached = result
        clearSavedReport()
        return result
    }

    private fun clearSavedReport() {
        lastReport.delete()
        lastReportMetadata.delete()
        File(dir, "last-post.json.tmp").delete()
        File(dir, "last-post.meta.json.tmp").delete()
    }

    private fun save(result: SelfTestResult) {
        runCatching {
            dir.mkdirs()
            val raw = result.rawJson.ifBlank {
                JSONObject().put("error", result.error ?: "driver POST returned no report").toString()
            }
            val tmp = File(dir, "last-post.json.tmp")
            tmp.writeText(raw)
            if (!tmp.renameTo(lastReport)) {
                lastReport.writeText(raw)
                tmp.delete()
            }
            val identity = result.identity ?: return@runCatching
            val metadata = JSONObject()
                .put("schemaVersion", 1)
                .put("finishedAt", result.finishedAt)
                .put("rawSha256", sha256Text(raw))
                .put("libraryPath", identity.libraryPath ?: JSONObject.NULL)
                .put("librarySha256", identity.librarySha256 ?: JSONObject.NULL)
                .put("configFingerprint", identity.configFingerprint)
            val metadataTmp = File(dir, "last-post.meta.json.tmp")
            metadataTmp.writeText(metadata.toString(2))
            if (!metadataTmp.renameTo(lastReportMetadata)) {
                lastReportMetadata.writeText(metadata.toString(2))
                metadataTmp.delete()
            }
        }
    }

    private fun buildIdentity(
        config: PluginConfig,
        libraryPath: String?,
    ): SelfTestIdentity {
        val normalizedPath = libraryPath?.takeIf { it.isNotBlank() }
        return SelfTestIdentity(
            libraryPath = normalizedPath,
            librarySha256 = normalizedPath?.let(::sha256OrNull),
            configFingerprint = selfTestConfigFingerprint(config),
        )
    }

    private fun sha256OrNull(path: String): String? = runCatching {
        sha256File(File(path))
    }.getOrNull()

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256Text(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun parse(raw: String): SelfTestResult {
        val root = runCatching { JSONObject(raw) }.getOrElse {
            return SelfTestResult(false, "自检返回的不是合法 JSON", emptyList(), raw, System.currentTimeMillis())
        }
        val error = root.optString("error", "")
        if (error.isNotEmpty()) {
            return SelfTestResult(false, error, emptyList(), raw, System.currentTimeMillis())
        }

        val reports = mutableListOf<BackendReport>()
        val array = root.optJSONArray("backends")
        if (array != null) {
            for (i in 0 until array.length()) {
                array.optJSONObject(i)?.let { reports.add(parseBackend(it, "backend")) }
            }
        } else {
            // Upstream extractBackends() accepts these four section names.
            val keys = listOf(
                "gles" to "DirectGLES",
                "DirectGLES" to "DirectGLES",
                "vulkan" to "DirectVulkan",
                "DirectVulkan" to "DirectVulkan",
            )
            val seen = mutableSetOf<String>()
            keys.forEach { (key, title) ->
                root.optJSONObject(key)?.let { backend ->
                    if (!backend.has("backend") && !backend.has("name")) {
                        runCatching { backend.put("backend", key) }
                    }
                    val parsed = parseBackend(backend, title)
                    if (seen.add(parsed.backend + "|" + parsed.renderer)) reports.add(parsed)
                }
            }
        }
        if (reports.isEmpty()) {
            return SelfTestResult(false, "自检报告中没有后端段落", emptyList(), raw, System.currentTimeMillis())
        }
        return SelfTestResult(true, null, reports, raw, System.currentTimeMillis())
    }

    private fun parseBackend(json: JSONObject, nameHint: String): BackendReport {
        val name = json.optString("backend").ifEmpty {
            json.optString("name").ifEmpty { nameHint }
        }
        val checks = mutableListOf<CheckItem>()
        json.optJSONArray("checks")?.let { array ->
            for (i in 0 until array.length()) {
                val check = array.optJSONObject(i) ?: continue
                checks.add(
                    CheckItem(
                        name = check.optString("name", "check"),
                        status = check.optString("status", "INFO"),
                        detail = check.optString("detail", check.optString("message", "")),
                    )
                )
            }
        }
        val bugs = mutableListOf<DriverBug>()
        json.optJSONArray("knownDriverBugs")?.let { array ->
            for (i in 0 until array.length()) {
                val bug = array.optJSONObject(i) ?: continue
                bugs.add(
                    DriverBug(
                        name = bug.optString("name", "unnamed bug"),
                        verdict = bug.optString("verdict", "UNFIXABLE"),
                        detail = bug.optString("detail", ""),
                    )
                )
            }
        }
        return BackendReport(
            backend = name,
            available = json.optBoolean("available", true),
            verdict = json.optString("verdict", "UNKNOWN"),
            renderer = json.optString("renderer", ""),
            checks = checks,
            knownDriverBugs = bugs,
            formatCapabilities = parseFormatCapabilities(json.optJSONObject("formatCapabilities")),
        )
    }

    private fun parseFormatCapabilities(json: JSONObject?): FormatCapabilities? {
        if (json == null) return null
        val capabilities = mutableListOf<String>()
        json.optJSONArray("capabilities")?.let { array ->
            for (i in 0 until array.length()) capabilities.add(array.optString(i, "capability $i"))
        }
        val targets = mutableListOf<FormatTarget>()
        json.optJSONArray("targets")?.let { array ->
            for (i in 0 until array.length()) {
                val target = array.optJSONObject(i) ?: continue
                val rows = mutableListOf<FormatRow>()
                target.optJSONArray("rows")?.let { rowsArray ->
                    for (j in 0 until rowsArray.length()) {
                        val row = rowsArray.optJSONArray(j) ?: continue
                        if (row.length() < 3) continue
                        rows.add(
                            FormatRow(
                                name = row.optString(0, "Unknown"),
                                fullMask = row.optLong(1, 0L),
                                caveatMask = row.optLong(2, 0L),
                            )
                        )
                    }
                }
                targets.add(FormatTarget(target.optString("name", "Unknown target"), rows))
            }
        }
        if (capabilities.isEmpty() || targets.isEmpty()) return null
        return FormatCapabilities(capabilities, targets)
    }

    private companion object {
        const val SELF_TEST_TIMEOUT_MS = 500_000L
    }
}

internal fun selfTestConfigFingerprint(config: PluginConfig): String {
    val canonical = buildString {
        append("backend=").append(config.backend).append('\u001E')
        append("sfpew=").append(config.sfpewEnabled).append('\u001E')
        append("renderer=").append(config.activeRendererLibPath.orEmpty()).append('\u001E')
        append("renderer_sha256=").append(config.activeRendererSha256.orEmpty()).append('\u001E')
        config.env.toSortedMap().forEach { (key, value) ->
            append("env:").append(key).append('=').append(value).append('\u001E')
        }
    }
    return MessageDigest.getInstance("SHA-256")
        .digest(canonical.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
