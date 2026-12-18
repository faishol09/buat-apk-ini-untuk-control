package com.mikhaylacom.stbrepair.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.mikhaylacom.stbrepair.data.RiskLevel
import com.mikhaylacom.stbrepair.data.ThermalSample
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import java.util.Locale

@Composable
fun AppLogo(size: Dp = 44.dp) {
    val c = StbTheme.colors
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.linearGradient(listOf(c.navy, c.blue))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "M",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.56f).sp,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(size * 0.1f)
                .size(size * 0.3f)
                .clip(CircleShape)
                .background(c.orange),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.22f),
            )
        }
    }
}

@Composable
fun BrandBlock(modifier: Modifier = Modifier, compact: Boolean = false) {
    val c = StbTheme.colors
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        AppLogo(if (compact) 36.dp else 46.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = "MIKHAYLACOMP",
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                color = c.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
            )
            Text(
                text = "STB REPAIR MOBILE",
                style = MaterialTheme.typography.labelMedium,
                color = c.orange,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
        }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color? = null,
    action: (@Composable () -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val c = StbTheme.colors
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = c.surface),
        border = BorderStroke(1.dp, c.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(contentPadding)) {
            if (title != null || action != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background((iconColor ?: c.orange).copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, contentDescription = null, tint = iconColor ?: c.orange, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        if (title != null) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                        }
                        if (subtitle != null) {
                            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                    if (action != null) action()
                }
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

@Composable
fun StatusChip(
    text: String,
    color: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun RiskBadge(risk: RiskLevel) {
    val c = StbTheme.colors
    val color = when (risk) {
        RiskLevel.AMAN -> c.success
        RiskLevel.HATI_HATI -> c.warning
        RiskLevel.DILINDUNGI -> c.danger
    }
    StatusChip(text = risk.label, color = color)
}

@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    subtitle: String? = null,
) {
    val c = StbTheme.colors
    val shape = RoundedCornerShape(16.dp)
    val background = if (enabled) {
        Brush.horizontalGradient(listOf(c.orange, c.orangeDark))
    } else {
        Brush.horizontalGradient(listOf(c.border, c.border))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = if (subtitle != null) 14.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (enabled) Color.White else c.textSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                color = if (enabled) Color.White else c.textSecondary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = if (enabled) Color.White.copy(alpha = 0.9f) else c.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val c = StbTheme.colors
    val tint = when {
        !enabled -> c.textSecondary
        danger -> c.danger
        else -> c.navy
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (danger && enabled) c.danger.copy(alpha = 0.5f) else c.border),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
) {
    val c = StbTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = true,
        label = { Text(label) },
        placeholder = { if (placeholder.isNotEmpty()) Text(placeholder, color = c.textSecondary.copy(alpha = 0.7f)) },
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null, tint = c.textSecondary) } },
        trailingIcon = trailingIcon,
        isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.orange,
            unfocusedBorderColor = c.border,
            focusedLabelColor = c.orange,
            unfocusedLabelColor = c.textSecondary,
            cursorColor = c.orange,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            disabledContainerColor = c.surfaceAlt,
            disabledBorderColor = c.border,
            disabledTextColor = c.textSecondary,
            errorBorderColor = c.danger,
            errorLabelColor = c.danger,
        ),
    )
}

@Composable
fun InfoRow(label: String, value: String, mono: Boolean = false, valueColor: Color? = null) {
    val c = StbTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            modifier = Modifier.width(110.dp),
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value.ifBlank { "—" },
            modifier = Modifier.weight(1f),
            style = if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            else MaterialTheme.typography.bodyMedium,
            color = valueColor ?: c.textPrimary,
            fontWeight = if (mono) FontWeight.Normal else FontWeight.Medium,
        )
    }
}

@Composable
fun MetricTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val c = StbTheme.colors
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = c.surface),
        border = BorderStroke(1.dp, c.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(color.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = c.textSecondary, maxLines = 1)
            }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                ProgressBar(progress = progress, color = color)
            }
        }
    }
}

@Composable
fun ProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier, trackColor: Color? = null, height: Dp = 7.dp) {
    val c = StbTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(trackColor ?: c.border.copy(alpha = 0.6f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(height)
                .clip(RoundedCornerShape(50))
                .background(color),
        )
    }
}

@Composable
fun InlineMessage(
    text: String,
    type: MessageType = MessageType.INFO,
    modifier: Modifier = Modifier,
) {
    val c = StbTheme.colors
    val (bg, fg, icon) = when (type) {
        MessageType.INFO -> Triple(c.blueBg, c.blue, Icons.Rounded.Info)
        MessageType.SUCCESS -> Triple(c.successBg, c.success, Icons.Rounded.CheckCircle)
        MessageType.WARNING -> Triple(c.warningBg, c.warning, Icons.Rounded.Warning)
        MessageType.ERROR -> Triple(c.dangerBg, c.danger, Icons.Rounded.Error)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = fg, modifier = Modifier.weight(1f))
    }
}

