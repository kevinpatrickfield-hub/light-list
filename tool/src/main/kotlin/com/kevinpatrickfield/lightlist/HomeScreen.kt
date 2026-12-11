package com.kevinpatrickfield.lightlist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.thelightphone.lp3Keyboard.ui.KeyboardOptions
import com.thelightphone.lp3Keyboard.ui.LayoutOptions
import com.thelightphone.lp3Keyboard.ui.viewmodel.EnQwertyLp3KeyboardViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.Lp3KeyboardViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.TextFieldKeyboardCallback
import com.thelightphone.lp3Keyboard.ui.viewmodel.defaultEmojis
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeController
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.designVerticalPxToSp
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.keyboard.LightEmbeddedLp3Keyboard
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.format.DateTimeFormatter

/** Shown on the "?" pages and in the test settings. Keep in step with versionName in lighttool.toml. */
private const val APP_VERSION = "0.8"

/** the hold that begins a journey: one slow circle, so it's clear that completing it starts something */
private const val BEGIN_HOLD_MS = 6000

/** the hold on a box that starts its 5 minutes (or empties or unchecks it): the same as a sit's hold in referent */
private const val HOLD_MS = 3000

/** a press shorter than this is a tap */
private const val TAP_MS = 400L

/** the hold that begins another journey from the report */
private const val AGAIN_HOLD_MS = 3000

/** the hidden test menu opens by holding the "?" this long */
private const val TEST_HOLD_MS = 15_000L

/** how many dots wide the opening's wave of light is */
private const val WAVE = 3.2f

/** a dot's place in the wave: 0 before it arrives, 1 once it has, eased in between */
private fun waveAt(front: Float, i: Int): Float {
    val x = ((front - i) / WAVE).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** the day dots: their size and the space between their centres */
private val DOT = 18.dp
private val DOT_STEP = 33.dp

/** where the row of days sits while the list is showing: the centre of its dots, from the top */
private val TOP_ROW = 32.dp

@InitialScreen
class HomeScreen(sealedActivity: SealedLightActivity) :
    LightScreen<Unit, ListViewModel>(sealedActivity) {

    private val vib = sealedActivity.vibrator

    override val viewModelClass: Class<ListViewModel>
        get() = ListViewModel::class.java

    override fun createViewModel(): ListViewModel =
        ListViewModel(File(lightContext.filesDir, "light-list.json"), vib)

    @Composable
    override fun Content() {
        val themeColors by LightThemeController.colors.collectAsState()
        val version by viewModel.version.collectAsState()
        val editing by viewModel.editing.collectAsState()
        val testMenu by viewModel.testMenu.collectAsState()
        val howTo by viewModel.howTo.collectAsState()
        val j = viewModel.journal

        LightTheme(colors = themeColors) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(LightThemeTokens.colors.background)
            ) {
                when {
                    j.closed -> ReviewView(viewModel, version)
                    j.start == null -> BeginView(viewModel, version)
                    else -> DayView(viewModel, version)
                }
                if (!j.closed) {
                    // how it works: a plain question mark in the bottom-left corner; white until the pages have been seen once
                    val fresh = j.start == null && !j.seenHow
                    // a tap opens the pages; holding it for 15 seconds opens the test menu
                    val qScope = rememberCoroutineScope()
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 2.dp, start = 4.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(onPress = {
                                    var opened = false
                                    val job = qScope.launch {
                                        delay(TEST_HOLD_MS)
                                        opened = true
                                        viewModel.openTestMenu()
                                    }
                                    val up = tryAwaitRelease()
                                    job.cancel()
                                    if (up && !opened) viewModel.openHowTo()
                                })
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LightText(text = "?", variant = LightTextVariant.Heading, color = if (fresh) LightThemeTokens.colors.content else infoGrey())
                    }
                }
                // the name, bottom right, across from the "?": on the screens with the stone, so light-list is
                // never mistaken for referent. A tap hides it; a tap on the same corner brings it back.
                val stoneShown = !j.closed && (j.start == null || j.completeToday() || j.todayList().all { it.text.isBlank() })
                if (stoneShown) {
                    val nameAlpha by animateFloatAsState(
                        targetValue = if (j.nameHidden) 0f else 1f,
                        animationSpec = tween(900),
                        label = "name",
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 2.dp, end = 4.dp)
                            .lightClickable(hapticsEnabled = false) { viewModel.toggleName() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        LightText(
                            text = "referent · begin",
                            variant = LightTextVariant.Detail,
                            color = infoGrey(),
                            modifier = Modifier.alpha(nameAlpha),
                        )
                    }
                }
                val e = editing
                if (e != null) key(e) { WriteView(viewModel, vib, e) }
                if (howTo) HowView(viewModel)
                if (testMenu) TestMenu(viewModel, version)
            }
        }
    }
}

