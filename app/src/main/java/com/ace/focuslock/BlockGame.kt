package com.ace.focuslock

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Random

@Composable
fun DinoJump(modifier: Modifier = Modifier, height: Dp = 168.dp) {
    val ctx = LocalContext.current
    val store = remember { Store.of(ctx) }
    var best by remember { mutableStateOf(store.dinoBest) }
    var score by remember { mutableStateOf(0) }
    var dead by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }
    val y = remember { mutableStateOf(0f) }
    val vy = remember { mutableStateOf(0f) }
    val obs = remember { mutableStateOf(ArrayList<Float>()) }
    val gap = remember { mutableStateOf(1.1f) }
    val rnd = remember { Random() }
    var clock by remember { mutableStateOf(0f) }

    fun reset() {
        y.value = 0f
        vy.value = 0f
        obs.value = ArrayList()
        gap.value = 1.1f
        score = 0
        clock = 0f
        dead = false
        round += 1
    }

    LaunchedEffect(round) {
        var last = 0L
        var counted = false
        while (true) {
            withFrameNanos { now ->
                if (last == 0L) last = now
                val dt = ((now - last) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                last = now
                if (dead) return@withFrameNanos
                clock += dt
                val speed = 0.40f + (clock * 0.006f).coerceAtMost(0.34f)
                var ny = y.value + vy.value * dt
                var nv = vy.value - 2.4f * dt
                if (ny <= 0f) {
                    ny = 0f
                    nv = 0f
                }
                y.value = ny
                vy.value = nv
                val moved = ArrayList<Float>()
                for (o in obs.value) {
                    val x = o - speed * dt
                    if (x > -0.12f) moved.add(x)
                }
                gap.value -= dt
                if (gap.value <= 0f) {
                    moved.add(1.05f)
                    gap.value = 0.95f + rnd.nextFloat() * 0.55f
                }
                obs.value = moved
                val dinoL = 0.15f
                val dinoR = 0.24f
                for (o in moved) {
                    if (o + 0.05f > dinoL && o < dinoR && ny < 0.135f) {
                        dead = true
                    }
                }
                score = (clock * 6f).toInt()
                if (dead && !counted) {
                    counted = true
                    if (score > best) best = score
                    store.registerDinoRun(score)
                }
            }
        }
    }

    Box(
        modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp))
            .background(C.Bg2).border(1.dp, C.Border, RoundedCornerShape(16.dp))
            .pointerInput(round) {
                detectTapGestures {
                    Eggs.fire(store, "dino")
                    if (dead) reset() else if (y.value < 0.02f) vy.value = 0.95f
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val gh = h * 0.80f
            drawRect(brush = Brush.verticalGradient(listOf(Color(0xFF0B1B33), Color(0xFF07101F))), size = Size(w, h))
            drawCircle(color = C.Gold.copy(alpha = 0.10f), radius = w * 0.16f, center = Offset(w * 0.82f, h * 0.20f))
            drawCircle(color = C.Gold.copy(alpha = 0.25f), radius = w * 0.10f, center = Offset(w * 0.82f, h * 0.20f))
            drawLine(C.Cyan.copy(alpha = 0.35f), Offset(0f, gh), Offset(w, gh), strokeWidth = h * 0.012f)
            var dx = ((clock * 0.30f) % 0.08f) * w
            while (dx < w) {
                drawLine(
                    C.Border.copy(alpha = 0.7f), Offset(dx, gh + h * 0.07f), Offset(dx + w * 0.03f, gh + h * 0.07f),
                    strokeWidth = h * 0.008f
                )
                dx += w * 0.08f
            }
            val bodyH = h * 0.14f
            val bodyW = w * 0.085f
            val bx = w * 0.15f
            val by = gh - h * y.value - bodyH
            for (o in obs.value) {
                val cx = w * o
                val ch = h * 0.16f
                drawRoundRect(
                    color = C.Rose, topLeft = Offset(cx, gh - ch),
                    size = Size(w * 0.048f, ch), cornerRadius = CornerRadius(w * 0.014f)
                )
                drawRoundRect(
                    color = C.Rose, topLeft = Offset(cx + w * 0.012f, gh - ch - h * 0.05f),
                    size = Size(w * 0.014f, h * 0.06f), cornerRadius = CornerRadius(w * 0.006f)
                )
            }
            val dinoCol = if (dead) C.Danger else C.Mint
            drawRoundRect(
                color = dinoCol, topLeft = Offset(bx, by),
                size = Size(bodyW, bodyH), cornerRadius = CornerRadius(w * 0.018f)
            )
            drawRoundRect(
                color = dinoCol, topLeft = Offset(bx + bodyW * 0.55f, by - bodyH * 0.42f),
                size = Size(bodyW * 0.52f, bodyH * 0.55f), cornerRadius = CornerRadius(w * 0.012f)
            )
            drawCircle(C.Ink, radius = w * 0.006f, center = Offset(bx + bodyW * 0.86f, by - bodyH * 0.26f))
            drawLine(C.Ink, Offset(bx + bodyW * 0.30f, by + bodyH), Offset(bx + bodyW * 0.30f, by + bodyH * 1.22f), strokeWidth = w * 0.014f)
            drawLine(C.Ink, Offset(bx + bodyW * 0.72f, by + bodyH), Offset(bx + bodyW * 0.72f, by + bodyH * 1.22f), strokeWidth = w * 0.014f)
            drawLine(C.Ink, Offset(bx, by + bodyH * 0.55f), Offset(bx - bodyW * 0.28f, by + bodyH * 0.30f), strokeWidth = w * 0.012f)
        }
        Text(
            "SCORE $score   BEST $best   LV " + (1 + score / 15),
            color = C.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
        )
        if (dead) {
            Text(
                "TAP TO RUN AGAIN",
                color = C.Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Text(
                "TAP TO JUMP",
                color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
            )
        }
    }
}
