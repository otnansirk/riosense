package id.bangsadigital.riosense.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import id.bangsadigital.riosense.ui.theme.ObsidianColors

/**
 * RioSense settings switch. Off = knob left on dark grey track, On = knob right on soft brushed-steel track (no glare at night).
 * Use for every boolean setting so On/Off position and colours stay consistent.
 */
@Composable
fun ObsidianToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val trackWidth = 38.dp
    val knobSize = 16.dp
    val inset = 3.dp
    val knobOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - knobSize - inset else inset,
        animationSpec = tween(180),
        label = "toggleKnobOffset"
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) ObsidianSelectedColor else ObsidianTrackColor,
        animationSpec = tween(180),
        label = "toggleTrackColor"
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) ObsidianColors.DeepObsidian else ObsidianColors.DimSilver,
        animationSpec = tween(180),
        label = "toggleKnobColor"
    )
    Box(
        modifier = modifier
            .size(width = trackWidth, height = knobSize + inset * 2)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .padding(start = knobOffset)
                .size(knobSize)
                .clip(CircleShape)
                .background(knobColor)
        )
    }
}

/** Small green "● Aktif" badge shown next to a settings label when that feature is active. */
@Composable
fun ObsidianActiveBadge(text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(ObsidianColors.EmeraldNominal)
        )
        Text(
            text = text,
            color = ObsidianColors.EmeraldNominal,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Plain text action for settings rows (no pill/box). Green = positive action,
 * pass [ObsidianColors.CrimsonAlert] for destructive actions, or set [enabled] false to dim it.
 */
@Composable
fun ObsidianTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = ObsidianColors.EmeraldNominal,
    enabled: Boolean = true
) {
    Text(
        text = text,
        color = if (enabled) color else ObsidianColors.DimSilver,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

/** Shared on/selected colour for toggles, segments and sliders: soft brushed steel (no night glare). */
val ObsidianSelectedColor: Color get() = ObsidianColors.ChampagneAccent

/** Shared off/unselected track colour for toggles, segment containers and slider tracks. */
val ObsidianTrackColor: Color get() = ObsidianColors.DarkGreyButton

/**
 * Container for a 2–4 option choice. Put the Off / default option first (left).
 * Selected segment looks exactly like a toggle in its On state.
 */
@Composable
fun ObsidianSegmentedRow(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianTrackColor)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** One segment with custom content (e.g. a logo). Use [ObsidianSegment] for plain text. */
@Composable
fun ObsidianSegmentBox(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .heightIn(min = 18.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) ObsidianSelectedColor else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun ObsidianSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ObsidianSegmentBox(selected = selected, onClick = onClick, modifier = modifier) {
        Text(
            text = text,
            color = obsidianSegmentTextColor(selected),
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

fun obsidianSegmentTextColor(selected: Boolean): Color =
    if (selected) ObsidianColors.DeepObsidian else ObsidianColors.MutedSilver

/**
 * Colour for a permission/setup action in Settings: orange (amber) = not granted yet ("Allow", "Set as Default"),
 * green = already granted ("Change").
 */
fun permissionActionColor(granted: Boolean): Color =
    if (granted) ObsidianColors.EmeraldNominal else ObsidianColors.AmberCaution
