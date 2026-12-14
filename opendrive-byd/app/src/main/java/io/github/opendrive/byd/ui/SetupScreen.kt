package io.github.opendrive.byd.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Permissions: shown at start whenever something is missing (and from Launcher settings).
 * BYD blocks Android's own permission pages, so everything is granted through the car's own
 * connection in one go: "Allow everything", then the car asks once "Allow USB debugging?".
 * The car's data is the one switch only the driver can turn on, in BYD's own settings.
 */
@Composable
fun SetupScreen(ui: Ui, a: Actions) {
    val s = ui.setup
    Box(
        Modifier.fillMaxSize().background(Od.Bg0).background(Od.background)
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 36.dp)) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.VerifiedUser, null, tint = Od.Accent, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.height(22.dp))
                T("Permissions", 38.sp, weight = FontWeight.Light)
                Spacer(Modifier.height(14.dp))
                if (s.plain) T(
                    "This screen has no car connection, so Android asks for each one. Tap Allow on each line on the right, " +
                        "turn OpenDrive on in the page that opens, then press Back.",
                    18.sp, Od.Dim, lines = 5,
                ) else T(
                    "Tap Allow everything. The car then asks \"Allow USB debugging?\": tick Always allow and tap Allow. " +
                        "OpenDrive gets every permission at once through the car's own connection, the way car launchers do.",
                    18.sp, Od.Dim, lines = 5,
                )
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("Allow everything") { a.fix("all") }
                    if (s.plain) { Spacer(Modifier.width(14.dp)); Pill("Android settings", false) { a.fix("settings") } }
                    Spacer(Modifier.width(14.dp))
                    Pill("Continue", false) { a.finishSetup() }
                }
            }
            Panel(Modifier.fillMaxWidth(.56f), pad = 22.dp) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Step(Icons.Outlined.Link, "Car connection", if (s.plain) "Off on this car: tap Turn on for the steps, then Allow everything" else "The car's own connection that gives OpenDrive the rest", s.linked, if (s.plain) "Turn on" else "Allow") { a.fix(if (s.plain) "carconn" else "link") }
                    Gap()
                    Step(Icons.Outlined.Home, "Home button opens OpenDrive", if (s.plain) "Choose OpenDrive, then tap Always" else "OpenDrive is the car's Home", s.isHome, "Allow") { a.fix("home") }
                    Gap()
                    Step(Icons.Outlined.Fullscreen, "Hide the car's bars",
                        if (s.plain) "Android's bar hides on OpenDrive's home: swipe from the bottom edge to see it" else "Its clock and buttons hide on OpenDrive's home",
                        s.barsHidden || (s.plain && s.hideCarBars), "Allow") { a.fix(if (s.plain) "bars" else "link") }
                    Gap()
                    if (!s.plain) {
                        Step(Icons.Outlined.PowerSettingsNew, "Open when the car starts", "Takes the place of the car's own home", s.startAllowed || s.isHome, "Allow") { a.fix("start") }
                        Gap()
                    }
                    if (s.plain && !s.widgetAsk && !s.widgets)
                        Step(Icons.Outlined.Widgets, "Widgets from other apps", "This car has no question for them: only the car connection allows them", false, "Turn on") { a.fix("carconn") }
                    else
                        Step(Icons.Outlined.Widgets, "Widgets", if (s.plain) "The screen asks once when you add one: tick Always, tap Create" else "Any app's widget on your home", s.widgets || s.plain, "Allow") { a.fix(if (s.plain) "widgets" else "link") }
                    Gap()
                    if (s.plain && !s.notifPage && !s.notifications)
                        Step(Icons.Outlined.MusicNote, "Song names and messages", "This car has no page for it: the music buttons still work. The car connection allows it", false, "Turn on") { a.fix("carconn") }
                    else
                        Step(Icons.Outlined.MusicNote, "Song names and messages", "Notification access", s.notifications, "Allow") { a.fix("notifications") }
                    Gap()
                    if (s.plain && !s.overlayPage && !s.overlay)
                        Step(Icons.Outlined.RadioButtonChecked, "Pop-ups over other apps", "Achievement cards and the floating Home button. This car has no page for it", false, "Turn on") { a.fix("carconn") }
                    else
                        Step(Icons.Outlined.RadioButtonChecked, "Pop-ups over other apps", "Achievement cards over other apps, and the floating Home button", s.overlay, "Allow") { a.fix("overlay") }
                    Gap()
                    Step(Icons.Outlined.DirectionsCar, "Car data",
                        if (s.carLive) "Speed, battery, doors and climate, live from the car"
                        else "In the car's settings: Basic settings → Advanced permissions → Use advanced permissions",
                        s.carLive, "Open") { a.fix("cardata") }
                }
            }
        }
    }
}

@Composable
private fun Gap() = Box(Modifier.padding(start = 62.dp, top = 9.dp, bottom = 9.dp).fillMaxWidth().height(1.dp).background(Od.Line))

@Composable
private fun Step(icon: ImageVector, title: String, sub: String, done: Boolean, button: String? = null, onAllow: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Od.CardHi), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Od.Text, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            T(title, 18.sp, weight = FontWeight.Medium, lines = 2)
            T(sub, 14.sp, Od.Dim, lines = 2)
        }
        if (done) Icon(Icons.Outlined.CheckCircle, "Done", tint = Od.Green, modifier = Modifier.size(28.dp))
        else if (button != null) Pill(button, false, onAllow)
        else Icon(Icons.Outlined.Cancel, "Not yet", tint = Od.Amber, modifier = Modifier.size(28.dp))
    }
}
