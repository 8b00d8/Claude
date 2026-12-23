package io.github.opendrive.byd.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.vehicle.Achievement
import io.github.opendrive.byd.vehicle.Achievements
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Gold = Color(0xFFFFC857)
/** Gold that stays readable on a light background. */
private val GoldDeep = Color(0xFFA86A00)

fun awardIcon(name: String): ImageVector = when (name) {
    "flag" -> Icons.Outlined.Flag
    "road" -> Icons.Outlined.Timeline
    "trophy" -> Icons.Outlined.EmojiEvents
    "map" -> Icons.Outlined.Map
    "timer" -> Icons.Outlined.Timer
    "bolt" -> Icons.Outlined.ElectricBolt
    "moon" -> Icons.Outlined.DarkMode
    "sun" -> Icons.Outlined.WbSunny
    "beach" -> Icons.Outlined.BeachAccess
    "calendar" -> Icons.Outlined.CalendarMonth
    "repeat" -> Icons.Outlined.Repeat
    "plug" -> Icons.Outlined.Power
    "battery" -> Icons.Outlined.BatteryChargingFull
    "leaf" -> Icons.Outlined.Eco
    "speed" -> Icons.Outlined.Speed
    "city" -> Icons.Outlined.LocationCity
    "food" -> Icons.Outlined.Restaurant
    "heart" -> Icons.Outlined.FavoriteBorder
    "gift" -> Icons.Outlined.CardGiftcard
    "car" -> Icons.Outlined.DirectionsCar
    else -> Icons.Outlined.Star
}

/** Achievements: earned ones shine in gold, the rest show how close they are. */
@Composable
fun AwardsScreen() {
    val list = remember { Achievements.all() }
    val earned = list.count { it.earnedAt != null }
    var show by remember { mutableIntStateOf(0) } // 0 all, 1 earned, 2 still to earn
    val shown = list.filter { show == 0 || (show == 1) == (it.earnedAt != null) }
    LazyVerticalGrid(
        GridCells.Adaptive(270.dp), Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Panel(Modifier.fillMaxWidth(), pad = 22.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(Gold.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.EmojiEvents, null, tint = Gold, modifier = Modifier.size(36.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        T("$earned of ${list.size} achievements", 26.sp, weight = FontWeight.Medium)
                        T("Earned by driving. A new one appears on the home as soon as you earn it", 15.sp, Od.Dim)
                    }
                    Box(Modifier.width(260.dp).height(12.dp).clip(CircleShape).background(Od.CardHi)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(earned / list.size.toFloat().coerceAtLeast(1f)).clip(CircleShape).background(Gold))
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("All ${list.size}", "Earned $earned", "To earn ${list.size - earned}").forEachIndexed { i, label -> Pill(label, show == i) { show = i } }
            }
        }
        Achievements.GROUPS.forEach { g ->
            val inGroup = shown.filter { it.group == g }.sortedWith(compareByDescending<Achievement> { it.earnedAt != null }.thenByDescending { it.progress })
            if (inGroup.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "g:$g") {
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(g, 22.sp, weight = FontWeight.Medium)
                        Spacer(Modifier.width(12.dp))
                        T("${inGroup.count { it.earnedAt != null }} of ${list.count { it.group == g }}", 15.sp, Od.Dim)
                    }
                }
                items(inGroup, key = { it.id }) { Award(it) }
            }
        }
    }
}

@Composable
private fun Award(a: Achievement) {
    val got = a.earnedAt != null
    val shape = RoundedCornerShape(Od.Radius - 6.dp)
    Column(
        Modifier.clip(shape)
            .background(if (got) Brush.verticalGradient(listOf(Gold.copy(alpha = .16f), Od.Card)) else Brush.verticalGradient(listOf(Od.Card, Od.Card)))
            .border(1.dp, if (got) Gold.copy(alpha = .5f) else Od.Line, shape).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                val col = if (got) Gold else Od.Accent; val track = Od.CardHi
                Canvas(Modifier.fillMaxSize()) {
                    val s = 6f
                    drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s))
                    drawArc(col, -90f, 360f * a.progress, false, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), style = Stroke(s, cap = StrokeCap.Round))
                }
                Icon(awardIcon(a.icon), null, tint = if (got) Gold else Od.Faint, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                T(a.title, 18.sp, if (got) Od.Text else Od.Dim, FontWeight.Medium)
                T(if (got) "Earned " + SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(a.earnedAt!!)) else "%.0f%%".format(a.progress * 100), 13.sp,
                    if (got) (if (Od.light) GoldDeep else Gold) else Od.Faint, FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(10.dp))
        T(a.text, 14.sp, Od.Dim, lines = 2)
        a.count?.let { T(it, 13.sp, Od.Faint) }
    }
}
