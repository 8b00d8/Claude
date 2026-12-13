package io.github.opendrive.launcher.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.camera.CameraPreview
import io.github.opendrive.launcher.vehicle.Ctl
import io.github.opendrive.launcher.vehicle.VehicleState
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Rear camera settings the reverse screen needs. */
data class CamUi(val id: String? = null, val permission: Boolean = false, val mirror: Boolean = false)

// ---------------------------------------------------------------- welcome

/**
 * Shown when the car starts: the theme's own speedometer sweeps up and back like a real dashboard,
 * with a greeting and the car's charge. Tap to skip.
 */
@Composable
fun WelcomeScreen(car: VehicleState, onDone: () -> Unit) {
    val s = C.skin
    val bd = LocalBackdrop.current
    var sweep by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "welcome")
    LaunchedEffect(Unit) {
        shown = true
        delay(400); sweep = 180f
        delay(900); sweep = 0f
        delay(1800); onDone()
    }
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = stringResource(
        when {
            hour < 12 -> R.string.welcome_morning
            hour < 18 -> R.string.welcome_afternoon
            else -> R.string.welcome_evening
        }
    )
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(s.bg)
            .drawBehind { bd?.let { drawImage(it.sharp, filterQuality = FilterQuality.Low) } }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth > maxHeight
        val gaugeSide = (min(maxWidth.value, maxHeight.value) * .62f).dp
        val gauge = @Composable {
            Panel(Modifier.size(gaugeSide), padding = 24.dp) {
                SpeedGauge(sweep, stringResource(R.string.speed_unit), Modifier.fillMaxSize())
            }
        }
        val text = @Composable {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally) {
                Label(greeting)
                Text(
                    C.label("OpenDrive"),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp, lineHeight = 66.sp, shadow = C.shadow()),
                    color = s.ink,
                )
                Text(stringResource(R.string.welcome_ready), style = MaterialTheme.typography.titleLarge, color = s.acc)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    car.batteryPct?.let { Pill("${it.toInt()}%", color = s.ink) }
                    car.totalRangeKm?.let { Pill("$it ${stringResource(R.string.km)}", color = s.ink) }
                    car.outsideTempC?.let { Pill("${it.toInt()}°", color = s.ink) }
                }
            }
        }
        if (wide) {
            Row(Modifier.alpha(alpha), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(56.dp)) {
                gauge(); text()
            }
        } else {
            Column(Modifier.alpha(alpha), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(40.dp)) {
                gauge(); text()
            }
        }
    }
}

// ---------------------------------------------------------------- doors

private val OPENING_NAMES = mapOf(
    Ctl.DOOR_FL to R.string.door_fl, Ctl.DOOR_FR to R.string.door_fr,
    Ctl.DOOR_RL to R.string.door_rl, Ctl.DOOR_RR to R.string.door_rr,
    Ctl.TRUNK to R.string.door_trunk, Ctl.HOOD to R.string.door_hood,
)

/** A picture of the car from above with the open doors, boot or bonnet swung open. */
@Composable
fun DoorScreen(car: VehicleState, onClose: () -> Unit) {
    val s = C.skin
    val open = Ctl.openings.filter { car[it] == 1 }
    val moving = (car.speedKmh ?: 0f) >= 3f
    val tone = if (moving) s.warm else s.acc
    Box(
        Modifier
            .fillMaxSize()
            .background(s.bg.copy(alpha = .86f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Panel(Modifier.fillMaxWidth(.78f).widthIn(max = 820.dp).heightIn(min = 360.dp, max = 460.dp), padding = 28.dp) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                DoorCar(car, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Ic.Warn, null, Modifier.size(40.dp), tint = tone)
                    Text(
                        C.label(stringResource(if (moving) R.string.door_title_moving else R.string.door_title)),
                        style = MaterialTheme.typography.headlineMedium, color = if (moving) s.warm else s.ink,
                    )
                    open.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(s.warm))
                            Spacer(Modifier.width(12.dp))
                            Text(stringResource(OPENING_NAMES.getValue(c)), style = MaterialTheme.typography.titleMedium, color = s.ink)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val close = stringResource(R.string.close)
                    Box(
                        Modifier
                            .clip(BtnShape)
                            .background(s.acc)
                            .clickable(onClick = onClose)
                            .semantics { contentDescription = close }
                            .padding(horizontal = 30.dp, vertical = 14.dp),
                    ) { Text(C.label(close), style = MaterialTheme.typography.labelLarge, color = s.on) }
                }
            }
        }
    }
}

