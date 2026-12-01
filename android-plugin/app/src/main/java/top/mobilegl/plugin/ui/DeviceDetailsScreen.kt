// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.selftest.SelfTestResult

@Composable
internal fun DeviceDetailsScreen(
    config: PluginConfig,
    report: SelfTestResult?,
    probing: Boolean,
    externalCount: Int,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    val info = remember(report, config.activeRendererVersion, config.activeRendererCommit) {
        deviceInfo(context, report, config)
    }
    val driverVerdict = listOfNotNull(
        info.glesVerdict?.let { "OpenGL ES: $it" },
        info.vulkanVerdict?.let { "Vulkan: $it" },
    ).joinToString(" · ").ifBlank { "未检测到" }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        StaggeredReveal(0) {
            ColorOsPageHeader(
                eyebrow = "DEVICE INSPECTOR",
                title = "设备详情",
                description = "完整查看 GPU、图形接口、内存和当前渲染核心信息。",
                trailing = {
                    ColorOsPill(
                        text = if (probing) "检测中" else "已就绪",
                        color = if (probing) palette.warning else palette.accentDeep,
                    )
                },
            )
        }

        StaggeredReveal(1) {
            KernelSuGroupLabel(title = "图形能力")
        }
        StaggeredReveal(2) {
            KernelSuSegmentedColumn(
                items = listOf(
                    {
                        KernelSuListItem(
                            title = if (probing) "正在检测 GPU" else info.gpu,
                            summary = info.vulkanRenderer
                                ?: info.glesRenderer
                                ?: "驱动自检未返回渲染器信息",
                            badge = "GPU",
                            badgeBackground = palette.accentSoft,
                            badgeForeground = palette.accentDeep,
                        )
                    },
                    {
                        KernelSuInfoItem(
                            label = "OpenGL ES",
                            value = if (probing) "检测中…" else info.gles,
                        )
                    },
                    {
                        KernelSuInfoItem(
                            label = "Vulkan",
                            value = if (probing) "检测中…" else info.vulkan,
                        )
                    },
                    {
                        KernelSuInfoItem(
                            label = "OpenGL 渲染器",
                            value = info.glesRenderer ?: "未检测到",
                        )
                    },
                    {
                        KernelSuInfoItem(
                            label = "Vulkan 渲染器",
                            value = info.vulkanRenderer ?: "未检测到",
                        )
                    },
                    {
                        KernelSuInfoItem(
                            label = "驱动自检",
                            value = driverVerdict,
                        )
                    },
                ),
            )
        }

        StaggeredReveal(3) {
            KernelSuGroupLabel(title = "设备与运行环境")
        }
        StaggeredReveal(4) {
            KernelSuSegmentedColumn(
                items = listOf(
                    { KernelSuInfoItem("设备型号", Build.MODEL) },
                    { KernelSuInfoItem("Android", Build.VERSION.RELEASE) },
                    { KernelSuInfoItem("内存", info.memory) },
                    { KernelSuInfoItem("外部库", "${externalCount} 个") },
                    { KernelSuInfoItem("运行后端", config.backend) },
                ),
            )
        }

        StaggeredReveal(5) {
            KernelSuGroupLabel(title = "渲染核心")
        }
        StaggeredReveal(6) {
            KernelSuSegmentedColumn(
                items = listOf(
                    { KernelSuInfoItem("核心版本", info.coreVersion ?: "未检测到") },
                    {
                        KernelSuInfoItem(
                            label = "提交",
                            value = info.coreCommit ?: "未检测到",
                        )
                    },
                    { KernelSuInfoItem("运行模式", if (config.sfpewEnabled) "SFPEW" else "直连") },
                ),
            )
        }

        Spacer(Modifier.height(30.dp))
    }
}
