package com.example.custom.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

object TransitPalette {
    val screen = Color(0xFFDCDCDC)
    val surface = Color(0xFFEBEBEB)
    val elevated = Color(0xFFCFCFCF)
    val ink = Color(0xFF111111)
    val muted = Color(0xFF4B5563)
    val line = Color(0xFF18181B)
    val accent = Color(0xFF0039A6)
    val warning = Color(0xFFEE352E)
    val active = Color(0xFF00933C)
    val white = Color(0xFFFFFFFF)
    val disabled = Color(0xFF9CA3AF)
    val route = Color(0xFFFFD84D)
    val switchOff = Color(0xFFCFCFCF)
    val switchThumbOff = Color(0xFF8A8A8A)
    val successSurface = Color(0xFFDCEBDD)
    val warningSurface = Color(0xFFF5DAD8)
}

val TransitShape = RoundedCornerShape(2.dp)

@Composable
fun TransitCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = TransitShape,
    containerColor: Color = TransitPalette.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.transitBevelBorder(),
        shape = shape,
        color = containerColor,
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
        contentColor = TransitPalette.ink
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

fun Modifier.transitBevelBorder(): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.5.dp.toPx()
    val edge = 2.dp.toPx()
    val width = size.width
    val height = size.height
    drawRect(color = TransitPalette.line, style = Stroke(width = stroke))
    drawLine(TransitPalette.white.copy(alpha = 0.9f), androidx.compose.ui.geometry.Offset(0f, edge), androidx.compose.ui.geometry.Offset(0f, 0f), edge)
    drawLine(TransitPalette.white.copy(alpha = 0.9f), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(width, 0f), edge)
    drawLine(TransitPalette.disabled, androidx.compose.ui.geometry.Offset(0f, height - edge), androidx.compose.ui.geometry.Offset(0f, height), edge)
    drawLine(TransitPalette.disabled, androidx.compose.ui.geometry.Offset(width, 0f), androidx.compose.ui.geometry.Offset(width, height), edge)
    drawLine(TransitPalette.line, androidx.compose.ui.geometry.Offset(0f, height), androidx.compose.ui.geometry.Offset(width, height), edge)
}

fun Modifier.transitBottomRule(): Modifier = this.drawBehind {
    val y = size.height - 1.dp.toPx()
    drawLine(
        color = TransitPalette.line,
        start = androidx.compose.ui.geometry.Offset(0f, y),
        end = androidx.compose.ui.geometry.Offset(size.width, y),
        strokeWidth = 1.5.dp.toPx()
    )
}
