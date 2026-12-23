package com.ace.focuslock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StatsScreen(store: Store, gated: ((() -> Unit) -> Unit)) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
    ) {
        ScreenHeader("PROGRESS", right = "DAY " + store.streak)

        KCard(accent = C.Gold, modifier = Modifier.padding(bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusRing(
                    progress = (store.todayFocusSec.toFloat() / Store.FOCUS_DAY_SEC.toFloat()).coerceIn(0f, 1f),
                    big = store.focusMinutes().toString(),
                    small = "MIN TODAY",
                    accent = C.Emerald,
                    size = 118.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("TODAY FOCUS", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text(store.focusMinutes().toString() + " / 10 min", color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(store.todayFocusSec.toString() + " sec logged", color = C.Dim, fontSize = 11.sp)
                    Text("10 min fills the ring and keeps the streak", color = C.Dim, fontSize = 10.sp)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("STREAK", store.streak.toString(), "days in a row", C.Gold, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("LONGEST", store.longest.toString(), "best streak", C.Mint, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("BLOCKED TODAY", store.blockedToday.toString(), "open tries stopped", C.Cyan, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("TOTAL BLOCKED", store.totalBlocked.toString(), "all time", C.Violet, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            StatTile("BROKEN LOCKS", store.brokenLocks.toString(), "Settings opened in a lock", C.Rose, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            StatTile("DINO BEST", store.dinoBest.toString(), "block screen run", C.Gold, Modifier.weight(1f))
        }

        SectionTitle("LAST 7 DAYS", "MIN FOCUS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val days = store.last7()
            val maxV = ((days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)).toFloat()
            Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.Bottom) {
                for ((label, sec) in days) {
                    Column(
                        Modifier.weight(1f).height(120.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            Modifier.width(18.dp).height((36 + 64 * (sec.toFloat() / maxV)).dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sec >= Store.FOCUS_DAY_SEC) C.Emerald else C.Card2)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(label.take(2), color = C.Muted, fontSize = 9.sp)
                    }
                }
            }
        }

        SectionTitle("MOST BLOCKED APPS")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            val top = store.topBlocked()
            if (top.isEmpty()) EmptyNote("Nothing blocked yet. Open a locked app to see it here.")
            for ((pkg, n) in top) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(store.targetLabel(pkg), color = C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(n.toString() + " blocks", color = C.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionTitle("DINO RUN")
        KCard(modifier = Modifier.padding(bottom = 10.dp)) {
            Text("Beat your best " + store.dinoBest + " while a lock is on.", color = C.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))
            DinoJump(height = 150.dp)
        }

        GhostButton("RESET STATS", modifier = Modifier.fillMaxWidth(), fg = C.Danger) {
            gated { store.resetStats() }
        }
        Spacer(Modifier.height(20.dp))
    }
}
