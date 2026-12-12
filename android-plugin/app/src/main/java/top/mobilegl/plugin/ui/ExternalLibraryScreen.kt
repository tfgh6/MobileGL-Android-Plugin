// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.driver.ExternalLibrary
import top.mobilegl.plugin.driver.ExternalLibraryRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ExternalLibraryScreen(
    externalRepository: ExternalLibraryRepository,
    externalLibraries: List<ExternalLibrary>,
    config: PluginConfig,
    onRefresh: () -> Unit,
    onActivateLibrary: (ExternalLibrary?) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }
    var importedCount by remember { mutableIntStateOf(0) }
    var importTotal by remember { mutableIntStateOf(0) }
    var pendingDeleteLibrary by remember { mutableStateOf<ExternalLibrary?>(null) }
    var preparingSha256 by remember { mutableStateOf<String?>(null) }

    val libraryImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                importing = true
                importedCount = 0
                importTotal = uris.size
                var succeeded = 0
                val failures = mutableListOf<String>()

                uris.forEachIndexed { index, uri ->
                    externalRepository.import(uri).fold(
                        onSuccess = { succeeded += 1 },
                        onFailure = { failure ->
                            val label = uri.lastPathSegment?.substringAfterLast('/')
                                ?.takeIf { it.isNotBlank() }
                                ?: "第 ${index + 1} 个文件"
                            failures += "$label：${failure.message ?: failure.toString()}"
                        },
                    )
                    importedCount = index + 1
                }
                onRefresh()
                importing = false
                message = buildString {
                    append("成功导入 $succeeded / ${uris.size} 个外部库")
                    if (failures.isNotEmpty()) {
                        append("\n失败项：\n")
                        append(failures.joinToString("\n"))
                    }
                }
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            StaggeredReveal(0) {
                ColorOsPageHeader(
                    eyebrow = "COMPONENT STORE",
                    title = "外部 .so 库",
                    description = "批量导入、校验并切换 MobileGL 渲染核心。",
                )
            }
        }

        item {
            StaggeredReveal(1) {
                ColorOsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ColorOsIconBadge(
                            label = "SO",
                            background = palette.blueSoft,
                            foreground = palette.blue,
                        )
                        Spacer(Modifier.padding(start = 12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "导入与校验",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.ink,
                            )
                            Text(
                                text = "批量导入 · 自动检查 · 重复文件识别",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.inkSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "可一次选择多个文件，自动检查兼容性和重复项。",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        ColorOsButton(
                            text = if (importing) "正在校验…" else "导入多个 .so",
                            onClick = {
                                libraryImporter.launch(
                                    arrayOf(
                                        "application/octet-stream",
                                        "application/x-sharedlib",
                                        "*/*",
                                    ),
                                )
                            },
                            enabled = !importing,
                            modifier = Modifier.weight(1f),
                        )
                        ColorOsButton(
                            text = "刷新",
                            onClick = onRefresh,
                            enabled = !importing,
                            filled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (importing) {
                        Spacer(Modifier.height(13.dp))
                        Text(
                            text = "正在处理 $importedCount / $importTotal",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.inkSecondary,
                        )
                        Spacer(Modifier.height(7.dp))
                        LinearProgressIndicator(
                            progress = {
                                if (importTotal == 0) 0f
                                else importedCount.toFloat() / importTotal
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp)),
                        )
                    }
                    message?.let {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary,
                        )
                    }
                }
            }
        }

        item {
            StaggeredReveal(2) {
                ColorOsSectionHeader(
                    title = "已导入",
                    subtitle = "${externalLibraries.size} 个",
                    modifier = Modifier.padding(top = 2.dp, bottom = 0.dp),
                )
            }
        }

        if (externalLibraries.isEmpty()) {
            item {
                StaggeredReveal(3) {
                    ColorOsCard {
                        Text(
                            text = "还没有导入外部库。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.inkSecondary,
                        )
                    }
                }
            }
        } else {
            items(
                items = externalLibraries,
                key = { it.sha256 },
            ) { library ->
                val selected = library.gameLoadPath() == config.activeRendererLibPath
                ExternalLibraryCard(
                    library = library,
                    selected = selected,
                    preparing = preparingSha256 == library.sha256,
                    reportedVersion = config.activeRendererVersion,
                    reportedCommit = config.activeRendererCommit,
                    onActivate = {
                        if (selected) {
                            onActivateLibrary(null)
                        } else if (!importing && preparingSha256 == null) {
                            scope.launch {
                                preparingSha256 = library.sha256
                                try {
                                    externalRepository.prepareForActivation(library).fold(
                                        onSuccess = { prepared ->
                                            message = "共享副本已校验，正在启用 ${prepared.name}"
                                            onRefresh()
                                            onActivateLibrary(prepared)
                                        },
                                        onFailure = { failure ->
                                            message = "无法启用 ${library.name}：" +
                                                (failure.message ?: failure.toString())
                                        },
                                    )
                                } finally {
                                    preparingSha256 = null
                                }
                            }
                        }
                    },
                    onDelete = { pendingDeleteLibrary = library },
                )
            }
        }
    }

    pendingDeleteLibrary?.let { library ->
        AlertDialog(
            onDismissRequest = { pendingDeleteLibrary = null },
            containerColor = palette.surface,
            shape = RoundedCornerShape(30.dp),
            title = {
                Text(
                    text = "删除外部库",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
            },
            text = {
                Text(
                    text = "确认删除 ${library.name}？这不会删除列表中的其他导入文件。",
                    color = palette.inkSecondary,
                )
            },
            confirmButton = {
                ColorOsButton(
                    text = "删除",
                    filled = true,
                    onClick = {
                        if (library.gameLoadPath() == config.activeRendererLibPath) {
                            onActivateLibrary(null)
                        }
                        message = if (externalRepository.delete(library)) {
                            "已删除 ${library.name}"
                        } else {
                            "删除失败：${library.name}"
                        }
                        pendingDeleteLibrary = null
                        onRefresh()
                    },
                )
            },
            dismissButton = {
                ColorOsButton(
                    text = "取消",
                    filled = false,
                    onClick = { pendingDeleteLibrary = null },
                )
            },
        )
    }
}

