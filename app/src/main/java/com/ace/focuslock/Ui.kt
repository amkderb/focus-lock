package com.ace.focuslock

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.remember
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun KCard(modifier: Modifier = Modifier, accent: Color = C.Border, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .drawWithContent {
                drawContent()
                val l = 12.dp.toPx()
                val w = 2.dp.toPx()
                val col = accent.copy(alpha = 0.9f)
                drawLine(col, Offset(0f, 0f), Offset(l, 0f), w, StrokeCap.Square)
                drawLine(col, Offset(0f, 0f), Offset(0f, l), w, StrokeCap.Square)
                drawLine(col, Offset(size.width, 0f), Offset(size.width - l, 0f), w, StrokeCap.Square)
                drawLine(col, Offset(size.width, 0f), Offset(size.width, l), w, StrokeCap.Square)
                drawLine(col, Offset(0f, size.height), Offset(l, size.height), w, StrokeCap.Square)
                drawLine(col, Offset(0f, size.height), Offset(0f, size.height - l), w, StrokeCap.Square)
                drawLine(col, Offset(size.width, size.height), Offset(size.width - l, size.height), w, StrokeCap.Square)
                drawLine(col, Offset(size.width, size.height), Offset(size.width, size.height - l), w, StrokeCap.Square)
            }
            .background(C.Card, RoundedCornerShape(14.dp))
            .border(1.dp, accent, RoundedCornerShape(14.dp)).padding(14.dp),
        content = content
    )
}

@Composable
fun SectionTitle(text: String, right: String = "") {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = C.Gold, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.4.sp)
        if (right.isNotEmpty()) {
            Spacer(Modifier.weight(1f))
            Text(right, color = C.Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun PButton(text: String, modifier: Modifier = Modifier, bg: Color = C.Emerald, fg: Color = C.Ink, onClick: () -> Unit) {
    val brush: Brush = if (bg == C.Emerald) Brush.horizontalGradient(listOf(C.Emerald, C.Mint)) else SolidColor(bg)
    val inter = remember { MutableInteractionSource() }
    val pressed by inter.collectIsPressedAsState()
    val scale by animateFloatAsState(targetValue = if (pressed) 0.96f else 1f, animationSpec = tween(90), label = "pressScale")
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(12.dp)).background(brush)
            .clickable(interactionSource = inter, indication = LocalIndication.current) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.6.sp)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, fg: Color = C.Text, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(C.Card2)
            .border(1.dp, C.Border, RoundedCornerShape(12.dp)).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.4.sp)
    }
}

@Composable
fun SmallBtn(text: String, color: Color = C.Mint, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(C.Card2)
            .border(1.dp, C.Border, RoundedCornerShape(8.dp)).clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, accent: Color = C.Emerald) {
    Box(
        Modifier.padding(end = 8.dp, bottom = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) accent else C.Card2)
            .border(1.dp, if (selected) accent else C.Border, RoundedCornerShape(20.dp))
            .clickable { onClick() }.padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (selected) C.Ink else C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Pill(text: String, color: Color = C.Mint) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
    }
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.width(52.dp).height(30.dp).clip(RoundedCornerShape(15.dp))
            .background(if (checked) C.Emerald else C.Card2)
            .border(1.dp, if (checked) C.Mint else C.Border, RoundedCornerShape(15.dp))
            .clickable { onChange(!checked) }.padding(3.dp)
    ) {
        Box(
            Modifier.size(22.dp).align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .clip(CircleShape).background(if (checked) C.Ink else C.Muted)
        )
    }
}

@Composable
fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, color = C.Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(8.dp))
        Toggle(checked, onChange)
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    desc: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false
) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        textStyle = TextStyle(color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Mint,
            unfocusedBorderColor = C.Border,
            focusedTextColor = C.Text,
            unfocusedTextColor = C.Text,
            cursorColor = C.Mint,
            focusedLabelColor = C.Mint,
            unfocusedLabelColor = C.Muted,
            focusedContainerColor = C.Bg2,
            unfocusedContainerColor = C.Bg2
        ),
        modifier = modifier.fillMaxWidth().semantics { contentDescription = desc }
    )
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)? = null, right: String = "", onRight: (() -> Unit)? = null, onTitleTap: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(C.Card2)
                    .border(1.dp, C.Border, RoundedCornerShape(10.dp))
                    .clickable { onBack() }.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text("← BACK", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
        }
        Text(
            title, color = C.Gold, fontWeight = FontWeight.Bold, fontSize = 19.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.weight(1f).let { m -> if (onTitleTap != null) m.clickable { onTitleTap() } else m },
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (right.isNotEmpty()) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(C.Card2)
                    .border(1.dp, C.Border, RoundedCornerShape(10.dp))
                    .clickable { onRight?.invoke() }.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(right, color = C.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun StatTile(label: String, value: String, sub: String, accent: Color = C.Mint, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(C.Card)
            .border(1.dp, C.Border, RoundedCornerShape(14.dp)).padding(12.dp)
    ) {
        Text(label, color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(4.dp))
        Text(value, color = accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (sub.isNotEmpty()) Text(sub, color = C.Dim, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ProgressBar(frac: Float, color: Color = C.Mint, modifier: Modifier = Modifier) {
    val f by animateFloatAsState(targetValue = frac.coerceIn(0f, 1f), animationSpec = tween(450), label = "barFill")
    Box(modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(C.Card2)) {
        Box(
            Modifier.fillMaxWidth(f).height(10.dp).clip(RoundedCornerShape(5.dp))
                .background(Brush.horizontalGradient(listOf(color, C.Gold)))
        )
    }
}

@Composable
fun FocusRing(progress: Float, big: String, small: String, accent: Color = C.Mint, size: Dp = 132.dp) {
    val tr = rememberInfiniteTransition(label = "ring")
    val glow by tr.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(1900), RepeatMode.Reverse),
        label = "glow"
    )
    val sweep by animateFloatAsState(targetValue = progress.coerceIn(0f, 1f), animationSpec = tween(700), label = "ringSweep")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val sw = w * 0.075f
            val inset = sw / 2 + 2f
            drawArc(
                color = C.Card2, startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2, w - inset * 2),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent.copy(alpha = 0.25f * glow + 0.1f), startAngle = -90f,
                sweepAngle = 360f * sweep, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2, w - inset * 2),
                style = Stroke(width = sw * 1.9f, cap = StrokeCap.Round)
            )
            drawArc(
                color = accent, startAngle = -90f,
                sweepAngle = 360f * sweep, useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2, w - inset * 2),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, color = C.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(small, color = C.Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
fun LockGlyph(size: Dp = 34.dp, color: Color = C.Gold, body: Color = C.Emerald, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        drawRoundRect(
            color = body, topLeft = Offset(w * 0.16f, h * 0.44f),
            size = Size(w * 0.68f, h * 0.46f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.12f)
        )
        drawArc(
            color = color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(w * 0.30f, h * 0.16f),
            size = Size(w * 0.40f, h * 0.44f),
            style = Stroke(width = w * 0.10f, cap = StrokeCap.Round)
        )
        drawCircle(color = C.Ink, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.66f))
    }
}

@Composable
fun RowScroll(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), content = { content() })
}

@Composable
fun EmptyNote(text: String) {
    Text(text, color = C.Dim, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), textAlign = TextAlign.Center)
}
