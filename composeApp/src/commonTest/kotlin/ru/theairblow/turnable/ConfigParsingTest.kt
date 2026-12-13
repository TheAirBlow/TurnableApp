package ru.theairblow.turnable

import ru.theairblow.turnable.config.PORTS_PER_ENTRY
import ru.theairblow.turnable.config.listenAddrsFor
import ru.theairblow.turnable.config.parsePlatformSpec
import ru.theairblow.turnable.config.qualifier
import ru.theairblow.turnable.config.randomLocalPort
import ru.theairblow.turnable.config.splitConfigs
import ru.theairblow.turnable.proto.PlatformPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConfigParsingTest {
    private val platforms = listOf(
        PlatformPreview("main", "vk-turn", "vk", "VK TURN", priority = 10),
        PlatformPreview("main", "vkteams", "vkteams", "VK Teams", priority = 5),
        PlatformPreview("backup", "vk-turn", "vk", "Backup TURN", priority = 1),
    )

    @Test
    fun specKeepsEveryIdAndEndsWithTheRestMarker() {
        val selection = parsePlatformSpec("", platforms)
        assertEquals(platforms.map { it.id }, selection.included.map { it.id })
        assertEquals("main/vk-turn,vkteams,backup/vk-turn,@", selection.toSpec(qualifier(selection)))
    }

    @Test
    fun exclusionsAndNewEntriesFollowTheSpec() {
        val parsed = parsePlatformSpec("vkteams,@,!main/vk-turn", platforms)
        assertEquals(listOf("main/vkteams", "backup/vk-turn"), parsed.included.map { "${it.serverId}/${it.id}" })
        assertEquals(listOf("main/vk-turn"), parsed.excluded.map { "${it.serverId}/${it.id}" })
        val spec = parsed.toSpec(qualifier(parsed))
        assertTrue(spec.endsWith(",@"), spec)
        // Every entry is named, either to try it or to skip it
        assertTrue(spec.split(',').filter { it != "@" }.size == platforms.size, spec)
    }

    @Test
    fun togglingAndMovingKeepsTheSelectionConsistent() {
        var selection = parsePlatformSpec("", platforms)
        val key = selection.included.first()
        selection = selection.toggle(key)
        assertTrue(key in selection.excluded && key !in selection.included)
        selection = selection.toggle(key)
        assertTrue(key in selection.included)
        val moved = selection.move(selection.included.last(), up = true)
        assertEquals(selection.included.last(), moved.included[selection.included.size - 2])
    }

    @Test
    fun randomPortBlocksNeverOverlapTakenPorts() {
        val taken = (20000 until 40000).filter { it % 100 < 50 }.toSet()
        repeat(200) {
            val p = randomLocalPort(taken)
            assertEquals(emptyList(), (p until p + PORTS_PER_ENTRY).filter { it in taken })
        }
    }

    @Test
    fun listenAddressesFollowPortHintsInRouteOrder() {
        assertEquals(listOf("127.0.0.1:30000"), listenAddrsFor(emptyList(), 30000))
        assertEquals(listOf("127.0.0.1:30000", "127.0.0.1:9443"), listenAddrsFor(listOf(0, 9443), 30000))
    }

    @Test
    fun splitConfigsKeepsJsonWholeAndIgnoresBracesInStrings() {
        val text = "turnable://one\n{\n  \"name\": \"a } b\",\n  \"x\": {\"y\": 1}\n}\nturnable://two"
        val parts = splitConfigs(text)
        assertEquals(3, parts.size)
        assertEquals("turnable://two", parts[2])
    }
}
