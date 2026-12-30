package de.jrpie.android.launcher.limits

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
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
    return "${formatMinute(context, hours.from)} – ${formatMinute(context, hours.to)}, $days"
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
        context.getString(R.string.block_for_item, duration, formatEnd(context, end))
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

    fun updateSummary() {
        summary.text = if (days.isEmpty()) {
            context.getString(R.string.block_hours_no_days)
        } else {
            describe(context, BlockedHours(days, from, to))
        }
    }

    fun timeButton(id: Int, get: () -> Int, set: (Int) -> Unit) {
        view.findViewById<Button>(id).apply {
            text = formatMinute(context, get())
            setOnClickListener {
                TimePickerDialog(builder.context, { _, hour, minute ->
                    set(hour * 60 + minute)
                    text = formatMinute(context, get())
                    updateSummary()
                }, get() / 60, get() % 60, DateFormat.is24HourFormat(context)).show()
            }
        }
    }
    timeButton(R.id.dialog_blocked_hours_from, { from }, { from = it })
    timeButton(R.id.dialog_blocked_hours_to, { to }, { to = it })

    val row = view.findViewById<LinearLayout>(R.id.dialog_blocked_hours_days)
    WEEKDAYS.forEach { day ->
        row.addView(dayButton(builder.context, day, summary.currentTextColor, day in days) { on ->
            if (on) days.add(day) else days.remove(day)
            updateSummary()
        })
    }
    updateSummary()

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

/** Filled when the day is on, a faint outline when it's off. */
private fun dayButton(
    context: Context, day: Int, color: Int, checked: Boolean, onChange: (Boolean) -> Unit
) = CheckedTextView(context).apply {
    val dp = resources.displayMetrics.density
    val name = DateFormatSymbols.getInstance().weekdays[day]
    text = name.take(2)
    contentDescription = name
    gravity = Gravity.CENTER
    layoutParams = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
        setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
    }

    fun update() {
        val faint = ColorUtils.setAlphaComponent(color, 110)
        val inverse = if (ColorUtils.calculateLuminance(color or (0xff shl 24)) > 0.5) Color.BLACK else Color.WHITE
        setTextColor(if (isChecked) inverse else faint)
        background = GradientDrawable().apply {
            cornerRadius = 8 * dp
            if (isChecked) setColor(color) else setStroke(dp.toInt(), faint)
        }
    }
    isChecked = checked
    update()
    setOnClickListener {
        isChecked = !isChecked
        update()
        onChange(isChecked)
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
