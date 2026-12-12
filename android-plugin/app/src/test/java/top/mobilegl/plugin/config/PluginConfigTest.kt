// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginConfigTest {
    @Test
    fun jsonRoundTripPreservesSettings() {
        val expected = PluginConfig(
            backend = "DirectGLES",
            sfpewEnabled = true,
            selfTestLibraryPath = "/data/app/test/libMobileGL.so",
            activeRendererLibPath = "/sdcard/MobileGL/libs/libMobileGL.so",
            activeRendererVersion = "26.0.9",
            activeRendererCommit = "a1b2c3d",
            activeRendererSha256 = "a".repeat(64),
            env = linkedMapOf(
                "MOBILEGL_BACKEND_TYPE" to "DirectGLES",
                "MOBILEGL_ESPRYT_USE_ANGLE" to "1",
                "LIBGL_ES" to "3",
            ),
        )

        assertEquals(expected, PluginConfig.fromJson(expected.toJson()))
    }

    @Test
    fun missingNullableFieldsRemainNull() {
        val parsed = PluginConfig.fromJson(org.json.JSONObject())

        assertEquals("DirectVulkan", parsed.backend)
        assertNull(parsed.selfTestLibraryPath)
        assertNull(parsed.activeRendererLibPath)
        assertNull(parsed.activeRendererVersion)
        assertNull(parsed.activeRendererCommit)
        assertNull(parsed.activeRendererSha256)
    }

    @Test
    fun missingBackendUsesTheFlavorDefault() {
        val parsed = PluginConfig.fromJson(
            org.json.JSONObject(),
            defaultBackend = "DirectGLES",
        )

        assertEquals("DirectGLES", parsed.backend)
    }
}
