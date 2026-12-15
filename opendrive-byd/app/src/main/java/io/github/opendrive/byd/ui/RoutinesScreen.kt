package io.github.opendrive.byd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.routine.Act
import io.github.opendrive.byd.routine.Pending
import io.github.opendrive.byd.routine.Routine
import io.github.opendrive.byd.routine.Routines
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun actIcon(kind: String): ImageVector = when (kind) {
    "app" -> Icons.Outlined.Apps
    "music" -> Icons.Outlined.MusicNote
    "ac" -> Icons.Outlined.AcUnit
    "temp" -> Icons.Outlined.Thermostat
    "nav" -> Icons.Outlined.Navigation
    else -> Icons.Outlined.Bolt
}

/**
 * Routines: what OpenDrive does by itself when the car starts. The first week it learns, then it
 * offers what it saw repeat; every routine can be kept, changed, switched off or made by hand.
 */
@Composable
fun RoutinesScreen(ui: Ui) {
    val c = LocalContext.current
    remember { Routines.init(c) }
    val version by Routines.version.collectAsState()
    var editing by remember { mutableStateOf<Routine?>(null) }
    // read again whenever something changed
    val suggestions = remember(version) { Routines.suggestions() }
    val mine = remember(version) { Routines.all() }
    val starts = remember(version) { Routines.allStarts().sortedByDescending { it.at } }
    val day = remember(version) { Routines.learnDay() }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            LazyColumn(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { Learning(day, starts.size) }
                if (suggestions.isNotEmpty()) {
                    item { Caption("OpenDrive noticed", Modifier.padding(start = 6.dp, top = 6.dp)) }
                    items(suggestions, key = { it.id }) { r -> Suggestion(r, onKeep = { Routines.keep(r) }, onEdit = { editing = r.copy(suggestion = false) }, onNo = { Routines.decline(r) }) }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Caption("My routines", Modifier.weight(1f))
                        Pill("New routine") {
                            val now = Routines.minuteOf(System.currentTimeMillis())
                            editing = Routine(Routines.newId(), "My routine", (1..7).toSet(), (now - 60).coerceAtLeast(0), (now + 60).coerceAtMost(1439), emptyList())
                        }
                    }
                }
                if (mine.isEmpty()) item {
                    Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
                        T(if (day <= Routines.LEARN_DAYS) "None yet. Drive as usual: after 7 days OpenDrive offers what it learned. Or make one now."
                            else "None yet. Tap New routine to make one.", 16.sp, Od.Dim, lines = 3)
                    }
                }
                items(mine, key = { it.id }) { r -> Mine(r, onToggle = { Routines.put(r.copy(on = !r.on)) }, onEdit = { editing = r }, onRun = { Routines.run(c, r) }) }
                item { Spacer(Modifier.height(8.dp)) }
            }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Options()
                Panel(Modifier.fillMaxWidth().weight(1f), pad = 22.dp) {
                    Column(Modifier.fillMaxSize()) {
                        Caption("Car starts seen")
                        Spacer(Modifier.height(10.dp))
                        if (starts.isEmpty()) T("Nothing yet: the next time the car starts, it shows here.", 15.sp, Od.Dim, lines = 2)
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(starts.take(40), key = { it.at }) { s ->
                                Row(verticalAlignment = Alignment.Top) {
                                    T(SimpleDateFormat("EEE HH:mm", Locale.ENGLISH).format(Date(s.at)), 15.sp, Od.Text, FontWeight.SemiBold, Modifier.width(96.dp))
                                    T(if (s.acts.isEmpty()) "nothing done" else s.acts.joinToString("  ·  ") { it.title() }, 15.sp, if (s.acts.isEmpty()) Od.Faint else Od.Dim, lines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
        editing?.let { r -> Editor(r, ui, onSave = { Routines.put(it); editing = null }, onDelete = { Routines.remove(r.id); editing = null }, onClose = { editing = null }) }
    }
}

@Composable
private fun Learning(day: Int, seen: Int) = Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = Od.Accent, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            when {
                !Routines.learning -> {
                    T("Learning is off", 20.sp, weight = FontWeight.SemiBold)
                    T("Your routines still run. Turn learning on to find new ones.", 15.sp, Od.Dim, lines = 2)
                }
                day == 0 -> {
                    T("Learning starts with your next drive", 20.sp, weight = FontWeight.SemiBold)
                    T("For 7 days OpenDrive watches what you do after starting the car, then offers it as routines.", 15.sp, Od.Dim, lines = 2)
                }
                day <= Routines.LEARN_DAYS -> {
                    T("Learning your drives: day $day of ${Routines.LEARN_DAYS}", 20.sp, weight = FontWeight.SemiBold)
                    T("$seen car starts seen. Keep using the car as usual.", 15.sp, Od.Dim)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Od.CardHi)) {
                        Box(Modifier.fillMaxWidth(day / Routines.LEARN_DAYS.toFloat()).fillMaxHeight().clip(CircleShape).background(Od.Accent))
                    }
                }
                else -> {
                    T("Learned from $seen car starts", 20.sp, weight = FontWeight.SemiBold)
                    T("OpenDrive keeps watching and offers new habits when it sees them.", 15.sp, Od.Dim, lines = 2)
                }
            }
        }
    }
}

