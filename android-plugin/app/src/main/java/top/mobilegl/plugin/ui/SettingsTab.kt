// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.mobilegl.plugin.BuildConfig
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.config.generatedConfigDefaults
import top.mobilegl.plugin.config.RuntimeConfigText
import top.mobilegl.plugin.config.RuntimeConfigWriter
import top.mobilegl.plugin.driver.ExternalLibrary
import top.mobilegl.plugin.storage.AllFilesAccess

@Composable
internal fun SettingsTab(
    config: PluginConfig,
    runtime: RuntimeConfigWriter.Status,
    externalLibraries: List<ExternalLibrary>,
    onSave: (PluginConfig) -> Unit,
    onOpenConfigFile: () -> Unit,
    onOpenExternalLibraries: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    var backend by remember(config.backend) { mutableStateOf(config.backend) }
    var sfpewBackend by remember(config.env["SFPEW_EGL"]) {
        mutableStateOf(
            config.env["SFPEW_EGL"]
                ?: generatedConfigDefaults.getValue("SFPEW_EGL"),
        )
    }

    fun env(key: String): String =
        config.env[key] ?: generatedConfigDefaults[key] ?: "0"
    fun setEnv(key: String, value: String) {
        val updated = LinkedHashMap(config.env)
        updated[key] = value
        onSave(config.copy(env = updated))
    }
    fun setBackend(choice: String) {
        backend = choice
        val updated = LinkedHashMap(config.env)
        updated["MOBILEGL_BACKEND_TYPE"] = choice
        onSave(config.copy(backend = choice, env = updated))
    }
    fun setSfpewBackend(choice: String) {
        sfpewBackend = choice
        setEnv("SFPEW_EGL", choice)
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        StaggeredReveal(0) {
            ColorOsPageHeader(
                eyebrow = "RENDERER CONTROL",
                title = "设置",
                description = "更改会立即保存，并在下次启动游戏时生效。",
                trailing = {
                    ColorOsPill(
                        text = "自动保存",
                        color = palette.accentDeep,
                    )
                },
            )
        }

        StaggeredReveal(1) {
            KernelSuGroupLabel(title = "渲染")
        }
        StaggeredReveal(2) {
            val renderItems = buildList<@Composable () -> Unit> {
                add {
                    KernelSuChoiceItem(
                        title = "渲染后端",
                        summary = "选择 MobileGL 使用的图形管线",
                    ) {
                        ColorOsSegmentedControl(
                            options = listOf(
                                ColorOsSegment("DirectVulkan", "Magma"),
                                ColorOsSegment("DirectGLES", "Espryt"),
                            ),
                            selected = backend,
                            onSelect = ::setBackend,
                        )
                    }
                }
                add {
                    KernelSuSwitchItem(
                        title = "使用 ANGLE",
                        summary = "Espryt 后端用 ANGLE 作为 GLES 实现",
                        checked = RuntimeConfigText.isEnabled(
                            env("MOBILEGL_ESPRYT_USE_ANGLE"),
                        ),
                        onCheckedChange = {
                            setEnv(
                                "MOBILEGL_ESPRYT_USE_ANGLE",
                                RuntimeConfigText.encodeEnabled(it),
                            )
                        },
                    )
                }
                if (BuildConfig.SFPEW_BUNDLED && config.sfpewEnabled) {
                    add {
                        KernelSuChoiceItem(
                            title = "SFPEW 后端",
                            summary = "选择包装器底层使用的 EGL 实现",
                        ) {
                            ColorOsSegmentedControl(
                                options = listOf(
                                    ColorOsSegment("libMobileGL.so", "MobileGL"),
                                    ColorOsSegment("libEGL.so", "系统 EGL"),
                                ),
                                selected = sfpewBackend,
                                onSelect = ::setSfpewBackend,
                            )
                        }
                    }
                }
                add {
                    KernelSuSwitchItem(
                        title = "启用 SFPEW 包装器",
                        summary = if (BuildConfig.SFPEW_BUNDLED) {
                            if (config.sfpewEnabled) {
                                "适用于 Minecraft 1.16.5 及以下版本，重启游戏后生效。"
                            } else {
                                "当前按直连 MobileGL 使用；打开后适合 1.16.5 及以下版本。"
                            }
                        } else {
                            "当前安装包不包含 SFPEW 包装器"
                        },
                        checked = config.sfpewEnabled,
                        enabled = BuildConfig.SFPEW_BUNDLED,
                        onCheckedChange = {
                            val updatedEnv = LinkedHashMap(config.env)
                            updatedEnv["SFPEW_ENABLED"] = if (it) "1" else "0"
                            onSave(config.copy(sfpewEnabled = it, env = updatedEnv))
                        },
                    )
                }
            }
            KernelSuSegmentedColumn(items = renderItems)
        }

        StaggeredReveal(3) {
            KernelSuGroupLabel(title = "配置")
        }
        StaggeredReveal(4) {
            val configItems = buildList<@Composable () -> Unit> {
                add {
                    KernelSuListItem(
                        title = "全部配置",
                        summary = "通用 / 按后端 / SFPEW 选项（原高级设置）",
                        badge = "CFG",
                        onClick = onOpenConfigFile,
                    )
                }
                add {
                    KernelSuInfoItem(
                        label = "运行时配置",
                        value = when {
                            runtime.pending -> "正在检查共享路径"
                            runtime.sharedWritten -> "已写入共享路径"
                            else -> "仅私有副本（共享路径不可写）"
                        },
                    )
                }
                if (!AllFilesAccess.isGranted(context)) {
                    add {
                        KernelSuListItem(
                            title = "授予共享存储访问权限",
                            summary = if (android.os.Build.VERSION.SDK_INT >= 30) {
                                "打开“所有文件访问”页面，让启动器读取配置"
                            } else {
                                "请求旧版 Android 所需的存储权限"
                            },
                            badge = "KEY",
                            badgeBackground = palette.warmSoft,
                            badgeForeground = palette.warm,
                            onClick = {
                                AllFilesAccess.openSettings(context)
                            },
                        )
                    }
                }
            }
            KernelSuSegmentedColumn(items = configItems)
        }

        StaggeredReveal(5) {
            KernelSuGroupLabel(title = "组件")
        }
        StaggeredReveal(6) {
            KernelSuSegmentedColumn(
                items = listOf {
                    KernelSuListItem(
                        title = "外部库",
                        summary = externalLibraries.size.toString() + " 个 · 批量导入并管理 .so",
                        badge = "SO",
                        badgeBackground = palette.blueSoft,
                        badgeForeground = palette.blue,
                        onClick = onOpenExternalLibraries,
                    )
                },
            )
        }

        Spacer(Modifier.height(28.dp))
    }
}
