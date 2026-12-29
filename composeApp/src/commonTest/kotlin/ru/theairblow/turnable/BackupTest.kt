package ru.theairblow.turnable

import ru.theairblow.turnable.data.AppPreferencesData
import ru.theairblow.turnable.data.BackupPart
import ru.theairblow.turnable.data.ServiceConfig
import ru.theairblow.turnable.data.ServiceType
import ru.theairblow.turnable.data.ThemeMode
import ru.theairblow.turnable.data.decodeBackup
import ru.theairblow.turnable.data.encodeBackup
import ru.theairblow.turnable.data.mergeServiceData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BackupTest {
    private val preferences = AppPreferencesData(
        services = listOf(ServiceConfig("local", "Phone", ServiceType.LOCAL, logLevel = "warn")),
        selectedServiceId = "local",
        themeMode = ThemeMode.DARK,
    )
    private val files = mapOf(
        "service/c.json" to """{"type":"client","big":9007199254740993}""",
        "service/s.json" to """{"type":"server"}""",
        "service/groups/g.json" to "{}",
        "service/providers/p.json" to "{}",
        "service/flags/flags.json" to "{}",
        "vk.json" to "{}",
    )

    @Test
    fun roundTripsEverything() {
        val text = encodeBackup(BackupPart.entries.toSet(), preferences, mapOf("local" to files))
        val backup = assertNotNull(decodeBackup(text))
        assertEquals(preferences, backup.preferences)
        assertEquals(files, backup.data.getValue("local").mapValues { it.value.toString() })
    }

    @Test
    fun leavesOutUnselectedParts() {
        val backup = assertNotNull(decodeBackup(encodeBackup(setOf(BackupPart.SERVERS), preferences, mapOf("local" to files))))
        assertNull(backup.preferences)
        assertEquals(setOf("service/s.json", "service/providers/p.json", "vk.json"), backup.data.getValue("local").keys)
    }

    @Test
    fun mergeTouchesOnlyChosenParts() {
        val current = mapOf("service/old.json" to """{"type":"client"}""", "service/s.json" to """{"type":"server"}""")
        val merged = mergeServiceData(current, files, setOf(BackupPart.CLIENTS))
        assertEquals(setOf("service/s.json", "service/c.json", "service/groups/g.json", "vk.json"), merged.keys)
    }

    @Test
    fun rejectsOtherFiles() {
        assertNull(decodeBackup("{}"))
        assertNull(decodeBackup("not json"))
        assertNull(decodeBackup("""{"format":"other","version":1,"parts":[],"data":{}}"""))
        assertNull(decodeBackup("""{"format":"turnable-backup","version":2,"parts":[],"data":{}}"""))
    }
}
