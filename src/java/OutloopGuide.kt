package com.v2ray.ang.outloop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.v2ray.ang.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Täze ulanyja öwrediji. Wait: birikmegine garaşylýar, ekranda hiç zat görkezilmeýär. */
internal enum class Guide { None, Hello, Copy, Plus, Paste, Submit, Connect, Wait, Refresh }

private const val INTRO_SECONDS = 5f

internal fun part(time: Float, start: Float, length: Float): Float =
    ((time - start) / length).coerceIn(0f, 1f)

internal fun smooth(x: Float): Float =
    if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f

internal fun settle(x: Float): Float = 1f - (1f - x).pow(3)

// ---------- 1-nji sahypa: Hoş geldiňiz ----------

@Composable
internal fun HelloPage(t: OutloopText, onLanguage: () -> Unit, onShow: () -> Unit, onSkip: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        clock.animateTo(INTRO_SECONDS, tween((INTRO_SECONDS * 1000).toInt(), easing = LinearEasing))
    }
    val time = clock.value

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(60.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextTap(t.otherLanguage, onLanguage)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IntroRing(time, Modifier.size(200.dp))
            Spacer(Modifier.height(24.dp))
            Rise(part(time, 3.7f, 0.6f)) { Text(t.welcome, style = Body, fontWeight = FontWeight.Medium) }
            Rise(part(time, 4f, 0.6f)) { Text(t.question, style = Body, color = Mute) }
        }
        Rise(part(time, 4.4f, 0.6f)) {
            Column(Modifier.fillMaxWidth()) {
                MainButton(t.show, icon = R.drawable.ic_play_24dp, onClick = onShow)
                Spacer(Modifier.height(16.dp))
                FrameButton(t.know, onSkip)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
internal fun Rise(progress: Float, content: @Composable () -> Unit) {
    val shown = settle(progress)
    Box(
        Modifier
            .alpha(shown)
            .offset { IntOffset(0, ((1f - shown) * 14.dp.toPx()).roundToInt()) }
    ) { content() }
}

/** Nokat aýlanyp halkany çyzýar, soň açyk ýerden daşary bökýär. Ölçegi baş ekranyň halkasy bilen deň. */
@Composable
private fun IntroRing(time: Float, modifier: Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 52f
        val radius = 19f * unit
        val middle = Offset(size.width / 2f, size.height / 2f + 2f * unit)
        fun onRing(degrees: Float): Offset {
            val angle = degrees * PI.toFloat() / 180f
            return Offset(middle.x + radius * cos(angle), middle.y + radius * sin(angle))
        }

        val first = onRing(RING_START)
        val last = onRing(RING_START + RING_SWEEP)
        val top = Offset(middle.x, middle.y - 21f * unit)
        val drawn = smooth(part(time, 1.2f, 1.9f))

        if (drawn > 0f) {
            drawArc(
                color = Ink,
                startAngle = RING_START,
                sweepAngle = RING_SWEEP * drawn,
                useCenter = false,
                topLeft = Offset(middle.x - radius, middle.y - radius),
                size = Size(radius * 2f, radius * 2f),
                style = Stroke(width = 2f * unit, cap = StrokeCap.Round),
            )
        }

        val wave = part(time, 3.6f, 1.1f)
        if (wave > 0f && wave < 1f) {
            drawCircle(
                color = Live,
                radius = (3f + 22f * wave) * unit,
                center = top,
                alpha = 0.8f * (1f - wave),
                style = Stroke(width = 0.6f * unit),
            )
        }

        val dot = when {
            time < 1.2f -> {
                val go = smooth(part(time, 0.6f, 0.6f))
                Offset(middle.x + (first.x - middle.x) * go, middle.y + (first.y - middle.y) * go)
            }

            time < 3.1f -> onRing(RING_START + RING_SWEEP * drawn)

            else -> {
                val go = settle(part(time, 3.1f, 0.6f))
                Offset(
                    last.x + (top.x - last.x) * go,
                    last.y + (top.y - last.y) * go - 3f * unit * sin(PI.toFloat() * go),
                )
            }
        }
        val swell = 1f + 0.35f * sin(PI.toFloat() * part(time, 3.5f, 0.5f))
        drawCircle(Live, radius = 2.2f * unit * settle(part(time, 0f, 0.5f)) * swell, center = dot)
    }
}

// ---------- 2-nji sahypa: kody kopyalamak ----------

@Composable
internal fun CopyPage(t: OutloopText, onDone: () -> Unit, onSkip: () -> Unit) {
    val move = remember { Animatable(0f) }
    LaunchedEffect(Unit) { move.animateTo(1f, tween(1_100, delayMillis = 200, easing = FastOutSlowInEasing)) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(60.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("1 / 4", style = Body, color = Mute)
            TextTap(t.skip, onSkip)
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(Modifier.size(120.dp)) {
                val unit = size.minDimension / 48f
                val line = Stroke(width = 1.5f * unit, cap = StrokeCap.Round)
                val sheet = Size(22f * unit, 27f * unit)
                val corner = CornerRadius(5f * unit, 5f * unit)
                drawRoundRect(Idle, Offset(9f * unit, 6f * unit), sheet, corner, style = line)
                val back = (1f - move.value) * -8f * unit
                val x = 17f * unit + back
                val y = 14f * unit + back
                drawRoundRect(Back, Offset(x, y), sheet, corner, alpha = move.value)
                drawRoundRect(Live, Offset(x, y), sheet, corner, alpha = move.value, style = line)
                listOf(10f, 10f, 5f).forEachIndexed { index, width ->
                    val row = y + (9f + index * 6f) * unit
                    drawLine(
                        color = Live,
                        start = Offset(x + 6f * unit, row),
                        end = Offset(x + (6f + width) * unit, row),
                        strokeWidth = 1.5f * unit,
                        cap = StrokeCap.Round,
                        alpha = move.value,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(t.copyTitle, style = Body, fontWeight = FontWeight.Medium)
            Text(t.copyText, style = Body, color = Mute, textAlign = TextAlign.Center)
        }
        MainButton(t.copied, onClick = onDone)
        Spacer(Modifier.height(20.dp))
    }
}

// ---------- Strelkaly görkeziji ----------

/**
 * Ekrany garaldýar, diňe [target] açyk galýar. Basyş hem diňe şol ýerde kabul edilýär.
 * [above]: strelka ýokardan aşak görkezýär. [halo]: töwereginde ýanyp-öçýän çyzyk.
 */
@Composable
internal fun Pointer(
    target: Rect,
    step: String,
    text: String,
    above: Boolean,
    round: Boolean,
    halo: Boolean,
    onHit: () -> Unit,
) {
    val hit by rememberUpdatedState(onHit)
    val area by rememberUpdatedState(target)
    val spot by animateRectAsState(target, tween(450, easing = FastOutSlowInEasing), label = "spot")
    val loop = rememberInfiniteTransition(label = "guide")
    val bob by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(550, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val wave by loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_500, easing = LinearEasing), RepeatMode.Restart),
        label = "wave",
    )

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { point -> if (area.inflate(8.dp.toPx()).contains(point)) hit() }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = text
                onClick(label = text) {
                    hit()
                    true
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val hole = if (round) spot else spot.inflate(5.dp.toPx())
            val corner = if (round) hole.width / 2f else 18.dp.toPx()
            val shade = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                addRoundRect(RoundRect(hole, CornerRadius(corner, corner)))
            }
            drawPath(shade, Color(0xD10C0D0F))

            if (halo) {
                val grow = wave * 9.dp.toPx()
                val edge = hole.inflate(grow)
                drawRoundRect(
                    color = Live,
                    topLeft = edge.topLeft,
                    size = edge.size,
                    cornerRadius = CornerRadius(corner + grow, corner + grow),
                    alpha = 0.8f * (1f - wave),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            val width = 44.dp.toPx()
            val height = 60.dp.toPx()
            val shift = bob * 8.dp.toPx()
            val left = (spot.center.x - width / 2f).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
            val top = if (above) spot.top - 78.dp.toPx() + shift else spot.bottom + 28.dp.toPx() - shift
            withTransform({
                translate(left, top)
                if (above) rotate(180f, Offset(width / 2f, height / 2f))
            }) {
                val p = 1.dp.toPx()
                val arrow = Path().apply {
                    moveTo(31f * p, 56f * p)
                    cubicTo(16f * p, 46f * p, 14f * p, 26f * p, 22f * p, 6f * p)
                    moveTo(11f * p, 16f * p)
                    lineTo(22f * p, 5f * p)
                    lineTo(31f * p, 18f * p)
                }
                drawPath(
                    path = arrow,
                    color = Live,
                    style = Stroke(width = 2.6f * p, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        Column(
            modifier = Modifier
                .offset {
                    val y = if (above) spot.top - 128.dp.toPx() else spot.bottom + 100.dp.toPx()
                    IntOffset(0, y.roundToInt())
                }
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(step, style = Body, color = Mute)
            Text(text, style = Body, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    }
}
