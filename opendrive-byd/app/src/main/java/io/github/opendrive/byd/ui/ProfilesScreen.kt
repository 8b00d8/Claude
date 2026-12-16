package io.github.opendrive.byd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.Profiles
import kotlinx.coroutines.delay

private val ProfileColors = listOf(Color(0xFF3E9BFF), Color(0xFFFFB547), Color(0xFF34D399), Color(0xFFF472B6), Color(0xFFA78BFA), Color(0xFF2DD4BF))
private fun colorOf(p: Profiles.Profile) = ProfileColors[p.color.mod(ProfileColors.size)]

@Composable
private fun Avatar(p: Profiles.Profile, size: Int) =
    Box(Modifier.size(size.dp).clip(CircleShape).background(colorOf(p)), contentAlignment = Alignment.Center) {
        T(p.name.take(1).uppercase(), (size * .45f).sp, Color(0xFF10141A), FontWeight.Bold)
    }

/** At the car's start: one big tile per driver. Goes by itself after 20 seconds, keeping the last driver. */
@Composable
fun DriverPicker(list: List<Profiles.Profile>, active: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { delay(20_000); onDismiss() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f)).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
        Panel(onClick = {}, pad = 36.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T("Who's driving?", 30.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    list.forEach { p ->
                        val on = p.id == active
                        Column(
                            Modifier.width(150.dp).clip(RoundedCornerShape(24.dp)).background(if (on) Od.AccentSoft else Od.CardHi)
                                .clickable { onPick(p.id) }.padding(vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Avatar(p, 76)
                            Spacer(Modifier.height(12.dp))
                            T(p.name, 19.sp, weight = FontWeight.SemiBold)
                            if (on) T("Last driver", 13.sp, Od.Dim)
                        }
                    }
                }
            }
        }
    }
}

/** Settings → Profiles: add, rename, remove and pick drivers, and what each one keeps. */
@Composable
internal fun ProfilesPage(ui: Ui, a: Actions) {
    val s = ui.setup
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Column {
            Caption("Drivers", Modifier.padding(start = 6.dp, bottom = 10.dp))
            Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
                Column {
                    T(if (s.profiles.isEmpty()) "Add a driver for you and one for each person who drives. Each one keeps its own home screen, dock, theme, seat heating and cooling, wheel heat and (when the car reports it) seat position."
                      else "Tap a driver to switch. With two or more, OpenDrive asks who's driving when the car starts.", 15.sp, Od.Dim, lines = 4)
                    Spacer(Modifier.height(16.dp))
                    s.profiles.forEach { p ->
                        val on = p.id == s.profile
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (on) Od.AccentSoft else Color.Transparent).clickable { a.profilePick(p.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(p, 46)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                T(p.name, 18.sp, weight = FontWeight.SemiBold)
                                T(if (on) "Driving now" else "Tap to switch", 13.sp, if (on) Od.Accent else Od.Dim)
                            }
                            Icon(Icons.Outlined.Edit, "Rename", tint = Od.Dim, modifier = Modifier.size(40.dp).clip(CircleShape)
                                .clickable { renaming = p.id; text = p.name; adding = false }.padding(9.dp))
                            if (s.profiles.size > 1) Icon(Icons.Outlined.Delete, "Remove", tint = Od.Red, modifier = Modifier.size(40.dp).clip(CircleShape)
                                .clickable { a.profileDelete(p.id) }.padding(9.dp))
                        }
                    }
                    if (adding || renaming != null) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Od.CardHi).padding(horizontal = 16.dp, vertical = 13.dp)) {
                                if (text.isEmpty()) T("Name, like Dad", 16.sp, Od.Faint)
                                BasicTextField(text, { text = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true,
                                    textStyle = TextStyle(color = Od.Text, fontSize = 16.sp), cursorBrush = SolidColor(Od.Accent))
                            }
                            Spacer(Modifier.width(10.dp))
                            Pill(if (renaming != null) "Save" else "Add") {
                                renaming?.let { a.profileRename(it, text) } ?: a.profileAdd(text)
                                adding = false; renaming = null; text = ""
                            }
                            Spacer(Modifier.width(8.dp))
                            Pill("Cancel", false) { adding = false; renaming = null; text = "" }
                        }
                    } else {
                        Spacer(Modifier.height(12.dp))
                        Pill("Add a driver") { adding = true; text = "" }
                    }
                }
            }
        }
        Column {
            Caption("Seat memory", Modifier.padding(start = 6.dp, bottom = 10.dp))
            Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
                Column {
                    T(when {
                        !s.seatReadable -> "This car does not report the seat position, so seat memory is not available. Everything else in a profile still works."
                        s.seatNoMove -> "This car reports the seat position, but did not move the seat when asked. Your position is still saved and shown."
                        else -> "Save where the seat, mirrors and steering wheel are for the driver now. Move seat brings them back, only in P, with a Stop button."
                    }, 15.sp, Od.Dim, lines = 4)
                    if (s.seatReadable) {
                        Spacer(Modifier.height(14.dp))
                        SeatButtons(s, a)
                    }
                }
            }
        }
    }
}

/** Save my seat / Move seat / Stop. */
@Composable
internal fun SeatButtons(s: Setup, a: Actions) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    if (s.seatMoving) {
        Box(Modifier.clip(CircleShape).background(Od.Red).clickable { a.seatStop() }.padding(horizontal = 34.dp, vertical = 14.dp)) {
            T("STOP", 20.sp, Color.White, FontWeight.Bold)
        }
        T("Moving…", 15.sp, Od.Dim)
    } else {
        Pill("Save my seat", false) { a.seatSave() }
        if (s.seatSaved) Pill("Move seat") { a.seatMove() }
    }
}