@Composable
private fun ExternalLibraryCard(
    library: ExternalLibrary,
    selected: Boolean,
    preparing: Boolean,
    reportedVersion: String?,
    reportedCommit: String?,
    onActivate: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val version = library.version ?: reportedVersion
    val commit = library.commit ?: reportedCommit
    StaggeredReveal(3) {
        ColorOsCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorOsIconBadge(
                    label = "SO",
                    background = if (selected) palette.accentSoft else palette.surfaceMuted,
                    foreground = if (selected) palette.accentDeep else palette.inkSecondary,
                )
                Spacer(Modifier.padding(start = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = library.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                    )
                    Text(
                        text = library.kind.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary,
                    )
                }
                if (selected) {
                    ColorOsPill(
                        text = "已启用",
                        color = palette.accentDeep,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            ColorOsInfoRow("ABI", library.abi)
            ColorOsInfoRow(
                "版本",
                buildString {
                    append(version ?: "未检测到")
                    commit?.let { append(" · GIT@$it") }
                },
            )
            ColorOsInfoRow("文件大小", formatFileSize(library.size))
            ColorOsInfoRow("导入时间", formatImportTime(library.importedAt))
            ColorOsInfoRow("校验", libraryValidationLabel(library.validation))
            ColorOsInfoRow(
                "共享副本",
                when {
                    !library.isRenderer() -> "仅校验，不参与启动"
                    library.gameLoadPath() != null -> "可用"
                    else -> "缺失，启用时将尝试修复"
                },
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = "SHA-256",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
            )
            Text(
                text = library.sha256,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = palette.inkSecondary,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                ColorOsButton(
                    text = when {
                        preparing -> "正在准备…"
                        selected -> "取消启用"
                        !library.isRenderer() -> "仅支持校验"
                        library.gameLoadPath() == null -> "准备共享副本"
                        else -> "启用"
                    },
                    onClick = onActivate,
                    enabled = library.isRenderer() && !preparing,
                    modifier = Modifier.weight(1f),
                )
                ColorOsButton(
                    text = "删除",
                    onClick = onDelete,
                    filled = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun libraryValidationLabel(validation: String): String = when {
    validation.contains("MobileGL", ignoreCase = true) -> "MobileGL 渲染器校验通过"
    validation.contains("SFPEW", ignoreCase = true) -> "SFPEW 包装器校验通过"
    validation.contains("未识别") -> "未识别库类型"
    else -> validation
}

private fun formatImportTime(timestamp: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 ->
        String.format(Locale.US, "%.2f GiB", bytes / 1024.0 / 1024.0 / 1024.0)
    bytes >= 1024L * 1024 ->
        String.format(Locale.US, "%.2f MiB", bytes / 1024.0 / 1024.0)
    bytes >= 1024L ->
        String.format(Locale.US, "%.1f KiB", bytes / 1024.0)
    else -> "$bytes B"
}
