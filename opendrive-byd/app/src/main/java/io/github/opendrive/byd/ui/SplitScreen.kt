package io.github.opendrive.byd.ui

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.split.Split

/** Shared between the Apps page and the picker: the test result, read again after a test. */
private object SplitState { var version by mutableIntStateOf(0) }

/** On the Apps page: split screen, with the pairs used before for one tap. */
@Composable
fun SplitEntry(ui: Ui, onChoose: () -> Unit) {
    val c = LocalContext.current
    val v = SplitState.version
    val works = remember(v) { Split.works(c) }
    val pairs = remember(v, ui.apps) {
        Split.pairs(c).mapNotNull { (l, r) -> ui.apps.firstOrNull { it.key == l }?.let { a -> ui.apps.firstOrNull { it.key == r }?.let { b -> a to b } } }.take(3)
    }
    Panel(Modifier.fillMaxWidth(), onClick = onChoose, pad = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.VerticalSplit, null, tint = Od.Accent, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                T("Split screen", 21.sp, weight = FontWeight.Medium)
                T(when (works) {
                    null -> "Two apps side by side. Tap to test if this car allows it"
                    true -> "Two apps side by side: Maps on the left, music on the right"
                    false -> "This car does not allow split screen (${Split.why(c)})"
                }, 15.sp, Od.Dim, lines = 2)
            }
            if (works == true) pairs.forEach { (l, r) ->
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.clip(CircleShape).background(Od.CardHi).clickable { Split.open(c, l.key, r.key) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(l.icon, null, Modifier.size(30.dp))
                    Spacer(Modifier.width(4.dp))
                    Image(r.icon, null, Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Icon(Icons.Outlined.ChevronRight, null, tint = Od.Faint, modifier = Modifier.size(28.dp))
        }
    }
}

/** Choose the left and the right app, then open them side by side. Tests the car first if needed. */
@Composable
fun SplitPicker(ui: Ui, preselect: String?, onClose: () -> Unit) {
    val c = LocalContext.current
    val v = SplitState.version
    val works = remember(v) { Split.works(c) }
    var testing by remember { mutableStateOf(false) }
    var left by remember { mutableStateOf(ui.apps.firstOrNull { it.key == preselect }) }
    var right by remember { mutableStateOf<AppEntry?>(null) }
    val apps = remember(ui.apps) { ui.apps.sortedBy { it.label.lowercase() } }
    fun test() {
        val act = c as? Activity ?: return
        testing = true
        Split.probe(act) { testing = false; SplitState.version++ }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
        Panel(Modifier.fillMaxWidth(.9f).fillMaxHeight(.94f).clickable(enabled = false) {}, color = Od.Bg1, pad = 24.dp) {
            Column(Modifier.fillMaxSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T("Split screen", 24.sp, weight = FontWeight.SemiBold)
                        T(when {
                            testing -> "Testing this car…"
                            works == null -> "First, a 2 second test to see if this car allows split screen"
                            works -> "Choose the app for each side"
                            else -> "This car does not allow split screen: ${Split.why(c)}"
                        }, 16.sp, Od.Dim)
                    }
                    if (works != true && !testing) { Pill(if (works == null) "Test this car" else "Test again") { test() }; Spacer(Modifier.width(10.dp)) }
                    Pill("Close", false, onClose)
                }
                Spacer(Modifier.height(18.dp))
                if (works == true) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Side("Left", left, apps, Modifier.weight(1f)) { left = it }
                        Side("Right", right, apps, Modifier.weight(1f)) { right = it }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(if (left != null && right != null) "${left!!.label} on the left, ${right!!.label} on the right" else "Pick one app on each side",
                            16.sp, Od.Dim, modifier = Modifier.weight(1f))
                        Pill("Open side by side") {
                            val l = left; val r = right
                            if (l != null && r != null && l.key != r.key) { Split.open(c, l.key, r.key); onClose() }
                        }
                    }
                } else Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Side(title: String, chosen: AppEntry?, apps: List<AppEntry>, modifier: Modifier, onPick: (AppEntry) -> Unit) =
    Column(modifier.fillMaxHeight()) {
        Caption(title + (chosen?.let { ": ${it.label}" } ?: ""))
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Od.Card).padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(apps, key = { it.key }) { app ->
                val on = app.key == chosen?.key
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Od.AccentSoft else Color.Transparent)
                        .then(if (on) Modifier.border(2.dp, Od.Accent, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { onPick(app) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(app.icon, null, Modifier.size(36.dp))
                    Spacer(Modifier.width(12.dp))
                    T(app.label, 16.sp, if (on) Od.Accent else Od.Text, if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
