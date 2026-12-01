// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.config.RuntimeConfigText
import top.mobilegl.plugin.config.RuntimeConfigWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DEFAULT_CONFIG = RuntimeConfigText.DEFAULT_TEMPLATE

@Composable
internal fun ConfigScreen(
    config: PluginConfig,
    writer: RuntimeConfigWriter,
    status: RuntimeConfigWriter.Status,
    exitRequested: Boolean,
    onExitRequestDismissed: () -> Unit,
    onExitConfirmed: () -> Unit,
    onDirtyChanged: (Boolean) -> Unit,
    onConfigSaved: (PluginConfig) -> Unit,
    onStatusChanged: (RuntimeConfigWriter.Status) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun readLatest(): String = if (writer.hasAllFilesAccess()) {
        writer.readShared() ?: writer.readPrivate() ?: DEFAULT_CONFIG
    } else {
        writer.readPrivate() ?: writer.readShared() ?: DEFAULT_CONFIG
    }
    val initialText = remember { readLatest() }
    var text by remember { mutableStateOf(initialText) }
    var lastPersistedText by remember { mutableStateOf(initialText) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var showExitDialog by remember { mutableStateOf(false) }

    suspend fun persist(rawText: String): Boolean {
        if (rawText == lastPersistedText) return true
        saving = true
        return try {
            val statusAfterSave = withContext(Dispatchers.IO) {
                writer.writeRaw(rawText)
            }
            onConfigSaved(RuntimeConfigText.mergeInto(config, rawText))
            onStatusChanged(statusAfterSave)
            val written = statusAfterSave.sharedWritten || statusAfterSave.privateWritten
            if (written) {
                lastPersistedText = rawText
            }
            message = when {
                statusAfterSave.sharedWritten -> "已保存：" + statusAfterSave.sharedPath
                statusAfterSave.privateWritten ->
                    "已保存到应用私有目录；共享路径不可写，游戏进程不会读取该副本。"
                else -> "保存失败：" + (statusAfterSave.reason ?: "无法写入配置")
            }
            written
        } finally {
            saving = false
        }
    }

    fun saveNow() {
        scope.launch {
            persist(text)
        }
    }

    val dirty = text != lastPersistedText

    LaunchedEffect(dirty) {
        onDirtyChanged(dirty)
    }

    LaunchedEffect(exitRequested) {
        if (exitRequested) {
            showExitDialog = true
        }
    }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        StaggeredReveal(0) {
            ColorOsPageHeader(
                eyebrow = "RUNTIME PROFILE",
                title = "配置文件",
                description = "图形选项会写入启动器和游戏进程共享的 runtime.conf。",
            )
        }

        StaggeredReveal(1) {
            ColorOsSectionHeader(title = "文件")
        }
        StaggeredReveal(2) {
            ColorOsCard {
                ColorOsPill(
                    text = if (status.sharedWritten) {
                        "共享配置已连接"
                    } else {
                        "仅应用私有副本"
                    },
                    color = if (status.sharedWritten) palette.accentDeep else palette.warning,
                )
                if (saving) {
                    Spacer(Modifier.height(8.dp))
                    ColorOsPill(
                        text = "正在保存…",
                        color = palette.warning,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = status.sharedPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = if (status.sharedWritten) {
                        "启动器进程可以读取当前配置。"
                    } else {
                        "尚未写入共享路径：" + (status.reason ?: "权限不足")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.ink,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = "官方 CI 的 libMobileGL.so 只读环境变量；本项目补丁库会在启动时读取此文件。",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ColorOsButton(
                        text = "立即保存",
                        onClick = ::saveNow,
                        modifier = Modifier.weight(1f),
                    )
                    ColorOsButton(
                        text = "重新读取",
                        onClick = {
                            val latest = readLatest()
                            lastPersistedText = latest
                            text = latest
                            message = "已重新读取，不会自动回写"
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ColorOsButton(
                        text = "恢复模板",
                        onClick = { text = DEFAULT_CONFIG },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                    if (!hasAllFilesAccess()) {
                        ColorOsButton(
                            text = "授予文件权限",
                            onClick = { openAllFilesSettings(context) },
                            filled = false,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                message?.let {
                    Spacer(Modifier.height(12.dp))
                    ColorOsPill(
                        text = it,
                        color = if (
                            it.startsWith("已保存") ||
                            it.startsWith("已重新读取")
                        ) {
                            palette.accentDeep
                        } else {
                            palette.warning
                        },
                    )
                }
            }
        }

        ConfigOptions.sections.forEachIndexed { sectionIndex, section ->
            StaggeredReveal(3 + sectionIndex) {
                ColorOsSectionHeader(title = section.title)
            }
            StaggeredReveal(4 + sectionIndex) {
                val rows = buildList<@Composable () -> Unit> {
                    section.note?.let { note ->
                        add {
                            Text(
                                text = note,
                                modifier = Modifier.padding(vertical = 8.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.inkSecondary,
                            )
                        }
                    }
                    section.items.forEach { item ->
                        add {
                            ConfigOptionRow(
                                item = item,
                                text = text,
                                onChange = { key, value ->
                                    text = RuntimeConfigText.set(text, key, value)
                                },
                            )
                        }
                    }
                }
                KernelSuSegmentedColumn(items = rows)
            }
        }

        StaggeredReveal(7) {
            ColorOsSectionHeader(title = "原始文件")
        }
        StaggeredReveal(8) {
            ColorOsCard {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 12,
                    shape = RoundedCornerShape(20.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    label = { Text("runtime.conf") },
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    ColorOsButton(
                        text = "复制",
                        onClick = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("runtime.conf", text))
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                    ColorOsButton(
                        text = "分享",
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, "分享配置文件"),
                            )
                        },
                        filled = false,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showExitDialog) {
        Dialog(
            onDismissRequest = {
                showExitDialog = false
                onExitRequestDismissed()
            },
        ) {
            ColorOsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = palette.surface,
            ) {
                Text(
                    text = "保存配置修改？",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.ink,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "当前修改尚未写入 runtime.conf。可以先保存再退出，也可以放弃本次修改。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    ColorOsButton(
                        text = if (saving) "正在保存…" else "保存并退出",
                        onClick = {
                            scope.launch {
                                if (persist(text)) {
                                    showExitDialog = false
                                    onExitConfirmed()
                                }
                            }
                        },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ColorOsButton(
                        text = "不保存退出",
                        onClick = {
                            showExitDialog = false
                            onExitConfirmed()
                        },
                        filled = false,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ColorOsButton(
                        text = "取消",
                        onClick = {
                            showExitDialog = false
                            onExitRequestDismissed()
                        },
                        filled = false,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigOptionRow(
    item: ConfigItem,
    text: String,
    onChange: (key: String, value: String) -> Unit,
) {
    when (item) {
        is ConfigItem.Heading -> ConfigHeading(item.title)
        is ConfigItem.Select -> OptionSelect(
            label = item.label,
            options = item.options,
            value = RuntimeConfigText.read(text, item.key, item.defaultValue),
            onSelect = { onChange(item.key, it) },
        )
        is ConfigItem.Text -> OptionText(
            label = item.label,
            key = item.key,
            text = text,
            defaultValue = item.defaultValue,
            onChange = { onChange(item.key, it) },
        )
        is ConfigItem.Toggle -> OptionToggle(
            label = item.label,
            key = item.key,
            text = text,
            defaultValue = item.defaultValue,
            onToggle = { onChange(item.key, onOff(it)) },
        )
    }
}

@Composable
private fun ConfigHeading(title: String) {
    val palette = LocalColorOsPalette.current
    Text(
        text = title,
        modifier = Modifier.padding(top = 14.dp, bottom = 7.dp),
        style = MaterialTheme.typography.labelLarge,
        color = palette.accentDeep,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun OptionSelect(
    label: String,
    options: List<String>,
    value: String,
    onSelect: (String) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = palette.ink,
        )
        Spacer(Modifier.height(9.dp))
        ColorOsSegmentedControl(
            options = options.map { ColorOsSegment(it, it) },
            selected = value,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun OptionText(
    label: String,
    key: String,
    text: String,
    defaultValue: String,
    onChange: (String) -> Unit,
) {
    var value by remember(key, text, defaultValue) {
        mutableStateOf(RuntimeConfigText.read(text, key, defaultValue))
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                onChange(it.replace('\n', ' ').replace('\r', ' '))
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            label = { Text(label) },
            supportingText = {
                Text(
                    text = key,
                    style = MaterialTheme.typography.labelSmall,
                )
            },
            singleLine = true,
        )
    }
}

@Composable
private fun OptionToggle(
    label: String,
    key: String,
    text: String,
    defaultValue: String,
    onToggle: (Boolean) -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val enabled = RuntimeConfigText.read(text, key, defaultValue) == "1"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.ink,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = key,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
            )
        }
        ColorOsToggle(checked = enabled, onCheckedChange = onToggle)
    }
}

private fun onOff(value: Boolean): String = if (value) "1" else "0"

private fun openAllFilesSettings(context: Context) {
    val packageUri = Uri.parse("package:" + context.packageName)
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                packageUri,
            ),
        )
    }.onFailure {
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}
