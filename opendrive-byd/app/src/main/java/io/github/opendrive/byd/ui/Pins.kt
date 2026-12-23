package io.github.opendrive.byd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.opendrive.byd.apps.AppEntry
import io.github.opendrive.byd.byd.BydTarget

/** Something pinned to a home tile or the side bar: one of the car's own windows, or any app. */
sealed interface Pin {
    val key: String
    val title: String

    data class Car(val t: BydTarget) : Pin {
        override val key get() = "byd:${t.name}"
        override val title get() = t.title
    }

    data class App(val app: AppEntry) : Pin {
        override val key get() = app.key
        override val title get() = app.label
    }

    companion object {
        /** Turns a stored key back into a pin; null if empty or the app is no longer installed. */
        fun of(key: String, apps: Map<String, AppEntry>): Pin? = when {
            key.isBlank() -> null
            key.startsWith("byd:") -> BydTarget.entries.firstOrNull { it.name == key.removePrefix("byd:") }?.let { Car(it) }
            else -> apps[key]?.let { App(it) }
        }
    }
}

fun bydIcon(t: BydTarget): ImageVector = when (t) {
    BydTarget.SETTINGS -> Icons.Outlined.Settings
    BydTarget.WIFI -> Icons.Outlined.Wifi
    BydTarget.BLUETOOTH -> Icons.Outlined.Bluetooth
    BydTarget.SOUND -> Icons.AutoMirrored.Outlined.VolumeUp
    BydTarget.DISPLAY -> Icons.Outlined.LightMode
    BydTarget.PHONE -> Icons.Outlined.Phone
    BydTarget.CLIMATE -> Icons.Outlined.AcUnit
    BydTarget.ENERGY -> Icons.Outlined.ElectricBolt
    BydTarget.VEHICLE -> Icons.Outlined.DirectionsCar
    BydTarget.MUSIC -> Icons.Outlined.MusicNote
    BydTarget.RADIO -> Icons.Outlined.Radio
    BydTarget.NAVIGATION -> Icons.Outlined.Map
    BydTarget.CAMERA -> Icons.Outlined.Videocam
}

/** The pin's picture: the car window's symbol in an accent circle, or the app's own icon. */
@Composable
fun PinIcon(p: Pin, size: Dp) {
    if (Od.clean) { CleanPinIcon(p, size); return }
    when (p) {
        is Pin.Car -> Box(Modifier.size(size).clip(CircleShape).background(Od.AccentSoft), contentAlignment = Alignment.Center) {
            Icon(bydIcon(p.t), p.title, tint = Od.Accent, modifier = Modifier.size(size * .55f))
        }
        is Pin.App -> Image(p.app.icon, p.title, Modifier.size(size))
    }
}

/** Choosing what to pin: the car's windows first, then every app. */
@Composable
fun PinPicker(
    title: String,
    sub: String,
    apps: List<AppEntry>,
    noneLabel: String?,
    noneIcon: ImageVector = Icons.Outlined.Block,
    showCar: Boolean = true,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Panel(Modifier.width(600.dp).heightIn(max = 660.dp), color = Od.CardHi, pad = 0.dp) {
            Column {
                Column(Modifier.padding(26.dp)) {
                    T(title, 24.sp, weight = FontWeight.Medium)
                    T(sub, 15.sp, Od.Dim)
                }
                LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (noneLabel != null) item {
                        PickRow({ onPick(null) }) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Od.Card), contentAlignment = Alignment.Center) {
                                Icon(noneIcon, null, tint = Od.Dim)
                            }
                            Spacer(Modifier.width(16.dp))
                            T(noneLabel, 17.sp)
                        }
                    }
                    if (showCar) {
                        item { Caption("The car", Modifier.padding(start = 26.dp, top = 12.dp, bottom = 6.dp)) }
                        items(BydTarget.entries) { t ->
                            PickRow({ onPick("byd:${t.name}") }) {
                                PinIcon(Pin.Car(t), 44.dp)
                                Spacer(Modifier.width(16.dp))
                                T(t.title, 17.sp)
                            }
                        }
                        item { Caption("Apps", Modifier.padding(start = 26.dp, top = 18.dp, bottom = 6.dp)) }
                    }
                    items(apps, key = { it.key }) { app ->
                        PickRow({ onPick(app.key) }) {
                            Image(app.icon, null, Modifier.size(44.dp))
                            Spacer(Modifier.width(16.dp))
                            Column {
                                T(app.label, 17.sp)
                                T(app.packageName, 12.sp, Od.Faint)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 26.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)
