// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.mobilegl.plugin.selftest.BackendReport
import top.mobilegl.plugin.selftest.CheckItem
import top.mobilegl.plugin.selftest.SelfTestResult

class DeviceInfoTest {
    @Test
    fun extractsOnlyTheReportedOpenGlEsVersion() {
        val report = report(
            glesChecks = listOf(
                CheckItem(
                    "reported GL_VERSION",
                    "PASS",
                    "OpenGL ES 3.2.0 v1.r50p0 driver",
                ),
                CheckItem("OpenGL ES version", "PASS", "PASS"),
            ),
        )

        val versions = detectedDriverVersions(report)

        assertEquals("3.2.0", versions.gles)
    }

    @Test
    fun fallsBackToReportedGlVersionWhenTheNamedGlesCheckIsMissing() {
        val report = report(
            glesChecks = listOf(
                CheckItem(
                    "reported GL_VERSION",
                    "PASS",
                    "OpenGL ES 3.1 MobileGL 26.12-dev, GIT@7a04609",
                ),
            ),
        )

        assertEquals("3.1", detectedDriverVersions(report).gles)
    }

    @Test
    fun extractsOnlyTheVulkanApiVersion() {
        val report = report(
            vulkanChecks = listOf(
                CheckItem(
                    "Vulkan instance",
                    "PASS",
                    "Vulkan instance creation succeeded",
                ),
                CheckItem(
                    "Vulkan API version",
                    "PASS",
                    "loader version 1.3.290, API version 1.3.278",
                ),
            ),
        )

        assertEquals("1.3.278", detectedDriverVersions(report).vulkan)
    }

    @Test
    fun prefersExactVersionsPrintedInTheDriverRendererResults() {
        val report = report(
            glesRenderer =
                "Mali-G925-Immortalis MC12 (OpenGL ES 3.2 " +
                    "v1.r49p1-03bet0.4505ac1771886c7c25f13653ad4cdff7)",
            vulkanRenderer =
                "Mali-G925-Immortalis MC12 (Vulkan 1.3.278, driver 0x0c401000)",
            glesChecks = listOf(
                CheckItem("OpenGL ES version", "PASS", "OpenGL ES 3.2"),
            ),
            vulkanChecks = listOf(
                CheckItem("Vulkan instance", "PASS", "API version 1.3.0"),
            ),
        )

        val versions = detectedDriverVersions(report)

        assertEquals("3.2", versions.gles)
        assertEquals("1.3.278", versions.vulkan)
    }

    @Test
    fun missingDriverPostDoesNotFallBackToAnotherGraphicsProbe() {
        val versions = detectedDriverVersions(report = null)

        assertNull(versions.gles)
        assertNull(versions.vulkan)
    }

    private fun report(
        glesChecks: List<CheckItem> = emptyList(),
        vulkanChecks: List<CheckItem> = emptyList(),
        glesRenderer: String = "Espryt renderer",
        vulkanRenderer: String = "Magma renderer",
    ): SelfTestResult = SelfTestResult(
        ok = true,
        error = null,
        backends = listOf(
            BackendReport(
                backend = "DirectGLES",
                available = glesChecks.isNotEmpty(),
                verdict = "OK",
                renderer = glesRenderer,
                checks = glesChecks,
                knownDriverBugs = emptyList(),
                formatCapabilities = null,
            ),
            BackendReport(
                backend = "DirectVulkan",
                available = vulkanChecks.isNotEmpty(),
                verdict = "OK",
                renderer = vulkanRenderer,
                checks = vulkanChecks,
                knownDriverBugs = emptyList(),
                formatCapabilities = null,
            ),
        ),
        rawJson = "{}",
        finishedAt = 0L,
    )
}
