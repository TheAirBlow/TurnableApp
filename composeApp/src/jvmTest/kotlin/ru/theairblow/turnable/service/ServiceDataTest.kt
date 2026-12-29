package ru.theairblow.turnable.service

import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServiceDataTest {
    @Test
    fun importReplacesDataAndStaysInside() = runBlocking {
        val base = Files.createTempDirectory("turnable-data").toFile()
        try {
            val host = JvmLocalServiceHost(base, assetName = null)
            val files = mapOf("vk.json" to "{}", "service/groups/g1.json" to """{"id":"g1"}""")
            host.importData("local", mapOf("service/old.json" to "{}"))
            host.importData("local", files)
            assertEquals(files, host.exportData("local"))

            assertFailsWith<IllegalArgumentException> { host.importData("local", mapOf("../escaped.json" to "{}")) }
            assertFailsWith<IllegalArgumentException> { host.importData("..", files) }
            assertFalse(File(base, "services/local/escaped.json").exists())
            assertEquals(files, host.exportData("local"))
        } finally {
            base.deleteRecursively()
        }
    }

    @Test
    fun customCoreIsCopiedIntoStorage() = runBlocking {
        val base = Files.createTempDirectory("turnable-core").toFile()
        try {
            val host = JvmLocalServiceHost(base, assetName = null)
            val picked = File(base, "picked").apply { writeText("core") }
            assertFalse(host.hasCore("local"))
            host.installCore("local", picked.path)
            picked.delete()
            assertTrue(host.hasCore("local"))
            assertTrue(File(base, "cores/local/turnable").canExecute())
        } finally {
            base.deleteRecursively()
        }
    }
}
