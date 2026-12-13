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
 * First launch. OpenDrive installs with as few permissions as possible; everything else is
 * asked for here, one button each, and can be changed later in Launcher settings.
 */
@Composable
fun SetupScreen(s: Setup, a: Actions) {
    Box(
        Modifier.fillMaxSize().background(Od.Bg0).background(Od.background)
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 40.dp).verticalScroll(rememberScrollState())) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.DirectionsCar, null, tint = Od.Accent, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.height(28.dp))
                T("Welcome to OpenDrive", 44.sp, weight = FontWeight.Light)
                Spacer(Modifier.height(14.dp))
                T(
                    "Allow what you want to use. Each one opens the car's own setting; switch OpenDrive on there " +
                        "and come back. You can change these any time in Launcher settings.",
                    18.sp, Od.Dim, lines = 4,
                )
                Spacer(Modifier.height(36.dp))
                Pill("Start") { a.finishSetup() }
            }
            Panel(Modifier.fillMaxWidth(.55f), pad = 26.dp) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Step(Icons.Outlined.Home, "Home button opens OpenDrive",
                        if (s.homeAddon) "Tap Choose, tap OpenDrive Home in the list, then Set as default"
                        else "Install the small OpenDrive Home add-on, then come back",
                        s.isHome, if (s.homeAddon) "Choose" else "Get it") { a.fix("home") }
                    Gap()
                    Step(Icons.Outlined.RadioButtonChecked, "Floating Home button", "Appear over other apps", s.overlay) { a.fix("overlay") }
                }
            }
        }
    }
}

@Composable
private fun Gap() = Box(Modifier.padding(start = 62.dp, top = 14.dp, bottom = 14.dp).fillMaxWidth().height(1.dp).background(Od.Line))

@Composable
private fun Step(icon: ImageVector, title: String, sub: String, done: Boolean, button: String = "Allow", onAllow: () -> Unit) {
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
        else Pill(button, false, onAllow)
    }
}
