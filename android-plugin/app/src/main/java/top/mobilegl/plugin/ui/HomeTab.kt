// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.mobilegl.plugin.BuildConfig
import top.mobilegl.plugin.config.PluginConfig
import top.mobilegl.plugin.selftest.SelfTestResult
import top.mobilegl.plugin.storage.AllFilesAccess
import java.util.Locale

internal data class DeviceInfo(
    val gpu: String,
    val gles: String,
    val vulkan: String,
    val memory: String,
    val coreVersion: String?,
    val coreCommit: String?,
    val glesRenderer: String?,
    val vulkanRenderer: String?,
    val glesVerdict: String?,
    val vulkanVerdict: String?,
)

internal data class DriverVersions(
    val gles: String?,
    val vulkan: String?,
)

internal fun deviceInfo(
    context: Context,
    report: SelfTestResult?,
    config: PluginConfig,
): DeviceInfo {
    val glesReport = report?.backends?.firstOrNull { it.backend.contains("gles", true) }
    val vulkanReport = report?.backends?.firstOrNull { it.backend.contains("vulkan", true) }
    val glesRenderer = glesReport?.renderer.orEmpty()
    val vulkanRenderer = vulkanReport?.renderer.orEmpty()

    val gpu = vulkanRenderer.substringBefore(" (").trim().ifEmpty {
        glesRenderer.substringBefore(" (").trim().ifEmpty { "未检测到" }
    }
    val versions = detectedDriverVersions(report)
    val gles = versions.gles ?: "未检测到"
    val vulkan = when {
        vulkanReport == null -> "未检测到"
        !vulkanReport.available -> "不可用"
        else -> versions.vulkan ?: "未检测到"
    }
    val versionDetail = (vulkanReport?.checks.orEmpty() + glesReport?.checks.orEmpty())
        .firstOrNull { it.name.contains("reported GL_VERSION", true) }?.detail.orEmpty()
    val core = Regex("MobileGL\\s+([0-9][^,\\s]*)").find(versionDetail)?.groupValues?.getOrNull(1)
    val coreVersion =
        core?.removePrefix("v")?.ifBlank { null } ?: config.activeRendererVersion
    val coreCommit =
        Regex("GIT@([0-9a-fA-F]+)").find(versionDetail)?.groupValues?.getOrNull(1)
            ?: config.activeRendererCommit
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val memory = String.format(Locale.US, "%.1f GB", mi.totalMem / 1024.0 / 1024.0 / 1024.0)
    return DeviceInfo(
        gpu = gpu,
        gles = gles,
        vulkan = vulkan,
        memory = memory,
        coreVersion = coreVersion,
        coreCommit = coreCommit,
        glesRenderer = glesRenderer.takeIf { it.isNotBlank() },
        vulkanRenderer = vulkanRenderer.takeIf { it.isNotBlank() },
        glesVerdict = glesReport?.verdict?.takeIf { it.isNotBlank() },
        vulkanVerdict = vulkanReport?.verdict?.takeIf { it.isNotBlank() },
    )
}

private const val VERSION_NUMBER_PATTERN = """\d+\.\d+(?:\.\d+)*"""
private val esVersionRegex =
    Regex("""(?i)OpenGL\s+ES\s+v?($VERSION_NUMBER_PATTERN)""")
private val apiVersionRegex =
    Regex("""(?i)(?:api\s*version|apiversion)\s*[:=]?\s*($VERSION_NUMBER_PATTERN)""")
private val leadingVersionRegex =
    Regex("""^\s*($VERSION_NUMBER_PATTERN)(?=$|[\s,;:])""")
private val anyVersionRegex =
    Regex("""(?<![\d.])($VERSION_NUMBER_PATTERN)(?![\d.])""")

private fun parseGlesVersion(text: String): String? =
    esVersionRegex.find(text)?.groupValues?.getOrNull(1)
        ?: leadingVersionRegex.find(text)?.groupValues?.getOrNull(1)
        ?: anyVersionRegex.find(text)?.groupValues?.getOrNull(1)