/* ---------------- the row of days ---------------- */

/**
 * The days of the journey in one row. A complete day is a white dot; any other day is an open grey
 * circle, and today's circle is white. [alphas] fades each dot (the opening's wave); [todayFill] grows
 * today's white in when its fifth thing is done; [whiteFirst] turns day 1's outline white.
 */
@Composable
private fun DaysRow(
    complete: List<Boolean>,
    today: Int,
    modifier: Modifier = Modifier,
    alphas: List<Float>? = null,
    todayFill: Float = 1f,
    whiteFirst: Float = 0f,
) {
    val c = LightThemeTokens.colors
    val grey = c.contentSecondary
    Canvas(modifier.width(DOT_STEP * (DAYS - 1) + DOT + 4.dp).height(DOT + 4.dp)) {
        val step = DOT_STEP.toPx()
        val r = DOT.toPx() / 2
        val stroke = 1.5.dp.toPx()
        val x0 = size.width / 2 - step * (DAYS - 1) / 2
        val y = size.height / 2
        for (i in 0 until DAYS) {
            val a = alphas?.getOrNull(i) ?: 1f
            if (a <= 0f) continue
            val o = Offset(x0 + step * i, y)
            if (i == today) {
                drawCircle(c.content.copy(alpha = a), r - stroke / 2, o, style = Stroke(stroke))
                if (complete[i] && todayFill > 0f) drawCircle(c.content.copy(alpha = a), r * todayFill, o)
            } else if (complete[i]) {
                drawCircle(c.content.copy(alpha = a), r, o)
            } else {
                drawCircle(grey.copy(alpha = a), r - stroke / 2, o, style = Stroke(stroke))
                if (i == 0 && whiteFirst > 0f) drawCircle(c.content.copy(alpha = a * whiteFirst), r - stroke / 2, o, style = Stroke(stroke))
            }
        }
    }
}

/* ---------------- the referent stone: shown only when a day is complete ---------------- */

/** referent's symbol: the stone's outline, in a 700 x 950 design space */
private const val STONE_PATH =
    "M350 8C258 8 196 18 160 40C104 78 22 196 6 300C0 342 12 386 30 432C82 566 196 774 268 900" +
        "C302 952 398 952 432 900C504 774 618 566 670 432C688 386 700 342 694 300C678 196 596 78 540 40" +
        "C504 18 442 8 350 8Z"

private val STONE_W = 100.dp

/** the stone's height, from its width */
private val STONE_H = STONE_W * 950f / 700f

/** the stone sits in the middle of the screen; before a journey, the days fade in beneath it */
private fun stoneY(mid: Dp) = mid
private fun restY(mid: Dp) = stoneY(mid) + STONE_H / 2 + 44.dp

/**
 * The stone, drawn in one thin white line. Its window is white on a complete day ([windowWhite]) and grey otherwise;
 * [fill] (0..1) fills the window with light (a complete day); [hold] (0..1) draws a bold ring just inside the window.
 */
