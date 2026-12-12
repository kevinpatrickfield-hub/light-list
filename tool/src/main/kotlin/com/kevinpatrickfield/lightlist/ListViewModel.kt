package com.kevinpatrickfield.lightlist

import androidx.lifecycle.viewModelScope
import com.thelightphone.sdk.LightVibrator
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SimpleLightScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/** what the test settings fill an empty list with */
private val SAMPLE = listOf("make the bed", "stretch", "answer one letter", "water the plants", "clear the counter")

class ListViewModel(
    private val file: File,
    private val vibrator: LightVibrator,
) : LightViewModel<Unit>() {

    val journal: Journal = Journal.load(file)

    /** Bumped on every change so the screen redraws from [journal]. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    /** the line being written, or null */
    private val _editing = MutableStateFlow<Int?>(null)
    val editing: StateFlow<Int?> = _editing

    /** the line whose 5 minutes are running, or null */
    private val _running = MutableStateFlow<Int?>(null)
    val running: StateFlow<Int?> = _running

    /** true just after the opening, so the list fades in once */
    private val _justBegan = MutableStateFlow(false)
    val justBegan: StateFlow<Boolean> = _justBegan
    fun beganShown() { _justBegan.value = false }

    private val _testMenu = MutableStateFlow(false)
    val testMenu: StateFlow<Boolean> = _testMenu

    private val _howTo = MutableStateFlow(false)
    val howTo: StateFlow<Boolean> = _howTo
    fun openHowTo() { _howTo.value = true }
    fun closeHowTo() {
        _howTo.value = false
        if (!journal.seenHow) { journal.seenHow = true; changed() }
    }

    /** Short timers (10 seconds) are for testing, and are never kept: every launch starts with 5-minute timers. */
    var shortTimers = false
        private set
    val timerMillis: Long get() = if (shortTimers) 10_000L else 300_000L

    private var timerJob: Job? = null
    private var closeJob: Job? = null

    private fun changed(lastDay: Boolean = true) {
        journal.checkEnd(lastDay)
        if (journal.closed) stopTimer()
        persist()
        _version.value += 1
    }

    /** Writes the journal off the main thread, so taps never wait on the file. */
    private fun persist() {
        val json = journal.toJson()
        viewModelScope.launch(Dispatchers.IO) { Journal.saveText(file, json) }
    }

    override fun onScreenShow(screen: SimpleLightScreen<Unit>) {
        super.onScreenShow(screen)
        resumeTimer()
        changed()
    }

    /** a tap on the bottom-right corner hides the name, or brings it back */
    fun toggleName() {
        journal.nameHidden = !journal.nameHidden
        changed()
    }

    /* ---------------- the opening ---------------- */

    fun beginJourney() {
        if (journal.start != null) return
        journal.start = journal.today()
        journal.closed = false
        _justBegan.value = true
        vibrator.vibrate(250.milliseconds)
        changed()
    }

    fun beginAnother() {
        journal.beginAnother()
        changed()
    }

    /* ---------------- writing the list ---------------- */

    private fun active() = journal.start != null && !journal.closed && !journal.completeToday()

    /**
     * The day's list can be written until it's set. Before a journey, writing the first list is how it begins.
     * Nothing waits on the "?" pages: the white "?" only invites.
     */
    private fun canWrite() = !journal.closed && !journal.setToday() &&
        active()

    /** The stone glides from the centre to its place once each time the tool opens. */
    var introShown = false

    /** A tap on a line: write it, or change it until the list is set. */
    fun edit(i: Int) {
        if (!canWrite()) return
        val item = journal.todayList()[i]
        if (item.done || _running.value == i) return
        // before the list is whole, lines are written in order: a tap anywhere opens the first empty one
        val list = journal.todayList()
        _editing.value = if (journal.allWritten(list)) i else list.indexOfFirst { it.text.isBlank() }.takeIf { it >= 0 } ?: i
    }

    /**
     * NEXT or DONE on a line. A blank line doesn't close the writing: it waits for the words. A kept line moves on
     * to the next empty one; a line rewritten in a whole list (before it's set) goes back to the list.
     */
    fun writeDone(text: String) {
        val i = _editing.value ?: return
        if (text.isBlank()) return
        val list = journal.editToday()
        val wasWhole = journal.allWritten(list)
        list[i].text = text.trim().replace('\n', ' ').take(ITEM_MAX)
        val next = if (wasWhole) -1 else list.indexOfFirst { it.text.isBlank() }
        _editing.value = if (next >= 0) next else null
        if (next < 0) vibrator.vibrate(120.milliseconds)
        changed()
        if (next < 0 && beginAfterWriting) {
            beginAfterWriting = false
            setList()
        }
    }

    /** Back: on the first pass it steps back a line, keeping what's written; from line 1, or once all 5 are written, it closes. */
    fun writeBack(current: String) {
        val i = _editing.value ?: return
        val list = journal.todayList()
        if (!journal.allWritten(list) && i > 0) {
            if (current.isNotBlank()) {
                journal.editToday()[i].text = current.trim().replace('\n', ' ').take(ITEM_MAX)
                changed()
            }
            _editing.value = i - 1
            return
        }
        closeWriter()
    }

    private fun closeWriter() {
        _editing.value = null
        beginAfterWriting = false
        _version.value += 1
    }

    /** Holding the stone sets the written list: from now on it can be started, and not changed. */
    fun canSet(): Boolean = canWrite() && journal.allWritten(journal.todayList())

    /** A hold anywhere can begin the day whenever the list can still be written: it needn't be written yet. */
    fun canBegin(): Boolean = canWrite()

    /** Before a journey, a long hold anywhere begins it: its own moment, before the first day. */
    fun canBeginJourney(): Boolean = journal.start == null && !journal.closed

    /** set when the hold came before the writing: the day begins as soon as the fifth line is written */
    private var beginAfterWriting = false

    /** The hold that begins the day: sets a whole list at once, or opens the writing and sets it when it's whole. */
    fun beginDay() {
        if (!canBegin()) return
        if (journal.allWritten(journal.todayList())) {
            setList()
        } else {
            beginAfterWriting = true
            vibrator.vibrate(120.milliseconds)
            edit(0)
        }
    }

    /** Holding the stone sets the day: the first time, it also begins the journey. */
    fun setList() {
        if (!canSet()) return
        if (journal.start == null) {
            journal.start = journal.today()
            journal.closed = false
        }
        journal.set.add(journal.today())
        vibrator.vibrate(250.milliseconds)
        changed()
    }

    /* ---------------- doing ---------------- */

    /**
     * A 3-second hold on a box, like a sit in referent: on an empty box it starts the 5 minutes (the box fills, then
     * checks itself); on a filling box it empties it (interrupted, start again); on a checked box it unchecks it.
     * Only one fills at a time.
     */
    fun holdBox(i: Int) {
        if (!active() || !journal.setToday()) return
        val list = journal.editToday()
        if (!journal.allWritten(list)) return
        val cur = _running.value
        when {
            cur == i -> {
                stopTimer()
                vibrator.click()
                changed()
            }
            list[i].done -> {
                list[i].done = false
                list[i].timed = false
                vibrator.click()
                changed()
            }
            cur == null -> {
                val run = Run(journal.today(), i, System.currentTimeMillis())
                journal.run = run
                persist()
                vibrator.vibrate(120.milliseconds)
                startLoop(run)
                _version.value += 1
            }
        }
    }

    /** A tap on the filling box checks it at once (finished sooner). A tap on any other box does nothing. */
    fun tapBox(i: Int) {
        if (!active() || _running.value != i) return
        val list = journal.editToday()
        stopTimer()
        list[i].done = true
        list[i].timed = false
        afterCheck(true, timed = false)
    }

    /** whether a hold on this box would do something, so the screen only draws the hold where it counts */
    fun canHold(i: Int): Boolean {
        if (!active() || !journal.setToday()) return false
        val list = journal.todayList()
        if (!journal.allWritten(list)) return false
        val cur = _running.value
        return cur == i || list[i].done || cur == null
    }

    private fun startLoop(run: Run) {
        _running.value = run.index
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (System.currentTimeMillis() - run.startMs < timerMillis) delay(250)
            finishTimer(run.index)
        }
    }

    /** A timer left running when the tool closed carries on: finish it, or pick it up again. */
    private fun resumeTimer() {
        val run = journal.run ?: return
        if (_running.value != null) return
        if (run.date != journal.today() || journal.closed) {
            journal.run = null
            return
        }
        if (System.currentTimeMillis() - run.startMs >= timerMillis) finishTimer(run.index) else startLoop(run)
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
        _running.value = null
        journal.run = null
    }

    private fun finishTimer(i: Int) {
        timerJob = null
        _running.value = null
        journal.run = null
        val list = journal.editToday()
        if (i !in list.indices || list[i].done) { persist(); return }
        list[i].done = true
        list[i].timed = true
        Bell.ring()
        afterCheck(true, timed = true)
    }

    private fun afterCheck(done: Boolean, timed: Boolean) {
        val complete = journal.completeToday()
        when {
            complete -> vibrator.vibrate(900.milliseconds)
            timed -> vibrator.vibrate(400.milliseconds)
            else -> vibrator.click()
        }
        // on the last day, the day completes on screen first, then the journey closes
        changed(lastDay = false)
        if (complete && journal.dayIndex() == DAYS - 1) {
            closeJob?.cancel()
            closeJob = viewModelScope.launch {
                delay(6000)
                changed()
            }
        }
    }

    /* ---------------- test settings: hold the "?" for 15 seconds ---------------- */
    fun openTestMenu() { _testMenu.value = true }
    fun closeTestMenu() { _testMenu.value = false }
    fun toggleShort() {
        shortTimers = !shortTimers
        _version.value += 1
    }
    fun fillToday() {
        if (!canWrite()) return
        val list = journal.editToday()
        list.forEachIndexed { k, it -> if (it.text.isBlank()) it.text = SAMPLE[k] }
        _testMenu.value = false
        changed()
    }
    fun nextDay() {
        stopTimer()
        _editing.value = null
        journal.dayOffset += 1
        changed()
    }
    fun skipToEnd() {
        stopTimer()
        _editing.value = null
        if (journal.start == null) journal.start = journal.today()
        journal.dayOffset += maxOf(0, DAYS - journal.dayIndex())
        _testMenu.value = false
        changed()
    }
    fun resetAll() {
        stopTimer()
        closeJob?.cancel()
        _editing.value = null
        journal.resetAll()
        _testMenu.value = false
        changed()
    }

    override fun onBackPressed(): Boolean {
        if (_editing.value != null) { closeWriter(); return true }
        if (_howTo.value) { closeHowTo(); return true }
        if (_testMenu.value) { _testMenu.value = false; return true }
        return false
    }
}

/** the longest a line can be */
const val ITEM_MAX = 60
