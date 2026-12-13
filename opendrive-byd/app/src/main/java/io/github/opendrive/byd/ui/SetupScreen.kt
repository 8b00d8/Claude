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
                T(
                    "Tap Allow everything. The car then asks \"Allow USB debugging?\": tick Always allow and tap Allow. " +
                        "OpenDrive gets every permission at once through the car's own connection, the way car launchers do.",
                    18.sp, Od.Dim, lines = 5,
                )
                Spacer(Modifier.height(28.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill("Allow everything") { a.fix("all") }
                    Spacer(Modifier.width(14.dp))
                    Pill("Continue", false) { a.finishSetup() }
                }
            }
            Panel(Modifier.fillMaxWidth(.56f), pad = 22.dp) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Step(Icons.Outlined.Link, "Car connection", "The car's own connection that gives OpenDrive the rest", s.linked)
                    Gap()
                    Step(Icons.Outlined.Home, "Home button opens OpenDrive", "OpenDrive is the car's Home", s.isHome)
                    Gap()
                    Step(Icons.Outlined.Fullscreen, "Hide the car's bars", "Its clock and buttons hide on OpenDrive's home", s.barsHidden)
                    Gap()
                    Step(Icons.Outlined.PowerSettingsNew, "Open when the car starts", "Takes the place of the car's own home", s.startAllowed)
                    Gap()
                    Step(Icons.Outlined.Widgets, "Widgets", "Any app's widget on your home", s.widgets)
                    Gap()
                    Step(Icons.Outlined.MusicNote, "Song names and messages", "Notification access", s.notifications)
                    Gap()
                    Step(Icons.Outlined.RadioButtonChecked, "Floating Home button", "Appear over other apps", s.overlay)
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