private fun parseVulkanVersion(text: String): String? =
    apiVersionRegex.find(text)?.groupValues?.getOrNull(1)
        ?: leadingVersionRegex.find(text)?.groupValues?.getOrNull(1)
        ?: anyVersionRegex.find(text)?.groupValues?.getOrNull(1)

private fun glesCheckPriority(name: String): Int = when {
    name.contains("OpenGL ES version", ignoreCase = true) -> 0
    name.contains("Backend driver reported GL_VERSION", ignoreCase = true) -> 1
    name.contains("reported GL_VERSION", ignoreCase = true) -> 2
    name.contains("GL_VERSION", ignoreCase = true) -> 3
    else -> 4
}

private fun vulkanCheckPriority(name: String): Int = when {
    name.contains("Vulkan instance API", ignoreCase = true) -> 0
    name.contains("API version", ignoreCase = true) -> 1
    name.contains("Vulkan API", ignoreCase = true) -> 2
    name.contains("Vulkan instance", ignoreCase = true) -> 3
    else -> 4
}

internal fun detectedDriverVersions(report: SelfTestResult?): DriverVersions {
    val glesReport = report?.backends?.firstOrNull {
        it.backend.contains("gles", ignoreCase = true) ||
            it.backend.contains("espryt", ignoreCase = true)
    }
    val vulkanReport = report?.backends?.firstOrNull {
        it.backend.contains("vulkan", ignoreCase = true) ||
            it.backend.contains("magma", ignoreCase = true)
    }

    val glesVersion = glesReport?.renderer
        ?.let(::parseGlesVersion)
        ?: glesReport?.checks.orEmpty()
        .asSequence()
        .filter {
            it.name.contains("OpenGL ES", ignoreCase = true) ||
                it.name.contains("GL_VERSION", ignoreCase = true)
        }
        .sortedBy { glesCheckPriority(it.name) }
        .mapNotNull { parseGlesVersion(it.detail) }
        .firstOrNull()

    val vulkanVersion = vulkanReport?.renderer
        ?.let(::parseVulkanVersion)
        ?: vulkanReport?.checks.orEmpty()
        .asSequence()
        .filter {
            it.name.contains("Vulkan", ignoreCase = true) ||
                it.name.contains("API version", ignoreCase = true)
        }
        .sortedBy { vulkanCheckPriority(it.name) }
        .mapNotNull { parseVulkanVersion(it.detail) }
        .firstOrNull()

    return DriverVersions(glesVersion, vulkanVersion)
}