@Composable
private fun DoorCar(car: VehicleState, modifier: Modifier) {
    val t = Ctl.openings.map { c ->
        animateFloatAsState(
            if (car[c] == 1) 1f else 0f,
            spring(dampingRatio = .55f, stiffness = Spring.StiffnessLow), label = c.name,
        ).value
    }
    // openings order: DOOR_FL, DOOR_FR, DOOR_RL, DOOR_RR, TRUNK, HOOD
    Box(modifier, contentAlignment = Alignment.Center) {
        SealTopView(
            Modifier.fillMaxHeight(.94f),
            doors = listOf(t[0], t[1], t[2], t[3]), trunk = t[4], hood = t[5], tone = C.skin.warm,
        )
    }
}

/**
 * The white BYD Seal 05 seen from above (drawings in res/drawable/car_*.xml, made by tools/carmodel.py).
 * [doors] = front left, front right, rear left, rear right, each 0 (shut) .. 1 (open 60°).
 */
@Composable
fun SealTopView(modifier: Modifier, doors: List<Float> = listOf(0f, 0f, 0f, 0f), trunk: Float = 0f, hood: Float = 0f, tone: Color = C.skin.warm) {
    // hinge points in the drawing's 400 x 1000 grid
    val parts = listOf(
        Triple(R.drawable.car_door_fl, Offset(21f, 330f), 1f),
        Triple(R.drawable.car_door_fr, Offset(379f, 330f), -1f),
        Triple(R.drawable.car_door_rl, Offset(24f, 562f), 1f),
        Triple(R.drawable.car_door_rr, Offset(376f, 562f), -1f),
    )
    Box(modifier.aspectRatio(.4f).drawBehind {
        // soft shadow under the car
        drawRoundRect(Color.Black.copy(alpha = .28f), Offset(size.width * .02f, size.height * .015f), Size(size.width * .96f, size.height * .985f), CornerRadius(size.width * .3f))
    }) {
        Image(painterResource(R.drawable.car_body), null, Modifier.fillMaxSize())
        parts.forEachIndexed { i, (res, hinge, dir) ->
            Image(
                painterResource(res), null,
                Modifier.fillMaxSize().graphicsLayer {
                    transformOrigin = TransformOrigin(hinge.x / 400f, hinge.y / 1000f)
                    rotationZ = dir * 60f * doors[i]
                },
            )
        }
        if (hood > .01f) Image(painterResource(R.drawable.car_hood), null, Modifier.fillMaxSize().alpha(.6f * hood), colorFilter = ColorFilter.tint(tone))
        if (trunk > .01f) Image(painterResource(R.drawable.car_trunk), null, Modifier.fillMaxSize().alpha(.6f * trunk), colorFilter = ColorFilter.tint(tone))
    }
}

// ---------------------------------------------------------------- reverse

