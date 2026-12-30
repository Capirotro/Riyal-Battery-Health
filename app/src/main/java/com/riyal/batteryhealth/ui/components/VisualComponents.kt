package com.riyal.batteryhealth.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.riyal.batteryhealth.data.ThemeMode
import com.riyal.batteryhealth.data.UiStyle
import kotlin.math.max

/** Composition locals so every card, tile, and bar adapts cleanly to UI Style & Theme. */
val LocalUiStyle = compositionLocalOf { UiStyle.LIQUID_GLASS }
val LocalIsLight = compositionLocalOf { false }
val LocalThemeMode = compositionLocalOf { ThemeMode.SUNSET }

/**
 * Dual-tone Liquid Glass backdrop (optional) OR flat Minimalist surface.
 * Guarantees crisp LocalContentColor so text never loses contrast.
 */
@Composable
fun SunsetBackdrop(
    themeMode: ThemeMode,
    uiStyle: UiStyle,
    isLight: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.background,
        animationSpec = tween(280),
        label = "backdropBg"
    )
    val fg = MaterialTheme.colorScheme.onBackground
    val isAmoled = themeMode == ThemeMode.AMOLED
    val isGlass = uiStyle == UiStyle.LIQUID_GLASS

    CompositionLocalProvider(
        LocalUiStyle provides uiStyle,
        LocalIsLight provides isLight,
        LocalThemeMode provides themeMode,
        LocalContentColor provides fg
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bg)
        ) {
            if (isGlass && !isAmoled) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (isLight) {
                        // Refined cool-pearl dual-tone light refraction
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFFFFFFFF), Color(0xFFEDF1F8), Color(0xFFE5EAF4)),
                                startY = 0f,
                                endY = size.height
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x22007AFF), Color.Transparent),
                                center = Offset(size.width * 0.10f, size.height * 0.06f),
                                radius = size.width * 0.85f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x1630D158), Color.Transparent),
                                center = Offset(size.width * 0.92f, size.height * 0.24f),
                                radius = size.width * 0.72f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x126E5CE6), Color.Transparent),
                                center = Offset(size.width * 0.22f, size.height * 0.88f),
                                radius = size.width * 0.85f
                            )
                        )
                    } else {
                        // Dual-tone Dark Mode matching Light's exact layered luminance & refraction
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFF1A1F2E), Color(0xFF0E1119), Color(0xFF08090F)),
                                startY = 0f,
                                endY = size.height
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x2438BDF8), Color.Transparent),
                                center = Offset(size.width * 0.12f, size.height * 0.05f),
                                radius = size.width * 0.82f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x1A30D158), Color.Transparent),
                                center = Offset(size.width * 0.90f, size.height * 0.22f),
                                radius = size.width * 0.68f
                            )
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x185E5CE6), Color.Transparent),
                                center = Offset(size.width * 0.20f, size.height * 0.86f),
                                radius = size.width * 0.85f
                            )
                        )
                    }
                }
            }
            content()
        }
    }
}

