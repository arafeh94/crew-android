package com.arafeh.crew.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arafeh.crew.*
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor

/** Where a meeting stands beside the ones at the same time: its column and how many there are. */
class Slot(val m: Meeting, val from: Float, val to: Float, val column: Int, val columns: Int)
fun slots(all: List<Meeting>, day: LocalDate, times: Times): List<Slot> {
    val start = times.start(day); val out = ArrayList<Slot>(); var group = ArrayList<Triple<Meeting, Pair<Float, Float>, Int>>(); var end = 0f
    fun close() { val n = (group.maxOfOrNull { it.third } ?: 0) + 1; group.forEach { (m, t, c) -> out += Slot(m, t.first, t.second, c, n) }; group = ArrayList() }
    for (m in all.sortedWith(compareBy({ it.from }, { -it.to }))) {
        val a = ((m.from - start) / 3_600_000f).coerceIn(0f, 24f); val b = ((m.to - start) / 3_600_000f).coerceIn(a, 24f).coerceAtLeast(a + .4f)
        if (a >= end) { close(); end = 0f }
        val column = generateSequence(0) { it + 1 }.first { c -> group.none { it.third == c && it.second.second > a } }
        group += Triple(m, a to b, column); end = maxOf(end, b)
    }
    close(); return out
}

@Composable fun CalendarScreen(open: String) { val s = shell; val w = s.world; val now = rememberNow(); val today = s.times.day(now)
    var shown by rememberSaveable { mutableStateOf(open) }
    var day by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver({ it.toEpochDay() }, { LocalDate.ofEpochDay(it) })) { mutableStateOf(w.meetings[open]?.let { s.times.day(it.from) } ?: today) }
    val first = Times.week(today.minusDays(7)); val weeks = (ChronoUnit.DAYS.between(first, Times.week(today.plusDays(30))) / 7 + 1).toInt()
    val byDay = remember(w.meetings) { w.meetings.values.groupBy { s.times.day(it.from) } }; val list = byDay[day].orEmpty()
    Column(Modifier.fillMaxSize()) {
        SubHead("Calendar") { Say(s.times.month(day), 15f, look.quiet, FontWeight.Medium, modifier = Modifier.padding(end = 24.dp)) }
        val pager = rememberPagerState((ChronoUnit.DAYS.between(first, Times.week(day)) / 7).toInt().coerceIn(0, weeks - 1)) { weeks }
        HorizontalPager(pager, Modifier.fillMaxWidth(), key = { it }) { p -> Row(Modifier.fillMaxWidth().padding(horizontal = 3.dp)) { (0L..6L).forEach { n -> val d = first.plusDays(p * 7L + n); val on = d == day; val any = byDay[d].orEmpty().any { !it.cancelled }
            Column(Modifier.weight(1f).heightIn(min = 82.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { day = d }.semantics { selected = on; contentDescription = "${s.times.day(d, today)}, ${d.dayOfMonth} ${s.times.month(d)}" + if (any) ", has meetings" else "" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Say(d.dayOfWeek.name.take(1), 12.5f, if (d == today) look.accentText else look.faint, FontWeight.Medium, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) look.accent else look.page), Alignment.Center) { Say("${d.dayOfMonth}", 15.5f, if (on) look.onAccent else if (n > 4) look.quiet else look.text, Semi) }
                Box(Modifier.padding(top = 5.dp).size(5.dp).clip(CircleShape).background(if (any && !on) look.faint else look.page))
            } } } }
        Rule(0.dp, 0.dp); OffLine()
        list.filter { it.allDay && !it.cancelled }.forEach { m -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap { shown = m.id }.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Say("All day", 12.5f, look.faint); Say(m.title, 14.5f, weight = Semi, lines = 1) } }
        if (!w.loaded || w.meetings.isEmpty() && w.arriving) Arriving { Column { Spacer(Modifier.height(16.dp)); BoneList(5, tall = 56.dp) } } else Day(list.filter { !it.allDay }, day, today, now) { shown = it }
    }
    w.meetings[shown]?.let { MeetingSheet(it, now) { shown = "" } }
}

