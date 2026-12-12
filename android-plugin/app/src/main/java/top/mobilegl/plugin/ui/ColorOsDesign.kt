// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.delay

@Immutable
internal data class ColorOsPalette(
    val canvas: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceMuted: Color,
    val ink: Color,
    val inkSecondary: Color,
    val outline: Color,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val warm: Color,
    val warmSoft: Color,
    val blue: Color,
    val blueSoft: Color,
    val lavender: Color,
    val lavenderSoft: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val onAccent: Color,
)

private val LightPalette = ColorOsPalette(
    canvas = Color(0xFFF5F3EE),
    surface = Color(0xFFFFFDF9),
    surfaceRaised = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFF0EEE8),
    ink = Color(0xFF171917),
    inkSecondary = Color(0xFF73766F),
    outline = Color(0xFFE7E3DA),
    accent = Color(0xFF20A56B),
    accentDeep = Color(0xFF087D4A),
    accentSoft = Color(0xFFE2F5EB),
    warm = Color(0xFFFF7448),
    warmSoft = Color(0xFFFFE8DF),
    blue = Color(0xFF477BEA),
    blueSoft = Color(0xFFE8EEFF),
    lavender = Color(0xFF8A6DE8),
    lavenderSoft = Color(0xFFF0ECFF),
    success = Color(0xFF1B9B63),
    warning = Color(0xFFD98916),
    danger = Color(0xFFD94A4A),
    onAccent = Color.White,
)

private val DarkPalette = ColorOsPalette(
    canvas = Color(0xFF111310),
    surface = Color(0xFF1C1F1B),
    surfaceRaised = Color(0xFF242823),
    surfaceMuted = Color(0xFF2A2E28),
    ink = Color(0xFFF4F4EE),
    inkSecondary = Color(0xFFA8ADA4),
    outline = Color(0xFF343931),
    accent = Color(0xFF64D49B),
    accentDeep = Color(0xFF8BE5B7),
    accentSoft = Color(0xFF1C3A2B),
    warm = Color(0xFFFF966F),
    warmSoft = Color(0xFF40291F),
    blue = Color(0xFF8CACFF),
    blueSoft = Color(0xFF202B46),
    lavender = Color(0xFFB5A1FF),
    lavenderSoft = Color(0xFF2D2743),
    success = Color(0xFF64D49B),
    warning = Color(0xFFF4BE62),
    danger = Color(0xFFFF8484),
    onAccent = Color(0xFF07150D),
)

internal val LocalColorOsPalette = staticCompositionLocalOf { LightPalette }

internal val ColorOsMotionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val ColorOsExpressiveEasing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

private val BaseTypography = Typography()

private val ColorOsTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp,
    ),
    headlineLarge = BaseTypography.headlineLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 39.sp,
        letterSpacing = (-0.7).sp,
    ),
    headlineMedium = BaseTypography.headlineMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = BaseTypography.titleLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = BaseTypography.titleMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = BaseTypography.titleSmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyLarge = BaseTypography.bodyLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = BaseTypography.bodyMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = BaseTypography.bodySmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = BaseTypography.labelLarge.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
    ),
    labelMedium = BaseTypography.labelMedium.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
    ),
    labelSmall = BaseTypography.labelSmall.copy(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.1.sp,
    ),
)

private val ColorOsShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(34.dp),
)

@Composable
internal fun MobileGlTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    UpdateSystemBarAppearance(darkTheme)
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.warm,
            background = palette.canvas,
            surface = palette.surface,
            surfaceVariant = palette.surfaceMuted,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.outline,
            error = palette.danger,
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            secondary = palette.warm,
            background = palette.canvas,
            surface = palette.surface,
            surfaceVariant = palette.surfaceMuted,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.outline,
            error = palette.danger,
        )
    }

    CompositionLocalProvider(LocalColorOsPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ColorOsTypography,
            shapes = ColorOsShapes,
            content = content,
        )
    }
}

@Composable
private fun UpdateSystemBarAppearance(darkTheme: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val activity = view.context.findActivity() ?: return@SideEffect
        WindowCompat.getInsetsController(activity.window, view).apply {
            isAppearanceLightStatusBars = !darkTheme
            isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
internal fun ColorOsBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.canvas)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            palette.canvas,
                            palette.canvas,
                            palette.surfaceMuted.copy(alpha = 0.44f),
                        ),
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.warm.copy(alpha = 0.15f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.92f, size.height * 0.08f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.accent.copy(alpha = 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.02f, size.height * 0.74f),
                        radius = size.width * 0.78f,
                    ),
                    radius = size.width * 0.78f,
                    center = Offset(size.width * 0.02f, size.height * 0.74f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            palette.lavender.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.92f),
                        radius = size.width * 0.62f,
                    ),
                    radius = size.width * 0.62f,
                    center = Offset(size.width * 0.92f, size.height * 0.92f),
                )
            },
    ) {
        content()
    }
}

