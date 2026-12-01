// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.selftest

import org.junit.Assert.assertEquals
import org.junit.Test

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
                            detail = "4.6.0 MobileGL 26.11, Direct (Vulkan) Backend, GIT@c2b6105",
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

        assertEquals("26.11", build.version)
        assertEquals("c2b6105", build.commit)
    }
}