@Composable
internal fun HomeTab(
    config: PluginConfig,
    report: SelfTestResult?,
    probing: Boolean,
    externalCount: Int,
    onOpenSettings: () -> Unit,
    onOpenDeviceDetails: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val context = LocalContext.current
    val info = remember(report, config.activeRendererVersion, config.activeRendererCommit) {
        deviceInfo(context, report, config)
    }
    val authorized = AllFilesAccess.isGranted(context)
    val sfpewActive = config.sfpewEnabled && BuildConfig.SFPEW_BUNDLED
    val summary = when (config.backend) {
        "DirectVulkan" -> if (sfpewActive) "MobileGL Magma · SFPEW" else "MobileGL Magma"
        "DirectGLES" -> buildString {
            append("MobileGL Espryt")
            if (config.env["MOBILEGL_ESPRYT_USE_ANGLE"] == "1") append(" · ANGLE")
            if (sfpewActive) append(" · SFPEW")
        }
        else -> "MobileGL"
    }
    val sfpewUsable = config.sfpewEnabled && BuildConfig.SFPEW_BUNDLED
    val supportsLegacyMinecraft = sfpewUsable

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        StaggeredReveal(index = 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "MOBILE GRAPHICS",
                        color = palette.accentDeep,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "Mobile",
                            color = palette.ink,
                            fontSize = 39.sp,
                            lineHeight = 43.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.4).sp,
                        )
                        Text(
                            text = "GL",
                            color = palette.warm,
                            fontSize = 39.sp,
                            lineHeight = 43.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1.4).sp,
                        )
                    }
                    Text(
                        text = info.coreVersion?.let { coreVersion ->
                            "v" + coreVersion +
                                (info.coreCommit?.let { " · " + it } ?: "")
                        } ?: "核心版本未检测到",
                        color = palette.inkSecondary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                MinecraftCompatibilityBadge(
                    supportsLegacyMinecraft = supportsLegacyMinecraft,
                    sfpewBundled = BuildConfig.SFPEW_BUNDLED,
                    onClick = onOpenSettings,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        StaggeredReveal(index = 1) {
            PermissionPill(authorized) { AllFilesAccess.openSettings(context) }
        }

        Spacer(Modifier.height(14.dp))
        StaggeredReveal(index = 2) {
            RendererHero(
                summary = summary,
                probing = probing,
                configuredBackend = config.backend,
                onClick = onOpenSettings,
            )
        }

        Spacer(Modifier.height(12.dp))
        StaggeredReveal(index = 3) {
            SfpewCompatibilityNotice(
                supportsLegacyMinecraft = supportsLegacyMinecraft,
                sfpewBundled = BuildConfig.SFPEW_BUNDLED,
                onClick = onOpenSettings,
            )
        }

        Spacer(Modifier.height(4.dp))
        StaggeredReveal(index = 4) {
            KernelSuGroupLabel(
                title = "设备能力",
                subtitle = if (probing) "正在读取驱动" else "已就绪",
            )
        }
        StaggeredReveal(index = 5) {
            KernelSuSegmentedColumn(
                items = listOf {
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onOpenDeviceDetails,
                            )
                            .padding(vertical = 10.dp),
                    ) {
                        AnimatedContent(
                            targetState = probing,
                            transitionSpec = {
                                fadeIn(tween(260, easing = FastOutSlowInEasing)) togetherWith
                                    fadeOut(tween(150))
                            },
                            label = "deviceProbe",
                        ) { isProbing ->
                            if (isProbing) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ProbePulse()
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "正在检测 GPU 与图形接口…",
                                        color = palette.inkSecondary,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            } else {
                                Column {
                                    Text(
                                        text = info.gpu,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = palette.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "当前图形处理器",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.inkSecondary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            MiniStat(
                                label = "OpenGL ES",
                                value = if (probing) "…" else info.gles,
                                background = palette.blueSoft,
                                foreground = palette.blue,
                                modifier = Modifier.weight(1f),
                            )
                            MiniStat(
                                label = "Vulkan",
                                value = if (probing) "…" else info.vulkan,
                                background = palette.lavenderSoft,
                                foreground = palette.lavender,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(9.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            MiniStat(
                                label = "内存",
                                value = info.memory,
                                background = palette.accentSoft,
                                foreground = palette.accentDeep,
                                modifier = Modifier.weight(1f),
                            )
                            MiniStat(
                                label = "外部库",
                                value = externalCount.toString(),
                                background = palette.warmSoft,
                                foreground = palette.warm,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "查看详细",
                                color = palette.accentDeep,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "›",
                                modifier = Modifier.padding(start = 5.dp),
                                color = palette.accentDeep,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                },
            )
        }

        Spacer(Modifier.height(26.dp))
    }
}

@Composable
private fun MinecraftCompatibilityBadge(
    supportsLegacyMinecraft: Boolean,
    sfpewBundled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val color = if (supportsLegacyMinecraft) palette.warm else palette.blue
    val background = if (supportsLegacyMinecraft) palette.warmSoft else palette.blueSoft
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .width(126.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, color.copy(alpha = 0.22f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "检测结果",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = if (supportsLegacyMinecraft) {
                "适合 1.16.5\n及以下"
            } else {
                "适合 1.17\n及以上"
            },
            style = MaterialTheme.typography.labelLarge,
            color = color,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = when {
                supportsLegacyMinecraft -> "SFPEW 已开启"
                sfpewBundled -> "SFPEW 未开启"
                else -> "安装包不含 SFPEW"
            },
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkSecondary,
        )
    }
}

@Composable
private fun SfpewCompatibilityNotice(
    supportsLegacyMinecraft: Boolean,
    sfpewBundled: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val color = if (supportsLegacyMinecraft) palette.warm else palette.blue
    val background = if (supportsLegacyMinecraft) palette.warmSoft else palette.blueSoft
    val title = if (supportsLegacyMinecraft) {
        "运行 1.17 及以上版本前"
    } else {
        "需要运行 1.16.5 及以下版本？"
    }
    val body = when {
        supportsLegacyMinecraft ->
            "请先在设置中关闭 SFPEW，再启动 Minecraft 1.17 及以上版本。"
        sfpewBundled ->
            "请在设置中打开 SFPEW 包装器，再启动旧版本 Minecraft。"
        else ->
            "当前安装包不含 SFPEW；请使用包含 SFPEW 的安装包并在设置中开启。"
    }
    ColorOsCard(
        containerColor = background,
        shape = RoundedCornerShape(22.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 16.dp,
            vertical = 14.dp,
        ),
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (supportsLegacyMinecraft) "1.17+" else "1.16",
                    color = color,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary,
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "›",
                color = color,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun RendererHero(
    summary: String,
    probing: Boolean,
    configuredBackend: String,
    onClick: () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .colorOsShadow(
                elevation = 12.dp,
                cornerRadius = 30.dp,
                shadowColor = palette.ink,
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        palette.warmSoft,
                        palette.surfaceRaised.copy(alpha = 0.92f),
                    ),
                ),
            )
            .border(1.dp, palette.warm.copy(alpha = 0.12f), shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (probing) palette.warning else palette.accent),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (probing) "正在准备渲染器" else "当前渲染引擎",
                    color = palette.inkSecondary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = summary,
                color = palette.ink,
                style = MaterialTheme.typography.headlineMedium,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = configuredBackend + " · 点击调整",
                color = palette.accentDeep,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        RendererOrb(
            active = !probing,
            modifier = Modifier
                .padding(start = 14.dp)
                .size(82.dp),
        )
    }
}

@Composable
private fun RendererOrb(active: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalColorOsPalette.current
    val glow by animateFloatAsState(
        targetValue = if (active) 1f else 0.45f,
        animationSpec = spring(dampingRatio = 0.66f, stiffness = 260f),
        label = "orbGlow",
    )
    Canvas(modifier = modifier) {
        val center = Offset(size.width * 0.52f, size.height * 0.5f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.warm.copy(alpha = 0.34f * glow),
                    Color.Transparent,
                ),
                center = center,
                radius = size.minDimension * 0.52f,
            ),
            radius = size.minDimension * 0.52f,
            center = center,
        )
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.warm,
                    palette.accent,
                    palette.blue.copy(alpha = 0.88f),
                ),
                start = Offset(size.width * 0.2f, 0f),
                end = Offset(size.width * 0.8f, size.height),
            ),
            radius = size.minDimension * 0.34f,
            center = center,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.56f),
                    Color.Transparent,
                ),
                center = Offset(size.width * 0.42f, size.height * 0.36f),
                radius = size.minDimension * 0.23f,
            ),
            radius = size.minDimension * 0.23f,
            center = Offset(size.width * 0.42f, size.height * 0.36f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.86f),
            radius = size.minDimension * 0.045f,
            center = Offset(size.width * 0.43f, size.height * 0.35f),
        )
    }
}

@Composable
private fun ProbePulse() {
    val palette = LocalColorOsPalette.current
    val glow by animateFloatAsState(
        targetValue = 0.72f,
        animationSpec = spring(dampingRatio = 0.48f, stiffness = 240f),
        label = "probeGlow",
    )
    Box(
        modifier = Modifier
            .size(42.dp)
            .graphicsLayer {
                scaleX = glow
                scaleY = glow
                alpha = glow
            }
            .clip(CircleShape)
            .background(palette.accentSoft),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(palette.accent),
        )
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(19.dp))
            .background(background)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = foreground.copy(alpha = 0.78f),
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            color = foreground,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PermissionPill(authorized: Boolean, onClick: () -> Unit) {
    val palette = LocalColorOsPalette.current
    val color = if (authorized) palette.accentDeep else palette.danger
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.11f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = if (authorized) "文件访问已授权" else "文件访问未授权 · 点击授权",
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
