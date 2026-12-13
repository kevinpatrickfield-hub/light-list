package com.kevinpatrickfield.lightlist

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
private const val APP_VERSION = "0.28"

/** the hold that begins a journey: one slow circle, so it's clear that completing it starts something */
private const val BEGIN_HOLD_MS = 6000

/** the hold that sets the day: the stone's 3 lines fill one at a time */
private const val LINES_MS = 3600

/** the hold that opens the day's writing: the stone's 3 lines fill together */
private const val OPEN_MS = 1800

/** the hold on a box that starts its 5 minutes (or empties or unchecks it): the same as a sit's hold in referent */
private const val HOLD_MS = 3000

/** a press shorter than this is a tap */
private const val TAP_MS = 400L

/** the hold that begins another journey from the report */
private const val AGAIN_HOLD_MS = 3000

/** the hidden test menu opens by holding the "?" this long, or by tapping the version on the "?" pages 5 times */
private const val TEST_HOLD_MS = 15_000L
private const val TEST_TAPS = 5

/** the longest pause between the quick taps on the "?"; after it, a single tap opens the pages */
private const val TAP_GAP_MS = 650L

/** how many dots wide the opening's wave of light is */
private const val WAVE = 3.2f

/** a dot's place in the wave: 0 before it arrives, 1 once it has, eased in between */
private fun waveAt(front: Float, i: Int): Float {
    val x = ((front - i) / WAVE).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** the day dots: their size and the space between their centres; 21 days sit in 3 rows of 7 */
private val DOT = 17.dp
private val DOT_STEP = 26.dp
private val PER_ROW = if (DAYS % 7 == 0) 7 else DAYS
private val DAY_ROWS = (DAYS + PER_ROW - 1) / PER_ROW

/** the bars: their height, the space between them, and their margin from the screen's sides */
private val BAR_H = 28.dp
private val BAR_GAP = 7.dp
private val BAR_SIDE = 30.dp

/** room kept at the bottom for the "?" and the name */
private val CORNERS = 44.dp

/** the dark grey a bar fills with as it's done: softer on the eyes than white */
private val FILL = Color(0xFF262524)
private val DONE_WORDS = Color(0xFF8A8784)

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
                    else -> DayView(viewModel, version)
                }
                if (!j.closed) {
                    // how it works: a plain question mark in the bottom-left corner; white until the pages have been seen once
                    val fresh = j.start == null && !j.seenHow
                    // a tap opens the pages; 5 quick taps, or holding it for 15 seconds, opens the test menu
                    val qScope = rememberCoroutineScope()
                    var qTaps by remember { mutableStateOf(0) }
                    var qOpen by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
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
                                    if (up && !opened) {
                                        // wait a moment before opening the pages, in case more taps follow
                                        qOpen?.cancel()
                                        qTaps += 1
                                        if (qTaps >= TEST_TAPS) {
                                            qTaps = 0
                                            viewModel.openTestMenu()
                                        } else {
                                            // the Light's screen is slower to register taps than a phone's: allow a
                                            // generous gap between them before the pages open
                                            qOpen = qScope.launch {
                                                delay(TAP_GAP_MS)
                                                qTaps = 0
                                                viewModel.openHowTo()
                                            }
                                        }
                                    }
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
                if (!j.closed) {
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

/* ---------------- the screen: the stone beside the days at the top, the 5 bars beneath ---------------- */

/**
 * The stone sits to the left of the days, the same height as their 3 rows; the bars below; spread evenly above the
 * corners. [place] moves the stone: at 0 it rests in the middle of the screen, larger, with a faint shadow
 * beneath; at 1 it's in its place beside the days. [rest] fades the bars in.
 */
@Composable
private fun Layout(
    stone: @Composable () -> Unit,
    days: @Composable () -> Unit,
    bars: @Composable () -> Unit,
    place: Float = 1f,
    rest: Float = 1f,
    up: Float = 0f,
    shadow: Float = 1f,
    onBars: (Rect) -> Unit = {},
) {
    val grey = LightThemeTokens.colors.contentSecondary
    var screen by remember { mutableStateOf(Offset.Zero) }
    var slot by remember { mutableStateOf(Offset.Zero) }
    var top by remember { mutableStateOf(0f) }
    var barsTop by remember { mutableStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { c ->
                val p = c.positionInRoot()
                screen = Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)
                top = p.y
            },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = CORNERS),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .onGloballyPositioned { c ->
                            val p = c.positionInRoot()
                            slot = Offset(p.x + c.size.width / 2f, p.y + c.size.height / 2f)
                        }
                        .graphicsLayer {
                            // away from its slot, the stone rests in the middle of the screen (larger), or, with
                            // [up], in the middle of the space above the list
                            val away = 1f - place
                            val ty = screen.y + ((top + barsTop) / 2f - screen.y) * up
                            translationX = (screen.x - slot.x) * away
                            translationY = (ty - slot.y) * away
                            val k = 1f + (0.8f - 0.3f * up) * away
                            scaleX = k
                            scaleY = k
                        },
                ) { stone() }
                Spacer(Modifier.width(10.dp))
                days()
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = BAR_SIDE)
                    .onGloballyPositioned { c ->
                        val p = c.positionInRoot()
                        barsTop = p.y
                        onBars(Rect(p.x, p.y, p.x + c.size.width, p.y + c.size.height))
                    }
                    .alpha(rest),
            ) { bars() }
        }
        // a faint shadow beneath the stone while it rests in the middle: a quiet sign that it can be touched
        if (place < 1f && shadow > 0f) {
            Canvas(
                Modifier
                    .align(Alignment.Center)
                    .offset(y = 84.dp)
                    .width(78.dp)
                    .height(14.dp)
                    .alpha((1f - place) * (1f - up) * shadow),
            ) {
                drawOval(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(grey.copy(alpha = 0.45f), grey.copy(alpha = 0f)),
                        center = Offset(size.width / 2, size.height / 2),
                        radius = size.width / 2,
                    ),
                )
            }
        }
    }
}

