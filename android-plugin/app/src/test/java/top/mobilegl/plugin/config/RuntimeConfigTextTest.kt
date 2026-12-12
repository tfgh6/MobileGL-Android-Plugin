// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeConfigTextTest {
    @Test
    fun readsKeysAndIgnoresCommentsAndEqualsInsideValues() {
        val text = """
            # MOBILEGL_BACKEND_TYPE=DirectGLES
            MOBILEGL_BACKEND_TYPE = DirectVulkan
            TOKEN = abc=def
        """.trimIndent()

        assertEquals(
            "DirectVulkan",
            RuntimeConfigText.read(text, "MOBILEGL_BACKEND_TYPE", "fallback"),
        )
        assertEquals("abc=def", RuntimeConfigText.read(text, "TOKEN", "fallback"))
        assertEquals("fallback", RuntimeConfigText.read(text, "MISSING", "fallback"))
    }

    @Test
    fun replacesEveryDuplicateAndPreservesTheFinalNewline() {
        val text = "AA=1\nBB=2\nAA=3\n"
        val updated = RuntimeConfigText.set(text, "AA", "9")

        assertEquals("AA=9\nBB=2\n", updated)
        assertFalse(updated.lineSequence().count { it.startsWith("AA=") } > 1)
    }

    @Test
    fun appendsWithoutAnEmptyLeadingLine() {
        assertEquals("AA=1", RuntimeConfigText.set("", "AA", "1"))
        assertEquals("AA=1\nBB=2\n", RuntimeConfigText.set("AA=1\n", "BB", "2"))
    }

    @Test
    fun defaultTemplateUsesTheSelectedFlavorBackend() {
        val template = RuntimeConfigText.defaultTemplate("DirectGLES")

        assertEquals(
            "DirectGLES",
            RuntimeConfigText.read(template, "MOBILEGL_BACKEND_TYPE", "missing"),
        )
        generatedConfigDefaults
            .filterKeys { it != generatedConfigBackendKey }
            .forEach { (key, value) ->
                assertEquals(value, RuntimeConfigText.read(template, key, "missing"))
            }
        generatedLauncherNormalEnv.forEach { (key, value) ->
            assertEquals(value, RuntimeConfigText.read(template, key, "missing"))
        }
    }

    @Test
    fun booleanValuesUseOneConsistentEncoding() {
        assertEquals(true, RuntimeConfigText.isEnabled("1"))
        assertEquals(true, RuntimeConfigText.isEnabled("true"))
        assertEquals(false, RuntimeConfigText.isEnabled("0"))
        assertEquals("1", RuntimeConfigText.encodeEnabled(true))
        assertEquals("0", RuntimeConfigText.encodeEnabled(false))
    }

    @Test
    fun rejectsControlCharactersInRuntimeValues() {
        assertEquals(true, RuntimeConfigText.isSafeValue("libMobileGL.so"))
        assertEquals(false, RuntimeConfigText.isSafeValue("value\nINJECTED=1"))
        assertEquals(false, RuntimeConfigText.isSafeValue("value\u0000suffix"))
    }

    @Test
    fun rejectsInvalidKeysAndMultilineValues() {
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeConfigText.set("", "bad-key", "1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            RuntimeConfigText.set("", "GOOD_KEY", "1\nINJECTED=1")
        }
    }

    @Test
    fun mergesRawTextBackIntoPluginConfig() {
        val base = PluginConfig(backend = "DirectVulkan")
        val text = """
            MOBILEGL_BACKEND_TYPE=DirectGLES
            RENDERER_MODE=sfpew
            RENDERER_SO=/sdcard/MobileGL/libs/test.so
            RENDERER_SHA256=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa
            MOBILEGL_ESPRYT_USE_ANGLE=1
        """.trimIndent()

        val merged = RuntimeConfigText.mergeInto(base, text)

        assertEquals("DirectGLES", merged.backend)
        assertEquals(true, merged.sfpewEnabled)
        assertEquals("/sdcard/MobileGL/libs/test.so", merged.activeRendererLibPath)
        assertEquals("/sdcard/MobileGL/libs/test.so", merged.selfTestLibraryPath)
        assertEquals("a".repeat(64), merged.activeRendererSha256)
        assertEquals("1", merged.env["MOBILEGL_ESPRYT_USE_ANGLE"])
        assertEquals("DirectGLES", merged.env["MOBILEGL_BACKEND_TYPE"])
        assertFalse(merged.env.containsKey("RENDERER_MODE"))
        assertFalse(merged.env.containsKey("RENDERER_SO"))
        assertFalse(merged.env.containsKey("RENDERER_SHA256"))
    }

    @Test
    fun rendersPinnedExternalRendererConfiguration() {
        val hash = "ABCDEF".repeat(10) + "ABCD"
        val text = RuntimeConfigText.render(
            PluginConfig(
                backend = "DirectVulkan",
                activeRendererLibPath = "/sdcard/MobileGL/libs/test.so",
                activeRendererSha256 = hash,
            ),
        )

        assertTrue(text.contains("RENDERER_MODE=direct"))
        assertTrue(text.contains("RENDERER_SO=/sdcard/MobileGL/libs/test.so"))
        assertTrue(text.contains("RENDERER_SHA256=${hash.lowercase()}"))
    }
}
