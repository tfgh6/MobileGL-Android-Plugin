// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.renderer

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProxyIntegrationTest {
    @Test
    fun externalLibraryLoadsThroughMemfd() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val external = bundledMobileGl(context)
        val status = runProxy(
            """
            MOBILEGL_BACKEND_TYPE=DirectVulkan
            RENDERER_MODE=direct
            RENDERER_SO=${external.absolutePath}
            RENDERER_SHA256=${sha256(external)}
            RENDERER_ALLOW_FALLBACK=0
            """.trimIndent(),
        )

        assertTrue(status.ok)
        assertTrue(status.externalSelected)
        assertTrue(status.externalLoaded)
        assertFalse(status.fallbackUsed)
        assertTrue(status.resolvedLibraryKind == "external")
    }

    @Test
    fun hashMismatchFailsClosed() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val external = bundledMobileGl(context)
        val status = runProxy(
            """
            MOBILEGL_BACKEND_TYPE=DirectVulkan
            RENDERER_MODE=direct
            RENDERER_SO=${external.absolutePath}
            RENDERER_SHA256=${"0".repeat(64)}
            RENDERER_ALLOW_FALLBACK=0
            """.trimIndent(),
        )

        assertFalse(status.ok)
        assertTrue(status.externalSelected)
        assertFalse(status.externalLoaded)
        assertFalse(status.fallbackUsed)
        assertTrue(status.error.orEmpty().isNotBlank())
    }

    @Test
    fun fallbackIsOnlyUsedWhenExplicitlyAllowedAndIsReported() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val external = bundledMobileGl(context)
        val status = runProxy(
            """
            MOBILEGL_BACKEND_TYPE=DirectVulkan
            RENDERER_MODE=direct
            RENDERER_SO=${external.absolutePath}
            RENDERER_SHA256=${"0".repeat(64)}
            RENDERER_ALLOW_FALLBACK=1
            """.trimIndent(),
        )

        assertTrue(status.ok)
        assertTrue(status.externalSelected)
        assertFalse(status.externalLoaded)
        assertTrue(status.fallbackUsed)
        assertTrue(status.resolvedLibraryKind == "bundled")
    }

    private fun bundledMobileGl(context: android.content.Context): File {
        val source = File(context.applicationInfo.nativeLibraryDir, "libMobileGL.so")
        check(source.isFile) { "bundled libMobileGL.so is missing" }
        val target = File(context.cacheDir, "proxy-external-${UUID.randomUUID()}.so")
        source.copyTo(target, overwrite = true)
        return target
    }

    private fun runProxy(configText: String): RendererLoadStatus {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        terminateProxyProcess(context)
        val config = File(context.cacheDir, "proxy-config-${UUID.randomUUID()}.conf")
        val statusFile = File(context.cacheDir, "proxy-status-${UUID.randomUUID()}.json")
        val doneFile = File(statusFile.absolutePath + ".done")
        config.writeText(configText)
        try {
            val intent = Intent(context, ProxyIntegrationService::class.java).apply {
                putExtra(ProxyIntegrationService.EXTRA_CONFIG_PATH, config.absolutePath)
                putExtra(ProxyIntegrationService.EXTRA_STATUS_PATH, statusFile.absolutePath)
            }
            check(context.startService(intent) != null)
            val deadline = System.currentTimeMillis() + 30_000
            while (!doneFile.isFile && System.currentTimeMillis() < deadline) {
                Thread.sleep(100)
            }
            check(doneFile.isFile) { "proxy integration service timed out" }
            val error = doneFile.readText()
            check(error.isBlank()) { "proxy integration failed: $error" }
            return parseRendererLoadStatus(statusFile.readText())
        } finally {
            terminateProxyProcess(context)
        }
    }

    private fun terminateProxyProcess(context: Context) {
        // System.loadLibrary caches DSOs for the lifetime of a process, so each
        // scenario must get a fresh :proxytest process to run C constructors again.
        val expectedName = "${context.packageName}:proxytest"
        val activityManager = checkNotNull(context.getSystemService(ActivityManager::class.java))
        val deadline = System.currentTimeMillis() + 5_000
        while (true) {
            val process = activityManager.runningAppProcesses
                ?.firstOrNull { it.processName == expectedName }
                ?: return
            android.os.Process.killProcess(process.pid)
            check(System.currentTimeMillis() < deadline) {
                "proxy integration process did not terminate"
            }
            Thread.sleep(50)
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
}
