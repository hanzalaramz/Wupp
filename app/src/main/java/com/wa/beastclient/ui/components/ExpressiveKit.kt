package com.wa.beastclient.ui.components

import com.wa.beastclient.R

import com.wa.beastclient.core.i18n.appString

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.graphics.shapes.toPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.contrastingContentColor
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.WuppRadius

enum class ExpressiveSegmentPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

fun expressiveSegmentShape(position: ExpressiveSegmentPosition): RoundedCornerShape = when (position) {
    ExpressiveSegmentPosition.SINGLE -> RoundedCornerShape(WuppRadius.Large)
    ExpressiveSegmentPosition.TOP -> RoundedCornerShape(
        topStart = WuppRadius.Large,
        topEnd = WuppRadius.Large,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )
    ExpressiveSegmentPosition.MIDDLE -> RoundedCornerShape(0.dp)
    ExpressiveSegmentPosition.BOTTOM -> RoundedCornerShape(
        topStart = 0.dp,
        topEnd = 0.dp,
        bottomStart = WuppRadius.Large,
        bottomEnd = WuppRadius.Large
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Modifier.expressivePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.985f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "expressive_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun ExpressiveSegmentedGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalWaColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = WuppTextSize.BodySmall,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    contentDescription: String?,
    active: Boolean,
    modifier: Modifier = Modifier,
    tintOverride: Color? = null
) {
    val colors = LocalWaColors.current
    val iconTint by animateColorAsState(
        targetValue = when {
            tintOverride != null -> tintOverride
            active -> colors.accentGreen
            else -> colors.textSecondary
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "badge_tint"
    )
    // A bare glyph reads lighter than a tinted tile on every row.
    Box(
        modifier = modifier.size(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(21.dp)
        )
    }
}

/**
 * Clean iOS/MB-inspired pill toggle switch with smooth spring thumb glide.
 */
@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalWaColors.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            colors.brightGreen
        } else if (colors.isDark) {
            Color.White.copy(alpha = 0.18f)
        } else {
            Color(0xFFCBD5E1)
        },
        animationSpec = spring(stiffness = 460f),
        label = "pill_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 2.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "pill_switch_thumb"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .shadow(
                    elevation = 2.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.25f)
                )
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun ExpressiveSegmentedContainer(
    position: ExpressiveSegmentPosition,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalWaColors.current
    val shape = expressiveSegmentShape(position)
    val containerColor = if (highlighted) {
        colors.pillActiveBg.copy(alpha = if (colors.isDark) 0.56f else 0.74f)
    } else {
        colors.elevatedBar.copy(alpha = if (colors.isDark) 0.96f else 0.99f)
    }
    val borderColor = if (highlighted) {
        colors.accentGreen.copy(alpha = 0.28f)
    } else if (colors.isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        colors.divider.copy(alpha = 0.85f)
    }
    val showBottomSeparator = position == ExpressiveSegmentPosition.TOP || position == ExpressiveSegmentPosition.MIDDLE

    Surface(
        shape = shape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (position == ExpressiveSegmentPosition.SINGLE) {
                    Modifier.border(0.6.dp, borderColor, shape)
                } else {
                    Modifier
                }
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
            if (showBottomSeparator) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 54.dp)
                        .height(0.5.dp)
                        .background(
                            if (colors.isDark) Color.White.copy(alpha = 0.08f)
                            else colors.divider
                        )
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSegmentedSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    position: ExpressiveSegmentPosition = ExpressiveSegmentPosition.MIDDLE,
    enabled: Boolean = true,
    onInfoClick: (() -> Unit)? = null
) {
    val colors = LocalWaColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val shape = expressiveSegmentShape(position)

    ExpressiveSegmentedContainer(
        position = position,
        highlighted = false,
        modifier = Modifier
            .then(if (enabled) Modifier.expressivePressScale(interactionSource) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.46f }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = { onCheckedChange(!checked) }
                )
                .padding(horizontal = 16.dp, vertical = if (subtitle.isBlank()) 10.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveIconBadge(
                icon = icon,
                contentDescription = null,
                active = checked && enabled
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.BodyLarge,
                        fontWeight = FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onInfoClick != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onInfoClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = appString(R.string.expressive_kit_info_about, title),
                                tint = colors.textSecondary.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Label,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            ExpressiveSwitch(
                checked = checked,
                onCheckedChange = { if (enabled) onCheckedChange(it) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveSegmentedActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    badgeText: String? = null,
    position: ExpressiveSegmentPosition = ExpressiveSegmentPosition.MIDDLE,
    enabled: Boolean = true,
    flashHighlightAlpha: Float = 0f,
    onInfoClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    val highlighted = !badgeText.isNullOrBlank() && enabled
    val interactionSource = remember { MutableInteractionSource() }
    val shape = expressiveSegmentShape(position)
    val clampedFlash = flashHighlightAlpha.coerceIn(0f, 1f)

    ExpressiveSegmentedContainer(
        position = position,
        highlighted = false,
        modifier = Modifier
            .then(if (enabled) Modifier.expressivePressScale(interactionSource) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.46f }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(
                    if (clampedFlash > 0.005f) {
                        Modifier
                            .background(colors.accentGreen.copy(alpha = 0.24f * clampedFlash))
                            .border(
                                width = 1.5.dp,
                                color = colors.accentGreen.copy(alpha = 0.9f * clampedFlash),
                                shape = shape
                            )
                    } else {
                        Modifier
                    }
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 16.dp, vertical = if (subtitle.isBlank()) 10.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveIconBadge(
                icon = icon,
                contentDescription = null,
                active = highlighted
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.BodyLarge,
                        fontWeight = FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onInfoClick != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onInfoClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = appString(R.string.expressive_kit_info_about, title),
                                tint = colors.textSecondary.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.Label,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!badgeText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accentGreen.copy(alpha = if (colors.isDark) 0.22f else 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = colors.accentGreen,
                        fontSize = WuppTextSize.Caption,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.48f),
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun ExpressiveSegmentedSliderRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    steps: Int = 0,
    position: ExpressiveSegmentPosition = ExpressiveSegmentPosition.MIDDLE,
    onClick: (() -> Unit)? = null
) {
    val colors = LocalWaColors.current
    val shape = expressiveSegmentShape(position)
    ExpressiveSegmentedContainer(position = position) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveIconBadge(
                    icon = icon,
                    contentDescription = title,
                    active = true
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = WuppTextSize.BodyLarge,
                        fontWeight = FontWeight.Normal
                    )
                    Text(
                        text = valueLabel,
                        color = colors.accentGreen,
                        fontSize = WuppTextSize.Label,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            androidx.compose.material3.Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = colors.accentGreen,
                    activeTrackColor = colors.accentGreen,
                    inactiveTrackColor = colors.pillInactiveBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 38.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun expressiveTileShape(index: Int): Shape = when (index % 4) {
    0 -> MaterialShapes.Cookie9Sided.toShape()
    1 -> MaterialShapes.Sunny.toShape()
    2 -> MaterialShapes.Clover4Leaf.toShape()
    else -> MaterialShapes.SoftBurst.toShape()
}

internal fun clampMorphProgress(progress: Float): Float = progress.coerceIn(0f, 1f)

/**
 * Compose [Shape] backed by `androidx.graphics.shapes.Morph` for smooth M3 Expressive
 * polygon morphing (normalized `[0..1]` MaterialShapes coordinates scaled to layout bounds).
 */
class MorphPolygonShape(
    private val morph: androidx.graphics.shapes.Morph,
    private val progress: Float
) : Shape {
    private val matrix = android.graphics.Matrix()

    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val androidPath = morph.toPath(progress = clampMorphProgress(progress))
        matrix.reset()
        matrix.setScale(size.width, size.height)
        androidPath.transform(matrix)
        return androidx.compose.ui.graphics.Outline.Generic(
            androidx.compose.ui.graphics.Path().apply {
                addPath(androidPath.asComposePath())
            }
        )
    }
}

@Composable
fun rememberExpressiveMorphShape(
    start: androidx.graphics.shapes.RoundedPolygon,
    end: androidx.graphics.shapes.RoundedPolygon,
    progress: Float
): Shape {
    val morph = remember(start, end) { androidx.graphics.shapes.Morph(start, end) }
    val clamped = clampMorphProgress(progress)
    return remember(morph, clamped) { MorphPolygonShape(morph, clamped) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberAvatarSelectionMorphShape(selected: Boolean): Shape {
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "avatar_selection_morph"
    )
    return rememberExpressiveMorphShape(
        start = MaterialShapes.Circle,
        end = MaterialShapes.Cookie9Sided,
        progress = progress
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun rememberFabMorphShape(
    active: Boolean,
    endPolygon: androidx.graphics.shapes.RoundedPolygon = MaterialShapes.SoftBurst
): Shape {
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "fab_morph"
    )
    return rememberExpressiveMorphShape(
        start = MaterialShapes.Circle,
        end = endPolygon,
        progress = progress
    )
}