@Composable
private fun Stone(modifier: Modifier = Modifier, windowWhite: Boolean = true, fill: Float = 0f, hold: Float = 0f, holdAlpha: Float = 1f) {
    val c = LightThemeTokens.colors
    val base = remember { PathParser().parsePathString(STONE_PATH).toPath() }
    Canvas(modifier.width(STONE_W).height(STONE_W * 950f / 700f)) {
        val w = 1.5.dp.toPx()
        val k = size.width / 700f
        val outline = Path().apply { addPath(base) }
        outline.transform(Matrix().apply { scale(k, k) })
        drawPath(outline, c.content, style = Stroke(w))
        val wc = Offset(350f * k, 370f * k)
        val r = 128f * k
        drawCircle(if (windowWhite) c.content else c.contentSecondary, r - w / 2, wc, style = Stroke(w))
        // the light sits just inside the window's outline, leaving a thin dark ring, as in referent
        if (fill > 0f) drawCircle(c.content.copy(alpha = fill), (r - 4.dp.toPx()) * (0.6f + 0.4f * fill), wc)
        if (hold > 0f) {
            val hw = 2.5.dp.toPx()
            drawArc(
                color = c.content.copy(alpha = holdAlpha),
                startAngle = -90f,
                sweepAngle = 360f * hold,
                useCenter = false,
                topLeft = Offset(wc.x - r + hw / 2, wc.y - r + hw / 2),
                size = Size(2 * r - hw, 2 * r - hw),
                style = Stroke(hw),
            )
        }
    }
}

/* ---------------- the opening: hold the stone to begin a journey ---------------- */

@Composable
private fun BeginView(vm: ListViewModel, version: Int) {
    val hold = remember { Animatable(0f) }
    val ringOut = remember { Animatable(1f) }
    val wave = remember { Animatable(0f) }
    val first = remember { Animatable(0f) }
    val stoneOut = remember { Animatable(1f) }
    val rise = remember { Animatable(0f) }
    var starting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(version) {
                detectTapGestures(
                    onPress = {
                        // before the "?" pages have been seen, nothing responds: the white "?" is the way in
                        if (starting || !vm.journal.seenHow) return@detectTapGestures
                        val job = scope.launch {
                            hold.snapTo(0f)
                            hold.animateTo(1f, tween(BEGIN_HOLD_MS, easing = LinearEasing))
                            starting = true
                            // runs on its own, so letting go doesn't stop it
                            scope.launch {
                                // the 10 days fade in beneath the stone, a slow wave from day 1, while the ring stays bold;
                                // day 1 opens white and the ring fades; then the days rise to the top. The stone stays:
                                // it is where each day begins (a tap on it opens the writing)
                                wave.animateTo(DAYS + WAVE - 1f, tween(3400, easing = LinearEasing))
                                delay(200)
                                launch { ringOut.animateTo(0f, tween(1400)) }
                                first.animateTo(1f, tween(900))
                                delay(900)
                                delay(300)
                                rise.animateTo(1f, tween(1700, easing = FastOutSlowInEasing))
                                vm.beginJourney()
                            }
                        }
                        tryAwaitRelease()
                        job.cancel()
                        if (!starting) scope.launch { hold.animateTo(0f, tween(300)) }
                    },
                )
            },
    ) {
        val mid = maxHeight / 2
        val cy = restY(mid) + (TOP_ROW - restY(mid)) * rise.value
        if (stoneOut.value > 0f) {
            Stone(
                windowWhite = false,
                hold = hold.value,
                holdAlpha = if (starting) ringOut.value else 1f,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = stoneY(mid) - STONE_H / 2)
                    .alpha(stoneOut.value),
            )
        }
        if (wave.value > 0f) {
            DaysRow(
                complete = List(DAYS) { false },
                today = -1,
                alphas = List(DAYS) { waveAt(wave.value, it) },
                whiteFirst = first.value,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = cy - (DOT + 4.dp) / 2),
            )
        }
    }
}

