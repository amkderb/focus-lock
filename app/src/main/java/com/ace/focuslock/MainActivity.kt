package com.ace.focuslock

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

sealed interface Route {
    data class ScheduleEdit(val id: String?) : Route
    data class LimitEdit(val id: String?) : Route
    data class GroupEdit(val id: String?) : Route
    object BlockLog : Route
}

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try { ReminderScheduler.ensureChannel(applicationContext) } catch (t: Throwable) { }
        setContent { FocusLockRoot(resumeTick) }
    }

    override fun onResume() {
        super.onResume()
        resumeTick += 1
        if (Perms.a11yOn(this)) Foreground.start(applicationContext)
        try { FocusWidget.refresh(applicationContext) } catch (t: Throwable) { }
        try { ReminderScheduler.reschedule(applicationContext, Store.of(applicationContext)) } catch (t: Throwable) { }
    }
}

@Composable
fun FocusLockRoot(resumeTick: Int) {
    val ctx = LocalContext.current
    val store = remember { Store.of(ctx) }
    var onboarded by remember { mutableStateOf(store.onboarded) }
    Box(Modifier.fillMaxSize().background(C.Bg)) {
        if (!onboarded) {
            OnboardingFlow(store, resumeTick) { onboarded = true }
        } else {
            AppShell(store, resumeTick)
        }
        EggOverlay()
    }
}

@Composable
fun AppShell(store: Store, resumeTick: Int) {
    var tab by remember { mutableStateOf(0) }
    var stack by remember { mutableStateOf(listOf<Route>()) }
    var gateOpen by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun askGate(action: () -> Unit) {
        pending = action
        gateOpen = true
    }

    val current = stack.lastOrNull()

    BackHandler(enabled = stack.isNotEmpty() && !gateOpen) {
        stack = stack.dropLast(1)
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        if (gateOpen) {
            GateScreen(
                onPass = {
                    gateOpen = false
                    val run = pending
                    pending = null
                    run?.invoke()
                },
                onCancel = {
                    gateOpen = false
                    pending = null
                }
            )
        } else if (current != null) {
            when (current) {
                is Route.ScheduleEdit -> ScheduleEditor(store, current.id) { stack = stack.dropLast(1) }
                is Route.LimitEdit -> LimitEditor(store, current.id) { stack = stack.dropLast(1) }
                is Route.GroupEdit -> GroupEditor(store, current.id) { stack = stack.dropLast(1) }
                is Route.BlockLog -> BlockLogScreen(store) { stack = stack.dropLast(1) }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "tabFade"
                    ) { shown ->
                        when (shown) {
                            0 -> HomeScreen(store, resumeTick, gated = { askGate(it) })
                            1 -> RulesScreen(store, gated = { askGate(it) }, push = { stack = stack + it })
                            2 -> StatsScreen(store, gated = { askGate(it) }, push = { stack = stack + it })
                            else -> SettingsScreen(store, resumeTick)
                        }
                    }
                }
                BottomNav4(tab) {
                    if (it == 3 && tab != 3) {
                        askGate { tab = 3 }
                    } else {
                        tab = it
                    }
                }
            }
        }
    }
}

@Composable
fun BottomNav4(tab: Int, onTab: (Int) -> Unit) {
    val tabs = listOf("HOME", "RULES", "STATS", "SETTINGS")
    Row(
        Modifier.fillMaxWidth().background(C.Bg2)
            .border(1.dp, C.Border, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp)
    ) {
        for (i in tabs.indices) {
            val sel = tab == i
            Column(
                Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp))
                    .semantics { contentDescription = "Tab " + tabs[i] }
                    .clickable { onTab(i) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.width(22.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                        .background(if (sel) C.Gold else Color.Transparent)
                )
                Spacer(Modifier.height(5.dp))
                Text(tabs[i], color = if (sel) C.Gold else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
        }
    }
}

@Composable
fun GateScreen(onPass: () -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.of(ctx) }
    val q = remember { Gate.make() }
    var input by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { Eggs.fire(store, "open_gate") }

    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ScreenHeader("MATH CHECK", onBack = onCancel)
        Spacer(Modifier.height(8.dp))
        LockGlyph(56.dp)
        Spacer(Modifier.height(8.dp))
        Text("Solve to continue", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(10.dp))
        KCard(accent = C.Gold.copy(alpha = 0.5f)) {
            Text(
                q.text, color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 24.sp,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Spacer(Modifier.height(10.dp))
        Field(value = input, onChange = { input = it; err = "" }, label = "Answer", desc = "Gate answer field")
        if (err.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(err, color = C.Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        PButton("UNLOCK", modifier = Modifier.fillMaxWidth()) {
            if (Gate.check(input, q)) {
                Eggs.fire(store, "gate_pass")
                onPass()
            } else {
                err = "Wrong answer - try again"
                Eggs.fire(store, "gate_wrong")
            }
        }
    }
}