/** Full-screen rear camera with guide lines and parking sensors, while the car is in R. */
@Composable
fun ReverseScreen(car: VehicleState, cam: CamUi, a: Actions, onClose: () -> Unit) {
    val s = C.skin
    val bd = LocalBackdrop.current
    var error by remember(cam.id) { mutableStateOf<String?>(null) }
    val live = cam.permission && cam.id != null && error == null
    Box(
        Modifier
            .fillMaxSize()
            .background(if (live) Color.Black else s.bg)
            .drawBehind { if (!live) bd?.let { drawImage(it.sharp, filterQuality = FilterQuality.Low) } }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        when {
            !cam.permission -> CamMessage(stringResource(R.string.rev_no_permission), stringResource(R.string.rev_allow)) { a.fix("camera") }
            cam.id == null -> CamMessage(stringResource(R.string.rev_no_camera))
            error != null -> CamMessage(stringResource(R.string.rev_failed, error ?: ""))
            else -> {
                CameraPreview(
                    cam.id,
                    Modifier.fillMaxSize().graphicsLayer { if (cam.mirror) scaleX = -1f },
                ) { error = it }
                GuideLines(Modifier.fillMaxSize())
            }
        }
        // what this screen is
        Panel(Modifier.align(Alignment.TopStart).systemBarsPadding().padding(20.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(C.Small).background(s.acc), contentAlignment = Alignment.Center) {
                    Text("R", style = MaterialTheme.typography.headlineMedium, color = s.on, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(C.label(stringResource(R.string.rev_title)), style = MaterialTheme.typography.titleMedium, color = s.ink)
                    Label(stringResource(R.string.rev_check))
                }
            }
        }
        // parking sensors, when the car reports them
        val radars = Ctl.radars.map { car[it] }
        if (radars.any { it != null }) {
            Panel(Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(20.dp).size(260.dp, 340.dp), padding = 16.dp) {
                Column {
                    Label(stringResource(R.string.rev_sensors))
                    Sensors(radars, Modifier.weight(1f).fillMaxWidth())
                    val near = radars.filterNotNull().filter { it > 0 }.minOrNull()
                    Text(
                        near?.let { "$it cm" } ?: "—", Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleLarge, color = s.ink, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).systemBarsPadding().padding(24.dp)) {
            RoundButton(Ic.Close, stringResource(R.string.close), onClose, size = 64.dp)
        }
    }
}

@Composable
private fun BoxScope.CamMessage(text: String, button: String? = null, onClick: () -> Unit = {}) {
    Panel(Modifier.align(Alignment.Center).widthIn(max = 560.dp).padding(24.dp), padding = 28.dp) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Icon(Ic.Car, null, Modifier.size(48.dp), tint = C.Accent)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = C.Text, textAlign = TextAlign.Center)
            if (button != null) Pill(button, Modifier.clickable(onClick = onClick), C.OnAccent, C.Accent)
        }
    }
}

/** Standard red / yellow / green distance lines, the same in every theme so they are easy to read. */
@Composable
private fun GuideLines(modifier: Modifier) {
    Canvas(modifier) {
        val bottom = size.height
        val horizon = size.height * .42f
        val nearHalf = size.width * .31f
        val farHalf = size.width * .11f
        val cx = size.width / 2
        val bands = listOf(Color(0xFFFF3B30), Color(0xFFFFCC00), Color(0xFF34C759))
        fun edge(f: Float, side: Float) = Offset(cx + side * (nearHalf + (farHalf - nearHalf) * f), bottom + (horizon - bottom) * f)
        val stops = listOf(0f, .33f, .66f, 1f)
        for (side in listOf(-1f, 1f)) {
            for (i in 0..2) {
                val p0 = edge(stops[i], side)
                val p1 = edge(stops[i + 1], side)
                drawLine(Color.Black.copy(alpha = .35f), p0, p1, 9.dp.toPx(), StrokeCap.Round)
                drawLine(bands[i], p0, p1, 5.dp.toPx(), StrokeCap.Round)
                val tick = edge(stops[i + 1], side)
                drawLine(bands[min(i + 1, 2)], tick, Offset(tick.x - side * 26.dp.toPx(), tick.y), 4.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

private fun sensorColor(cm: Int?, s: Skin): Color = when {
    cm == null || cm <= 0 -> s.ink.copy(alpha = .15f)
    cm <= 40 -> Color(0xFFFF3B30)
    cm <= 80 -> Color(0xFFFF9500)
    cm <= 150 -> Color(0xFFFFCC00)
    else -> s.ok
}

@Composable
private fun Sensors(values: List<Int?>, modifier: Modifier) {
    val s = C.skin
    BoxWithConstraints(modifier) {
        val carH = maxHeight * .52f
        SealTopView(Modifier.align(Alignment.TopCenter).height(carH))
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, carH.toPx() * .97f)
            for (ring in 0..2) {
                val r = carH.toPx() * (.16f + ring * .14f)
                values.forEachIndexed { i, v ->
                    val start = 150f - i * 30f - 28f
                    drawArc(
                        sensorColor(v, s).copy(alpha = if (ring == 0) 1f else .55f - ring * .15f),
                        startAngle = start, sweepAngle = 26f, useCenter = false,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2),
                        style = Stroke(9.dp.toPx() - ring * 2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}
