package de.jrpie.android.launcher.limits

import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.core.content.edit
import de.jrpie.android.launcher.R
import de.jrpie.android.launcher.preferences.LauncherPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Calendar

/*
 * Blocked apps: the launcher refuses to open them at certain hours, or for a while.
 *
 * Only opening from the launcher is blocked. Android's app timers and focus mode also hide an
 * app's notifications, which is why this exists. There is no "open anyway" on purpose: a
 * notification or Android's own app settings still open the app if it's really needed.
 */

const val BLOCKS_KEY = "apps.blocks"

/**
 * @param days weekdays a period starts on, as in [Calendar.DAY_OF_WEEK]
 * @param from minutes after midnight
 * @param to minutes after midnight; if not after [from], the period ends on the next day
 */
@Serializable
data class BlockedHours(val days: Set<Int>, val from: Int, val to: Int) {

    /** The end of the period at [time], or null if there is none. */
    fun endAt(time: Calendar): Calendar? =
        periods(time, -1..0).filter { (start, end) -> start <= time && time < end }
            .map { it.second }.maxOrNull()

    /** The next time a period ends, whether or not it has started. */
    fun nextEnd(time: Calendar): Calendar? =
        periods(time, -1..7).map { it.second }.filter { it > time }.minOrNull()

    private fun periods(time: Calendar, dayOffsets: IntRange): List<Pair<Calendar, Calendar>> =
        dayOffsets.map { offset -> at(time, offset, 0) }
            .filter { it.get(Calendar.DAY_OF_WEEK) in days }
            .map { day -> Pair(at(day, 0, from), at(day, if (to > from) 0 else 1, to)) }

    // Sets the clock rather than adding minutes, for days when the clocks change.
    private fun at(day: Calendar, offset: Int, minute: Int): Calendar =
        (day.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, offset)
            set(Calendar.HOUR_OF_DAY, minute / 60)
            set(Calendar.MINUTE, minute % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
}

/**
 * @param hours blocked every week at these hours
 * @param until also blocked until this time (milliseconds since 1970)
 */
@Serializable
data class AppBlock(val hours: BlockedHours? = null, val until: Long = 0) {

    /** When the app can be opened again, or null if it isn't blocked at [now]. */
    fun openAgain(now: Calendar): Calendar? {
        var time = now
        // One block can lead straight into the next. Apps that are always blocked never open
        // again, so stop somewhere.
        repeat(20) {
            val ends = listOfNotNull(
                hours?.endAt(time),
                (time.clone() as Calendar).apply { timeInMillis = until }
            )
            time = ends.filter { it > time }.maxOrNull() ?: return time.takeIf { it > now }
        }
        return time
    }
}

fun getBlocks(): Map<String, AppBlock> {
    val json = LauncherPreferences.getSharedPreferences().getString(BLOCKS_KEY, null)
        ?: return emptyMap()
    return Json.decodeFromString(json)
}

fun setBlock(packageName: String, block: AppBlock) {
    val all = getBlocks().toMutableMap()
    val empty = block.hours == null && block.until <= System.currentTimeMillis()
    if (empty) all.remove(packageName) else all[packageName] = block
    LauncherPreferences.getSharedPreferences().edit {
        putString(BLOCKS_KEY, Json.encodeToString(all))
    }
}

/** If the app is blocked now, says until when and returns true: the caller must not open it. */
fun refuseIfBlocked(context: Context, packageName: String): Boolean {
    val end = getBlocks()[packageName]?.openAgain(Calendar.getInstance()) ?: return false
    Toast.makeText(
        context,
        context.getString(
            R.string.block_refused, appLabel(context, packageName), formatEnd(context, end)
        ),
        Toast.LENGTH_SHORT
    ).show()
    return true
}

/** The time, with the weekday if it's more than a day away. */
fun formatEnd(context: Context, end: Calendar): String {
    val far = end.timeInMillis - System.currentTimeMillis() > DateUtils.DAY_IN_MILLIS
    return DateUtils.formatDateTime(
        context, end.timeInMillis,
        DateUtils.FORMAT_SHOW_TIME or
                if (far) DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY else 0
    )
}