/**
 * The days of the journey, in rows of 7. A complete day is a white dot; any other day is an open grey circle,
 * and today's circle is white. [alphas] fades each dot (the opening's wave); [todayFill] grows today's white in
 * when its fifth thing is done; [whiteFirst] turns day 1's outline white.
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
    Canvas(modifier.width(DOT_STEP * (PER_ROW - 1) + DOT + 4.dp).height(DOT_STEP * (DAY_ROWS - 1) + DOT + 4.dp)) {
        val step = DOT_STEP.toPx()
        val r = DOT.toPx() / 2
        val stroke = 1.6.dp.toPx()
        val x0 = size.width / 2 - step * (PER_ROW - 1) / 2
        val y0 = size.height / 2 - step * (DAY_ROWS - 1) / 2
        for (i in 0 until DAYS) {
            val a = alphas?.getOrNull(i) ?: 1f
            if (a <= 0f) continue
            val o = Offset(x0 + step * (i % PER_ROW), y0 + step * (i / PER_ROW))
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

/* ---------------- the referent stone ---------------- */

/** referent's symbol: the stone's outline, in a 700 x 950 design space */
private const val STONE_PATH =
    "M350 8C258 8 196 18 160 40C104 78 22 196 6 300C0 342 12 386 30 432C82 566 196 774 268 900" +
        "C302 952 398 952 432 900C504 774 618 566 670 432C688 386 700 342 694 300C678 196 596 78 540 40" +
        "C504 18 442 8 350 8Z"

private val STONE_W = 52.dp

/**
 * The stone, drawn in one thin white line. Its window is white on a complete day ([windowWhite]) and grey otherwise;
 * [fill] (0..1) fills the window with light (a complete day); [hold] (0..1) draws a bold ring just inside the window.
 */