/* ---------------- the day: the days along the top; the stone, or today's 5 things ---------------- */

@Composable
private fun DayView(vm: ListViewModel, version: Int) {
    val j = vm.journal
    val c = LightThemeTokens.colors
    val today = j.dayIndex()
    val list = j.todayList()
    val complete = j.completeToday()
    val empty = list.all { it.text.isBlank() }
    val running by vm.running.collectAsState()
    LaunchedEffect(Unit) { vm.beganShown() }

    // each day begins with the stone in the middle: a tap on it opens the writing. Once the 5 are written the stone
    // gives way to the list. When the fifth is checked, the list fades, the stone returns and its window fills with
    // light, and today's dot fills in.
    val showStone = complete || empty
    val listAlpha by animateFloatAsState(if (showStone) 0f else 1f, tween(1400), label = "list")
    val stoneAlpha by animateFloatAsState(
        if (showStone) 1f else 0f,
        tween(1400, delayMillis = if (complete) 1300 else 0),
        label = "stone",
    )
    val light = remember { Animatable(if (complete) 1f else 0f) }
    val todayFill = remember { Animatable(if (complete) 1f else 0f) }
    LaunchedEffect(complete, today) {
        if (complete && light.value < 1f) {
            delay(2900)
            light.animateTo(1f, tween(2400, easing = FastOutSlowInEasing))
            todayFill.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        } else if (!complete) {
            light.snapTo(0f)
            todayFill.snapTo(0f)
        }
    }

    // the running box fills from the bottom over the 5 minutes
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running != null) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val progress = j.run?.let { ((now - it.startMs).toFloat() / vm.timerMillis).coerceIn(0f, 1f) } ?: 0f

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .then(if (running != null) Modifier.keepScreenOn() else Modifier),
    ) {
        val mid = maxHeight / 2
        DaysRow(
            complete = List(DAYS) { j.completeAt(it) },
            today = today,
            todayFill = todayFill.value,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = TOP_ROW - (DOT + 4.dp) / 2),
        )
        if (stoneAlpha > 0f) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = stoneY(mid) - STONE_H / 2 - 12.dp)
                    .alpha(stoneAlpha)
                    .lightClickable(enabled = empty && !complete) { vm.edit(0) }
                    .padding(12.dp),
            ) {
                Stone(windowWhite = complete, fill = light.value)
            }
        }
        if (listAlpha > 0f) {
            val firstEmpty = list.indexOfFirst { it.text.isBlank() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 62.dp, start = 8.dp, end = 12.dp)
                    .alpha(listAlpha),
            ) {
                list.forEachIndexed { i, item ->
                    ItemRow(
                        vm = vm,
                        i = i,
                        text = item.text,
                        done = item.done,
                        written = j.allWritten(list),
                        running = running,
                        progress = if (running == i) progress else 0f,
                        empty = i == firstEmpty,
                    )
                }
            }
        }
        if (vm.shortTimers) {
            LightText(
                text = "short timers",
                variant = LightTextVariant.Micro,
                lighten = true,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 14.dp),
            )
        }
    }
}

/**
 * One of the day's 5. The box does it all: a 3-second hold starts 5 minutes (a bold line draws round the box as it's
 * held) and the box fills slowly from the bottom, then checks itself with a beep. A tap while it fills checks it at
 * once; a hold while it fills empties it (interrupted: the line unwinds), and a hold on a checked box unchecks it.
 * The line's words and check come as plain values, not as the Item itself: the Item is changed in place, so Compose
 * would see the same object and skip redrawing the row (the bug in v0.6, where written lines didn't appear).
 */
