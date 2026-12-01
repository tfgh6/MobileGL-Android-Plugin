// SPDX-License-Identifier: LGPL-3.0-only
package top.mobilegl.plugin.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * KernelSU-style grouped settings surface. Items are separated automatically,
 * while the typography, palette and pre-rendered depth remain from the previous UI.
 */
@Composable
internal fun KernelSuSegmentedColumn(
    modifier: Modifier = Modifier,
    items: List<@Composable () -> Unit>,
) {
    ColorOsCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 7.dp),
    ) {
        items.forEachIndexed { index, item ->
            item()
            if (index != items.lastIndex) {
                ColorOsDivider()
            }
        }
    }
}

@Composable
internal fun KernelSuGroupLabel(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    ColorOsSectionHeader(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
    )
}

@Composable
internal fun KernelSuListItem(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badge: String? = null,
    badgeBackground: Color = LocalColorOsPalette.current.accentSoft,
    badgeForeground: Color = LocalColorOsPalette.current.accentDeep,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    ColorOsListRow(
        title = title,
        subtitle = summary,
        modifier = modifier.padding(horizontal = 2.dp),
        icon = icon,
        badge = badge,
        badgeBackground = badgeBackground,
        badgeForeground = badgeForeground,
        trailing = trailing,
        onClick = onClick,
    )
}

@Composable
internal fun KernelSuInfoItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    ColorOsInfoRow(label = label, value = value, modifier = modifier.padding(horizontal = 2.dp))
}

@Composable
internal fun KernelSuSwitchItem(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalColorOsPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary,
            )
        }
        ColorOsToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
@Suppress("ModifierParameter")
internal fun KernelSuChoiceItem(
    title: String,
    summary: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = LocalColorOsPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = palette.ink,
        )
        summary?.let {
            Spacer(Modifier.height(3.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary,
            )
        }
        Spacer(Modifier.height(11.dp))
        content()
    }
}

@Composable
internal fun KernelSuActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
) {
    ColorOsButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        filled = filled,
    )
}

@Composable
internal fun KernelSuClickableRow(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}
