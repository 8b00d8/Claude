package io.github.opendrive.byd.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.byd.wallpaper.Wallpapers
import io.github.opendrive.byd.wallpaper.WebPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TOPICS = listOf("Mountains", "Ocean", "Forest", "Desert", "Sunset", "City at night", "Space", "Snow", "Lake", "Cars", "Aurora", "Waterfall")

/** Wallpapers searched on the web (Wikimedia Commons, free pictures); tap one to make it the background. */
@Composable
fun WallpaperScreen(ui: Ui, a: Actions) {
    var typed by remember { mutableStateOf("") }
    var query by remember { mutableStateOf(TOPICS[0]) }
    var results by remember { mutableStateOf<List<WebPicture>?>(null) }
    var failed by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(query) {
        results = null; failed = false
        val r = withContext(Dispatchers.IO) { runCatching { Wallpapers.search(query) }.getOrNull() }
        failed = r == null || r.isEmpty()
        results = r.orEmpty()
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(CircleShape).background(Od.Card).border(1.dp, Od.Line, CircleShape).padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Search, null, tint = Od.Dim, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(14.dp))
                Box(Modifier.weight(1f)) {
                    if (typed.isEmpty()) T("Search the web for wallpapers: beach, Alps, night sky…", 18.sp, Od.Faint)
                    BasicTextField(
                        typed, { typed = it }, Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = TextStyle(color = Od.Text, fontSize = 18.sp), cursorBrush = SolidColor(Od.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (typed.isNotBlank()) query = typed.trim(); focus.clearFocus() }),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Pill("Search") { if (typed.isNotBlank()) query = typed.trim(); focus.clearFocus() }
            Spacer(Modifier.width(10.dp))
            Pill("No wallpaper", false) { a.wallpaper(null) }
        }
        Spacer(Modifier.height(14.dp))
        // OpenDrive's own pictures: the dusk one, its light version, or both following the theme
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            T("OpenDrive's own", 17.sp, Od.Dim)
            Spacer(Modifier.width(4.dp))
            Pill("Day and night", ui.builtinWp == 1) { a.toggle("wallpaper_builtin_1") }
            Pill("Dusk", ui.builtinWp == 2) { a.toggle("wallpaper_builtin_2") }
            Pill("Daylight", ui.builtinWp == 3) { a.toggle("wallpaper_builtin_3") }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TOPICS.forEach { t -> Pill(t, t == query) { typed = ""; query = t } }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val r = results
            when {
                r == null -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Od.Accent)
                    Spacer(Modifier.height(14.dp))
                    T("Searching the web for \"$query\"…", 16.sp, Od.Dim)
                }
                failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.CloudOff, null, tint = Od.Dim, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(12.dp))
                    T("Nothing found. Check the car's internet connection, or try another word", 16.sp, Od.Dim)
                }
                else -> LazyVerticalGrid(
                    GridCells.Adaptive(280.dp), Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(r, key = { it.full }) { p -> Thumb(p) { a.wallpaper(p) } }
                }
            }
        }
        T("Free pictures from Wikimedia Commons. Each belongs to its author", 12.sp, Od.Faint, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Thumb(p: WebPicture, onClick: () -> Unit) {
    var img by remember(p.thumb) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(p.thumb) { img = withContext(Dispatchers.IO) { Wallpapers.thumb(p.thumb)?.asImageBitmap() } }
    val shape = RoundedCornerShape(Od.Radius - 8.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Od.CardHi).clickable(onClick = onClick)) {
        img?.let { Image(it, p.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .6f))))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column {
                T(p.title, 14.sp, Color.White, FontWeight.Medium)
                p.author?.let { T(it, 11.sp, Color.White.copy(alpha = .7f)) }
            }
        }
    }
}