@Composable
private fun Stone(modifier: Modifier = Modifier, windowWhite: Boolean = true, fill: Float = 0f, hold: Float = 0f, holdAlpha: Float = 1f, lines: Float = 0f, linesTogether: Boolean = false, linesLit: Boolean = false) {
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
        // begin's stone has no window circle: its mark is the 3 lines alone
        // begin's mark: 3 lines in the window, grey until the day is set; held, they fill white one at a time
        val lw = 25f * k
        listOf(279f, 370f, 461f).forEachIndexed { n, y ->
            val x1 = 210f * k
            val x2 = 490f * k
            val f = if (linesLit) 1f else if (linesTogether) lines else (lines * 3f - n).coerceIn(0f, 1f)
            drawLine(c.contentSecondary, Offset(x1, y * k), Offset(x2, y * k), lw, StrokeCap.Round)
            if (f > 0f) drawLine(c.content, Offset(x1, y * k), Offset(x1 + (x2 - x1) * f, y * k), lw, StrokeCap.Round)
        }
        // the light sits just inside the window's outline, leaving a thin dark ring, as in referent
        if (fill > 0f) drawCircle(c.content.copy(alpha = fill), (r - 2.5.dp.toPx()) * (0.6f + 0.4f * fill), wc)
        if (hold > 0f) {
            val hw = 2.dp.toPx()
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

/** the 5 bars, empty: where the list will be */
@Composable
private fun EmptyBars(alpha: Float) {
    val grey = LightThemeTokens.colors.contentSecondary
    Column(Modifier.fillMaxWidth().alpha(alpha), verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
        repeat(THINGS) {
            Box(Modifier.fillMaxWidth().height(BAR_H).border(1.5.dp, grey.copy(alpha = 0.45f), RoundedCornerShape(4.dp)))
        }
    }
}

/* ---------------- the day ---------------- */

private enum class Mode { NONE, EMPTY, DRAFT, PLACED, DONE }

@Composable
private fun DayView(vm: ListViewModel, version: Int) {
    val j = vm.journal
    val today = j.dayIndex()
    val list = j.todayList()
    val complete = j.completeToday()
    val running by vm.running.collectAsState()
    LaunchedEffect(Unit) { vm.beganShown() }

    // The outline of operations (v0.25): before a journey the stone rests alone in the middle. Once the journey
    // has begun, the stone sits at the top with the 21 days beside it, and stays there: a hold opens the writing,
    // the 5 written show dashed beneath, a hold confirms them all, and they turn solid. When the fifth is done the
    // list fades and the stone returns to the middle, the 21 days beneath it, until the next morning.
    val mode = when {
        j.start == null || j.closed -> Mode.NONE
        complete -> Mode.DONE
        j.setToday() -> Mode.PLACED
        j.allWritten(list) -> Mode.DRAFT
        else -> Mode.EMPTY
    }
    // the journey's main screen is the one the opening leaves: the stone in the middle, the 21 days beneath it
    val atTop = mode == Mode.DRAFT || mode == Mode.PLACED
    val gridShown = mode == Mode.EMPTY || mode == Mode.DONE
    val listShown = mode == Mode.DRAFT || mode == Mode.PLACED
    val place = remember { Animatable(if (atTop) 1f else 0f) }
    val up = remember { Animatable(0f) }
    val wave = remember { Animatable(if (atTop) DAYS + WAVE else 0f) }
    val barsIn = remember { Animatable(if (listShown) 1f else 0f) }
    val grid = remember { Animatable(if (gridShown) DAYS + WAVE else 0f) }
    val lineHold = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var lastMode by remember { mutableStateOf<Mode?>(null) }

    // the journey's opening, its own moment: before a journey, a long hold anywhere fills the 3 lines slowly;
    // then the 21 days come up beneath the stone in a slow wave, day 1 opens white, and they fade, leaving
    // the stone in the middle for the first day
    val ceremonyWave = remember { Animatable(0f) }
    val ceremony = remember { Animatable(0f) }
    val firstDay = remember { Animatable(0f) }
    var opening by remember { mutableStateOf(false) }
    // the shadow beneath the stone dissolves as soon as the opening begins
    val shadowAlpha = animateFloatAsState(if (mode == Mode.NONE && !opening) 1f else 0f, tween(700), label = "shadow")
    LaunchedEffect(mode) {
        val from = lastMode
        lastMode = mode
        vm.introShown = true
        val placeTo = if (atTop) 1f else 0f
        val waveTo = if (atTop) DAYS + WAVE else 0f
        val barsTo = if (listShown) 1f else 0f
        val gridTo = if (gridShown) DAYS + WAVE else 0f
        if (from == null || mode == Mode.NONE || (from == Mode.NONE && mode == Mode.EMPTY)) {
            place.snapTo(placeTo); wave.snapTo(waveTo); barsIn.snapTo(barsTo); grid.snapTo(gridTo); up.snapTo(0f)
            return@LaunchedEffect
        }
        if (mode == Mode.PLACED || mode == Mode.DONE) lineHold.snapTo(0f)
        // first what leaves: the list, and the days if the stone is going to the middle
        if (barsIn.value > barsTo || wave.value > waveTo) {
            launch { if (wave.value > waveTo) wave.animateTo(waveTo, tween(900)) }
            barsIn.animateTo(barsTo, tween(if (mode == Mode.DONE) 900 else 500))
        }
        if (grid.value > gridTo) grid.animateTo(0f, tween(600))
        // then the stone moves
        if (place.value != placeTo) place.animateTo(placeTo, tween(1100, easing = FastOutSlowInEasing))
        // then what arrives: the days in a wave, the list, or (a day done) the days beneath the stone
        if (wave.value < waveTo) wave.animateTo(waveTo, tween(1800, easing = LinearEasing))
        if (barsIn.value < barsTo) barsIn.animateTo(barsTo, tween(900))
        if (grid.value < gridTo) grid.animateTo(gridTo, tween(2400, easing = LinearEasing))
    }

    // if the hold came first and the writing was closed before the 5 were written, the lines go grey again
    val editing by vm.editing.collectAsState()
    LaunchedEffect(editing, mode) {
        if (editing == null && (mode == Mode.EMPTY || mode == Mode.DRAFT) && !opening && lineHold.value > 0f && !lineHold.isRunning) lineHold.animateTo(0f, tween(400))
    }

    // when the fifth is done, today's dot fills in. The stone stays as it is: it's the symbol, not a meter.
    val todayFill = remember { Animatable(if (complete) 1f else 0f) }
    LaunchedEffect(complete, today) {
        if (complete && todayFill.value < 1f) {
            delay(900)
            todayFill.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
        } else if (!complete) {
            todayFill.snapTo(0f)
        }
    }
    // plain values, read fresh each time: the list is changed in place, so the bars must not hold on to it
    // (the v0.11 bug, where written lines didn't show until a bar was started)
    val texts = list.map { it.text }
    val dones = list.map { it.done }
    val completes = List(DAYS) { j.completeAt(it) }
    val written = j.allWritten(list)

    // the running bar fills from the left over the 5 minutes
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) {
        while (running != null) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    val progress = j.run?.let { ((now - it.startMs).toFloat() / vm.timerMillis).coerceIn(0f, 1f) } ?: 0f

    var boxAt by remember { mutableStateOf(Offset.Zero) }
    var barsRect by remember { mutableStateOf<Rect?>(null) }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { boxAt = it.positionInRoot() }
            .then(if (running != null) Modifier.keepScreenOn() else Modifier)
            .then(
                if (mode == Mode.PLACED || mode == Mode.DONE) Modifier else Modifier.pointerInput(version, mode, j.seenHow) {
                    detectTapGestures(onPress = {
                        val pressed = System.currentTimeMillis()
                        var fired = false
                        if (opening) return@detectTapGestures
                        if (vm.canBeginJourney()) {
                            val job = scope.launch {
                                lineHold.snapTo(0f)
                                lineHold.animateTo(1f, tween(BEGIN_HOLD_MS, easing = LinearEasing))
                                fired = true
                                opening = true
                                // runs on its own, so letting go doesn't stop it
                                scope.launch {
                                    ceremony.snapTo(1f)
                                    ceremonyWave.snapTo(0f)
                                    firstDay.snapTo(0f)
                                    ceremonyWave.animateTo(DAYS + WAVE, tween(4200, easing = LinearEasing))
                                    firstDay.animateTo(1f, tween(900))
                                    delay(1400)
                                    // the opening's days stay as they are: this is the journey's main screen
                                    vm.beginJourney()
                                    lineHold.animateTo(0f, tween(1400))
                                    ceremony.snapTo(0f)
                                    opening = false
                                }
                            }
                            val up = tryAwaitRelease()
                            if (!fired) {
                                job.cancel()
                                scope.launch { lineHold.animateTo(0f, tween(400)) }
                            }
                            return@detectTapGestures
                        }
                        if (mode == Mode.NONE) return@detectTapGestures
                        // before the 5 are written, a hold opens the writing (the 3 lines fill together); once
                        // they're written, a hold confirms them all (the lines fill one at a time)
                        val job = if (vm.canBegin()) scope.launch {
                            lineHold.snapTo(0f)
                            lineHold.animateTo(1f, tween(if (mode == Mode.DRAFT) LINES_MS else OPEN_MS, easing = LinearEasing))
                            fired = true
                            if (mode == Mode.DRAFT) vm.setList() else vm.edit(0)
                        } else null
                        val up = tryAwaitRelease()
                        if (!fired) {
                            job?.cancel()
                            if (job != null) scope.launch { lineHold.animateTo(0f, tween(400)) }
                            if (up && System.currentTimeMillis() - pressed < TAP_MS) {
                                if (mode == Mode.DRAFT) {
                                    // a tap on a written line rewrites it; a tap elsewhere does nothing
                                    val at = Offset(boxAt.x + it.x, boxAt.y + it.y)
                                    val r = barsRect
                                    if (r != null && r.contains(at)) {
                                        val row = ((at.y - r.top) / (BAR_H + BAR_GAP).toPx()).toInt()
                                        if (row in 0 until THINGS) vm.edit(row)
                                    }
                                } else {
                                    vm.edit(0)
                                }
                            }
                        }
                    })
                },
            ),
    ) {
        Layout(
            stone = {
                Stone(windowWhite = false, lines = lineHold.value, linesTogether = mode == Mode.EMPTY, linesLit = mode == Mode.PLACED || mode == Mode.DONE, modifier = Modifier.padding(12.dp))
            },
            days = {
                DaysRow(
                    complete = completes,
                    today = today,
                    alphas = List(DAYS) { waveAt(wave.value, it) },
                    todayFill = todayFill.value,
                )
            },
            bars = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BAR_GAP)) {
                    texts.forEachIndexed { i, text ->
                        ItemRow(
                            vm = vm,
                            i = i,
                            text = text,
                            done = dones[i],
                            written = written,
                            draft = mode == Mode.DRAFT,
                            setHold = lineHold,
                            running = running,
                            progress = if (running == i) progress else 0f,
                            empty = false,
                        )
                    }
                }
            },
            place = place.value,
            rest = barsIn.value,
            up = up.value,
            shadow = shadowAlpha.value,
            onBars = { barsRect = it },
        )
        // the day done: the 21 days beneath the stone in the middle, today's filled
        if (grid.value > 0f) {
            DaysRow(
                complete = completes,
                today = today,
                alphas = List(DAYS) { waveAt(grid.value, it) },
                todayFill = todayFill.value,
                modifier = Modifier.align(Alignment.Center).offset(y = 118.dp),
            )
        }
        // the opening's 21 days, beneath the stone in the middle
        if (ceremony.value > 0f) {
            DaysRow(
                complete = List(DAYS) { false },
                today = -1,
                alphas = List(DAYS) { waveAt(ceremonyWave.value, it) * ceremony.value },
                whiteFirst = firstDay.value,
                modifier = Modifier.align(Alignment.Center).offset(y = 118.dp),
            )
        }
        if (vm.shortTimers) {
            LightText(
                text = "short timers",
                variant = LightTextVariant.Micro,
                lighten = true,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            )
        }
    }
}