/** Smooth Apple-style spring/fade numeric transition for live wattage, current, and temp readings. */
@Composable
fun AnimatedMetricValue(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (fadeIn(tween(210, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(210, easing = FastOutSlowInEasing)) { it / 4 })
                .togetherWith(
                    fadeOut(tween(150)) +
                        slideOutVertically(tween(150)) { -it / 4 }
                )
        },
        label = "metricRoll",
        modifier = modifier
    ) { value ->
        Text(
            text = value,
            style = style.copy(fontFeatureSettings = "tnum"),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Subtle breathing live pulse indicator (only active while charging or monitoring). */
@Composable
fun PulsingLiveDot(
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "livePulse")
    val alpha by infinite.animateFloat(
        initialValue = if (active) 0.35f else 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )
    val scale by infinite.animateFloat(
        initialValue = if (active) 0.88f else 1f,
        targetValue = if (active) 1.24f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    Box(
        modifier = modifier
            .size(7.5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Precision ring gauge with smooth spring animation and optional subtle charging glow in Liquid Glass mode.
 */
@Composable
fun BatteryHeroGauge(
    percent: Int,
    statusLabel: String,
    subtitle: String,
    accentStart: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false
) {
    val isGlass = LocalUiStyle.current == UiStyle.LIQUID_GLASS
    val animatedProgress by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100)) / 100f,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 220f),
        label = "batteryGauge"
    )
    val haloAlpha = if (isGlass && isCharging) {
        val infinite = rememberInfiniteTransition(label = "gaugeHalo")
        infinite.animateFloat(
            initialValue = 0.08f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "haloAlpha"
        ).value
    } else if (isGlass) {
        0.08f
    } else {
        0f
    }

    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val fontScale = LocalDensity.current.fontScale.coerceIn(0.85f, 1.35f)

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        val diameter = (maxWidth * 0.60f).coerceIn(160.dp, 212.dp)
        val pctFont = ((diameter.value * 0.25f) / fontScale).sp
        val statusFont = ((diameter.value * 0.068f) / fontScale).sp
        val subFont = ((diameter.value * 0.058f) / fontScale).sp

        Box(
            modifier = Modifier.size(diameter),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = (size.minDimension * 0.068f).coerceIn(10.dp.toPx(), 14.dp.toPx())
                val inset = strokePx / 2f + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)
                val startAngle = -90f
                val totalSweep = 360f

                if (haloAlpha > 0f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentStart.copy(alpha = haloAlpha), Color.Transparent),
                            center = center,
                            radius = size.minDimension * 0.50f
                        )
                    )
                }

                // Track ring
                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                // Active progress ring (clamped safely to avoid negative/overflow sweep)
                val safeProgress = animatedProgress.coerceIn(0f, 1f)
                if (safeProgress > 0.005f) {
                    drawArc(
                        brush = Brush.linearGradient(listOf(accentStart, accentEnd)),
                        startAngle = startAngle,
                        sweepAngle = totalSweep * safeProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 20.dp)
            ) {
                AnimatedMetricValue(
                    text = "$percent%",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = pctFont,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.8).sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusLabel,
                    fontSize = statusFont,
                    fontWeight = FontWeight.SemiBold,
                    color = accentStart,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = subFont,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** Smooth rounded capsule progress bar — NO ugly Material 3 stop-indicator dots. */
@Composable
fun SleekProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 300f),
        label = "sleekProgress"
    )
    val safeWidth = animated.coerceIn(0f, 1f)
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(track)
    ) {
        if (safeWidth > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(safeWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(color)
            )
        }
    }
}

/**
 * Adaptive surface card:
 * - Liquid Glass mode: dual-tone frosted translucent layers with specular top-lit rim border.
 * - Minimalist mode: ultra-clean flat solid tonal card with thin hairline divider.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isGlass = LocalUiStyle.current == UiStyle.LIQUID_GLASS
    val isLight = LocalIsLight.current
    val isAmoled = LocalThemeMode.current == ThemeMode.AMOLED
    val shape = RoundedCornerShape(if (isGlass) 24.dp else 18.dp)

    if (!isGlass) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .border(
                    width = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = shape
                ),
            shape = shape,
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp
        ) {
            content()
        }
        return
    }

    val fillBrush = when {
        isLight -> Brush.verticalGradient(
            listOf(Color(0xE8FFFFFF), Color(0xD0F5F7FC))
        )
        isAmoled -> Brush.verticalGradient(
            listOf(Color(0xD815171D), Color(0xCC0C0D11))
        )
        else -> Brush.verticalGradient(
            listOf(Color(0xCC282D3B), Color(0xBA141822))
        )
    }
    val sheenBrush = when {
        isLight -> Brush.linearGradient(
            colors = listOf(Color(0x66FFFFFF), Color.Transparent),
            start = Offset(0f, 0f),
            end = Offset(500f, 260f)
        )
        else -> Brush.linearGradient(
            colors = listOf(Color(0x16FFFFFF), Color.Transparent),
            start = Offset(0f, 0f),
            end = Offset(500f, 260f)
        )
    }
    val rimBrush = if (isLight) {
        Brush.linearGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0x1D000000), Color(0x66FFFFFF))
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0x4DFFFFFF), Color(0x14FFFFFF), Color(0x28FFFFFF))
        )
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillBrush)
            .background(sheenBrush)
            .border(width = 0.85.dp, brush = rimBrush, shape = shape),
        shape = shape,
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp
    ) {
        content()
    }
}

/** Adaptive metric tile matching Liquid Glass or Minimalist UI cleanly. */
@Composable
fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    hint: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val isGlass = LocalUiStyle.current == UiStyle.LIQUID_GLASS
    val isLight = LocalIsLight.current
    val shape = RoundedCornerShape(if (isGlass) 20.dp else 16.dp)

    val bgBrush = if (isGlass) {
        when {
            isLight -> Brush.verticalGradient(listOf(Color(0xE0FFFFFF), Color(0xCCF3F6FC)))
            else -> Brush.verticalGradient(listOf(Color(0xB8252A36), Color(0xA6141720)))
        }
    } else {
        null
    }
    val borderColor = if (isGlass && !isLight) Color(0x24FFFFFF) else MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = modifier
            .clip(shape)
            .let { m -> if (bgBrush != null) m.background(bgBrush) else m }
            .border(
                width = if (isGlass) 0.7.dp else 0.5.dp,
                color = borderColor,
                shape = shape
            ),
        shape = shape,
        color = if (isGlass) Color.Transparent else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Clean tinted capsule badge — never truncates Wi-Fi or Mobile Data. */
