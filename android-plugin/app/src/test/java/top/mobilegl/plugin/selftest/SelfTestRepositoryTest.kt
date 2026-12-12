// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.selftest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import top.mobilegl.plugin.config.PluginConfig

class SelfTestRepositoryTest {
    @Test
    fun extractsVersionAndCommitFromDriverPostGlVersion() {
        val result = SelfTestResult(
            ok = true,
            error = null,
            backends = listOf(
                BackendReport(
                    backend = "DirectVulkan",
                    available = true,
                    verdict = "OK",
                    renderer = "Magma (MobileGL Core)",
                    checks = listOf(
                        CheckItem(
                            name = "reported GL_VERSION",
                            status = "PASS",
                            detail = "4.6.0 MobileGL 26.12-dev, Direct (Vulkan) Backend, GIT@7a04609",
                        ),
                    ),
                    knownDriverBugs = emptyList(),
                    formatCapabilities = null,
                ),
            ),
            rawJson = "{}",
            finishedAt = 0L,
        )

        val build = extractMobileGlBuildInfo(result)

        assertEquals("26.12-dev", build.version)
        assertEquals("7a04609", build.commit)
    }

    @Test
    fun configFingerprintIgnoresEnvironmentMapOrdering() {
        val first = PluginConfig(
            backend = "DirectGLES",
            env = linkedMapOf(
                "LIBGL_ES" to "3",
                "MOBILEGL_BACKEND_TYPE" to "DirectGLES",
            ),
        )
        val second = first.copy(
            env = linkedMapOf(
                "MOBILEGL_BACKEND_TYPE" to "DirectGLES",
                "LIBGL_ES" to "3",
            ),
        )

        assertEquals(selfTestConfigFingerprint(first), selfTestConfigFingerprint(second))
    }

    @Test
    fun configFingerprintChangesWithRendererInputs() {
        val base = PluginConfig(backend = "DirectVulkan")
        val changedBackend = base.copy(backend = "DirectGLES")
        val changedSfpew = base.copy(sfpewEnabled = true)
        val changedExternal = base.copy(activeRendererLibPath = "/sdcard/MobileGL/libs/a.so")
        val changedRendererHash = base.copy(activeRendererSha256 = "a".repeat(64))
        val changedEnv = base.copy(
            env = base.env + ("MOBILEGL_FRAMES_IN_FLIGHT" to "2"),
        )

        val fingerprint = selfTestConfigFingerprint(base)
        assertNotEquals(fingerprint, selfTestConfigFingerprint(changedBackend))
        assertNotEquals(fingerprint, selfTestConfigFingerprint(changedSfpew))
        assertNotEquals(fingerprint, selfTestConfigFingerprint(changedExternal))
        assertNotEquals(fingerprint, selfTestConfigFingerprint(changedRendererHash))
        assertNotEquals(fingerprint, selfTestConfigFingerprint(changedEnv))
    }
}
