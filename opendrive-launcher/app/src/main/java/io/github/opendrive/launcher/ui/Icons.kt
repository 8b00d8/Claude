package io.github.opendrive.launcher.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.sharp.VolumeUp
import androidx.compose.material.icons.automirrored.sharp.Backspace
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.sharp.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.sharp.*
import androidx.compose.ui.graphics.vector.ImageVector

/** Icons in the line style that suits the theme: rounded, sharp (HUD, racing) or outlined (paper, luxe). */
object Ic {
    private val set: Int
        get() = when (C.skin.id) {
            "hud", "terminal", "carbon", "synthwave", "lcd" -> 1
            "paper", "luxe" -> 2
            else -> 0
        }

    private fun p(r: ImageVector, s: ImageVector, o: ImageVector) = when (set) { 1 -> s; 2 -> o; else -> r }

    val Home get() = p(Icons.Rounded.Home, Icons.Sharp.Home, Icons.Outlined.Home)
    val Dashboard get() = p(Icons.Rounded.SpaceDashboard, Icons.Sharp.SpaceDashboard, Icons.Outlined.SpaceDashboard)
    val Apps get() = p(Icons.Rounded.Apps, Icons.Sharp.Apps, Icons.Outlined.Apps)
    val Car get() = p(Icons.Rounded.DirectionsCar, Icons.Sharp.DirectionsCar, Icons.Outlined.DirectionsCar)
    val Climate get() = p(Icons.Rounded.AcUnit, Icons.Sharp.AcUnit, Icons.Outlined.AcUnit)
    val Phone get() = p(Icons.Rounded.PhoneIphone, Icons.Sharp.PhoneIphone, Icons.Outlined.PhoneIphone)
    val Call get() = p(Icons.Rounded.Call, Icons.Sharp.Call, Icons.Outlined.Call)
    val CallEnd get() = p(Icons.Rounded.CallEnd, Icons.Sharp.CallEnd, Icons.Outlined.CallEnd)
    val Message get() = p(Icons.Rounded.ChatBubble, Icons.Sharp.ChatBubble, Icons.Outlined.ChatBubble)
    val Bell get() = p(Icons.Rounded.Notifications, Icons.Sharp.Notifications, Icons.Outlined.Notifications)
    val Settings get() = p(Icons.Rounded.Settings, Icons.Sharp.Settings, Icons.Outlined.Settings)
    val Palette get() = p(Icons.Rounded.Palette, Icons.Sharp.Palette, Icons.Outlined.Palette)
    val Play get() = p(Icons.Rounded.PlayArrow, Icons.Sharp.PlayArrow, Icons.Outlined.PlayArrow)
    val Pause get() = p(Icons.Rounded.Pause, Icons.Sharp.Pause, Icons.Outlined.Pause)
    val Next get() = p(Icons.Rounded.SkipNext, Icons.Sharp.SkipNext, Icons.Outlined.SkipNext)
    val Prev get() = p(Icons.Rounded.SkipPrevious, Icons.Sharp.SkipPrevious, Icons.Outlined.SkipPrevious)
    val Music get() = p(Icons.Rounded.MusicNote, Icons.Sharp.MusicNote, Icons.Outlined.MusicNote)
    val Lock get() = p(Icons.Rounded.Lock, Icons.Sharp.Lock, Icons.Outlined.Lock)
    val Unlock get() = p(Icons.Rounded.LockOpen, Icons.Sharp.LockOpen, Icons.Outlined.LockOpen)
    val Window get() = p(Icons.Rounded.Window, Icons.Sharp.Window, Icons.Outlined.Window)
    val Up get() = p(Icons.Rounded.KeyboardArrowUp, Icons.Sharp.KeyboardArrowUp, Icons.Outlined.KeyboardArrowUp)
    val Down get() = p(Icons.Rounded.KeyboardArrowDown, Icons.Sharp.KeyboardArrowDown, Icons.Outlined.KeyboardArrowDown)
    val Sun get() = p(Icons.Rounded.WbSunny, Icons.Sharp.WbSunny, Icons.Outlined.WbSunny)
    val Trunk get() = p(Icons.Rounded.Luggage, Icons.Sharp.Luggage, Icons.Outlined.Luggage)
    val Mirror get() = p(Icons.Rounded.Flip, Icons.Sharp.Flip, Icons.Outlined.Flip)
    val Heat get() = p(Icons.Rounded.Whatshot, Icons.Sharp.Whatshot, Icons.Outlined.Whatshot)
    val Seat get() = p(Icons.Rounded.AirlineSeatReclineNormal, Icons.Sharp.AirlineSeatReclineNormal, Icons.Outlined.AirlineSeatReclineNormal)
    val Fan get() = p(Icons.Rounded.Air, Icons.Sharp.Air, Icons.Outlined.Air)
    val Wheel get() = p(Icons.Rounded.TripOrigin, Icons.Sharp.TripOrigin, Icons.Outlined.TripOrigin)
    val Defrost get() = p(Icons.Rounded.Waves, Icons.Sharp.Waves, Icons.Outlined.Waves)
    val Recirc get() = p(Icons.Rounded.Autorenew, Icons.Sharp.Autorenew, Icons.Outlined.Autorenew)
    val Power get() = p(Icons.Rounded.PowerSettingsNew, Icons.Sharp.PowerSettingsNew, Icons.Outlined.PowerSettingsNew)
    val Plus get() = p(Icons.Rounded.Add, Icons.Sharp.Add, Icons.Outlined.Add)
    val Minus get() = p(Icons.Rounded.Remove, Icons.Sharp.Remove, Icons.Outlined.Remove)
    val Bolt get() = p(Icons.Rounded.Bolt, Icons.Sharp.Bolt, Icons.Outlined.Bolt)
    val Fuel get() = p(Icons.Rounded.LocalGasStation, Icons.Sharp.LocalGasStation, Icons.Outlined.LocalGasStation)
    val Battery get() = p(Icons.Rounded.BatteryChargingFull, Icons.Sharp.BatteryChargingFull, Icons.Outlined.BatteryChargingFull)
    val Speed get() = p(Icons.Rounded.Speed, Icons.Sharp.Speed, Icons.Outlined.Speed)
    val Thermo get() = p(Icons.Rounded.Thermostat, Icons.Sharp.Thermostat, Icons.Outlined.Thermostat)
    val Light get() = p(Icons.Rounded.LightMode, Icons.Sharp.LightMode, Icons.Outlined.LightMode)
    val Tyre get() = p(Icons.Rounded.TireRepair, Icons.Sharp.TireRepair, Icons.Outlined.TireRepair)
    val Bluetooth get() = p(Icons.Rounded.Bluetooth, Icons.Sharp.Bluetooth, Icons.Outlined.Bluetooth)
    val Search get() = p(Icons.Rounded.Search, Icons.Sharp.Search, Icons.Outlined.Search)
    val Close get() = p(Icons.Rounded.Close, Icons.Sharp.Close, Icons.Outlined.Close)
    val Chevron get() = p(Icons.Rounded.ChevronRight, Icons.Sharp.ChevronRight, Icons.Outlined.ChevronRight)
    val Back get() = p(Icons.AutoMirrored.Rounded.ArrowBack, Icons.AutoMirrored.Sharp.ArrowBack, Icons.AutoMirrored.Outlined.ArrowBack)
    val Build get() = p(Icons.Rounded.Build, Icons.Sharp.Build, Icons.Outlined.Build)
    val Check get() = p(Icons.Rounded.CheckCircle, Icons.Sharp.CheckCircle, Icons.Outlined.CheckCircle)
    val Warn get() = p(Icons.Rounded.ErrorOutline, Icons.Sharp.ErrorOutline, Icons.Outlined.ErrorOutline)
    val Clear get() = p(Icons.Rounded.ClearAll, Icons.Sharp.ClearAll, Icons.Outlined.ClearAll)
    val Star get() = p(Icons.Rounded.Star, Icons.Sharp.Star, Icons.Outlined.StarOutline)
    val Wifi get() = p(Icons.Rounded.Wifi, Icons.Sharp.Wifi, Icons.Outlined.Wifi)
    val Dialpad get() = p(Icons.Rounded.Dialpad, Icons.Sharp.Dialpad, Icons.Outlined.Dialpad)
    val History get() = p(Icons.Rounded.History, Icons.Sharp.History, Icons.Outlined.History)
    val Person get() = p(Icons.Rounded.Person, Icons.Sharp.Person, Icons.Outlined.Person)
    val Brightness get() = p(Icons.Rounded.BrightnessMedium, Icons.Sharp.BrightnessMedium, Icons.Outlined.BrightnessMedium)
    val Volume get() = p(Icons.AutoMirrored.Rounded.VolumeUp, Icons.AutoMirrored.Sharp.VolumeUp, Icons.AutoMirrored.Outlined.VolumeUp)
    val Backspace get() = p(Icons.AutoMirrored.Rounded.Backspace, Icons.AutoMirrored.Sharp.Backspace, Icons.AutoMirrored.Outlined.Backspace)
    val Share get() = p(Icons.Rounded.Share, Icons.Sharp.Share, Icons.Outlined.Share)
}
