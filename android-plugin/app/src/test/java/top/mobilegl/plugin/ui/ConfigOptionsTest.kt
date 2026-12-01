// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.mobilegl.plugin.config.generatedConfigDefaults

class ConfigOptionsTest {
    @Test
    fun everyEditableKeyAppearsOnlyOnce() {
        val keys = ConfigOptions.sections
            .flatMap { it.items }
            .mapNotNull { item ->
                when (item) {
                    is ConfigItem.Select -> item.key
                    is ConfigItem.Text -> item.key
                    is ConfigItem.Toggle -> item.key
                    is ConfigItem.Heading -> null
                }
            }

        assertEquals(keys.size, keys.distinct().size)
    }

    @Test
    fun selectDefaultsAreValidAndObsoleteKeysAreGone() {
        val items = ConfigOptions.sections.flatMap { it.items }
        val obsolete = setOf(
            "MOBILEGL_DISABLE_SUBGROUP",
            "MOBILEGL_MAGMA_FRAMESINFLIGHT",
            "MOBILEGL_VULKAN_R11G11B10F_FALLBACK",
            "MOBILEGL_DISABLE_TEXTURE_VIEW",
            "SFPEW_NO_LIST_BATCH",
        )
        val keys = items.mapNotNull {
            when (it) {
                is ConfigItem.Select -> it.key
                is ConfigItem.Text -> it.key
                is ConfigItem.Toggle -> it.key
                is ConfigItem.Heading -> null
            }
        }.toSet()

        assertTrue(obsolete.intersect(keys).isEmpty())
        items.filterIsInstance<ConfigItem.Select>().forEach {
            assertTrue("${it.key} default must be selectable", it.defaultValue in it.options)
        }
    }

    @Test
    fun autoEnabledCoreFeaturesStayInAutoByDefault() {
        val selects = ConfigOptions.sections
            .flatMap { it.items }
            .filterIsInstance<ConfigItem.Select>()
            .associateBy { it.key }

        listOf(
            "MOBILEGL_ASYNC_SHADER_COMPILE",
            "MOBILEGL_SHADER_CACHE",
            "MOBILEGL_MAGMA_PASS_CACHE",
            "MOBILEGL_ESPRYT_VAO_SHADOW",
        ).forEach { key ->
            assertEquals("Auto", selects.getValue(key).defaultValue)
        }
    }

    @Test
    fun generatedDefaultsMatchEveryEditableOption() {
        ConfigOptions.sections.flatMap { it.items }.forEach { item ->
            val key = when (item) {
                is ConfigItem.Select -> item.key
                is ConfigItem.Text -> item.key
                is ConfigItem.Toggle -> item.key
                is ConfigItem.Heading -> null
            } ?: return@forEach
            val defaultValue = when (item) {
                is ConfigItem.Select -> item.defaultValue
                is ConfigItem.Text -> item.defaultValue
                is ConfigItem.Toggle -> item.defaultValue
                is ConfigItem.Heading -> error("unreachable")
            }
            assertEquals(defaultValue, generatedConfigDefaults[key])
        }
    }
}
