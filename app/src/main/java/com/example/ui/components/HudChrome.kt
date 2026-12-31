package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActionStatus
import com.example.data.AssistantLanguage
import com.example.data.OrbMode
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ArcBlue
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.HudOutline
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavyVoid

@Composable
fun HudBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hud_backdrop)
    } else {
        null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyVoid)
    ) {
        AsyncImage(
            model = R.drawable.img_hud_backdrop,
            contentDescription = stringResource(R.string.cd_hud_backdrop),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            alpha = 0.72f,
            modifier = Modifier.fillMaxSize()
        )
        // Subtle vignette for crisp foreground readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            NavyVoid.copy(alpha = 0.35f),
                            Color.Transparent,
                            NavyVoid.copy(alpha = 0.65f)
                        )
                    )
                )
        )
        content()
    }
}

@Composable
fun HudCard(
    modifier: Modifier = Modifier,
    borderColor: Color = HudOutline.copy(alpha = 0.85f),
    containerColor: Color = NavySurface.copy(alpha = 0.82f),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}

@Composable
fun StatusTelemetryPill(
    orbMode: OrbMode,
    modifier: Modifier = Modifier
) {
    val (label, dotColor, bgColor) = when (orbMode) {
        OrbMode.IDLE -> Triple(stringResource(R.string.status_online), ElectricCyan, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
        OrbMode.LISTENING -> Triple(stringResource(R.string.status_listening), EmeraldVerified, EmeraldContainer.copy(alpha = 0.85f))
        OrbMode.THINKING -> Triple(stringResource(R.string.status_thinking), ArcBlue, MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
        OrbMode.SPEAKING -> Triple(stringResource(R.string.status_speaking), CyanBright, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
        OrbMode.ERROR -> Triple(stringResource(R.string.status_error), CrimsonError, CrimsonContainer.copy(alpha = 0.85f))
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun ActionStatusBadge(
    status: ActionStatus,
    summary: String,
    modifier: Modifier = Modifier
) {
    if (status == ActionStatus.NONE) return

    val (tint, bg, icon) = when (status) {
        ActionStatus.COMPLETED -> Triple(EmeraldVerified, EmeraldContainer.copy(alpha = 0.78f), Icons.Rounded.CheckCircle)
        ActionStatus.PENDING_PERMISSION -> Triple(AmberWarning, AmberContainer.copy(alpha = 0.85f), Icons.Rounded.Lock)
        ActionStatus.CANCELLED -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceContainerHigh, Icons.Rounded.Cancel)
        ActionStatus.FAILED -> Triple(CrimsonError, CrimsonContainer.copy(alpha = 0.82f), Icons.Rounded.ErrorOutline)
        ActionStatus.NONE -> return
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = status.label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun LanguageSelectorRow(
    selected: AssistantLanguage,
    onSelect: (AssistantLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Translate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        AssistantLanguage.entries.forEach { lang ->
            val isSelected = lang == selected
            Surface(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { onSelect(lang) }
                    .testTag("lang_chip_${lang.name.lowercase()}"),
                shape = RoundedCornerShape(50),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
                },
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else HudOutline.copy(alpha = 0.7f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = lang.shortBadge,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    if (lang != AssistantLanguage.AUTO) {
                        Text(
                            text = lang.nativeName,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
