package fr.tofpon.mentor

import android.Manifest.permission.READ_CALENDAR
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Color
import android.graphics.Typeface
import android.os.BatteryManager
import android.provider.CalendarContract
import android.view.*
import android.widget.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class Line(val title: String, val detail: String = "", val time: String = "",
                        val heading: Boolean = false, val event: CalendarItem? = null,
                        val notice: Notice? = null, val note: Note? = null, val addNote: Boolean = false,
                        val weather: Boolean = false, val faded: Boolean = false)

private val dateText = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRANCE)
private val clockText = DateTimeFormatter.ofPattern("HH:mm")

private fun eventLines(events: List<CalendarItem>, now: ZonedDateTime): List<Line> = buildList {
    val today = now.toLocalDate()
    var last: LocalDate? = null
    val next = events.firstOrNull { !it.allDay && it.start > now }
    for (event in events) {
        val day = maxOf(event.start.toLocalDate(), today)
        if (day != last) {
            add(Line(when (day) {
                today -> "Aujourd’hui"
                today.plusDays(1) -> "Demain"
                else -> day.format(dateText).replaceFirstChar { it.uppercase() }
            }, heading = true))
            last = day
        }
        val stamp = when {
            event.allDay -> "Journée"
            event.start.toLocalDate() < today -> "En cours"
            else -> event.start.format(clockText)
        }
        val detail = if (event === next) "À venir · ${event.calendar}" else event.calendar
        add(Line(event.name, detail, stamp, event = event, faded = !event.allDay && event.end <= now))
    }
}

