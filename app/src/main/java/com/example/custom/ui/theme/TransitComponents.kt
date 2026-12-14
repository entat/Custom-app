package com.example.custom.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

internal data class TransitColors(
    val screen: Color,
    val surface: Color,
    val elevated: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    val accent: Color,
    val warning: Color,
    val active: Color,
    val white: Color,
    val disabled: Color,
    val route: Color,
    val switchOff: Color,
    val switchThumbOff: Color,
    val successSurface: Color,
    val warningSurface: Color,
    val bevelHighlight: Color,
    val bevelShadow: Color
)

object TransitPalette {
    internal val light = TransitColors(
        screen = Color(0xFFDCDCDC),
        surface = Color(0xFFEBEBEB),
        elevated = Color(0xFFCFCFCF),
        ink = Color(0xFF111111),
        muted = Color(0xFF4B5563),
        line = Color(0xFF18181B),
        accent = Color(0xFF0039A6),
        warning = Color(0xFFEE352E),
        active = Color(0xFF00933C),
        white = Color(0xFFFFFFFF),
        disabled = Color(0xFF9CA3AF),
        route = Color(0xFFFFD84D),
        switchOff = Color(0xFFCFCFCF),
        switchThumbOff = Color(0xFF8A8A8A),
        successSurface = Color(0xFFDCEBDD),
        warningSurface = Color(0xFFF5DAD8),
        bevelHighlight = Color(0xFFFFFFFF).copy(alpha = 0.9f),
        bevelShadow = Color(0xFF9CA3AF)
    )
    internal val dark = TransitColors(
        screen = Color(0xFF15191F),
        surface = Color(0xFF20262E),
        elevated = Color(0xFF2C333D),
        ink = Color(0xFFF3F4F6),
        muted = Color(0xFFB0BAC7),
        line = Color(0xFF657080),
        accent = Color(0xFF2563EB),
        warning = Color(0xFFFF6B63),
        active = Color(0xFF43C982),
        white = Color(0xFFFFFFFF),
        disabled = Color(0xFF596473),
        route = Color(0xFFFFD84D),
        switchOff = Color(0xFF434B56),
        switchThumbOff = Color(0xFFAAB2BC),
        successSurface = Color(0xFF163A2B),
        warningSurface = Color(0xFF462522),
        bevelHighlight = Color(0xFFFFFFFF).copy(alpha = 0.18f),
        bevelShadow = Color(0xFF080A0D)
    )

    internal val current: TransitColors
        @Composable get() = LocalTransitColors.current

    val screen: Color @Composable get() = current.screen
    val surface: Color @Composable get() = current.surface
    val elevated: Color @Composable get() = current.elevated
    val ink: Color @Composable get() = current.ink
    val muted: Color @Composable get() = current.muted
    val line: Color @Composable get() = current.line
    val accent: Color @Composable get() = current.accent
    val warning: Color @Composable get() = current.warning
    val active: Color @Composable get() = current.active
    val white: Color @Composable get() = current.white
    val disabled: Color @Composable get() = current.disabled
    val route: Color @Composable get() = current.route
    val switchOff: Color @Composable get() = current.switchOff
    val switchThumbOff: Color @Composable get() = current.switchThumbOff
    val successSurface: Color @Composable get() = current.successSurface
    val warningSurface: Color @Composable get() = current.warningSurface
}

internal val LocalTransitColors = staticCompositionLocalOf { TransitPalette.light }

val TransitShape = RoundedCornerShape(2.dp)

@Composable
fun TransitCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = TransitShape,
    containerColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.transitBevelBorder(),
        shape = shape,
        color = containerColor ?: TransitPalette.surface,
        contentColor = TransitPalette.ink
    ) {
        Column(content = content)
    }
}