@Composable
fun PillBadge(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Subtle iOS-style uppercase section header. */
@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** DPI-safe right-aligned key-value row with tabular numerals. */
@Composable
fun CleanKvRow(
    key: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    mono: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1.05f)
                .padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.Medium,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                fontFeatureSettings = "tnum"
            ),
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.95f)
        )
    }
}

/** Smooth cubic-Bezier sparkline chart with restrained Apple/Pixel polish. */
@Composable
fun SparklineChart(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    minFloor: Float? = null
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        val padTop = 8.dp.toPx()
        val padBottom = 8.dp.toPx()
        val drawH = size.height - padTop - padBottom

        for (i in 0..2) {
            val y = padTop + drawH * (i / 2f)
            drawLine(
                color = gridColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 0.5.dp.toPx()
            )
        }

        if (values.size < 2) {
            val y = padTop + drawH * 0.5f
            drawLine(
                color = lineColor.copy(alpha = 0.4f),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }

        val rawMin = values.minOrNull() ?: 0f
        val minVal = if (minFloor != null) minOf(rawMin, minFloor) else rawMin
        val maxVal = values.maxOrNull() ?: (minVal + 1f)
        val range = max(maxVal - minVal, 0.5f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val points = values.mapIndexed { idx, v ->
            val x = idx * stepX
            val normalized = ((v - minVal) / range).coerceIn(0f, 1f)
            val y = padTop + drawH * (1f - normalized)
            Offset(x, y)
        }

        val linePath = Path().apply { moveTo(points.first().x, points.first().y) }
        val fillPath = Path().apply {
            moveTo(points.first().x, size.height)
            lineTo(points.first().x, points.first().y)
        }

        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val curr = points[i]
            val midX = (prev.x + curr.x) / 2f
            linePath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
            fillPath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
        }
        fillPath.lineTo(points.last().x, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
        )

        val last = points.last()
        drawCircle(color = lineColor.copy(alpha = 0.24f), radius = 6.dp.toPx(), center = last)
        drawCircle(color = lineColor, radius = 3.2.dp.toPx(), center = last)
    }
}

/**
 * Adaptive floating navigation bar:
 * - Liquid Glass mode: frosted translucent pill with GPU-accelerated spring sliding glass lens.
 * - Minimalist mode: clean flat solid bar with crisp active indicator.
 *
 * Crash-safe: uses `graphicsLayer { translationX = ... }` instead of `Modifier.padding(start = ...)`
 * so spring overshoot NEVER throws IllegalArgumentException("Padding must be non-negative")!
 */
