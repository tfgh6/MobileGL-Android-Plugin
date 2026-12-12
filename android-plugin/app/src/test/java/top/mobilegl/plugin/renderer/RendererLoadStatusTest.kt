// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererLoadStatusTest {
    @Test
    fun parsesFailedExternalLoadWithoutAcceptingFallback() {
        val status = parseRendererLoadStatus(
            """
            {
              "writtenAt": 123,
              "requestedMode": "direct",
              "requestedLibrary": "/sdcard/MobileGL/libs/test.so",
              "expectedSha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "resolvedLibraryKind": "none",
              "resolvedLibrary": "",
              "externalSelected": true,
              "externalLoaded": false,
              "fallbackUsed": false,
              "loaded": false,
              "missingSymbols": 2900,
              "error": "renderer SHA-256 mismatch"
            }
            """.trimIndent(),
        )

        assertFalse(status.ok)
        assertTrue(status.externalSelected)
        assertFalse(status.externalLoaded)
        assertFalse(status.fallbackUsed)
        assertEquals(2900, status.missingSymbols)
        assertEquals("renderer SHA-256 mismatch", status.error)
    }

    @Test
    fun parsesSuccessfulExternalLoad() {
        val status = parseRendererLoadStatus(
            """
            {
              "requestedMode": "sfpew",
              "requestedLibrary": "/sdcard/MobileGL/libs/test.so",
              "resolvedLibraryKind": "external",
              "resolvedLibrary": "/proc/self/fd/42",
              "externalSelected": true,
              "externalLoaded": true,
              "fallbackUsed": false,
              "loaded": true,
              "missingSymbols": 12
            }
            """.trimIndent(),
        )

        assertTrue(status.ok)
        assertTrue(status.externalLoaded)
        assertEquals("external", status.resolvedLibraryKind)
        assertEquals(12, status.missingSymbols)
    }
}
