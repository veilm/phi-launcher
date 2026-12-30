package de.jrpie.android.launcher

import de.jrpie.android.launcher.backup.decodeSettings
import de.jrpie.android.launcher.backup.encodeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsBackupTest {
    @Test
    fun settingsRoundTrip() {
        val all = mapOf(
            "a" to true, "b" to 3, "c" to 5_000_000_000L, "d" to 1.5f, "e" to "ü\"\n",
            "f" to setOf("x", "y")
        )
        assertEquals(all, decodeSettings(encodeSettings(all)))
        assertThrows(Exception::class.java) { decodeSettings("[1]") }
        assertThrows(Exception::class.java) { decodeSettings("not json") }
    }
}
