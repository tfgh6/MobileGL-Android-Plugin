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
    private val runMutex = Mutex()

    @Volatile
    private var cached: SelfTestResult? = null

    fun cached(): SelfTestResult? = cached ?: loadLast()

    suspend fun run(config: PluginConfig, libraryPath: String? = null): SelfTestResult =
        withContext(Dispatchers.IO) {
            runMutex.withLock {
                val raw = try {
                    withTimeout(SELF_TEST_TIMEOUT_MS) {
                        runInWorker(config, libraryPath)
                    }
                } catch (timeout: TimeoutCancellationException) {
                    return@withLock SelfTestResult(
                        ok = false,
                        error = timeout.message ?: "driver POST timed out",
                        backends = emptyList(),
                        rawJson = "",
                        finishedAt = System.currentTimeMillis(),
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Throwable) {
                    return@withLock SelfTestResult(
                        ok = false,
                        error = failure.message ?: failure.toString(),
                        backends = emptyList(),
                        rawJson = "",
                        finishedAt = System.currentTimeMillis(),
                    )
                }
                val parsed = parse(raw)
                val result = parsed.copy(finishedAt = System.currentTimeMillis())
                cached = result
                save(raw)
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

    fun rawShareText(): String = cached()?.rawJson ?: ""

    private fun loadLast(): SelfTestResult? {
        if (!lastReport.isFile) return null
        return runCatching { parse(lastReport.readText()).copy(finishedAt = lastReport.lastModified()) }.getOrNull()
    }

    private fun save(raw: String) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "last-post.json.tmp")
            tmp.writeText(raw)
            if (!tmp.renameTo(lastReport)) {
                lastReport.writeText(raw)
                tmp.delete()
            }
        }
    }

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
        const val SELF_TEST_TIMEOUT_MS = 120_000L
    }
}