@Composable
private fun ItemRow(vm: ListViewModel, i: Int, text: String, done: Boolean, written: Boolean, running: Int?, progress: Float, empty: Boolean) {
    val c = LightThemeTokens.colors
    val grey = c.contentSecondary
    val hold = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .alpha(if (running != null && running != i) 0.35f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .pointerInput(written, done, running) {
                    detectTapGestures(onPress = {
                        if (!vm.canHold(i)) return@detectTapGestures
                        val pressed = System.currentTimeMillis()
                        var fired = false
                        val job = scope.launch {
                            hold.snapTo(0f)
                            hold.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                            fired = true
                            vm.holdBox(i)
                            hold.snapTo(0f)
                        }
                        val up = tryAwaitRelease()
                        job.cancel()
                        if (!fired) {
                            scope.launch { hold.animateTo(0f, tween(300)) }
                            if (up && System.currentTimeMillis() - pressed < TAP_MS) vm.tapBox(i)
                        }
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(22.dp)) {
                val stroke = 1.5.dp.toPx()
                val corner = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                if (done) {
                    drawRoundRect(c.content, cornerRadius = corner)
                    val p = Path().apply {
                        moveTo(size.width * 0.25f, size.height * 0.52f)
                        lineTo(size.width * 0.43f, size.height * 0.70f)
                        lineTo(size.width * 0.76f, size.height * 0.33f)
                    }
                    drawPath(p, c.background, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                } else {
                    if (running == i) {
                        // the fill rises from the bottom, inside the outline; there's no count of the time
                        val inset = stroke * 1.5f
                        val h = (size.height - inset * 2) * progress
                        if (h > 0f) drawRect(c.content, topLeft = Offset(inset, size.height - inset - h), size = Size(size.width - inset * 2, h))
                    }
                    drawRoundRect(
                        if (running == i) c.content else grey,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = corner,
                        style = Stroke(stroke),
                    )
                }
                // the hold: a bold line draws round the box from the top middle; on a filling box it unwinds instead
                val drawn = if (running == i) (if (hold.value > 0f) 1f - hold.value else 0f) else hold.value
                if (drawn > 0f) {
                    val bw = 2.5.dp.toPx()
                    val l = bw / 2
                    val r = size.width - bw / 2
                    val t = bw / 2
                    val b = size.height - bw / 2
                    val side = r - l
                    val pts = listOf(Offset((l + r) / 2, t), Offset(r, t), Offset(r, b), Offset(l, b), Offset(l, t), Offset((l + r) / 2, t))
                    val lens = listOf(side / 2, side, side, side, side / 2)
                    var left = drawn * side * 4
                    val path = Path().apply { moveTo(pts[0].x, pts[0].y) }
                    for (k in lens.indices) {
                        if (left <= 0f) break
                        val f = (left / lens[k]).coerceAtMost(1f)
                        val a0 = pts[k]
                        val a1 = pts[k + 1]
                        path.lineTo(a0.x + (a1.x - a0.x) * f, a0.y + (a1.y - a0.y) * f)
                        left -= lens[k]
                    }
                    drawPath(path, if (done) grey else c.content, style = Stroke(bw, cap = StrokeCap.Square))
                }
            }
        }
        // the words: a tap writes the line (or changes it, until it's checked or started)
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .lightClickable(hapticsEnabled = false) { vm.edit(i) }
                .padding(start = 6.dp, end = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (text.isNotBlank()) {
                LightText(
                    text = text,
                    variant = LightTextVariant.Paragraph,
                    color = if (done) infoGrey() else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .drawBehind {
                            val y = size.height - 0.5.dp.toPx()
                            drawLine(grey.copy(alpha = if (empty) 0.8f else 0.45f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                        },
                )
            }
        }
    }
}

/* ---------------- writing one line ---------------- */

@Composable
private fun WriteView(vm: ListViewModel, vib: LightVibrator, index: Int) {
    val c = LightThemeTokens.colors
    val b = LightThemeTokens.typography.paragraph
    val style = b.copy(
        color = c.content,
        fontSize = if (b.fontSize.isSp) b.fontSize.value.designVerticalPxToSp() else b.fontSize,
        lineHeight = if (b.lineHeight.isSp) b.lineHeight.value.designVerticalPxToSp() else b.lineHeight,
    )
    val state = rememberTextFieldState(vm.journal.todayList().getOrNull(index)?.text ?: "")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val capsTarget = remember { mutableStateOf<Lp3KeyboardViewModel<*>?>(null) }
    val callback = remember(state) {
        TextFieldKeyboardCallback(
            state = state,
            singleLine = true,
            onReturn = { vm.writeDone(state.text.toString()) },
            onHaptic = { vib.click() },
            onCapsModeChange = { caps -> capsTarget.value?.setCapsMode(caps) },
        )
    }
    val keyboard = remember(callback) {
        EnQwertyLp3KeyboardViewModel<Unit>(
            callback,
            // no letters popping up as keys are pressed
            keyboardOptionsFlow = MutableStateFlow(
                KeyboardOptions(defaultEmojis, displayReturn = true, displayVoice = false, enableKeyAnimation = false, swipeEnabled = false),
            ),
            optionsForLayout = { LayoutOptions(!it.isRootLayout) },
        )
    }
    capsTarget.value = keyboard
    LaunchedEffect(callback) {
        snapshotFlow { state.selection to state.text.toString() }.collect {
            if (state.text.length > ITEM_MAX) state.edit { replace(ITEM_MAX, length, "") }
            callback.updateCapsMode()
        }
    }
    val last = vm.journal.todayList().count { it.text.isBlank() } <= 1 && vm.journal.todayList()[index].text.isBlank()

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        LightTopBar(
            leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, onClick = { vm.writeDone(null) }),
            center = LightTopBarCenter.Text("${index + 1} of $THINGS"),
            modifier = Modifier.padding(bottom = 1f.gridUnitsAsDp()),
        )
        val follow = rememberScrollState()
        LaunchedEffect(Unit) {
            snapshotFlow { follow.maxValue }.collect { follow.scrollTo(it) }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .padding(horizontal = 2f.gridUnitsAsDp())
                .verticalScroll(follow, enabled = false),
            contentAlignment = Alignment.TopStart,
        ) {
            BasicText(
                text = state.text.toString(),
                style = style,
                onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth(),
            )
            layout?.let { l ->
                val pos = state.selection.min.coerceIn(0, l.layoutInput.text.length)
                val rect = l.getCursorRect(pos)
                Box(
                    Modifier
                        .offset { IntOffset(rect.left.toInt(), rect.top.toInt()) }
                        .width(2.dp)
                        .height(with(LocalDensity.current) { rect.height.toDp() })
                        .background(c.content),
                )
            }
        }
        LightEmbeddedLp3Keyboard(
            viewModel = keyboard,
            additionalBottomHeight = 5f.gridUnitsAsDp(),
            bottomBar = {
                LightBottomBar(
                    items = listOf(
                        LightBarButton.Text(text = if (last) "DONE" else "NEXT", onClick = { vm.writeDone(state.text.toString()) }),
                    ),
                )
            },
        )
    }
}

/* ---------------- how it works ---------------- */

@Composable
private fun HowView(vm: ListViewModel) {
    val c = LightThemeTokens.colors
    // pages: how this works (4, one step each) | why this (2). The Light screen is about 360 x 413 dp,
    // so each page holds only what fits, with no scrolling
    val pageTabs = listOf(0, 0, 0, 0, 1, 1)
    var page by remember { mutableStateOf(0) }
    val tab = pageTabs[page]
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .pointerInput(Unit) { detectTapGestures { } }
            .pointerInput(Unit) {
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dx = 0f },
                    onDragEnd = {
                        if (dx < -60f) page = (page + 1).coerceAtMost(pageTabs.size - 1)
                        else if (dx > 60f) page = (page - 1).coerceAtLeast(0)
                    },
                ) { _, d -> dx += d }
            },
    ) {
        LightTopBar(
            leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, onClick = { vm.closeHowTo() }),
        )
        Row(
            Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            listOf("how this works", "why this").forEachIndexed { i, label ->
                LightText(
                    text = label,
                    variant = LightTextVariant.Fine,
                    color = if (tab == i) null else infoGrey(),
                    maxLines = 1,
                    modifier = Modifier
                        .lightClickable { page = pageTabs.indexOf(i) }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
        }
        key(page) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 2f.gridUnitsAsDp(), vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                when (page) {
                    0, 1, 2, 3 -> HowStep(page)
                    4 -> WhyThis(0)
                    else -> WhyThis(1)
                }
            }
        }
        // the pages within this tab: faint dots, the current one white
        val within = pageTabs.indices.filter { pageTabs[it] == tab }
        Row(
            Modifier.align(Alignment.CenterHorizontally).height(14.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (within.size > 1) within.forEach { i ->
                Box(Modifier.size(6.dp).background(if (i == page) c.content else c.contentSecondary.copy(alpha = 0.4f), RoundedCornerShape(3.dp)))
            }
        }
        LightText(
            text = "v$APP_VERSION",
            variant = LightTextVariant.Micro,
            lighten = true,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 6.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun HowStep(i: Int) {
    listOf(
        "1 · Begin" to "Press and hold the stone to start a $DAYS-day journey.",
        "2 · Choose" to "Each morning, touch the stone and write $THINGS simple things to do today.",
        "3 · Start" to "Press and hold a box, and start. It fills over 5 minutes, then beeps and checks itself, " +
            "finished or not. Tap it to check it sooner; hold it to start over.",
        "4 · Complete" to "Check all $THINGS and the stone fills with light. After $DAYS days, you'll see your whole journey.",
    ).drop(i).take(1).forEach { (head, body) ->
        LightText(text = head, variant = LightTextVariant.Subheading, modifier = Modifier.padding(top = 14.dp))
        LightText(text = body, variant = LightTextVariant.Copy, color = infoGrey(), modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun WhyThis(half: Int) {
    if (half == 0) LightText(text = "by design", variant = LightTextVariant.Heading, modifier = Modifier.padding(bottom = 16.dp))
    listOf(
        listOf("$THINGS things" to true, " — a good start to the day." to false),
        listOf("5 minutes" to true, " — beginning is the goal." to false),
        listOf("$DAYS days" to true, " — long enough to change a habit." to false),
        listOf("The goal isn't to finish. It's to choose, and to begin. " to false, "Starting is the practice." to true),
    ).drop(half * 2).take(2).forEach { parts -> Mixed(parts, Modifier.padding(bottom = 18.dp)) }
}

/** a darker grey for the info pages, so white and grey read clearly apart on the Light screen */
@Composable
private fun infoGrey(): Color {
    val c = LightThemeTokens.colors
    return if (c.content == Color.White) Color(0xFF808080) else c.contentSecondary
}

/** one paragraph in the Copy style, bright where it matters and grey elsewhere */
@Composable
private fun Mixed(parts: List<Pair<String, Boolean>>, modifier: Modifier = Modifier) {
    val c = LightThemeTokens.colors
    val b = LightThemeTokens.typography.copy
    val fs = if (b.fontSize.isSp) b.fontSize.value.designVerticalPxToSp() else b.fontSize
    val lh = if (b.lineHeight.isSp) b.lineHeight.value.designVerticalPxToSp() else b.lineHeight
    val ls = if (b.letterSpacing.isSp) b.letterSpacing.value.designVerticalPxToSp() else b.letterSpacing
    val style = b.copy(fontSize = fs, lineHeight = lh, letterSpacing = ls)
    BasicText(
        text = buildAnnotatedString {
            parts.forEach { (t, bright) ->
                withStyle(SpanStyle(color = if (bright) c.content else infoGrey())) { append(t) }
            }
        },
        modifier = modifier,
        style = style,
    )
}

/* ---------------- the journey, at the end ---------------- */

private val dateFmt = DateTimeFormatter.ofPattern("MMM d")

@Composable
private fun ReviewView(vm: ListViewModel, version: Int) {
    val j = vm.journal
    val c = LightThemeTokens.colors
    val start = j.start ?: return
    val hold = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        // every thing of every day: one column a day, filled where it was done
        item {
            Box(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.width(22.dp * DAYS).height(22.dp * THINGS)) {
                    val cell = size.width / DAYS
                    val r = cell * 0.3f
                    val stroke = 1.2.dp.toPx()
                    for (d in 0 until DAYS) {
                        val list = j.dateAt(d)?.let { j.lists[it] }
                        for (k in 0 until THINGS) {
                            val o = Offset(cell * (d + 0.5f), cell * (k + 0.5f))
                            if (list?.getOrNull(k)?.done == true) drawCircle(c.content, r, o)
                            else drawCircle(c.contentSecondary.copy(alpha = 0.6f), r - stroke / 2, o, style = Stroke(stroke))
                        }
                    }
                }
            }
        }
        // below the dots, the master list: every thing that was done, under its day and date in small grey (no times:
        // a thing may have taken more or less than 5 minutes). It scrolls.
        for (d in 0 until DAYS) {
            val date = start.plusDays(d.toLong())
            val list = j.lists[date]?.filter { it.text.isNotBlank() && it.done } ?: continue
            if (list.isEmpty()) continue
            item {
                Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    LightText(text = "day ${d + 1} · ${date.format(dateFmt)}", variant = LightTextVariant.Detail, color = infoGrey(), maxLines = 1)
                    list.forEach { t ->
                        LightText(
                            text = t.text,
                            variant = LightTextVariant.Paragraph,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp, bottom = 40.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .border(1.dp, c.contentSecondary, RoundedCornerShape(22.dp))
                        .drawBehind {
                            drawRect(c.content.copy(alpha = 0.2f), size = Size(size.width * hold.value, size.height))
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onPress = {
                                val job = scope.launch {
                                    hold.snapTo(0f)
                                    hold.animateTo(1f, tween(AGAIN_HOLD_MS, easing = LinearEasing))
                                    vm.beginAnother()
                                }
                                tryAwaitRelease()
                                job.cancel()
                                scope.launch { hold.snapTo(0f) }
                            })
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    LightText(text = "hold to begin another journey", variant = LightTextVariant.Detail)
                }
            }
        }
    }
}

/* ---------------- test settings: hold the "?" for 15 seconds ---------------- */

@Composable
private fun TestMenu(vm: ListViewModel, version: Int) {
    val c = LightThemeTokens.colors
    // the label flips the moment it is tapped, before anything else redraws
    var short by remember { mutableStateOf(vm.shortTimers) }
    Box(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .lightClickable(hapticsEnabled = false) { vm.closeTestMenu() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            LightText(
                text = "test settings · v$APP_VERSION",
                variant = LightTextVariant.Detail,
                lighten = true,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            val rows = listOf(
                ("short timers (10 seconds): " + if (short) "on" else "off") to { short = !short; vm.toggleShort() },
                "fill today's list" to { vm.fillToday() },
                "next day" to { vm.nextDay() },
                "skip to the end of the journey" to { vm.skipToEnd() },
                "reset everything" to { vm.resetAll() },
                "close" to { vm.closeTestMenu() },
            )
            rows.forEach { (label, action) ->
                LightText(
                    text = label,
                    variant = LightTextVariant.Copy,
                    modifier = Modifier
                        .lightClickable { action() }
                        .padding(vertical = 10.dp),
                )
            }
        }
    }
}
