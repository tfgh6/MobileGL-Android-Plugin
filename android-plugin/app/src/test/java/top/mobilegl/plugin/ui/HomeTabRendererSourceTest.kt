// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import top.mobilegl.plugin.renderer.RendererLoadStatus

class HomeTabRendererSourceTest {
    @Test
    fun reportsTheLibraryKindResolvedByTheRendererProcess() {
        assertEquals("外置库", rendererLibraryTypeLabel(status("external"), false))
        assertEquals("内置库", rendererLibraryTypeLabel(status("bundled"), true))
    }

    @Test
    fun reportsUnloadedWhenTheLastInitializationResolvedNoLibrary() {
        assertEquals("未加载", rendererLibraryTypeLabel(status("none"), true))
    }

    @Test
    fun fallsBackToTheConfiguredSourceBeforeTheFirstGameLaunch() {
        assertEquals("外置库", rendererLibraryTypeLabel(null, true))
        assertEquals("内置库", rendererLibraryTypeLabel(null, false))
    }

    private fun status(libraryKind: String) = RendererLoadStatus(
        ok = libraryKind != "none",
        requestedMode = "direct",
        requestedLibrary = null,
        expectedSha256 = null,
        resolvedLibraryKind = libraryKind,
        resolvedLibrary = null,
        externalSelected = false,
        externalLoaded = libraryKind == "external",
        fallbackUsed = false,
        missingSymbols = 0,
        error = null,
        writtenAt = 0L,
    )
}
