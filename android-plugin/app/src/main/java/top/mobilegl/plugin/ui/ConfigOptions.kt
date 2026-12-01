// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

internal sealed interface ConfigItem {
    data class Heading(val title: String) : ConfigItem

    data class Toggle(
        val label: String,
        val key: String,
        val defaultValue: String = "0",
    ) : ConfigItem

    data class Text(
        val label: String,
        val key: String,
        val defaultValue: String = "",
    ) : ConfigItem

    data class Select(
        val label: String,
        val key: String,
        val options: List<String>,
        val defaultValue: String,
    ) : ConfigItem
}

internal data class ConfigSection(
    val title: String,
    val note: String? = null,
    val items: List<ConfigItem>,
)

internal object ConfigOptions {
    val sections: List<ConfigSection> = generatedConfigSections
}
