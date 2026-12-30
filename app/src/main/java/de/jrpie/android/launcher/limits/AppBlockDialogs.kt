package de.jrpie.android.launcher.limits

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import de.jrpie.android.launcher.R
import java.text.DateFormatSymbols
import java.util.Calendar

private val WEEKDAYS = listOf(
    Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY,
    Calendar.SATURDAY, Calendar.SUNDAY
)
private val DEFAULT_HOURS = BlockedHours(WEEKDAYS.toSet(), 23 * 60, 7 * 60)
private val HOURS_TO_BLOCK = listOf(1, 2, 3, 4, 6, 8, 12, 24)

private fun dialog(context: Context) = AlertDialog.Builder(context, R.style.AlertDialogCustom)

fun appLabel(context: Context, packageName: String): String {
    val pm = context.packageManager
    return try {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}

private fun formatMinute(context: Context, minute: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minute / 60)
        set(Calendar.MINUTE, minute % 60)
    }
    return DateFormat.getTimeFormat(context).format(time.time)
}

private fun describe(context: Context, hours: BlockedHours): String {
    val names = DateFormatSymbols.getInstance().shortWeekdays
    val days = if (hours.days.size == 7) {
        context.getString(R.string.block_every_day)
    } else {
        WEEKDAYS.filter { it in hours.days }.joinToString(" ") { names[it] }
    }
    return "$days, ${formatMinute(context, hours.from)} – ${formatMinute(context, hours.to)}"
}