@Composable
fun TransitSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val isLeftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val thumbAlignment = when {
        checked == isLeftToRight -> Alignment.CenterStart
        else -> Alignment.CenterEnd
    }
    val trackColor = when {
        checked && enabled -> TransitPalette.accent
        checked -> TransitPalette.accent.copy(alpha = 0.45f)
        enabled -> TransitPalette.switchOff
        else -> TransitPalette.switchOff.copy(alpha = 0.55f)
    }
    val thumbColor = when {
        checked && enabled -> TransitPalette.white
        checked -> TransitPalette.white.copy(alpha = 0.55f)
        enabled -> TransitPalette.switchThumbOff
        else -> TransitPalette.switchThumbOff.copy(alpha = 0.55f)
    }
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .toggleable(
                value = checked,
                enabled = enabled && onCheckedChange != null,
                role = Role.Switch,
                onValueChange = { onCheckedChange?.invoke(it) }
            ),
        contentAlignment = thumbAlignment
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .size(width = 44.dp, height = 22.dp)
                .background(trackColor)
                .transitBevelBorder(),
            contentAlignment = thumbAlignment
        ) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .size(13.dp)
                    .background(thumbColor)
                    .transitBevelBorder()
            )
        }
    }
}

@Composable
fun TransitButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = TransitShape,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.transitBevelBorder(),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = TransitPalette.accent,
            contentColor = TransitPalette.white,
            disabledContainerColor = TransitPalette.elevated,
            disabledContentColor = TransitPalette.muted
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        content = content
    )
}

@Composable
fun TransitOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = TransitShape,
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.transitBevelBorder(),
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = TransitPalette.elevated,
            contentColor = TransitPalette.ink,
            disabledContainerColor = TransitPalette.elevated.copy(alpha = 0.6f),
            disabledContentColor = TransitPalette.muted
        ),
        border = androidx.compose.foundation.BorderStroke(1.dp, TransitPalette.line),
        content = content
    )
}

@Composable
fun TransitTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = TransitShape,
    content: @Composable RowScope.() -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        colors = ButtonDefaults.textButtonColors(
            contentColor = TransitPalette.accent,
            disabledContentColor = TransitPalette.muted
        ),
        content = content
    )
}

@Composable
fun TransitRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .selectable(
                selected = selected,
                enabled = enabled && onClick != null,
                role = Role.RadioButton,
                onClick = { onClick?.invoke() }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(if (selected) TransitPalette.accent else TransitPalette.surface)
                .transitBevelBorder(),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(Modifier.size(8.dp).background(TransitPalette.white))
            }
        }
    }
}

