package com.kevinpatrickfield.lightlist

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** The journey's length in days. Change it here; everything else follows, the "?" pages too. */
const val DAYS = 21

/** Simple things a day. */
const val THINGS = 5

/** One thing on the day's list. [timed] is true when it was checked by 5 full minutes, false when checked by hand. */
class Item(var text: String = "", var done: Boolean = false, var timed: Boolean = false)

/** A 5-minute timer that is running: kept in the file, so leaving the tool doesn't stop it. */
data class Run(val date: LocalDate, val index: Int, val startMs: Long)

/** Everything light-list remembers, kept in one small JSON file on the phone. Nothing leaves it. */
class Journal(
    var start: LocalDate? = null,
    val lists: MutableMap<LocalDate, MutableList<Item>> = mutableMapOf(),
    var closed: Boolean = false,
    var number: Int = 1,
    var dayOffset: Int = 0,
    /** the "?" pages have been opened and closed at least once; until then, nothing else responds */
    var seenHow: Boolean = false,
    var run: Run? = null,
    /** the name in the bottom-right corner was tapped away (a tap on the corner brings it back) */
    var nameHidden: Boolean = false,
    /** the days whose list has been set (held into place): after that, the list can't be changed */
    val set: MutableSet<LocalDate> = mutableSetOf(),
) {
    fun today(): LocalDate = LocalDate.now().plusDays(dayOffset.toLong())

    fun dayIndex(): Int = start?.let { (today().toEpochDay() - it.toEpochDay()).toInt() } ?: 0

    fun dateAt(i: Int): LocalDate? = start?.plusDays(i.toLong())

    /** A day's list to read; a day with nothing written yet reads as 5 empty lines. */
    fun listAt(d: LocalDate): List<Item> = lists[d] ?: List(THINGS) { Item() }

    fun todayList(): List<Item> = listAt(today())

    /** Today's list, to change. The list is only ever written on its own day. */
    fun editToday(): MutableList<Item> = lists.getOrPut(today()) { MutableList(THINGS) { Item() } }

    fun allWritten(list: List<Item>) = list.size == THINGS && list.all { it.text.isNotBlank() }

    /** Today's list has been held into place: it can be started, and no longer changed. */
    fun setToday(): Boolean = today() in set

    fun doneCount(i: Int): Int = dateAt(i)?.let { d -> lists[d]?.count { it.done } } ?: 0

    fun completeAt(i: Int): Boolean = doneCount(i) >= THINGS

    fun completeToday(): Boolean = start != null && completeAt(dayIndex())

    /** The journey closes once the last day arrives and is complete ([lastDay] true), or once the day after it comes. */
    fun checkEnd(lastDay: Boolean = true) {
        if (start == null || closed) return
        val i = dayIndex()
        if (i >= DAYS || (lastDay && i == DAYS - 1 && completeAt(DAYS - 1))) closed = true
    }

    fun beginAnother() {
        start = null
        lists.clear()
        set.clear()
        closed = false
        run = null
        number += 1
    }

    fun resetAll() {
        beginAnother()
        number = 1
        dayOffset = 0
        seenHow = false
        nameHidden = false
    }

    fun toJson(): String {
        val o = JSONObject()
        start?.let { o.put("start", it.toString()) }
        o.put("closed", closed)
        o.put("number", number)
        o.put("dayOffset", dayOffset)
        o.put("seenHow", seenHow)
        o.put("nameHidden", nameHidden)
        run?.let { o.put("run", JSONObject().put("d", it.date.toString()).put("i", it.index).put("t", it.startMs)) }
        val l = JSONObject()
        lists.forEach { (d, list) ->
            val a = JSONArray()
            list.forEach { a.put(JSONObject().put("t", it.text).put("d", it.done).put("m", it.timed)) }
            l.put(d.toString(), a)
        }
        o.put("lists", l)
        o.put("set", JSONArray().apply { set.forEach { put(it.toString()) } })
        return o.toString()
    }

    companion object {
        fun fromJson(text: String): Journal {
            val o = JSONObject(text)
            val j = Journal(
                start = o.optString("start", "").takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) },
                closed = o.optBoolean("closed", false),
                number = o.optInt("number", 1),
                dayOffset = o.optInt("dayOffset", 0),
                seenHow = o.optBoolean("seenHow", false),
                nameHidden = o.optBoolean("nameHidden", false),
                run = o.optJSONObject("run")?.let { Run(LocalDate.parse(it.getString("d")), it.getInt("i"), it.getLong("t")) },
            )
            o.optJSONObject("lists")?.let { l ->
                l.keys().forEach { k ->
                    val a = l.getJSONArray(k)
                    j.lists[LocalDate.parse(k)] = MutableList(a.length()) {
                        val x = a.getJSONObject(it)
                        Item(x.optString("t", ""), x.optBoolean("d", false), x.optBoolean("m", false))
                    }
                }
            }
            val s = o.optJSONArray("set")
            if (s != null) {
                for (k in 0 until s.length()) j.set.add(LocalDate.parse(s.getString(k)))
            } else {
                // from before v0.14: a list already written counts as set
                j.lists.forEach { (date, list) -> if (j.allWritten(list)) j.set.add(date) }
            }
            return j
        }

        fun load(file: File): Journal =
            try {
                if (file.exists()) fromJson(file.readText()) else Journal()
            } catch (e: Exception) {
                Journal()
            }

        @Synchronized
        fun saveText(file: File, json: String) {
            try {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json)
                tmp.renameTo(file)
            } catch (e: Exception) {
                // nothing to do: the next save will try again
            }
        }
    }
}
