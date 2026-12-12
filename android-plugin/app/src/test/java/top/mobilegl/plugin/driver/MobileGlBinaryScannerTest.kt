// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.driver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

class MobileGlBinaryScannerTest {
    @Test
    fun findsMetadataSplitAcrossTheStreamingBufferBoundary() {
        val marker = "MobileGL v26.0.9 GIT@abc1234".toByteArray(Charsets.ISO_8859_1)
        val bytes = ByteArray(256 * 1024 + marker.size)
        System.arraycopy(marker, 0, bytes, 256 * 1024 - 4, marker.size)

        val (version, commit) = scanMobileGlVersion(ByteArrayInputStream(bytes))

        assertEquals("26.0.9", version)
        assertEquals("abc1234", commit)
    }

    @Test
    fun picksTheNearestVersionAndCommitPair() {
        val text = buildString {
            append("MobileGL 1.2.3")
            append("x".repeat(20))
            append("GIT@aaaaaa")
            append("x".repeat(400))
            append("GIT@fffff0")
            append("x".repeat(400))
            append("MobileGL 2.3.4 GIT@bbbbbb")
        }

        val (version, commit) =
            scanMobileGlVersion(ByteArrayInputStream(text.toByteArray(Charsets.ISO_8859_1)))

        assertEquals("2.3.4", version)
        assertEquals("bbbbbb", commit)
    }

    @Test(timeout = 2_000)
    fun capsRepeatedBuildMetadataCandidates() {
        val text = buildString {
            repeat(5_000) {
                append("MobileGL 1.2.3 x GIT@aaaaaa\n")
            }
            append("MobileGL 26.12-dev GIT@7a04609")
        }

        val (version, commit) =
            scanMobileGlVersion(ByteArrayInputStream(text.toByteArray(Charsets.ISO_8859_1)))

        assertEquals("26.12-dev", version)
        assertEquals("7a04609", commit)
    }

    @Test
    fun reportsACommitWhenNoVersionStringExists() {
        val (version, commit) = scanMobileGlVersion(
            ByteArrayInputStream("prefix GIT@123abc suffix".toByteArray()),
        )

        assertNull(version)
        assertEquals("123abc", commit)
    }

    @Test
    fun validatesMobileGlMetadataWithoutLoadingAString() {
        val valid = tempFile("header MobileGL nativeRunDriverPost footer")
        val invalid = tempFile("header MobileGL only footer")
        try {
            assertTrue(isMobileGlLibrary(valid))
            assertFalse(isMobileGlLibrary(invalid))
        } finally {
            valid.delete()
            invalid.delete()
        }
    }

    @Test
    fun recognizesSfpewAndRejectsUnknownLibraries() {
        val sfpew = inspectBinary(
            ByteArrayInputStream("SimpleFPE eglGetDisplay glGetString".toByteArray()),
        )
        val unknown = inspectBinary(
            ByteArrayInputStream("eglGetDisplay glGetString".toByteArray()),
        )

        assertEquals(ExternalLibraryKind.SFPEW, classifyExternalLibrary(sfpew))
        assertNull(classifyExternalLibrary(unknown))
    }

    @Test
    fun elfbranchValidatorRequiresAarch64SharedObject() {
        val valid = tempFile("")
        val wrongMachine = tempFile("")
        try {
            valid.writeBytes(elfHeader(machine = 0xB7))
            wrongMachine.writeBytes(elfHeader(machine = 0x3E))

            validateArm64SharedObject(valid)
            val failure = runCatching { validateArm64SharedObject(wrongMachine) }.exceptionOrNull()
            assertTrue(failure?.message.orEmpty().contains("AArch64"))
        } finally {
            valid.delete()
            wrongMachine.delete()
        }
    }

    private fun tempFile(content: String): File =
        File.createTempFile("mobilegl-scanner-", ".so").apply {
            writeText(content, Charsets.ISO_8859_1)
            deleteOnExit()
        }

    private fun elfHeader(machine: Int): ByteArray = ByteArray(64).apply {
        this[0] = 0x7F
        this[1] = 'E'.code.toByte()
        this[2] = 'L'.code.toByte()
        this[3] = 'F'.code.toByte()
        this[4] = 2
        this[5] = 1
        this[16] = 3
        this[17] = 0
        this[18] = (machine and 0xFF).toByte()
        this[19] = ((machine shr 8) and 0xFF).toByte()
    }
}
