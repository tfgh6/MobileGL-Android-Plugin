// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.selftest.BackendReport
import top.mobilegl.plugin.selftest.CheckItem
import top.mobilegl.plugin.selftest.DriverBug
import top.mobilegl.plugin.selftest.FormatCapabilities
import top.mobilegl.plugin.selftest.FormatRow
import top.mobilegl.plugin.selftest.SelfTestRepository
import top.mobilegl.plugin.selftest.SelfTestResult

@Composable
internal fun SelfTestScreen(
    repository: SelfTestRepository,
    config: PluginConfig,
    initialReport: SelfTestResult?,
    onResult: (SelfTestResult) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember(initialReport) { mutableStateOf(initialReport) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var shareMessage by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StaggeredReveal(0) {
                ColorOsPageHeader(
                    eyebrow = "DRIVER POST",
                    title = "驱动自检",
                    description = "枚举 DirectGLES 与 DirectVulkan，检查驱动能力和已知问题。",
                )
            }
        }

        item {
            StaggeredReveal(1) {
                ColorOsCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ColorOsIconBadge(
                            label = "POST",
                            background = palette.accentSoft,
                            foreground = palette.accentDeep,
                            size = 48.dp,
                        )
                        Spacer(Modifier.padding(start = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (running) "正在探测原生驱动…" else "原生兼容性探针",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink,
                            )
                            Text(
                                text = "检测当前驱动的图形能力与兼容性问题",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary,
                            )
                        }
                    }
                    val activeLib = config.selfTestLibraryPath ?: config.activeRendererLibPath
                    if (!activeLib.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "使用外部库自检",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary,
                        )
                        Text(
                            text = activeLib,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = palette.blue,
                        )
                    }
                    Spacer(Modifier.height(15.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        ColorOsButton(
                            text = if (running) "探测中…" else "运行自检",
                            enabled = !running,
                            onClick = {
                                if (!running) {
                                    scope.launch {
                                        running = true
                                        result = repository.run(
                                            config,
                                            config.selfTestLibraryPath ?: config.activeRendererLibPath,
                                        ).also(onResult)
                                        running = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                        ColorOsButton(
                            text = "分享原始报告",
                            onClick = {
                                shareMessage = shareSelfTestReportFile(context, result)
                            },
                            filled = false,
                            enabled = result?.rawJson?.isNotBlank() == true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    shareMessage?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.danger,
                        )
                    }
                    AnimatedVisibility(
                        visible = running,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160)),
                    ) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp)),
                            )
                        }
                    }
                }
            }
        }

        val report = result
        if (report == null) {
            item {
                ColorOsCard {
                    Text(
                        text = "还没有自检结果",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.ink,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "点击上方“运行自检”开始检测。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                    )
                }
            }
            return@LazyColumn
        }
        if (!report.ok) {
            item {
                ColorOsCard(containerColor = palette.warmSoft) {
                    Text(
                        text = "自检失败",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.danger,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = report.error ?: "未知错误",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink,
                    )
                }
            }
            return@LazyColumn
        }

        item {
            SelfTestSummary(report, config.backend)
        }

        items(
            items = report.backends,
            key = { it.backend + "|" + it.renderer },
        ) { backend ->
            BackendCard(
                backend = backend,
                expanded = expanded,
                onToggle = { key ->
                    expanded = if (key in expanded) expanded - key else expanded + key
                },
            )
        }
        item {
            RawReportCard(
                report = report,
                expanded = expanded,
                onToggle = { key ->
                    expanded = if (key in expanded) expanded - key else expanded + key
                },
            )
        }
    }
}