/**
 * Uses a lightweight, shape-correct halo in addition to the platform shadow.
 * The halo keeps depth visible during rapid page changes, even when a vendor
 * GPU defers the hardware shadow RenderNode by a few frames.
 */
internal fun Modifier.colorOsShadow(
    elevation: Dp,
    cornerRadius: Dp,
    shadowColor: Color,
): Modifier = drawWithCache {
    val elevationPx = elevation.toPx()
    val radiusPx = cornerRadius.toPx()
    val offsetY = elevationPx * 0.12f
    val rings = List(8) { index ->
        val progress = index / 7f
        val spread = elevationPx * 0.85f * (1f - progress * 0.88f)
        spread to (0.013f + progress * 0.004f)
    }
    onDrawBehind {
        rings.forEach { (spread, alpha) ->
            drawRoundRect(
                color = shadowColor.copy(alpha = shadowColor.alpha * alpha),
                topLeft = Offset(-spread, -spread * 0.45f + offsetY),
                size = Size(
                    size.width + spread * 2f,
                    size.height + spread * 1.30f,
                ),
                cornerRadius = CornerRadius(radiusPx + spread),
            )
        }
    }
}

internal fun Modifier.colorOsCircleShadow(
    elevation: Dp,
    shadowColor: Color,
): Modifier = drawWithCache {
    val elevationPx = elevation.toPx()
    val rings = List(7) { index ->
        val progress = index / 6f
        val spread = elevationPx * 0.65f * (1f - progress * 0.86f)
        spread to (0.016f + progress * 0.004f)
    }
    onDrawBehind {
        rings.forEach { (spread, alpha) ->
            drawCircle(
                color = shadowColor.copy(alpha = shadowColor.alpha * alpha),
                radius = size.minDimension * 0.5f + spread,
                center = Offset(
                    size.width * 0.5f,
                    size.height * 0.5f + elevationPx * 0.10f,
                ),
            )
        }
    }
}

@Composable
internal fun ColorOsPageHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = eyebrow.uppercase(),
                color = palette.accentDeep,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = palette.ink,
            )
            description?.let {
                Spacer(Modifier.height(7.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.inkSecondary,
                )
            }
        }
        trailing?.let {
            Spacer(Modifier.width(14.dp))
            it()
        }
    }
}

@Composable
internal fun ColorOsSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 7.dp, height = 18.dp)
                .clip(CircleShape)
                .background(palette.accent),
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        subtitle?.let {
            Spacer(Modifier.width(8.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ColorOsCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalColorOsPalette.current.surface,
    shape: Shape = RoundedCornerShape(27.dp),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalColorOsPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 640f),
        label = "cardPress",
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                clip = false
            }
            .colorOsShadow(
                elevation = if (onClick != null) 8.dp else 1.dp,
                cornerRadius = 27.dp,
                shadowColor = palette.ink,
            )
            .clip(shape)
            .background(containerColor)
            .border(1.dp, palette.outline.copy(alpha = 0.72f), shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
        content = content,
    )
}

@Composable
internal fun ColorOsInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(98.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.inkSecondary,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.ink,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ColorOsDivider(modifier: Modifier = Modifier) {
    val palette = LocalColorOsPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .height(1.dp)
            .background(palette.outline.copy(alpha = 0.64f)),
    )
}

@Composable
internal fun ColorOsPill(
    text: String,
    color: Color = LocalColorOsPalette.current.accent,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.13f),
        shape = CircleShape,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