private val HOUR = 74.dp
@Composable private fun Day(list: List<Meeting>, day: LocalDate, today: LocalDate, now: Long, open: (String) -> Unit) { val s = shell; val slots = remember(list, day) { slots(list, day, s.times) }
    val here = s.times.hour(now); val from = minOf(9, slots.minOfOrNull { floor(it.from).toInt() } ?: 9).coerceAtLeast(0); val to = maxOf(17, slots.maxOfOrNull { ceil(it.to).toInt() } ?: 17).coerceAtMost(24)
    val big = LocalDensity.current.fontScale.coerceIn(1f, 1.6f); val tall = HOUR * big
    val next = nextMeeting(s.world, s.times, now)?.id; val scroll = rememberScrollState(); val px = with(LocalDensity.current) { tall.toPx() }
    var went by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(day) { if (went != "$day") { scroll.scrollTo(if (day == today && here > from + 2) ((here - from - 1.5f) * px).toInt() else 0); went = "$day" } }
    BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll)) { val wide = maxWidth - 82.dp
        Box(Modifier.fillMaxWidth().height(tall * (to - from) + 60.dp)) {
            fun y(h: Float) = 22.dp + tall * (h - from)
            for (h in from..to) { Say(s.times.hourName(h), 12.5f, look.faint, modifier = Modifier.offset(16.dp, y(h.toFloat()) - 9.dp)); Box(Modifier.offset(62.dp, y(h.toFloat())).fillMaxWidth().padding(end = 62.dp).height(1.dp).background(look.line)) }
            if (list.isEmpty()) Say("No meetings", 14f, look.faint, modifier = Modifier.offset(78.dp, y(from.toFloat()) + 26.dp))
            slots.filter { a -> slots.none { it.from <= a.to && it.to > a.to } }.forEach { a -> val b = slots.filter { it.from >= a.to }.minByOrNull { it.from } ?: return@forEach; val start = ceil(a.to)
                if (b.from - start >= 1f && (day != today || b.from > here)) Box(Modifier.offset(62.dp, y(start)).size(wide + 4.dp, tall).clip(RoundedCornerShape(10.dp)).background(look.card).padding(start = 14.dp), Alignment.CenterStart) { Say("Free until ${s.times.clock(b.m.from)}", 13.5f, look.faint) } }
            slots.forEach { x -> key(x.m.id) { val m = x.m; val part = wide / x.columns; val high = tall * (x.to - x.from) - 4.dp; val asks = m.answer == "none" && !m.cancelled; val gone = m.cancelled || m.answer == "declined"
                val c = when { gone -> look.faint; asks -> look.warn; m.id == next && day == today -> look.accentText; else -> look.info }
                // A short meeting is drawn as short as it is, but takes a finger below it too.
                Box(Modifier.offset(66.dp + part * x.column, y(x.from) + 2.dp).size(part - if (x.columns > 1) 4.dp else 0.dp, maxOf(high, 48.dp)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { open(m.id) }) {
                    Row(Modifier.fillMaxWidth().height(high).clip(RoundedCornerShape(8.dp)).background(look.page).background(look.soft(c))) { Box(Modifier.width(4.dp).fillMaxHeight().background(c))
                        val sub = s.times.clock(m.from) + (if (high > 40.dp && m.to - m.from < 50 * 60_000 && x.columns == 1) " to ${s.times.clock(m.to)}" else "") + if (m.cancelled) ", cancelled" else if (m.answer == "declined") ", declined" else if (asks) ", not answered" else if (m.by.isNotEmpty() && m.answer != "organizer") ", ${s.short(m.by)}" else ""
                        val ink = if (gone) look.faint else look.text; val quiet = if (asks) look.warn else if (gone) look.faint else look.quiet
                        if (high < 40.dp * big) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Say(m.title, 14.5f, ink, Semi, 1, Modifier.weight(1f, false)); if (x.columns == 1) Say(sub, 13f, quiet, lines = 1) }
                        else Column(Modifier.fillMaxSize().padding(start = 12.dp, end = 8.dp, top = 6.dp)) { Say(m.title, 14.5f, ink, Semi, if (high > 80.dp * big) 2 else 1); Say(sub, 13f, quiet, lines = 1) } }
                } } }
            if (day == today && here >= from && here <= to) { Box(Modifier.offset(62.dp, y(here) - 1.dp).fillMaxWidth().height(2.dp).background(look.bad)); Box(Modifier.offset(57.dp, y(here) - 5.dp).size(10.dp).clip(CircleShape).background(look.bad)) }
        }
    }
}
@Composable private fun MeetingSheet(m: Meeting, now: Long, close: () -> Unit) { val s = shell; val today = s.times.day(now); val link = Markdown.safe(m.join); val teams = m.join.contains("teams.", true)
    Sheet(null, close) { Column(Modifier.fillMaxWidth().weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        when { m.cancelled -> Word("Cancelled", look.bad); m.answer == "none" -> Word("Not answered", look.warn); m.answer == "accepted" -> Word("Accepted", look.ok); m.answer == "maybe" -> Word("Maybe", look.info); m.answer == "declined" -> Word("Declined", look.bad); else -> Word("Your meeting", look.quiet) }
        Say(m.title, 22f, weight = Bold, height = 28f, modifier = Modifier.padding(top = 14.dp))
        Say(s.times.day(s.times.day(m.from), today) + if (m.allDay) ", all day" else ", ${s.times.clock(m.from)} to ${s.times.clock(m.to)}", 15f, look.quiet, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        val people = if (m.people > 0) "${m.people} people" else ""; val by = if (m.by.isEmpty() || m.answer == "organizer") "" else "${s.short(m.by)} invited you"
        if (by.isNotEmpty() || people.isNotEmpty()) Known(Icon.User, listOf(by, people).filter { it.isNotEmpty() }.joinToString(", "))
        if (link != null || m.place.isNotEmpty()) Known(if (link != null) Icon.Video else Icon.Building, m.place.ifEmpty { if (teams) "Teams meeting" else "Online meeting" })
        if (m.text.isNotBlank()) Rich(m.text, Modifier.padding(top = 12.dp), 14.5f, 21f, look.quiet)
        s.world.of("meeting|${m.id}", Act.MeetingAnswer).filter { it.step.bad || it.step.open && slow(it) }.forEach { WaitLine(it, named = true) }
    }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), Arrangement.spacedBy(12.dp)) {
            if (!m.cancelled && m.answer != "organizer" && m.to > now) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { listOf(Triple("Accept", "accept", "accepted"), Triple("Maybe", "maybe", "maybe"), Triple("Decline", "decline", "declined")).forEach { (name, say, state) -> Btn(name, modifier = Modifier.weight(1f).semantics { selected = m.answer == state }, tall = 48.dp, icon = if (m.answer == state) Icon.Check else null) { if (m.answer != state) s.send(Wishes.meeting(m, say)) } } }
            if (link != null && !m.cancelled) Btn(if (teams) "Join in Teams" else "Join", true, Modifier.fillMaxWidth(), 54.dp) { s.link(link) }
        }
    }
}
@Composable private fun Known(icon: Icon, text: String) = Row(Modifier.heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) { Sign(icon, 20f, look.quiet); Say(text, 15f, lines = 2, modifier = Modifier.padding(start = 12.dp)) }