@Composable
private fun SelfTestSummary(report: SelfTestResult, activeBackend: String) {
    val palette = LocalColorOsPalette.current
    val activeReports = report.backends
        .filter { backendMatches(it.backend, activeBackend) }
        .ifEmpty { report.backends }
    val checks = activeReports.flatMap { it.checks }
    val fails = checks.count { it.status.equals("FAIL", true) }
    val warns = checks.count { it.status.equals("WARN", true) }
    val passes = checks.count { it.status.equals("PASS", true) }
    val bugs = activeReports.sumOf { it.knownDriverBugs.size }
    val verdicts = activeReports.map { it.verdict.uppercase() }
    val overall = when {
        activeReports.any { !it.available } -> "当前后端不可用"
        verdicts.any { it == "UNSUPPORTED" } || fails > 0 -> "存在失败项"
        verdicts.any { it == "DEGRADED" } || warns > 0 -> "可用，部分降级"
        else -> "可用"
    }
    val color = when (overall) {
        "当前后端不可用", "存在失败项" -> palette.danger
        "可用，部分降级" -> palette.warning
        else -> palette.success
    }
    ColorOsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "自检总结",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.inkSecondary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = overall,
                    style = MaterialTheme.typography.headlineMedium,
                    color = color,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(color.copy(alpha = 0.12f))
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = passes.toString(),
                    color = color,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(11.dp))
        Text(
            text = "通过 $passes 项 · 替代 $warns 项 · 失败 $fails 项",
            style = MaterialTheme.typography.bodySmall,
            color = palette.ink,
        )
        if (bugs > 0) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = "已知驱动问题 $bugs 项",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
            )
        }
    }
}

private fun backendMatches(name: String, backend: String): Boolean {
    val lowerName = name.lowercase()
    return when (backend) {
        "DirectVulkan" ->
            lowerName.contains("vulkan") || lowerName.contains("magma")
        "DirectGLES" ->
            lowerName.contains("gles") || lowerName.contains("espryt")
        else -> name.equals(backend, ignoreCase = true)
    }
}

