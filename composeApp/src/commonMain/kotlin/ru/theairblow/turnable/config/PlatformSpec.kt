package ru.theairblow.turnable.config

import ru.theairblow.turnable.proto.PlatformPreview

/** One platform entry a config offers; [id] alone names it unless another server uses the same ID. */
data class PlatformKey(val serverId: String, val id: String) {
    /** What a platform spec calls this entry: `id`, or `server/id` when [qualified]. */
    fun label(qualified: Boolean): String = if (qualified) "$serverId/$id" else id
}

/** The platform spec of a client: [included] in the order they are tried, [excluded] kept out entirely. */
data class PlatformSelection(
    val included: List<PlatformKey> = emptyList(),
    val excluded: List<PlatformKey> = emptyList(),
) {
    fun toggle(key: PlatformKey): PlatformSelection =
        if (key in excluded) copy(included = included + key, excluded = excluded - key)
        else if (key in included) copy(included = included - key, excluded = excluded + key)
        else copy(included = included + key)

    fun move(key: PlatformKey, up: Boolean): PlatformSelection {
        val i = included.indexOf(key)
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in included.indices) return this
        return copy(included = included.toMutableList().also { it[i] = it[j]; it[j] = key })
    }

    /** `id,...` in order, then `!id` for every excluded entry, then `@` so new platforms land at the bottom. */
    fun toSpec(qualified: (PlatformKey) -> Boolean): String =
        (included.map { it.label(qualified(it)) } +
            excluded.map { "!" + it.label(qualified(it)) } +
            "@").joinToString(",")
}

/** Parses a platform spec against what the config offers, adding entries it does not name at the end. */
fun parsePlatformSpec(spec: String, available: List<PlatformPreview>): PlatformSelection {
    val keys = available.map { PlatformKey(it.serverId, it.id) }
    val included = mutableListOf<PlatformKey>()
    val excluded = mutableListOf<PlatformKey>()
    fun resolve(token: String): List<PlatformKey> {
        val server = if ('/' in token) token.substringBefore('/') else ""
        val id = token.substringAfter('/')
        return keys.filter { it.id == id && (server.isEmpty() || it.serverId == server) }
    }
    for (raw in spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }) {
        when {
            raw == "@" -> keys.filterNot { it in included || it in excluded }.forEach { included += it }
            // An exclusion wins wherever it sits in the list, so it also drops an earlier mention
            raw.startsWith("!") -> resolve(raw.removePrefix("!")).forEach {
                if (it !in excluded) excluded += it
                included -= it
            }
            else -> resolve(raw).forEach { if (it !in included && it !in excluded) included += it }
        }
    }
    // Entries the spec does not name are new, and `@` at the end would try them last
    keys.filterNot { it in included || it in excluded }.forEach { included += it }
    return PlatformSelection(included, excluded)
}

/** Qualifies an entry as `server/id` only when another server uses the same entry ID. */
fun qualifier(selection: PlatformSelection): (PlatformKey) -> Boolean {
    val all = (selection.included + selection.excluded).groupingBy { it.id }.eachCount()
    return { key -> (all[key.id] ?: 0) > 1 }
}
