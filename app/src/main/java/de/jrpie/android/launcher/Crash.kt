package de.jrpie.android.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.util.Log
import java.io.File

/*
 * After a crash, the home screen says so the next time it opens. No notification: that would mean
 * asking for the permission to send them, only for this.
 *
 * The last crash also stays readable with ADB, next to the settings:
 *   adb shell cat /sdcard/Android/data/net.crease.launcher/files/last-crash.txt
 */

private fun unseenCrash(context: Context) = File(context.filesDir, "crash.txt")

fun saveCrash(context: Context, throwable: Throwable) {
    Log.e("Launcher", "Crash", throwable)
    val report = "${getDeviceInfo()}\n\n${throwable.stackTraceToString()}"
    try {
        unseenCrash(context).writeText(report)
        context.getExternalFilesDir(null)?.let { File(it, "last-crash.txt").writeText(report) }
    } catch (e: Exception) {
        Log.e("Launcher", "Couldn't save the crash", e)
    }
}

fun showCrashIfAny(activity: Activity) {
    val file = unseenCrash(activity)
    if (!file.exists()) return
    val report = file.readText()
    // first, so that a crash in here can't repeat
    file.delete()
    AlertDialog.Builder(activity, R.style.AlertDialogCustom)
        .setTitle(R.string.crash_title)
        .setMessage(R.string.crash_message)
        .setPositiveButton(android.R.string.ok, null)
        .setNeutralButton(R.string.crash_copy) { _, _ -> copyToClipboard(activity, report) }
        .show()
}