@Composable
private fun Acts(acts: List<Act>) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    acts.forEach { a ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(actIcon(a.kind), null, tint = Od.Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            T(a.title(), 16.sp, Od.Text)
        }
    }
}

@Composable
private fun Suggestion(r: Routine, onKeep: () -> Unit, onEdit: () -> Unit, onNo: () -> Unit) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Od.Radius)).border(2.dp, Od.Accent, RoundedCornerShape(Od.Radius))) {
        Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
            Column {
                T(r.name, 20.sp, weight = FontWeight.SemiBold)
                T("${r.daysText()}, when the car starts ${r.timeText()}, you usually:", 15.sp, Od.Dim, lines = 2)
                Spacer(Modifier.height(12.dp))
                Acts(r.acts)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Do it for me", onClick = onKeep)
                    Pill("Change", false, onEdit)
                    Pill("No thanks", false, onNo)
                }
            }
        }
    }

@Composable
private fun Mine(r: Routine, onToggle: () -> Unit, onEdit: () -> Unit, onRun: () -> Unit) = Panel(Modifier.fillMaxWidth(), onClick = onEdit, pad = 22.dp) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(r.name, 20.sp, if (r.on) Od.Text else Od.Faint, FontWeight.SemiBold)
                    if (r.learned) {
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.clip(CircleShape).background(Od.AccentSoft).padding(horizontal = 10.dp, vertical = 3.dp)) { T("Learned", 12.sp, Od.Accent, FontWeight.SemiBold) }
                    }
                }
                T("${r.daysText()}  ·  ${r.timeText()}", 15.sp, Od.Dim)
            }
            Toggle(r.on, onToggle)
        }
        Spacer(Modifier.height(12.dp))
        if (r.acts.isEmpty()) T("Nothing to do yet: tap to add", 15.sp, Od.Faint) else Acts(r.acts)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Run now", false, onRun)
            Pill("Change", false, onEdit)
        }
    }
}

@Composable
private fun Options() = Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
    val version by Routines.version.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        key(version) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Run routines by themselves", 17.sp, weight = FontWeight.SemiBold)
                    T("When the car starts; you can cancel it for 8 seconds", 14.sp, Od.Dim)
                }
                Toggle(Routines.auto) { Routines.setAuto(!Routines.auto) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T("Learn my habits", 17.sp, weight = FontWeight.SemiBold)
                    T("Notes what you do after the car starts. It stays on this car.", 14.sp, Od.Dim)
                }
                Toggle(Routines.learning) { Routines.setLearning(!Routines.learning) }
            }
        }
        if (!confirm) Pill("Learn again from the start", false) { confirm = true }
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Forget what was seen?", 15.sp, Od.Dim, modifier = Modifier.weight(1f))
            Pill("Forget it") { Routines.learnAgain(); confirm = false }
            Pill("Keep", false) { confirm = false }
        }
    }
}

// ---- making or changing a routine ----