/** What the long-press menu's "Block…" opens. */
fun showBlockDialog(context: Context, packageName: String) {
    val now = Calendar.getInstance()
    val block = getBlocks()[packageName] ?: AppBlock()
    val openAgain = block.openAgain(now)
    val label = appLabel(context, packageName)

    val choices = mutableListOf<Pair<String, () -> Unit>>()
    choices += context.getString(R.string.block_for) to {
        showBlockForDialog(context, packageName, block)
    }
    block.hours?.nextEnd(now)?.let { end ->
        // pointless while the app is blocked until then anyway
        if (openAgain == null || end > openAgain) {
            choices += context.getString(R.string.block_until, formatEnd(context, end)) to {
                setBlock(packageName, block.copy(until = end.timeInMillis))
                refuseIfBlocked(context, packageName)
            }
        }
    }
    val hours = block.hours?.let { context.getString(R.string.block_hours_set, describe(context, it)) }
        ?: context.getString(R.string.block_hours)
    choices += hours to { showBlockedHoursDialog(context, packageName, block) }
    if (block.until > now.timeInMillis) {
        choices += context.getString(R.string.block_end_early) to {
            setBlock(packageName, block.copy(until = 0))
        }
    }

    dialog(context)
        .setTitle(
            if (openAgain == null) label
            else context.getString(R.string.block_refused, label, formatEnd(context, openAgain))
        )
        .setItems(choices.map { it.first }.toTypedArray()) { _, i -> choices[i].second() }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

private fun showBlockForDialog(context: Context, packageName: String, block: AppBlock) {
    val ends = HOURS_TO_BLOCK.map { hours ->
        Calendar.getInstance().apply { add(Calendar.HOUR, hours) }
    }
    val items = HOURS_TO_BLOCK.zip(ends).map { (hours, end) ->
        val duration = context.resources.getQuantityString(R.plurals.block_hours_count, hours, hours)
        // the blocked hours can make it longer
        val opens = block.copy(until = end.timeInMillis).openAgain(Calendar.getInstance()) ?: end
        context.getString(R.string.block_for_item, duration, formatEnd(context, opens))
    }
    dialog(context)
        .setTitle(context.getString(R.string.block_for_title, appLabel(context, packageName)))
        .setItems(items.toTypedArray()) { _, i ->
            setBlock(packageName, block.copy(until = ends[i].timeInMillis))
            refuseIfBlocked(context, packageName)
        }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}

private fun showBlockedHoursDialog(context: Context, packageName: String, block: AppBlock) {
    val initial = block.hours ?: DEFAULT_HOURS
    val days = initial.days.toMutableSet()
    var from = initial.from
    var to = initial.to

    val builder = dialog(context)
    val view = LayoutInflater.from(builder.context).inflate(R.layout.dialog_blocked_hours, null)
    val summary = view.findViewById<TextView>(R.id.dialog_blocked_hours_summary)

    fun time(id: Int) = view.findViewById<View>(id).findViewWithTag<TextView>("time")

    fun update() {
        time(R.id.dialog_blocked_hours_from).text = formatMinute(context, from)
        time(R.id.dialog_blocked_hours_to).text = formatMinute(context, to)
        view.findViewById<TextView>(R.id.dialog_blocked_hours_to_label).setText(
            if (to > from) R.string.block_hours_to else R.string.block_hours_to_next_day
        )
        summary.text = if (days.isEmpty()) {
            context.getString(R.string.block_hours_no_days)
        } else {
            describe(context, BlockedHours(days, from, to))
        }
    }

    fun pickTime(id: Int, get: () -> Int, set: (Int) -> Unit) {
        view.findViewById<View>(id).setOnClickListener {
            TimePickerDialog(context, R.style.AlertDialogCustom, { _, hour, minute ->
                set(hour * 60 + minute)
                update()
            }, get() / 60, get() % 60, DateFormat.is24HourFormat(context)).show()
        }
    }
    pickTime(R.id.dialog_blocked_hours_from, { from }, { from = it })
    pickTime(R.id.dialog_blocked_hours_to, { to }, { to = it })

    val row = view.findViewById<LinearLayout>(R.id.dialog_blocked_hours_days)
    WEEKDAYS.forEach { day ->
        row.addView(dayButton(builder.context, day, day in days) { on ->
            if (on) days.add(day) else days.remove(day)
            update()
        })
    }
    update()

    builder.setTitle(context.getString(R.string.block_hours_title, appLabel(context, packageName)))
        .setView(view)
        .setNegativeButton(android.R.string.cancel, null)
        .setPositiveButton(android.R.string.ok) { _, _ ->
            val hours = if (days.isEmpty()) null else BlockedHours(days, from, to)
            setBlock(packageName, block.copy(hours = hours))
        }
    if (block.hours != null) {
        builder.setNeutralButton(R.string.block_hours_remove) { _, _ ->
            setBlock(packageName, block.copy(hours = null))
        }
    }
    builder.show()
}

/** A circle: filled when the day is on, only an outline when it's off. */
private fun dayButton(
    context: Context, day: Int, checked: Boolean, onChange: (Boolean) -> Unit
): View {
    val dp = context.resources.displayMetrics.density
    val name = DateFormatSymbols.getInstance().weekdays[day]
    val circle = TextView(context).apply {
        text = name.take(1)
        contentDescription = name
        textSize = 15f
        gravity = Gravity.CENTER
        layoutParams = FrameLayout.LayoutParams((38 * dp).toInt(), (38 * dp).toInt(), Gravity.CENTER)
    }

    fun update() {
        val on = circle.isSelected
        circle.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        circle.setTextColor(context.getColor(if (on) R.color.dialog_background else R.color.dialog_text_dim))
        circle.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) setColor(context.getColor(R.color.dialog_accent))
            else setStroke(dp.toInt(), context.getColor(R.color.dialog_field))
        }
    }
    circle.isSelected = checked
    update()

    // the whole column can be tapped
    return FrameLayout(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, (44 * dp).toInt(), 1f)
        addView(circle)
        setOnClickListener {
            circle.isSelected = !circle.isSelected
            update()
            onChange(circle.isSelected)
        }
    }
}

/** Lists the apps that are blocked at some point. */
fun showBlockList(context: Context) {
    val now = Calendar.getInstance()
    val all = getBlocks().toList()
        .filter { (_, block) -> block.hours != null || block.openAgain(now) != null }
        .sortedBy { (app, _) -> appLabel(context, app).lowercase() }
    if (all.isEmpty()) {
        Toast.makeText(context, R.string.block_list_empty, Toast.LENGTH_LONG).show()
        return
    }
    val items = all.map { (app, block) ->
        val end = block.openAgain(now)
            ?.let { context.getString(R.string.block_until_now, formatEnd(context, it)) }
        listOfNotNull(appLabel(context, app), end, block.hours?.let { describe(context, it) })
            .joinToString("\n")
    }
    dialog(context)
        .setTitle(R.string.settings_blocked_apps)
        .setItems(items.toTypedArray()) { _, i -> showBlockDialog(context, all[i].first) }
        .setNegativeButton(android.R.string.cancel, null)
        .show()
}