@Composable
fun TransitIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .background(if (selected) TransitPalette.accent else TransitPalette.elevated)
            .transitBevelBorder()
            .alpha(if (enabled) 1f else 0.55f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun TransitLineTab(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.transitBevelBorder(),
        shape = TransitShape,
        color = TransitPalette.route,
        contentColor = Color(0xFF111111)
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
fun TransitStatusBadge(
    label: String,
    tone: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val accentBadge = tone == TransitPalette.accent
    val foreground = if (accentBadge) TransitPalette.white else tone
    Row(
        modifier = modifier
            .background(
                when (tone) {
                    TransitPalette.active -> TransitPalette.successSurface
                    TransitPalette.warning -> TransitPalette.warningSurface
                    TransitPalette.accent -> TransitPalette.accent
                    else -> TransitPalette.elevated
                },
                TransitShape
            )
            .border(1.dp, if (accentBadge) TransitPalette.line else tone, TransitShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = foreground
            )
            Box(Modifier.size(4.dp))
        }
        Text(
            text = label,
            color = foreground,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
fun TransitSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    modifier: Modifier = Modifier
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = TransitPalette.current
    val latestOnValueChange = rememberUpdatedState(onValueChange)
    val trackInset = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    val updateAtPosition = remember(valueRange, steps, isRtl, trackInset) {
        { x: Float, width: Float ->
            val availableWidth = (width - trackInset * 2f).coerceAtLeast(1f)
            if (width > 0f) {
                val physicalFraction = ((x - trackInset) / availableWidth).coerceIn(0f, 1f)
                val valueFraction = if (isRtl) 1f - physicalFraction else physicalFraction
                val intervals = (steps + 1).coerceAtLeast(1)
                val snappedFraction = (valueFraction * intervals).roundToInt()
                    .let { it.coerceIn(0, intervals) }
                    .toFloat() / intervals
                latestOnValueChange.value(
                    valueRange.start + snappedFraction * (valueRange.endInclusive - valueRange.start)
                )
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange, steps)
                setProgress { requested ->
                    latestOnValueChange.value(requested.coerceIn(valueRange))
                    true
                }
            }
            .pointerInput(valueRange, steps, isRtl) {
                detectTapGestures { updateAtPosition(it.x, size.width.toFloat()) }
            }
            .pointerInput(valueRange, steps, isRtl) {
                detectDragGestures { change, _ ->
                    updateAtPosition(change.position.x, size.width.toFloat())
                    change.consume()
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val trackHeight = 16.dp.toPx()
            val thumbHeight = 36.dp.toPx()
            val thumbWidth = 4.dp.toPx()
            val trackTop = (size.height - trackHeight) / 2f
            val centerY = trackTop + trackHeight / 2f
            val radius = 3.dp.toPx()
            val inset = 8.dp.toPx()
            val sliderWidth = (size.width - inset * 2f).coerceAtLeast(1f)
            val fraction = ((value - valueRange.start) /
                (valueRange.endInclusive - valueRange.start).coerceAtLeast(Float.MIN_VALUE))
                .coerceIn(0f, 1f)
            val physicalFraction = if (isRtl) 1f - fraction else fraction
            val thumbX = inset + physicalFraction * sliderWidth

            drawRoundRect(
                color = colors.switchOff,
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )
            val activeStart = if (isRtl) thumbX else 0f
            val activeEnd = if (isRtl) size.width else thumbX
            drawRoundRect(
                color = colors.accent,
                topLeft = Offset(activeStart, trackTop),
                size = Size((activeEnd - activeStart).coerceAtLeast(0f), trackHeight),
                cornerRadius = CornerRadius(radius, radius)
            )

            val tickCount = (steps + 2).coerceAtLeast(2)
            val tickRadius = 2.dp.toPx()
            repeat(tickCount) { index ->
                val tickFraction = index.toFloat() / (tickCount - 1)
                val tickX = inset + tickFraction * sliderWidth
                val activeTick = if (isRtl) tickX >= thumbX else tickX <= thumbX
                drawCircle(
                    color = if (activeTick) colors.white else colors.line,
                    radius = tickRadius,
                    center = Offset(tickX, centerY)
                )
            }
            drawRect(
                color = colors.accent,
                topLeft = Offset(thumbX - thumbWidth / 2f, (size.height - thumbHeight) / 2f),
                size = Size(thumbWidth, thumbHeight)
            )
        }
    }
}

@Composable
fun Modifier.transitBevelBorder(): Modifier {
    val colors = TransitPalette.current
    return drawWithContent {
        drawContent()
        val stroke = 1.5.dp.toPx()
        val edge = 2.dp.toPx()
        val width = size.width
        val height = size.height
        drawRect(color = colors.line, style = Stroke(width = stroke))
        drawLine(colors.bevelHighlight, androidx.compose.ui.geometry.Offset(0f, edge), androidx.compose.ui.geometry.Offset(0f, 0f), edge)
        drawLine(colors.bevelHighlight, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(width, 0f), edge)
        drawLine(colors.bevelShadow, androidx.compose.ui.geometry.Offset(0f, height - edge), androidx.compose.ui.geometry.Offset(0f, height), edge)
        drawLine(colors.bevelShadow, androidx.compose.ui.geometry.Offset(width, 0f), androidx.compose.ui.geometry.Offset(width, height), edge)
        drawLine(colors.line, androidx.compose.ui.geometry.Offset(0f, height), androidx.compose.ui.geometry.Offset(width, height), edge)
    }
}

@Composable
fun Modifier.transitBottomRule(): Modifier {
    val line = TransitPalette.line
    return this.drawBehind {
        val y = size.height - 1.dp.toPx()
        drawLine(
            color = line,
            start = androidx.compose.ui.geometry.Offset(0f, y),
            end = androidx.compose.ui.geometry.Offset(size.width, y),
            strokeWidth = 1.5.dp.toPx()
        )
    }
}