/**
 * One of the day's 5: a bar the width of the screen, the words inside. A 3-second hold anywhere on it starts 5
 * minutes: as it's held, its outline draws from the left edge across to the right. Then it fills slowly with dark
 * grey from the left; at 5 minutes it beeps and is grey all through, its words greyed: done. A tap while it fills
 * makes it done at once; a hold while it fills empties it (interrupted: the outline draws back to the left); a hold
 * on a done one undoes it. A tap on one that hasn't started changes its words (or, before all 5 are written,
 * opens the writing).
 * The words and done come as plain values, not as the Item itself: the Item is changed in place, so Compose would
 * see the same object and skip redrawing (the bug in v0.6, where written lines didn't appear).
 */
@Composable
private fun ItemRow(vm: ListViewModel, i: Int, text: String, done: Boolean, written: Boolean, draft: Boolean, setHold: Animatable<Float, AnimationVector1D>, running: Int?, progress: Float, empty: Boolean) {
    val c = LightThemeTokens.colors
    val grey = c.contentSecondary
    val hold = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(4.dp)
    val filled = if (done) 1f else if (running == i) progress else 0f
    val borderColor = when {
        running == i -> c.content
        done -> FILL
        text.isBlank() -> grey.copy(alpha = if (empty) 0.8f else 0.45f)
        else -> grey
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(BAR_H)
            .alpha(if (running != null && running != i) 0.35f else 1f)
            .then(if (draft) Modifier else Modifier.pointerInput(written, done, running, text) {
                // a written list that isn't set yet is touched through the screen behind it: a tap rewrites a
                // line, a hold anywhere sets all 5
                detectTapGestures(onPress = {
                    val pressed = System.currentTimeMillis()
                    var fired = false
                    val job = if (vm.canHold(i)) scope.launch {
                        hold.snapTo(0f)
                        hold.animateTo(1f, tween(HOLD_MS, easing = LinearEasing))
                        fired = true
                        vm.holdBox(i)
                        hold.snapTo(0f)
                    } else null
                    val up = tryAwaitRelease()
                    job?.cancel()
                    if (!fired) {
                        if (job != null) scope.launch { hold.animateTo(0f, tween(300)) }
                        if (up && System.currentTimeMillis() - pressed < TAP_MS) {
                            if (running == i) vm.tapBox(i) else if (!done) vm.edit(i)
                        }
                    }
                })
            })
            .drawBehind {
                // the fill: dark grey, rising from the left
                if (filled > 0f) drawRoundRect(FILL, size = Size(size.width * filled, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            }
            .then(
                if (draft) {
                    // written but not yet set: a dashed outline, the words grey, until the list is held
                    Modifier.drawBehind {
                        val w = 1.5.dp.toPx()
                        drawRoundRect(
                            grey,
                            topLeft = Offset(w / 2, w / 2),
                            size = Size(size.width - w, size.height - w),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                            style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                } else {
                    Modifier.border(1.5.dp, borderColor, shape)
                },
            )
            .drawBehind {
                // the hold: the outline draws from the left edge across to the right; on a filling bar it draws back
                val drawn = if (draft) setHold.value else if (running == i) (if (hold.value > 0f) 1f - hold.value else 0f) else hold.value
                if (drawn > 0f) {
                    val bw = 3.dp.toPx()
                    val l = bw / 2
                    val r = size.width - bw / 2
                    val t = bw / 2
                    val b = size.height - bw / 2
                    val x = l + (r - l) * drawn
                    val path = Path().apply {
                        moveTo(x, t)
                        lineTo(l, t)
                        lineTo(l, b)
                        lineTo(x, b)
                        if (drawn >= 1f) { moveTo(r, t); lineTo(r, b) }
                    }
                    drawPath(path, c.content, style = Stroke(bw, cap = StrokeCap.Square))
                }
            },
    ) {
        Words(text, when {
            text.isBlank() || draft -> grey
            done -> DONE_WORDS
            else -> c.content
        })
    }
}

@Composable
private fun Words(text: String, color: Color) {
    Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
        if (text.isNotBlank()) {
            LightText(
                text = text,
                variant = LightTextVariant.Detail,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
    val now = vm.journal.todayList()
    val last = vm.journal.allWritten(now) || (now.count { it.text.isBlank() } <= 1 && now[index].text.isBlank())

    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        LightTopBar(
            leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, onClick = { vm.writeBack(state.text.toString()) }),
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
    // pages: how this works (5, one step each) | why this (2). The Light screen is about 360 x 413 dp,
    // so each page holds only what fits, with no scrolling
    val pageTabs = listOf(0, 0, 0, 0, 0, 1, 1)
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
                    0, 1, 2, 3, 4 -> HowStep(page)
                    5 -> WhyThis(0)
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
        // tapping the version 5 times opens the test settings
        var taps by remember { mutableStateOf(0) }
        var lastTap by remember { mutableStateOf(0L) }
        LightText(
            text = "v$APP_VERSION",
            variant = LightTextVariant.Micro,
            lighten = true,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 2.dp, bottom = 8.dp)
                .lightClickable(hapticsEnabled = false) {
                    val now = System.currentTimeMillis()
                    taps = if (now - lastTap < 1500L) taps + 1 else 1
                    lastTap = now
                    if (taps >= TEST_TAPS) { taps = 0; vm.closeHowTo(); vm.openTestMenu() }
                }
                .padding(horizontal = 24.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun HowStep(i: Int) {
    listOf(
        "1 · Begin" to "Press and hold the screen to start a $DAYS-day journey.",
        "2 · Choose" to "Each morning, press and hold the screen, and write $THINGS simple things to do today.",
        "3 · Set" to "Look them over and change any you like. Then press and hold the screen: as the stone's 3 lines fill, the list is set for the day.",
        "4 · Start" to "Press and hold one, and start. It fills over 5 minutes, then beeps and greys out, " +
            "finished or not. Tap it to finish sooner; hold it to start over.",
        "5 · Complete" to "When all $THINGS are done, the day fills in. After $DAYS days, you'll see your whole journey.",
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
                Canvas(Modifier.width(minOf(22, 300 / DAYS).dp * DAYS).height(minOf(22, 300 / DAYS).dp * THINGS)) {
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