internal fun ColorOsIconBadge(
    icon: ImageVector? = null,
    label: String? = null,
    background: Color = LocalColorOsPalette.current.accentSoft,
    foreground: Color = LocalColorOsPalette.current.accentDeep,
    size: Dp = 42.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.36f))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(size * 0.48f),
            )
        } else {
            Text(
                text = label.orEmpty(),
                color = foreground,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun ColorOsListRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: String? = null,
    badgeBackground: Color = LocalColorOsPalette.current.accentSoft,
    badgeForeground: Color = LocalColorOsPalette.current.accentDeep,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = LocalColorOsPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.988f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 720f),
        label = "rowPress",
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ColorOsIconBadge(
            icon = icon,
            label = badge,
            background = badgeBackground,
            foreground = badgeForeground,
        )
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary,
            )
        }
        trailing?.let {
            Spacer(Modifier.width(10.dp))
            it()
        } ?: if (onClick != null) {
            Text(
                text = "›",
                modifier = Modifier.padding(start = 10.dp),
                color = palette.inkSecondary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Light,
            )
        } else {
            Unit
        }
    }
}

@Composable
internal fun ColorOsToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalColorOsPalette.current
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> palette.surfaceMuted
            checked -> palette.accent
            else -> palette.outline
        },
        animationSpec = tween(220),
        label = "switchTrack",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.67f, stiffness = 650f),
        label = "switchThumb",
    )
    Box(
        modifier = modifier
            .width(52.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(trackColor)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset)
                .size(26.dp)
                .colorOsCircleShadow(3.dp, palette.ink)
                .clip(CircleShape)
                .background(if (enabled) palette.surfaceRaised else palette.surface),
        )
    }
}

@Immutable
internal data class ColorOsSegment(
    val value: String,
    val label: String,
)

@Composable
internal fun ColorOsSegmentedControl(
    options: List<ColorOsSegment>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val containerShape = RoundedCornerShape(18.dp)
    val indicatorShape = RoundedCornerShape(15.dp)
    val selectedIndex = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(palette.surfaceMuted)
            .padding(4.dp),
    ) {
        val itemWidth = maxWidth / options.size.coerceAtLeast(1)
        val indicatorOffset by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = tween(
                durationMillis = 320,
                easing = ColorOsMotionEasing,
            ),
            label = "segmentIndicator",
        )
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(itemWidth)
                .height(46.dp)
                .clip(indicatorShape)
                .background(palette.surfaceRaised)
                .border(1.dp, palette.outline.copy(alpha = 0.82f), indicatorShape),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp),
        ) {
            options.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                val foreground by animateColorAsState(
                    targetValue = if (isSelected) palette.ink else palette.inkSecondary,
                    animationSpec = tween(180),
                    label = "segmentForeground",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(indicatorShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(option.value) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        color = foreground,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ColorOsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val palette = LocalColorOsPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 760f),
        label = "buttonPress",
    )
    val background = when {
        !enabled -> palette.surfaceMuted
        filled -> palette.ink
        else -> palette.surfaceRaised
    }
    val foreground = when {
        !enabled -> palette.inkSecondary.copy(alpha = 0.60f)
        filled -> palette.surfaceRaised
        else -> palette.ink
    }
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(17.dp))
            .background(background)
            .border(
                width = if (filled) 0.dp else 1.dp,
                color = if (filled) Color.Transparent else palette.outline,
                shape = RoundedCornerShape(17.dp),
            )
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 17.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

@Composable
internal fun StaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(index.coerceAtMost(8) * 42L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 480,
                easing = ColorOsExpressiveEasing,
            ),
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 18.dp.toPx()
        },
    ) {
        content()
    }
}

@Composable
internal fun ColorOsTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .colorOsShadow(
                elevation = 10.dp,
                cornerRadius = 24.dp,
                shadowColor = palette.ink,
            )
            .clip(RoundedCornerShape(24.dp))
            .background(palette.surface.copy(alpha = 0.96f))
            .border(1.dp, palette.outline.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(palette.surfaceMuted)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onBack,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = palette.ink,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = palette.ink,
        )
        Spacer(Modifier.weight(1f))
        ColorOsPill(text = "MOBILEGL", color = palette.warm)
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
internal fun colorOsVerdictColor(verdict: String): Color {
    val palette = LocalColorOsPalette.current
    return when (verdict.uppercase()) {
        "OK", "PASS", "FULL" -> palette.success
        "DEGRADED", "WARN", "CAVEAT" -> palette.warning
        "UNSUPPORTED", "FAIL", "NONE" -> palette.danger
        else -> palette.inkSecondary
    }
}

@Composable
internal fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalColorOsPalette.current
    ColorOsCard {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.ink,
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
internal fun StatusPill(text: String, color: Color) {
    ColorOsPill(text = text, color = color)
}

@Composable
internal fun verdictColor(verdict: String): Color = colorOsVerdictColor(verdict)
