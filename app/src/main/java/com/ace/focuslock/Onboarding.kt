package com.ace.focuslock

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun rememberPermState(resumeTick: Int): PermState {
    val ctx = LocalContext.current
    var st by remember { mutableStateOf(Perms.state(ctx)) }
    LaunchedEffect(resumeTick) {
        while (true) {
            st = Perms.state(ctx)
            delay(1000)
        }
    }
    return st
}

@Composable
fun PermRow(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = C.Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(6.dp))
        Pill(if (on) "ON" else "OFF", if (on) C.Mint else C.Amber)
        Spacer(Modifier.width(6.dp))
        SmallBtn(if (on) "OK" else "OPEN", color = if (on) C.Dim else C.Gold) { onClick() }
    }
}

@Composable
fun PermsCard(perm: PermState, ctx: Context) {
    KCard(accent = if (perm.ready) C.Emerald else C.Amber, modifier = Modifier.padding(bottom = 10.dp)) {
        Text(
            "${perm.count()}/4 PERMISSIONS ON",
            color = if (perm.ready) C.Mint else C.Amber, fontSize = 15.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            if (perm.ready) "Blocking works" else "Blocking needs Accessibility and Draw over other apps",
            color = C.Muted, fontSize = 11.sp
        )
        Spacer(Modifier.height(6.dp))
        PermRow("Accessibility service", "Watches which app is open so a lock can block it", perm.accessibility) { Perms.openA11y(ctx) }
        PermRow("Draw over other apps", "Lets the block screen cover the app you chose", perm.overlay) { Perms.openOverlay(ctx) }
        PermRow("Usage access", "Measures daily limits", perm.usage) { Perms.openUsage(ctx) }
        PermRow("Device admin", "Makes uninstalling need one more step", perm.admin) { Perms.openAdmin(ctx) }
    }
}

@Composable
fun OnboardingFlow(store: Store, resumeTick: Int, onDone: () -> Unit) {
    var stage by remember { mutableStateOf("welcome") }
    when (stage) {
        "welcome" -> {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("[ SYSTEM ONBOARDING · 1 / 3 ]", color = C.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(14.dp))
                LockGlyph(96.dp, color = C.Gold, body = C.Emerald, modifier = Modifier.clickable { Eggs.fire(store, "tap_logo") })
                Spacer(Modifier.height(14.dp))
                Text("FOCUS LOCK", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 36.sp, letterSpacing = 2.sp, modifier = Modifier.clickable { Eggs.fire(store, "tap_title") })
                Text("Pick the apps. Lock the time. Get your life back.", color = C.Mint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))
                KCard(accent = C.Gold.copy(alpha = 0.5f)) {
                    Text("WHAT YOU GET", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(8.dp))
                    for (line in listOf(
                        "Block any app you pick, alone or in a group",
                        "Fixed schedules and daily limits that reset at midnight",
                        "Strict mode: a running lock cannot be stopped",
                        "Full-screen block page with a quote and a dino run",
                        "Focus streak, stats and a broken-lock counter",
                        "Rules and settings sit behind a math gate",
                        "Emergencies stay open: dialer and contacts",
                        "Phone only: no account, no cloud, no Google Play"
                    )) {
                        Text("•  $line", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
                Spacer(Modifier.height(18.dp))
                PButton("GET STARTED", modifier = Modifier.fillMaxWidth()) { stage = "perms" }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Honest limit: on an unrooted phone Focus Lock cannot block its own uninstall, and it does not block the system Settings app - opening Settings during a strict lock counts as a broken lock.",
                    color = C.Dim, fontSize = 10.sp, textAlign = TextAlign.Center
                )
            }
        }
        "perms" -> {
            val ctx = LocalContext.current
            val perm = rememberPermState(resumeTick)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
            ) {
                Text("[ SYSTEM ONBOARDING · 2 / 3 ]", color = C.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                ScreenHeader("PERMISSIONS")
                Text(
                    "Focus Lock needs a few switches on. Tap OPEN on each, flip it on, then come back here.",
                    color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp)
                )
                PermsCard(perm, ctx)
                PButton("CONTINUE", modifier = Modifier.fillMaxWidth()) {
                    if (perm.ready) stage = "apps"
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (perm.ready) "Ready to block apps" else "Accessibility and Draw over other apps are needed to block apps.",
                    color = if (perm.ready) C.Mint else C.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(20.dp))
            }
        }
        "done" -> {
            val locked = store.groups.firstOrNull()?.members?.size ?: 0
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                Text("[ SYSTEM ONBOARDING · 3 / 3 ]", color = C.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(6.dp))
                LockGlyph(72.dp)
                Spacer(Modifier.height(8.dp))
                Text("YOU ARE SET", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                KCard(accent = C.Gold.copy(alpha = 0.5f)) {
                    Text("•  " + locked + " app" + (if (locked == 1) "" else "s") + " picked for locking", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    Text("•  Study (16:00 - 18:00) and Sleep (22:00 - 06:00) are on", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    Text("•  Strict mode is ON: a running lock cannot be stopped", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    Text("•  Rules and Settings sit behind a math gate", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                    Text("•  More presets (Prayer, Work) are one tap away in Rules", color = C.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp))
                }
                Spacer(Modifier.height(16.dp))
                PButton("ENTER FOCUS LOCK", modifier = Modifier.fillMaxWidth()) { onDone() }
                Spacer(Modifier.height(10.dp))
                Text("You can change every app, schedule and limit later in Rules.", color = C.Dim, fontSize = 10.sp, textAlign = TextAlign.Center)
            }
        }
        else -> AppPickerScreen(
            title = "PICK YOUR DISTRACTIONS",
            multi = true,
            allowGroups = false,
            initial = emptySet(),
            confirmLabel = { n -> "LOCK THESE APPS ($n)" },
            onBack = null,
            onSkip = {
                store.setOnboarded(true)
                stage = "done"
            }
        ) { list ->
            val g = store.groups.firstOrNull()
            if (g != null) {
                val members = g.members.toMutableList()
                for (p in list) if (!members.contains(p)) members.add(p)
                store.saveGroup(g.copy(members = members))
            }
            store.setOnboarded(true)
            stage = "done"
        }
    }
}