enum class MessageType { INFO, SUCCESS, WARNING, ERROR }

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val c = StbTheme.colors
    SectionCard(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(c.orangeBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = c.orange, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary, textAlign = TextAlign.Center)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                GradientButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth())
            }
            if (secondaryLabel != null && onSecondary != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onSecondary) { Text(secondaryLabel, color = c.blue) }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    dismissLabel: String = "Batal",
    content: (@Composable () -> Unit)? = null,
) {
    val c = StbTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.textPrimary,
        textContentColor = c.textSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary) },
        text = {
            Column {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                if (content != null) {
                    Spacer(Modifier.height(10.dp))
                    content()
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (danger) c.danger else c.orange,
                    contentColor = Color.White,
                ),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel, color = c.textSecondary) }
        },
    )
}

@Composable
fun CircularGauge(
    value: Float,
    centerTop: String,
    centerMain: String,
    centerBottom: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 150.dp,
) {
    val c = StbTheme.colors
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(
                color = c.border.copy(alpha = 0.55f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = 135f,
                sweepAngle = 270f * value.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerTop, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
            Text(centerMain, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary, fontWeight = FontWeight.ExtraBold)
            Text(centerBottom, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1)
        }
    }
}

@Composable
fun ThermalChart(
    samples: List<ThermalSample>,
    modifier: Modifier = Modifier,
    showTemperature: Boolean = true,
    showCpu: Boolean = true,
    showRam: Boolean = true,
) {
    val c = StbTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = c.textSecondary, fontSize = 10.sp)
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendDot("Suhu °C", c.orange, showTemperature)
            Spacer(Modifier.width(12.dp))
            LegendDot("CPU %", c.blue, showCpu)
            Spacer(Modifier.width(12.dp))
            LegendDot("RAM %", c.purple, showRam)
        }
        Spacer(Modifier.height(8.dp))
        if (samples.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceAlt),
                contentAlignment = Alignment.Center,
            ) {
                Text("Grafik muncul setelah minimal 2 sampel", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
            ) {
                val leftPad = 26.dp.toPx()
                val rightPad = 6.dp.toPx()
                val topPad = 6.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartWidth = size.width - leftPad - rightPad
                val chartHeight = size.height - topPad - bottomPad
                val gridColor = c.border.copy(alpha = 0.6f)
                for (i in 0..4) {
                    val y = topPad + chartHeight * i / 4f
                    drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + chartWidth, y), strokeWidth = 1.dp.toPx())
                    val label = (100 - i * 25).toString()
                    drawText(measurer, label, Offset(0f, y - 7.dp.toPx()), labelStyle)
                }
                fun drawSeries(values: List<Float?>, color: Color) {
                    var previous: Offset? = null
                    values.forEachIndexed { index, v ->
                        if (v == null) {
                            previous = null
                            return@forEachIndexed
                        }
                        val x = leftPad + chartWidth * index / (values.size - 1).coerceAtLeast(1)
                        val y = topPad + chartHeight * (1f - (v / 100f).coerceIn(0f, 1f))
                        val point = Offset(x, y)
                        previous?.let { prev ->
                            drawLine(color, prev, point, strokeWidth = 2.4.dp.toPx(), cap = StrokeCap.Round)
                        }
                        if (index == values.lastIndex || index == 0) {
                            drawCircle(color, radius = 3.dp.toPx(), center = point)
                        }
                        previous = point
                    }
                }
                if (showTemperature) drawSeries(samples.map { it.temperatureC?.toFloat() }, c.orange)
                if (showCpu) drawSeries(samples.map { it.cpuPercent?.toFloat() }, c.blue)
                if (showRam) drawSeries(samples.map { it.ramPercent?.toFloat() }, c.purple)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color, visible: Boolean) {
    if (!visible) return
    val c = StbTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
    }
}

fun formatTemperature(value: Double?): String {
    return if (value == null) "—" else String.format(Locale.US, "%.1f°C", value)
}

fun formatPercent(value: Double?): String {
    return if (value == null) "—" else String.format(Locale.US, "%.0f%%", value)
}

fun formatDuration(ms: Long): String {
    return when {
        ms < 1000 -> "${ms} ms"
        ms < 60_000 -> String.format(Locale.US, "%.1f dtk", ms / 1000.0)
        else -> "${ms / 60_000} mnt ${(ms % 60_000) / 1000} dtk"
    }
}
