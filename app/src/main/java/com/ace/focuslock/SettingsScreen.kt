package com.ace.focuslock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(store: Store, resumeTick: Int) {
    val ctx = LocalContext.current
    val perm = rememberPermState(resumeTick)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("SETTINGS", right = "${perm.count()}/4 ON")

        SectionTitle("PERMISSIONS")
        PermsCard(perm, ctx)

        SectionTitle("STRICT MODE")
        KCard(accent = if (store.strict) C.Rose else C.Border, modifier = Modifier.padding(bottom = 10.dp)) {
            SwitchRow(
                "Strict mode",
                "A running lock cannot be stopped: no cancel, no timer, no bypass",
                store.strict
            ) { store.setStrict(it) }
            Text(
                if (store.strict) "STRICT IS ON" else "STRICT IS OFF",
                color = if (store.strict) C.Rose else C.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }

        SectionTitle("LOCK RULES")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            SwitchRow("Focus Lock master", "OFF pauses every schedule, limit and session", store.masterOn) { store.setMaster(it) }
            SwitchRow("Emergency & contacts", "Dialer, emergency calls and contacts stay open", store.allowCalls) { store.setAllowCalls(it) }
            SwitchRow("Vibrate on block", "Buzz and show a quote when an app is blocked", store.blockNotify) { store.setBlockNotify(it) }
        }

        SectionTitle("HONEST LIMITS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text(
                "•  Focus Lock cannot block its own uninstall. Device admin means uninstalling needs the admin turned off first.",
                color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp)
            )
            Text(
                "•  It does not block the system Settings app. Opening Settings during a strict lock is counted as a broken lock.",
                color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp)
            )
            Text(
                "•  Blocking needs the Accessibility service, draw-over and usage access. Without them the app shows what is off.",
                color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp)
            )
            Text(
                "•  Emergencies stay open: dialer, emergency calls and contacts are never blocked.",
                color = C.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 3.dp)
            )
        }

        SectionTitle("ABOUT")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("FOCUS LOCK v1.0", color = C.Gold, fontFamily = C.Serif, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Build " + BuildConfig.GIT_SHA.take(7), color = C.Dim, fontSize = 11.sp)
            Text("Personal app for Ace. Never Google Play.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Text("Quote of the lock: " + Quotes.current(store), color = C.Cyan, fontSize = 11.sp)
        }
        Spacer(Modifier.height(20.dp))
    }
}
