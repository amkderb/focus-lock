package com.ace.focuslock

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class BlockInfo(
    val pkg: String,
    val label: String,
    val title: String,
    val reason: String,
    val until: Long,
    val strict: Boolean,
    val demo: Boolean
)

class BlockActivity : ComponentActivity() {
    private var info by mutableStateOf(BlockInfo("", "", "LOCKED", "", 0L, true, false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        info = readInfo(intent)
        setContent {
            BlockScreen(info = info, onLeave = { finish() })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        info = readInfo(intent)
    }

    private fun readInfo(i: Intent): BlockInfo = BlockInfo(
        pkg = i.getStringExtra("pkg") ?: "",
        label = i.getStringExtra("label") ?: "App",
        title = i.getStringExtra("title") ?: "LOCKED",
        reason = i.getStringExtra("reason") ?: "",
        until = i.getLongExtra("until", 0L),
        strict = i.getBooleanExtra("strict", true),
        demo = i.getBooleanExtra("demo", false)
    )
}

private fun buzz(ctx: Context) {
    try {
        val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (v != null) {
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(70)
            }
        }
    } catch (t: Throwable) {
        // a phone without a vibrator still gets the block screen
    }
}

private fun goHome(ctx: Context) {
    val i = Intent(Intent.ACTION_MAIN)
    i.addCategory(Intent.CATEGORY_HOME)
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(i)
    } catch (t: Throwable) {
        // no launcher to go to
    }
}

@Composable
fun BlockScreen(info: BlockInfo, onLeave: () -> Unit) {
    val ctx = LocalContext.current
    val store = remember { Store.of(ctx) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var quote by remember { mutableStateOf(Quotes.current(store)) }
    var showGate by remember { mutableStateOf(false) }
    var gateQ by remember { mutableStateOf(Gate.make()) }
    var gateIn by remember { mutableStateOf("") }
    var gateErr by remember { mutableStateOf("") }

    BackHandler(enabled = true) { }

    LaunchedEffect(Unit) {
        if (store.blockNotify) buzz(ctx)
    }

    LaunchedEffect(info.until, info.demo) {
        while (true) {
            now = System.currentTimeMillis()
            if (!info.demo && info.until > 0L && now >= info.until) {
                onLeave()
                break
            }
            delay(1000)
        }
    }

    Box(Modifier.fillMaxSize().background(C.Bg).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LockGlyph(30.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "FOCUS LOCK", color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold,
                    fontSize = 16.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f)
                )
                if (info.demo) Pill("PREVIEW", C.Cyan)
                else if (info.strict) Pill("STRICT MODE", C.Rose) else Pill("LOCKED", C.Gold)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                info.title, color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold,
                fontSize = 27.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(info.label, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text("is blocked right now", color = C.Muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))

            KCard(accent = C.Gold.copy(alpha = 0.5f)) {
                Text(
                    info.reason, color = C.Text, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Text("TIME LEFT", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(countdownLabel(info.until - now), color = C.Mint, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("This screen closes on its own when the lock ends.", color = C.Dim, fontSize = 10.sp)
            }
            Spacer(Modifier.height(12.dp))

            KCard(accent = C.Cyan.copy(alpha = 0.4f)) {
                Text("WHILE YOU WAIT", color = C.Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(quote, color = C.Text, fontSize = 14.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                SmallBtn("ANOTHER QUOTE", C.Cyan) { quote = Quotes.next(store).second }
            }
            Spacer(Modifier.height(12.dp))

            DinoJump(height = 168.dp)
            Spacer(Modifier.height(12.dp))

            if (info.demo) {
                PButton("CLOSE PREVIEW", modifier = Modifier.fillMaxWidth()) { onLeave() }
            } else if (!info.strict) {
                if (!showGate) {
                    GhostButton("SOLVE TO LEAVE", modifier = Modifier.fillMaxWidth(), fg = C.Danger) {
                        gateQ = Gate.make()
                        gateIn = ""
                        gateErr = ""
                        showGate = true
                    }
                } else {
                    KCard(accent = C.Danger.copy(alpha = 0.5f)) {
                        Text("MATH CHECK", color = C.Danger, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(gateQ.text, color = C.Gold, fontFamily = C.Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Spacer(Modifier.height(6.dp))
                        Field(value = gateIn, onChange = { gateIn = it; gateErr = "" }, label = "Answer", desc = "Gate answer field")
                        if (gateErr.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(gateErr, color = C.Danger, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(6.dp))
                        PButton("UNLOCK", modifier = Modifier.fillMaxWidth()) {
                            if (Gate.check(gateIn, gateQ)) onLeave() else gateErr = "Wrong answer - try again"
                        }
                    }
                }
            } else {
                Text(
                    "STRICT MODE: no cancel, no timer, no bypass.",
                    color = C.Rose, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(8.dp))
            GhostButton("GO HOME", modifier = Modifier.fillMaxWidth()) {
                goHome(ctx)
                onLeave()
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
