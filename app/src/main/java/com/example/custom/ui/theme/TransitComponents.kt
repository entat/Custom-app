package com.example.custom.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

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
    val enabledChange = onCheckedChange ?: return
    val backgroundColor = when {
        !enabled -> TransitPalette.elevated.copy(alpha = 0.55f)
        checked -> TransitPalette.accent
        else -> TransitPalette.surface
    }
    Box(
        modifier = modifier
            .size(width = 42.dp, height = 28.dp)
            .transitBevelBorder()
            .background(backgroundColor, TransitShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = enabledChange
            ),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(TransitPalette.white, TransitShape)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(if (enabled) TransitPalette.accent else TransitPalette.disabled, TransitShape)
            )
        }
    }
}

@Composable
fun TransitIndexTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .transitBevelBorder()
            .clickable(onClick = onClick),
        shape = TransitShape,
        color = if (selected) TransitPalette.accent else TransitPalette.elevated
    ) {
        Row(
            modifier = Modifier.background(
                if (selected) TransitPalette.accent else TransitPalette.elevated,
                TransitShape
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                color = if (selected) TransitPalette.white else TransitPalette.ink,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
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