@Composable
private fun BackendCard(
    backend: BackendReport,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    ColorOsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorOsIconBadge(
                label = if (backend.backend.contains("vulkan", true)) "VK" else "GL",
                background = if (backend.backend.contains("vulkan", true)) {
                    palette.lavenderSoft
                } else {
                    palette.blueSoft
                },
                foreground = if (backend.backend.contains("vulkan", true)) {
                    palette.lavender
                } else {
                    palette.blue
                },
            )
            Spacer(Modifier.padding(start = 12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = sectionTitle(backend.backend),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.ink,
                )
                if (backend.available && backend.renderer.isNotBlank()) {
                    Text(
                        text = backend.renderer,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.inkSecondary,
                    )
                }
            }
            if (backend.available) {
                ColorOsPill(
                    text = backend.verdict,
                    color = verdictColor(backend.verdict),
                )
            }
        }
        if (!backend.available) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = "未检测到该驱动或无法探测",
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary,
            )
        } else {
            Spacer(Modifier.height(10.dp))
            backend.checks.forEach { check ->
                CheckRow(
                    check = check,
                    open = (backend.backend + "/check/" + check.name) in expanded,
                    onClick = { onToggle(backend.backend + "/check/" + check.name) },
                )
            }
            if (backend.knownDriverBugs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "已知驱动问题",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink,
                )
                backend.knownDriverBugs.forEach { bug ->
                    val key = backend.backend + "/bug/" + bug.name
                    DriverBugRow(
                        bug = bug,
                        open = key in expanded,
                        onClick = { onToggle(key) },
                    )
                }
            }
            val formats = backend.formatCapabilities
            if (formats != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "格式能力",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.ink,
                )
                formats.targets.forEach { target ->
                    val key = backend.backend + "/format/" + target.name
                    val open = key in expanded
                    Text(
                        text = (if (open) "⌄  " else "›  ") +
                            target.name + " (" + target.rows.size + " formats)",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(key) }
                            .padding(vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.ink,
                        fontWeight = FontWeight.Medium,
                    )
                    AnimatedVisibility(
                        visible = open,
                        enter = fadeIn(tween(180)) + expandVertically(tween(260)),
                        exit = fadeOut(tween(120)) + shrinkVertically(tween(200)),
                    ) {
                        FormatTable(capabilities = formats, rows = target.rows)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(check: CheckItem, open: Boolean, onClick: () -> Unit) {
    val palette = LocalColorOsPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = check.name,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = palette.ink,
            )
            StatusPill(check.status, verdictColor(check.status))
        }
        AnimatedVisibility(
            visible = open && check.detail.isNotBlank(),
            enter = fadeIn(tween(170)) + expandVertically(tween(230)),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(170)),
        ) {
            Text(
                text = check.detail,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    ColorOsDivider()
}

@Composable
private fun DriverBugRow(bug: DriverBug, open: Boolean, onClick: () -> Unit) {
    val palette = LocalColorOsPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = bug.name,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = palette.ink,
            )
            StatusPill(bug.verdict, verdictColor(bug.verdict))
        }
        AnimatedVisibility(
            visible = open && bug.detail.isNotBlank(),
            enter = fadeIn(tween(170)) + expandVertically(tween(230)),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(170)),
        ) {
            Text(
                text = bug.detail,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
    ColorOsDivider()
}

@Composable
private fun FormatTable(capabilities: FormatCapabilities, rows: List<FormatRow>) {
    val palette = LocalColorOsPalette.current
    val scroll = rememberScrollState()
    Column(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll),
    ) {
        Row {
            TableCell(
                text = "格式",
                width = 150.dp,
                background = palette.surfaceMuted,
                foreground = palette.ink,
                bold = true,
            )
            capabilities.capabilities.forEach { name ->
                TableCell(
                    text = name,
                    width = 104.dp,
                    background = palette.surfaceMuted,
                    foreground = palette.ink,
                    bold = true,
                )
            }
        }
        rows.forEach { row ->
            Row {
                TableCell(
                    text = row.name,
                    width = 150.dp,
                    background = palette.surfaceMuted.copy(alpha = 0.5f),
                    foreground = palette.ink,
                    bold = false,
                )
                capabilities.capabilities.indices.forEach { index ->
                    val bit = if (index < 64) 1L shl index else 0L
                    val full = bit != 0L && (row.fullMask and bit) != 0L
                    val caveat = !full && bit != 0L && (row.caveatMask and bit) != 0L
                    val color = when {
                        full -> palette.success
                        caveat -> palette.warning
                        else -> palette.danger
                    }
                    TableCell(
                        text = if (full) "完整" else if (caveat) "有限" else "不支持",
                        width = 104.dp,
                        background = color,
                        foreground = if (caveat) Color(0xFF241B08) else Color.White,
                        bold = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun TableCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    background: Color,
    foreground: Color,
    bold: Boolean,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(32.dp)
            .padding(end = 1.dp, bottom = 1.dp)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = foreground,
            fontSize = 10.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun RawReportCard(
    report: SelfTestResult,
    expanded: Set<String>,
    onToggle: (String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val open = "raw" in expanded
    ColorOsCard {
        Text(
            text = "原始报告",
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle("raw") }
                .padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (open) "收起完整 JSON" else "展开完整 JSON",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = palette.accentDeep,
            )
            Text(
                text = if (open) "⌄" else "›",
                color = palette.inkSecondary,
                fontSize = 19.sp,
            )
        }
        AnimatedVisibility(
            visible = open,
            enter = fadeIn(tween(180)) + expandVertically(tween(280)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(200)),
        ) {
            Text(
                text = report.rawJson,
                modifier = Modifier.padding(top = 6.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = palette.inkSecondary,
            )
        }
    }
}

private fun sectionTitle(name: String): String {
    val lower = name.lowercase()
    return when {
        lower.contains("gles") || lower.contains("espryt") -> "DirectGLES (Espryt)"
        lower.contains("vulkan") || lower.contains("magma") -> "DirectVulkan (Magma)"
        else -> name
    }
}
