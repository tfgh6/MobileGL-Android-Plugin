// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal sealed interface PluginDestination {
    data object Home : PluginDestination
    data object Settings : PluginDestination
    data object Info : PluginDestination
    data object ExternalLibraries : PluginDestination
    data object ConfigFile : PluginDestination
    data object SelfTest : PluginDestination
    data object DeviceDetails : PluginDestination
}

internal data class MainTab(
    val label: String,
    val icon: ImageVector,
    val destination: PluginDestination,
)

internal val MainTabs = listOf(
    MainTab("首页", Icons.Filled.Home, PluginDestination.Home),
    MainTab("设置", Icons.Filled.Settings, PluginDestination.Settings),
    MainTab("信息", Icons.Filled.Info, PluginDestination.Info),
)

internal fun pluginDestinationKey(destination: PluginDestination): String = when (destination) {
    PluginDestination.Home -> "home"
    PluginDestination.Settings -> "settings"
    PluginDestination.Info -> "info"
    PluginDestination.ExternalLibraries -> "external_libraries"
    PluginDestination.ConfigFile -> "config_file"
    PluginDestination.SelfTest -> "self_test"
    PluginDestination.DeviceDetails -> "device_details"
}

@Composable
internal fun ColorOsBottomNavigation(
    selectedIndex: Int,
    selectedPosition: Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val navigationShape = RoundedCornerShape(30.dp)
    val itemShape = RoundedCornerShape(24.dp)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .colorOsShadow(
                elevation = 18.dp,
                cornerRadius = 30.dp,
                shadowColor = palette.ink,
            )
            .clip(navigationShape)
            .background(palette.surfaceRaised)
            .border(1.dp, palette.outline.copy(alpha = 0.72f), navigationShape)
            .padding(6.dp),
    ) {
        val itemWidth = maxWidth / MainTabs.size
        val indicatorOffset = itemWidth * selectedPosition.coerceIn(0f, MainTabs.lastIndex.toFloat())
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(itemWidth)
                .height(54.dp)
                .clip(itemShape)
                .background(palette.accentSoft),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
        ) {
            MainTabs.forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                val foreground by animateColorAsState(
                    targetValue = if (selected) palette.accentDeep else palette.inkSecondary,
                    animationSpec = tween(170),
                    label = "navigationForeground",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(itemShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(21.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = foreground,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ColorOsFloatingBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalColorOsPalette.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .colorOsCircleShadow(13.dp, palette.ink)
            .clip(CircleShape)
            .background(palette.surfaceRaised)
            .border(1.dp, palette.outline.copy(alpha = 0.7f), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(palette.ink),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = palette.surfaceRaised,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = "返回",
            color = palette.ink,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 13.sp,
        )
    }
}
