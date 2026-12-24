package com.ace.focuslock

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(store: Store, resumeTick: Int) {
    val ctx = LocalContext.current
    val perm = rememberPermState(resumeTick)
    var showEggs by remember { mutableStateOf(false) }
    var newQuote by remember { mutableStateOf("") }
    var emName by remember { mutableStateOf("") }
    var emNum by remember { mutableStateOf("") }
    var backupMsg by remember { mutableStateOf("") }
    var restoreText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { Eggs.fire(store, "open_settings") }

    if (showEggs) {
        EggLogScreen(store) { showEggs = false }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("SETTINGS", right = "${perm.count()}/4 ON", onTitleTap = { Eggs.fire(store, "tap_title") })

        SectionTitle("PERMISSIONS")
        PermsCard(perm, ctx)

        SectionTitle("STRICT MODE")
        KCard(accent = if (store.strict) C.Rose else C.Border, modifier = Modifier.padding(bottom = 10.dp)) {
            SwitchRow(
                "Strict mode",
                "A running lock cannot be stopped: no cancel, no timer, no bypass",
                store.strict
            ) {
                store.setStrict(it)
                Eggs.fire(store, "strict_toggle")
            }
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

        SectionTitle("BLOCK PAGE BACKGROUND", C.blockBgName(store.blockBg))
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("The colour wash behind the block screen.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            RowScroll {
                for (i in 0 until 4) {
                    Chip(C.blockBgName(i), store.blockBg == i, onClick = {
                        store.setBlockBg(i)
                        Eggs.fire(store, "bg_set")
                    }, accent = C.blockBgColors(i).first())
                }
            }
        }

        SectionTitle("SESSION REMINDERS", if (store.remindBefore > 0) store.remindBefore.toString() + " MIN BEFORE" else "OFF")
        KCard(accent = if (store.remindBefore > 0) C.Cyan else C.Border, modifier = Modifier.padding(bottom = 10.dp)) {
            SwitchRow(
                "Session start reminder",
                "A notification before a scheduled lock starts",
                store.remindBefore > 0
            ) { on ->
                store.setRemindBefore(if (on) 5 else 0)
                Eggs.fire(store, if (on) "remind_on" else "remind_off")
            }
            Text(
                if (store.remindBefore > 0) "REMINDERS ON · " + store.remindBefore + " MIN BEFORE" else "REMINDERS OFF",
                color = if (store.remindBefore > 0) C.Mint else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            RowScroll {
                for (m in listOf(5, 10, 15)) {
                    Chip(m.toString() + " MIN", store.remindBefore == m, onClick = {
                        store.setRemindBefore(m)
                        Eggs.fire(store, "remind_on")
                    }, accent = C.Cyan)
                }
            }
        }

        SectionTitle("QUOTES", Quotes.all(store).size.toString() + " TOTAL")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("QUOTE OF THE LOCK", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(3.dp))
            Text(Quotes.current(store), color = C.Cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("QUOTE CATEGORY", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(Modifier.height(4.dp))
            RowScroll {
                for (c in Quotes.CATS) {
                    Chip(c, store.quoteCat == c, onClick = {
                        store.setQuoteCat(c)
                        Eggs.fire(store, "quote_cat")
                    }, accent = C.Cyan)
                }
            }
            Text("CATEGORY " + store.quoteCat, color = C.Dim, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            SwitchRow("Shuffle quotes", "Pick a random quote instead of the next one", store.quoteShuffle) { on ->
                store.setQuoteShuffle(on)
                Eggs.fire(store, "quote_shuffle")
            }
            Text(
                if (store.quoteShuffle) "SHUFFLE ON" else "SHUFFLE OFF",
                color = if (store.quoteShuffle) C.Mint else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Field(value = newQuote, onChange = { newQuote = it }, label = "New quote", desc = "New quote field")
            Spacer(Modifier.height(6.dp))
            PButton("ADD QUOTE", modifier = Modifier.fillMaxWidth()) {
                if (newQuote.isNotBlank()) {
                    store.addQuote(newQuote)
                    newQuote = ""
                    Eggs.fire(store, "quote_add")
                }
            }
            if (store.customQuotes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("YOUR QUOTES", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                for ((i, q) in store.customQuotes.toList().withIndex()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(q, color = C.Text, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(6.dp))
                        SmallBtn("REMOVE", C.Danger) {
                            store.removeQuote(i)
                            Eggs.fire(store, "quote_del")
                        }
                    }
                }
            }
        }

        SectionTitle("EMERGENCY CONTACTS", store.emergencyContacts.size.toString() + " SAVED")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("These numbers sit on the block screen. The dialer is never blocked.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            for ((i, c) in store.emergencyContacts.toList().withIndex()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(c.number, color = C.Muted, fontSize = 11.sp)
                    }
                    SmallBtn("DIAL", C.Mint) {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.number)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (t: Throwable) {
                            // no dialer here
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    SmallBtn("REMOVE", C.Danger) {
                        store.removeEmergency(i)
                        Eggs.fire(store, "emerg_del")
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Field(value = emName, onChange = { emName = it }, label = "Name", desc = "Emergency name field")
            Spacer(Modifier.height(6.dp))
            Field(value = emNum, onChange = { emNum = it }, label = "Number", desc = "Emergency number field", numeric = true)
            Spacer(Modifier.height(6.dp))
            GhostButton("ADD NUMBER", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                if (emNum.isNotBlank()) {
                    store.addEmergency(emName, emNum)
                    emName = ""
                    emNum = ""
                    Eggs.fire(store, "emerg_add")
                }
            }
        }

        SectionTitle("EGG HUNT", "FOUND " + Eggs.foundCount(store) + "/" + Eggs.total)
        KCard(accent = C.Gold.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 10.dp)) {
            Text("EGGS FOUND " + Eggs.foundCount(store) + " / " + Eggs.total, color = C.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("TODAY'S HINT", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(
                Eggs.dailyHint(store),
                color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth().clickable { Eggs.fire(store, "egg_hint") }.padding(vertical = 4.dp)
            )
            Spacer(Modifier.height(6.dp))
            GhostButton("EGG LOG", modifier = Modifier.fillMaxWidth(), fg = C.Gold) { showEggs = true }
        }

        SectionTitle("BACKUP", "SETTINGS JSON")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("Copy your rules, stats and settings as text, or paste a backup to restore it.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            PButton("COPY BACKUP", modifier = Modifier.fillMaxWidth()) {
                try {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Focus Lock backup", store.backupJson()))
                    backupMsg = "BACKUP COPIED · " + store.backupJson().length + " CHARS"
                    Eggs.fire(store, "backup_copy")
                } catch (t: Throwable) {
                    backupMsg = "COPY FAILED"
                }
            }
            Spacer(Modifier.height(6.dp))
            GhostButton("EXPORT SETTINGS", modifier = Modifier.fillMaxWidth(), fg = C.Mint) {
                val name = store.exportSettings()
                backupMsg = if (name.isEmpty()) "SETTINGS EXPORT FAILED" else "SETTINGS EXPORTED · " + name
                Eggs.fire(store, "settings_export")
            }
            Spacer(Modifier.height(8.dp))
            Field(value = restoreText, onChange = { restoreText = it }, label = "Paste backup JSON", desc = "Restore field")
            Spacer(Modifier.height(6.dp))
            GhostButton("RESTORE BACKUP", modifier = Modifier.fillMaxWidth(), fg = C.Gold) {
                if (store.restoreJson(restoreText)) {
                    restoreText = ""
                    backupMsg = "BACKUP RESTORED"
                    Eggs.fire(store, "backup_restore")
                } else {
                    backupMsg = "INVALID BACKUP TEXT"
                }
            }
            if (backupMsg.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(backupMsg, color = C.Mint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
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
            Text("FOCUS LOCK v1.5", color = C.Gold, fontFamily = C.Serif, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Build " + BuildConfig.GIT_SHA.take(7), color = C.Dim, fontSize = 11.sp)
            Text("Personal app for Ace. Never Google Play.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            Text("SYSTEM theme · hidden eggs are waiting in places you have not tapped yet.", color = C.Muted, fontSize = 10.sp)
        }
        Spacer(Modifier.height(20.dp))
    }
}