internal class BoardView(private val panel: AssistantPanel, val spec: BoardSpec,
                         private val widgets: PanelWidgets, private val active: () -> Boolean) : LinearLayout(panel) {
    private val timer = Runnable { if (active()) panel.finish() }
    private var generation = 0
    private var weatherView: View? = null
    private val list = ListView(panel)
    private var days = spec.days
    val needsCalendar = spec.blocks.any { it == Block.EVENTS || it == Block.BIRTHDAYS }
    private val periods = LinearLayout(panel)
    private fun px(n: Int) = panel.px(n)

    init {
        orientation = VERTICAL
        addView(text(spec.phrases.first(), 22f, true).apply {
            maxLines = 2
            setPadding(px(4), px(4), 0, px(10))
        }, -1,-2)
        if (needsCalendar) {
            addView(periods, -1, -2)
            periodButtons()
        }
        list.apply {
            divider = null
            setCacheColorHint(Color.TRANSPARENT)
            setOnTouchListener { v, ev ->
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) v.parent.requestDisallowInterceptTouchEvent(true)
                false
            }
        }
        val available = resources.displayMetrics.heightPixels
        addView(list, -1, minOf(available * spec.height / 100, maxOf(px(128), available - px(300))))
    }

    private fun text(value: String, size: Float, bold: Boolean = false) = TextView(panel).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun periodButtons() {
        periods.removeAllViews()
        for (n in (listOf(1,7,30,90) + days).distinct().sorted()) {
            periods.addView(Button(panel).apply {
                text = if (n == 1) "Jour" else "$n j"
                contentDescription = if (n == 1) "Aujourd’hui" else "$n jours"
                pill(n == days)
                textSize = 14f
                setPadding(0,0,0,0)
                setOnClickListener {
                    days = n
                    periodButtons()
                    load()
                }
            }, LayoutParams(0, px(46), 1f).apply { marginEnd = px(3) })
        }
    }

    private fun schedule() {
        removeCallbacks(timer)
        if (spec.seconds > 0) postDelayed(timer, spec.seconds * 1000L)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        removeCallbacks(timer)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) schedule()
        return super.dispatchTouchEvent(ev)
    }

    fun close() {
        generation++
        removeCallbacks(timer)
        list.adapter = null
        widgets.close()
    }

    private fun calendarAllowed() = panel.checkSelfPermission(READ_CALENDAR) == PERMISSION_GRANTED

    fun load() {
        if (!active()) return
        removeCallbacks(timer)
        val ticket = ++generation
        val count = days
        val now = ZonedDateTime.now()
        val calendar = needsCalendar && calendarAllowed()
        list.adapter = Lines(listOf(Line("Chargement…")))
        Thread({
            val rows = mutableListOf<Line>()
            val events = if (calendar) runCatching {
                panel.contentResolver.items(Command.Schedule(Command.Schedule.Kind.DAY), now, count)
            }.getOrNull() else null
            for (block in spec.blocks) {
                if (spec.blocks.size > 1) rows.add(Line(block.title.uppercase(Locale.FRANCE), heading = true))
                val limit = spec.limit.takeIf { it > 0 } ?: Int.MAX_VALUE
                when (block) {
                    Block.EVENTS, Block.BIRTHDAYS -> {
                        if (events == null) {
                            rows.add(Line(if (calendar) "Agenda indisponible" else "Accès au calendrier requis"))
                            continue
                        }
                        val items = if (block == Block.EVENTS) events else events.filter { it.isBirthday() }
                        rows.addAll(eventLines(items.take(limit), now))
                        if (items.isEmpty()) rows.add(Line("Rien sur cette période"))
                        if (items.size > limit) rows.add(Line("+ ${items.size - limit} autres"))
                    }
                    Block.NOTICES, Block.MAIL -> {
                        val selected = Boards(panel).prefs.getStringSet(block.sourceKey, emptySet()).orEmpty()
                        val messages = runCatching { NoticeListener.snapshot(panel, selected) }.getOrNull()
                        when {
                            selected.isEmpty() -> rows.add(Line("Choisis tes applications", "Préférences · Widgets natifs · Applis · ${block.title}"))
                            messages == null -> rows.add(Line("Notifications indisponibles", "Vérifie l’accès dans Widgets natifs."))
                            messages.isEmpty() -> rows.add(Line("Aucune notification active"))
                            else -> for (message in messages.take(limit)) {
                                val stamp = Instant.ofEpochMilli(message.time).atZone(now.zone)
                                val preview = listOf(message.app, message.preview).filter { it.isNotBlank() }.joinToString(" · ")
                                rows.add(Line(message.title, preview,
                                    if (stamp.toLocalDate() == now.toLocalDate()) stamp.format(clockText)
                                    else stamp.format(DateTimeFormatter.ofPattern("dd/MM")), notice = message))
                            }
                        }
                    }
                    Block.NOTES -> {
                        val notes = Notes(panel)
                        rows.add(Line("＋ Nouvelle note", if (notes.draft(null) != null) "Brouillon à reprendre"
                            else "Ou dis « Note acheter du pain »", addNote = true))
                        for (note in notes.all().take(limit)) {
                            val stamp = Instant.ofEpochMilli(note.updated).atZone(now.zone)
                            val written = stamp.format(DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm"))
                            rows.add(Line(note.body.take(120), if (notes.draft(note) == null) written
                                else "$written · Brouillon à reprendre", note = note))
                        }
                    }
                    Block.BATTERY -> {
                        val level = panel.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                        rows.add(Line("Batterie", time = if (level != null && level in 0..100) "$level %" else "—"))
                    }
                    Block.WEATHER -> rows.add(Line("Configure ton widget météo dans Mes widgets.", weather = true))
                }
            }
            panel.runOnUiThread {
                if (ticket != generation || !active()) return@runOnUiThread
                if (calendar && !calendarAllowed()) return@runOnUiThread panel.finish()
                if (Block.WEATHER in spec.blocks && weatherView == null) {
                    val weather = Command.Weather("")
                    val height = widgets.settingsFor(weather)?.rows?.takeIf { it > 0 } ?: 3
                    weatherView = widgets.open(weather, false)?.apply {
                        layoutParams = AbsListView.LayoutParams(-1, px(height * 72))
                    }
                }
                list.adapter = Lines(rows)
                schedule()
            }
        }, "Mentor-tableau").start()
    }

    private fun open(row: Line) {
        if (!active()) return
        runCatching {
            if (row.addNote || row.note != null) {
                removeCallbacks(timer)
                panel.editNote(row.note, active, ::load)
                return
            }
            row.notice?.open?.let { if (NoticeListener.enabled(panel)) it.send() }
            row.event?.let {
                if (!calendarAllowed()) return panel.finish()
                val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, it.id)
                panel.startActivity(Intent(Intent.ACTION_VIEW, uri)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, it.start.toInstant().toEpochMilli())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, it.end.toInstant().toEpochMilli()))
            }
        }.onFailure { Toast.makeText(panel, "Ouverture indisponible.", Toast.LENGTH_SHORT).show() }
    }

    private inner class Lines(val data: List<Line>) : BaseAdapter() {
        override fun getCount() = data.size
        override fun getItem(index: Int) = data[index]
        override fun getItemId(index: Int) = index.toLong()
        override fun getItemViewType(position: Int) = if (data[position].weather) -1 else 0
        override fun getView(index: Int, recycled: View?, parent: ViewGroup): View {
            val row = data[index]
            if (row.weather) weatherView?.let { return it }
            val cell = recycled as? Cell ?: Cell()
            cell.bind(row)
            return cell
        }
    }

    private inner class Cell : LinearLayout(panel) {
        val stamp = text("", 14f, true)
        val dot = View(panel)
        val title = text("", 17f, true)
        val detail = text("", 14f)
        init {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(4), px(10), px(4), px(10))
            addView(stamp, px(78), -2)
            addView(dot, LayoutParams(px(8), px(8)).apply { marginEnd = px(10) })
            val group = LinearLayout(panel).apply { orientation = VERTICAL }
            group.addView(title)
            group.addView(detail)
            addView(group, LayoutParams(0,-2,1f))
            stamp.setTextColor(tint(0xffe6ceff))
            detail.setTextColor(tint(0xffe3d9f3))
            detail.maxLines = 3
        }

        fun bind(row: Line) {
            alpha = if (row.faded) .62f else 1f
            stamp.text = row.time
            stamp.visibility = if (row.time.isEmpty()) GONE else VISIBLE
            dot.visibility = if (row.event != null || row.notice != null) VISIBLE else GONE
            dot.background = panel.rounded(row.event?.color ?: tint(0xffc7a6ff), 8)
            title.text = row.title
            title.setTextColor(if (row.heading) tint(0xffdcbcff) else Color.WHITE)
            title.textSize = if (row.heading) 15f else 17f
            detail.text = row.detail
            detail.visibility = if (row.detail.isBlank()) GONE else VISIBLE
            val actionable = row.notice?.open != null || row.event != null || row.note != null || row.addNote
            setOnClickListener(if (actionable) OnClickListener { open(row) } else null)
            isClickable = actionable
        }
    }
}
