// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import top.mobilegl.plugin.selftest.SelfTestIdentity
import top.mobilegl.plugin.selftest.SelfTestResult

class HomeTabRendererSourceTest {
    @Test
    fun reportsTheExternalLibraryTestedByDriverPost() {
        val report = report("/data/user/0/top.mobilegl.plugin.ui/files/libraries/test.so")

        assertEquals("外置库", rendererLibraryTypeLabel(report, configuredExternalRenderer = false))
    }

    @Test
    fun reportsBundledWhenDriverPostHasNoExternalLibraryIdentity() {
        assertEquals("内置库", rendererLibraryTypeLabel(report(null), false))
    }

    @Test
    fun fallsBackToTheConfiguredSourceWhileDriverPostIsPending() {
        assertEquals("外置库", rendererLibraryTypeLabel(null, true))
        assertEquals("内置库", rendererLibraryTypeLabel(null, false))
    }

    private fun report(libraryPath: String?) = SelfTestResult(
        ok = true,
        error = null,
        backends = emptyList(),
        rawJson = "{}",
        finishedAt = 0L,
        identity = SelfTestIdentity(
            libraryPath = libraryPath,
            librarySha256 = libraryPath?.let { "a".repeat(64) },
            configFingerprint = "b".repeat(64),
        ),
    )
}
