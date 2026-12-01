// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.driver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExternalLibraryTest {
    @Test
    fun privateOnlyRendererCannotBeActivatedForTheLauncher() {
        val privateFile = File.createTempFile("mobilegl-private-", ".so").apply {
            writeBytes(byteArrayOf(1))
            deleteOnExit()
        }
        val library = rendererLibrary(privateFile, sharedFile = null)

        assertNull(library.gameLoadPath())
        assertFalse(library.canBeActivated())
        assertTrue(library.matchesRuntimePath(privateFile.absolutePath))
    }

    @Test
    fun sharedRendererExposesItsLauncherReadablePath() {
        val privateFile = File.createTempFile("mobilegl-private-", ".so").apply {
            writeBytes(byteArrayOf(1))
            deleteOnExit()
        }
        val sharedFile = File.createTempFile("mobilegl-shared-", ".so").apply {
            writeBytes(byteArrayOf(1))
            deleteOnExit()
        }
        val library = rendererLibrary(privateFile, sharedFile)

        assertEquals(sharedFile.absolutePath, library.gameLoadPath())
        assertTrue(library.canBeActivated())
        assertTrue(library.matchesRuntimePath(sharedFile.absolutePath))
    }

    private fun rendererLibrary(privateFile: File, sharedFile: File?): ExternalLibrary =
        ExternalLibrary(
            name = "libMobileGL.so",
            file = privateFile,
            sharedFile = sharedFile,
            size = privateFile.length(),
            sha256 = "00",
            importedAt = 0L,
            kind = ExternalLibraryKind.RENDERER,
        )
}