@Composable
private fun Editor(start: Routine, ui: Ui, onSave: (Routine) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    var r by remember(start.id) { mutableStateOf(start) }
    var adding by remember { mutableStateOf<String?>(null) } // "menu", "app", "nav"
    val isNew = Routines.all().none { it.id == start.id }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)).clickable(enabled = true, onClick = {}), contentAlignment = Alignment.Center) {
        Panel(Modifier.fillMaxWidth(.92f).fillMaxHeight(.96f), color = Od.Bg1, pad = 24.dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                // when
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Caption("Name")
                    TextBox(r.name, "Morning drive") { r = r.copy(name = it) }
                    Caption("Days")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Routine.ORDER.forEach { d ->
                            val on = d in r.days
                            Box(
                                Modifier.size(46.dp).clip(CircleShape).background(if (on) Od.Accent else Od.CardHi)
                                    .clickable { r = r.copy(days = if (on && r.days.size > 1) r.days - d else r.days + d) },
                                contentAlignment = Alignment.Center,
                            ) { T(Routine.DAY_NAMES[d].take(2), 14.sp, if (on) Od.OnAccent else Od.Dim, FontWeight.SemiBold) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Every day", r.days.size == 7) { r = r.copy(days = (1..7).toSet()) }
                        Pill("Weekdays", r.days == Routine.WEEKDAYS) { r = r.copy(days = Routine.WEEKDAYS) }
                        Pill("Weekends", r.days == Routine.WEEKEND) { r = r.copy(days = Routine.WEEKEND) }
                    }
                    Caption("When the car starts between")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeStepper(r.from) { r = r.copy(from = it.coerceAtMost(r.to)) }
                        T("and", 16.sp, Od.Dim)
                        TimeStepper(r.to) { r = r.copy(to = it.coerceAtLeast(r.from)) }
                    }
                    Pill("Any time", r.from == 0 && r.to == 1439) { r = r.copy(from = 0, to = 1439) }
                }
                // what
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Caption("Then do this, in order")
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (r.acts.isEmpty()) T("Nothing yet: add something below.", 15.sp, Od.Faint)
                        r.acts.forEachIndexed { i, a ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Od.Card).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(actIcon(a.kind), null, tint = Od.Accent, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                T(a.title(), 16.sp, modifier = Modifier.weight(1f))
                                if (a.kind == "temp") {
                                    val t = a.value.toFloatOrNull() ?: 22f
                                    Small(Icons.Outlined.Remove) { r = r.copy(acts = r.acts.toMutableList().also { it[i] = a.copy(value = (t - .5f).coerceAtLeast(17f).toString()) }) }
                                    Small(Icons.Outlined.Add) { r = r.copy(acts = r.acts.toMutableList().also { it[i] = a.copy(value = (t + .5f).coerceAtMost(32f).toString()) }) }
                                }
                                if (i > 0) Small(Icons.Outlined.KeyboardArrowUp) { r = r.copy(acts = r.acts.toMutableList().also { java.util.Collections.swap(it, i, i - 1) }) }
                                Small(Icons.Outlined.Close) { r = r.copy(acts = r.acts.filterIndexed { j, _ -> j != i }) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    when (adding) {
                        null -> Pill("Add something") { adding = "menu" }
                        "menu" -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Open an app", false) { adding = "app" }
                                Pill("Play music", false) { r = r.copy(acts = r.acts.filter { it.kind != "music" } + Act("music")); adding = null }
                                Pill("Directions", false) { adding = "nav" }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("AC on", false) { r = r.copy(acts = r.acts.filter { it.kind != "ac" } + Act("ac")); adding = null }
                                Pill("AC temperature", false) { r = r.copy(acts = r.acts.filter { it.kind != "temp" } + Act("temp", "22.0")); adding = null }
                                Pill("Back", false) { adding = null }
                            }
                        }
                        "nav" -> {
                            var place by remember { mutableStateOf("") }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.weight(1f)) { TextBox(place, "Place or address: Work, Home, a street…") { place = it } }
                                Pill("Add") { if (place.isNotBlank()) r = r.copy(acts = r.acts + Act("nav", place.trim())); adding = null }
                                Pill("Back", false) { adding = null }
                            }
                        }
                        "app" -> Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                T("Choose the app", 16.sp, Od.Dim, modifier = Modifier.weight(1f))
                                Pill("Back", false) { adding = null }
                            }
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(ui.apps.sortedBy { it.label.lowercase() }, key = { it.key }) { app ->
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                        r = r.copy(acts = r.acts + Act("app", app.key, app.label)); adding = null
                                    }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Image(app.icon, null, Modifier.size(34.dp))
                                        Spacer(Modifier.width(12.dp))
                                        T(app.label, 16.sp)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("Save") { onSave(r.copy(name = r.name.ifBlank { "My routine" }, suggestion = false)) }
                        Pill("Cancel", false, onClose)
                        if (!isNew) Pill("Delete", false, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun Small(icon: ImageVector, onClick: () -> Unit) =
    Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Od.Dim, modifier = Modifier.size(22.dp))
    }

@Composable
private fun TimeStepper(minute: Int, onChange: (Int) -> Unit) =
    Row(Modifier.clip(CircleShape).background(Od.CardHi).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Small(Icons.Outlined.Remove) { onChange((minute - 15).coerceAtLeast(0)) }
        T(Routine.clock(minute), 18.sp, weight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp))
        Small(Icons.Outlined.Add) { onChange((minute + 15).coerceAtMost(1439)) }
    }

@Composable
private fun TextBox(value: String, hint: String, onChange: (String) -> Unit) =
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Od.CardHi).padding(horizontal = 16.dp, vertical = 13.dp)) {
        if (value.isEmpty()) T(hint, 16.sp, Od.Faint)
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true,
            textStyle = TextStyle(color = Od.Text, fontSize = 16.sp), cursorBrush = SolidColor(Od.Accent))
    }

/** At a car start: the routine about to run, with Cancel and Run now. */
@Composable
fun RoutineBanner(p: Pending, modifier: Modifier) {
    val c = LocalContext.current
    var left by remember(p) { mutableStateOf(((p.runAt - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(0)) }
    LaunchedEffect(p) {
        while (left > 0) { kotlinx.coroutines.delay(250); left = ((p.runAt - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0) }
    }
    Row(
        modifier.padding(top = 14.dp).clip(CircleShape).background(Od.Bg1).border(2.dp, Od.Accent, CircleShape)
            .padding(start = 22.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.AutoAwesome, null, tint = Od.Accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column {
            T("${p.routine.name} in $left s", 18.sp, weight = FontWeight.SemiBold)
            T(p.routine.acts.joinToString("  ·  ") { it.title() }, 14.sp, Od.Dim)
        }
        Spacer(Modifier.width(18.dp))
        Pill("Run now") { Routines.runNow(c) }
        Spacer(Modifier.width(8.dp))
        Pill("Cancel", false) { Routines.cancel() }
    }
}
