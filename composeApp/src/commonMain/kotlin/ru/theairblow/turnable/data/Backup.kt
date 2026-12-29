package ru.theairblow.turnable.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val BACKUP_FORMAT = "turnable-backup"
private const val BACKUP_VERSION = 1

/** What the user can leave in or out of a backup. */
enum class BackupPart { SETTINGS, CLIENTS, SERVERS }

/**
 * The [parts] a file holds: the app's [preferences] with [BackupPart.SETTINGS], and files from the data directory
 * of every local service, as `serviceId -> relative path -> JSON file`.
 */
@Serializable
data class Backup(
    val format: String,
    val version: Int,
    val parts: Set<BackupPart>,
    val preferences: AppPreferencesData? = null,
    val data: Map<String, Map<String, JsonElement>>,
)

private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

/** The parts a data directory file belongs to; platform accounts serve both clients and servers. */
private fun partsOf(path: String, content: String): Set<BackupPart> = when {
    path == "vk.json" || path == "vkteams.json" -> setOf(BackupPart.CLIENTS, BackupPart.SERVERS)
    path.startsWith("service/groups/") -> setOf(BackupPart.CLIENTS)
    path.startsWith("service/providers/") || path.startsWith("service/usage/") -> setOf(BackupPart.SERVERS)
    // Instance records sit directly in the state directory
    path.startsWith("service/") && path.count { it == '/' } == 1 -> {
        val type = (runCatching { backupJson.parseToJsonElement(content) }.getOrNull() as? JsonObject)?.get("type")
        setOf(if ((type as? JsonPrimitive)?.content == "server") BackupPart.SERVERS else BackupPart.CLIENTS)
    }
    else -> setOf(BackupPart.SETTINGS)
}

private fun Map<String, String>.belongingTo(parts: Set<BackupPart>) =
    filter { (path, content) -> partsOf(path, content).any { it in parts } }

/** [current] files with everything in [parts] replaced by what [incoming] has for them. */
fun mergeServiceData(current: Map<String, String>, incoming: Map<String, String>, parts: Set<BackupPart>): Map<String, String> =
    current - current.belongingTo(parts).keys + incoming.belongingTo(parts)

/** [data] holds the raw text of each service's JSON files. */
fun encodeBackup(parts: Set<BackupPart>, preferences: AppPreferencesData, data: Map<String, Map<String, String>>): String {
    val parsed = data.mapValues { (_, files) ->
        files.belongingTo(parts).mapValues { backupJson.parseToJsonElement(it.value) }
    }
    val settings = preferences.takeIf { BackupPart.SETTINGS in parts }
    return backupJson.encodeToString(Backup(BACKUP_FORMAT, BACKUP_VERSION, parts, settings, parsed))
}

/** Returns null unless [text] is a backup this build can read. */
fun decodeBackup(text: String): Backup? =
    runCatching { backupJson.decodeFromString<Backup>(text) }.getOrNull()
        ?.takeIf { it.format == BACKUP_FORMAT && it.version <= BACKUP_VERSION }