@Composable
fun FloatingPillNavBar(
    items: List<Pair<String, ImageVector>>,
    selectedIndex: Int,
    themeMode: ThemeMode,
    uiStyle: UiStyle,
    isLight: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val labelSize = (10f / density.fontScale.coerceIn(0.9f, 1.25f)).sp
    val bgFade = MaterialTheme.colorScheme.background
    val isGlass = uiStyle == UiStyle.LIQUID_GLASS

    val barBrush = when {
        !isGlass && isLight -> Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFFFFFFF)))
        !isGlass && themeMode == ThemeMode.AMOLED -> Brush.verticalGradient(listOf(Color(0xFF101013), Color(0xFF101013)))
        !isGlass -> Brush.verticalGradient(listOf(Color(0xFF19191E), Color(0xFF19191E)))
        isLight -> Brush.verticalGradient(listOf(Color(0xEBFFFFFF), Color(0xDAF0F3FA)))
        themeMode == ThemeMode.AMOLED -> Brush.verticalGradient(listOf(Color(0xE816181F), Color(0xEC090A0D)))
        else -> Brush.verticalGradient(listOf(Color(0xE6292E3D), Color(0xDE141822)))
    }
    val rimBrush = when {
        !isGlass -> Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.outlineVariant)
        )
        isLight -> Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0x22000000), Color(0x88FFFFFF)))
        else -> Brush.linearGradient(listOf(Color(0x5AFFFFFF), Color(0x16FFFFFF), Color(0x30FFFFFF)))
    }
    val lensBrush = when {
        !isGlass && isLight -> Brush.verticalGradient(listOf(Color(0x1A007AFF), Color(0x1A007AFF)))
        !isGlass -> Brush.verticalGradient(listOf(Color(0x240A84FF), Color(0x240A84FF)))
        isLight -> Brush.verticalGradient(listOf(Color(0x22007AFF), Color(0x0E007AFF)))
        else -> Brush.verticalGradient(listOf(Color(0x3BFFFFFF), Color(0x18FFFFFF)))
    }
    val lensBorder = when {
        !isGlass -> Color.Transparent
        isLight -> Color(0x33007AFF)
        else -> Color(0x45FFFFFF)
    }

    val shape = RoundedCornerShape(if (isGlass) 32.dp else 22.dp)
    val lensShape = RoundedCornerShape(if (isGlass) 26.dp else 16.dp)

    Box(modifier = modifier.fillMaxWidth()) {
        // Protective fade scrim behind floating bar so scrolled content disappears cleanly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, bgFade.copy(alpha = if (isGlass) 0.85f else 0.94f), bgFade)
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = if (isGlass) 16.dp else 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(shape)
                    .background(barBrush)
                    .border(if (isGlass) 0.85.dp else 0.6.dp, rimBrush, shape),
                shape = shape,
                color = Color.Transparent,
                shadowElevation = if (isGlass) 18.dp else 4.dp
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                ) {
                    val slotWidth = maxWidth / items.size.coerceAtLeast(1)
                    val slotWidthPx = with(density) { slotWidth.toPx() }
                    val targetX = slotWidthPx * selectedIndex
                    val lensTx by animateFloatAsState(
                        targetValue = targetX,
                        animationSpec = spring(
                            dampingRatio = if (isGlass) 0.74f else Spring.DampingRatioNoBouncy,
                            stiffness = if (isGlass) 360f else 480f
                        ),
                        label = "liquidLensSlide"
                    )

                    // Sliding lens pill using GPU translationX (100% crash-free on spring overshoot)
                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = lensTx }
                            .width(slotWidth)
                            .fillMaxHeight()
                            .clip(lensShape)
                            .background(lensBrush)
                            .let { m ->
                                if (isGlass) m.border(0.7.dp, lensBorder, lensShape) else m
                            }
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items.forEachIndexed { idx, (label, icon) ->
                            val selected = idx == selectedIndex
                            val contentColor by animateColorAsState(
                                targetValue = when {
                                    selected && isLight -> Color(0xFF007AFF)
                                    selected && !isGlass -> Color(0xFF64B5FF)
                                    selected -> Color.White
                                    isLight -> Color(0xFF6C6C70)
                                    else -> Color(0xFF98A0B0)
                                },
                                animationSpec = tween(200),
                                label = "navContentColor"
                            )
                            val iconScale by animateFloatAsState(
                                targetValue = if (selected) 1.10f else 0.96f,
                                animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                                label = "navIconScale"
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(lensShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { onSelect(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = contentColor,
                                        modifier = Modifier
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = iconScale
                                                scaleY = iconScale
                                            }
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = label,
                                        fontSize = labelSize,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = contentColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
