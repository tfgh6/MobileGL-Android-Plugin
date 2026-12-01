// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.mobilegl.plugin.BuildConfig
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.selftest.SelfTestResult

@Composable
internal fun InfoTab(
    config: PluginConfig,
    lastReport: SelfTestResult?,
    onOpenSelfTest: () -> Unit,
    onShareReport: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    val verdict = lastReport?.backends
        ?.joinToString(" / ") { it.verdict }
        ?.ifBlank { "未运行" }
        ?: "未运行"

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        StaggeredReveal(0) {
            ColorOsPageHeader(
                eyebrow = "ABOUT MOBILEGL",
                title = "信息",
                description = "版本、组件与驱动诊断入口。",
            )
        }

        StaggeredReveal(1) {
            KernelSuGroupLabel(title = "应用")
        }
        StaggeredReveal(2) {
            KernelSuSegmentedColumn(
                items = listOf(
                    { KernelSuInfoItem("版本", BuildConfig.VERSION_NAME) },
                    {
                        KernelSuListItem(
                            title = "GitHub 仓库",
                            summary = "github.com/tfgh6/MobileGL-Android-Plugin",
                            badge = "GH",
                            badgeBackground = palette.surfaceMuted,
                            badgeForeground = palette.ink,
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/tfgh6/MobileGL-Android-Plugin"),
                                    ),
                                )
                            },
                        )
                    },
                    {
                        KernelSuListItem(
                            title = "上游项目",
                            summary = "MobileGL / SimpleFPEWrapper",
                            badge = "UP",
                            badgeBackground = palette.blueSoft,
                            badgeForeground = palette.blue,
                            onClick = {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/MobileGL-Dev"),
                                    ),
                                )
                            },
                        )
                    },
                    {
                        KernelSuListItem(
                            title = "驱动自检",
                            summary = "查看完整报告与兼容性说明",
                            badge = "POST",
                            onClick = onOpenSelfTest,
                        )
                    },
                    { KernelSuInfoItem("最近自检", verdict) },
                ),
            )
        }

        StaggeredReveal(3) {
            KernelSuGroupLabel(title = "关于")
        }
        StaggeredReveal(4) {
            KernelSuSegmentedColumn(
                items = listOf(
                    { KernelSuInfoItem("开发者", "MobileGL-Dev") },
                    { KernelSuInfoItem("开源许可证", "GNU LGPL-3.0") },
                    { KernelSuInfoItem("兼容启动器", "FCL · Zalith · Pojav") },
                    {
                        KernelSuActionButton(
                            text = "分享自检报告",
                            onClick = onShareReport,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    },
                ),
            )
        }

        StaggeredReveal(5) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "KernelSU-inspired segmented UI · ColorOS visual language",
                modifier = Modifier.padding(horizontal = 6.dp),
                color = palette.inkSecondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.height(28.dp))
    }
}
