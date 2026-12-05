package com.Tumbuhbersama.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsHubContent(
    summaries: SettingsHubSummaries,
    onSelectSection: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = summaries.asList()
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_hub_card"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                rows.forEachIndexed { index, row ->
                    SettingsHubCategoryRow(
                        row = row,
                        onClick = { onSelectSection(row.section) },
                    )
                    if (index < rows.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 74.dp, end = 18.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }

        Text(
            text = "Ketuk kategori untuk mengatur detail, izin, atau diagnostik.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsHubCategoryRow(
    row: SettingsHubRowUi,
    onClick: () -> Unit,
) {
    val (badgeContainer, iconTint) = hubIconColors(row.section, row.tone)
    val summaryColor = when (row.tone) {
        SettingsHubTone.ACTIVE -> MaterialTheme.colorScheme.primary
        SettingsHubTone.HIGHLIGHT -> MaterialTheme.colorScheme.tertiary
        SettingsHubTone.WARNING -> MaterialTheme.colorScheme.error
        SettingsHubTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp)
            .testTag(row.section.testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(badgeContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = hubIconFor(row.section),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (row.showAttentionDot) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error),
                    )
                }
                Text(
                    text = row.summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (row.tone == SettingsHubTone.NEUTRAL) {
                            FontWeight.Normal
                        } else {
                            FontWeight.Medium
                        },
                    ),
                    color = summaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "Buka ${row.title}",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

private fun hubIconFor(section: SettingsSection): ImageVector = when (section) {
    SettingsSection.PROFILE_ROOM -> Icons.Rounded.AccountCircle
    SettingsSection.LOCATION -> Icons.Rounded.LocationOn
    SettingsSection.AMBIENCE -> Icons.Rounded.Forest
    SettingsSection.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    SettingsSection.HELP -> Icons.AutoMirrored.Rounded.HelpOutline
    SettingsSection.HUB -> Icons.Rounded.AccountCircle
}

@Composable
private fun hubIconColors(
    section: SettingsSection,
    tone: SettingsHubTone,
): Pair<Color, Color> {
    if (tone == SettingsHubTone.WARNING) {
        return MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f) to
            MaterialTheme.colorScheme.error
    }
    return when (section) {
        SettingsSection.PROFILE_ROOM ->
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) to
                MaterialTheme.colorScheme.primary

        SettingsSection.LOCATION ->
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f) to
                MaterialTheme.colorScheme.secondary

        SettingsSection.AMBIENCE ->
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f) to
                MaterialTheme.colorScheme.primary

        SettingsSection.NOTIFICATIONS ->
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f) to
                MaterialTheme.colorScheme.tertiary

        SettingsSection.HELP, SettingsSection.HUB ->
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f) to
                MaterialTheme.colorScheme.onSurfaceVariant
    }
}
