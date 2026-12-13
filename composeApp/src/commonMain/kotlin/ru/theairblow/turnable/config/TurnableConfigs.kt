@file:OptIn(ExperimentalSerializationApi::class)

package ru.theairblow.turnable.config

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Transient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

// JSON shapes of Turnable configs (see turnable/docs/client/CONFIG.md and docs/server/CONFIG.md).

/** Known option values, with the recommended one first. */
object Choices {
    val platforms = listOf("vk", "vkteams")
    val cloaks = listOf("srtp", "mask", "none")
    val sockets = listOf("udp", "tcp")
    val clientTypes = listOf("relay", "direct")
    val vkTypes = listOf("turn")
    val nameStrategies = listOf("concat", "force", "first")
}

/** A required field a form still leaves empty. The UI supplies the label. */
enum class MissingField {
    UUID, GATEWAY, SERVER_PUBLIC_KEY, ROUTE_ID, ROUTE_TARGET, PLATFORM, PLATFORM_ENTRY,
    LISTEN_ADDRESS, KEY_PAIR, PROVIDER, SERVER,
}

/** Defaults are dropped from the output, except fields marked @EncodeDefault that the service needs to see. */
val ConfigJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = false
    explicitNulls = false
    prettyPrint = true
    prettyPrintIndent = "  "
}

/** The platform's own section, named after the platform ID; [type] is the only thing Turnable needs today. */
@Serializable
data class PlatformSection(val type: String = "")

/** One way of reaching a server, keyed by entry ID. */
@Serializable
data class ClientPlatformEntry(
    @EncodeDefault val platform: String = "vk",
    @SerialName("signaling_only") val signalingOnly: Boolean = false,
    val name: String = "",
    val priority: Int = 0,
    val turn: TurnSection? = null,
    val vk: PlatformSection? = null,
    val vkteams: PlatformSection? = null,
)

@Serializable
data class TurnSection(val peers: Int = 0)

@Serializable
data class Fallback(
    val retries: Int = 0,
    @SerialName("randomize_order") val randomizeOrder: Boolean = false,
)

@Serializable
data class ClientServer(
    val platforms: Map<String, ClientPlatformEntry> = emptyMap(),
    @EncodeDefault @SerialName("pub_key") val pubKey: String = "",
    @EncodeDefault val gateway: String = "",
    val cloak: String = "",
    val fallback: Fallback? = null,
)

/** Routes are keyed by ID in the JSON, so [routeId] only mirrors the key for the form. */
@Serializable
data class ClientRoute(
    @Transient val routeId: String = "",
    @EncodeDefault val socket: String = "udp",
    @SerialName("port_hint") val portHint: Int = 0,
    val name: String = "",
)

/** A client config in JSON; URL configs are the same data, compressed and base64url-encoded. */
@Serializable
data class ClientConfig(
    @EncodeDefault val type: String = "relay",
    val servers: Map<String, ClientServer> = emptyMap(),
    @EncodeDefault val uuid: String = "",
    val routes: Map<String, ClientRoute> = emptyMap(),
    val name: String = "",
)

/** A single server config, as passed to StartServerRequest.config. */
@Serializable
data class ServerConfig(
    @EncodeDefault val type: String = "relay",
    @EncodeDefault val provider: String = "",
    val platforms: Map<String, ClientPlatformEntry> = emptyMap(),
    @EncodeDefault @SerialName("pub_key") val pubKey: String = "",
    @SerialName("priv_key") val privKey: String = "",
    @EncodeDefault @SerialName("listen_addr") val listenAddr: String = "",
    val gateway: String = "",
    val cloak: String = "",
    val public: Boolean = false,
    @SerialName("signaling_only") val signalingOnly: Boolean = false,
    val grace: String = "",
    val fallback: Fallback? = null,
)

/** Provider config accepted by AddProviderRequest: `raw` embeds routes/users, `json` points at a file on the service host. */
@Serializable
data class ProviderConfig(
    @EncodeDefault val type: String = "raw",
    val path: String = "",
    val routes: Map<String, RouteConfig>? = null,
    val users: Map<String, UserConfig>? = null,
)

/** Route names may be a plain string or the object form with rules for configs holding several routes. */
@Serializable
data class RouteName(
    val singular: String = "",
    val multiple: NameMultiple? = null,
)

@Serializable
data class NameMultiple(
    val strategy: String = "",
    val delimiter: String = "",
    val priority: Int = 0,
    val override: String = "",
)

@Serializable
data class RouteConfig(
    val target: String = "",
    val socket: String = "",
    @SerialName("port_hint") val portHint: Int = 0,
    val name: RouteName? = null,
    val public: Boolean = false,
)

@Serializable
data class AccessConfig(
    val allowed: List<String> = emptyList(),
    val disallowed: List<String> = emptyList(),
    val overrides: Map<String, String> = emptyMap(),
)

@Serializable
data class ServerAccessConfig(
    val allowed: List<String> = emptyList(),
    val disallowed: List<String> = emptyList(),
    val overrides: Map<String, String> = emptyMap(),
)

@Serializable
data class UserConfig(
    val routes: AccessConfig? = null,
    val servers: Map<String, ServerAccessConfig> = emptyMap(),
)

fun parseClientConfig(text: String): ClientConfig? =
    runCatching { ConfigJson.decodeFromString<ClientConfig>(text) }.getOrNull()

fun parseServerConfig(text: String): ServerConfig? =
    runCatching { ConfigJson.decodeFromString<ServerConfig>(text) }.getOrNull()

/** Re-indents a JSON document for display; returns [text] unchanged if it isn't JSON. */
fun prettyJson(text: String): String =
    runCatching { ConfigJson.encodeToString(JsonElement.serializer(), ConfigJson.parseToJsonElement(text)) }.getOrDefault(text)

/** Splits pasted text into separate configs: one per line, with multi-line JSON objects kept whole. */
fun splitConfigs(text: String): List<String> {
    val results = mutableListOf<String>()
    val current = StringBuilder()
    var depth = 0
    var inString = false
    var escaped = false
    fun flush() {
        current.toString().trim().takeIf { it.isNotEmpty() }?.let(results::add)
        current.clear()
    }
    for (ch in text) {
        current.append(ch)
        if (inString) {
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == '"' -> inString = false
            }
            continue
        }
        when (ch) {
            '"' -> if (depth > 0) inString = true
            '{' -> depth++
            '}' -> if (--depth == 0) flush()
            '\n' -> if (depth == 0) flush()
        }
    }
    flush()
    return results
}

/** The display name a config carries: its JSON `name` or URL `#fragment`. */
fun configDisplayName(config: String): String? {
    val trimmed = config.trim()
    if (trimmed.startsWith("{")) {
        return parseClientConfig(trimmed)?.name?.trim()?.takeIf { it.isNotEmpty() }
    }
    val hash = trimmed.indexOf('#')
    if (hash >= 0 && hash < trimmed.lastIndex) {
        return percentDecode(trimmed.substring(hash + 1)).trim().takeIf { it.isNotEmpty() }
    }
    return null
}

/** Decodes %XX escapes (UTF-8). */
fun percentDecode(s: String): String {
    if ('%' !in s) return s
    val out = ArrayList<Byte>(s.length)
    var i = 0
    while (i < s.length) {
        val hex = if (s[i] == '%' && i + 2 <= s.lastIndex) s.substring(i + 1, i + 3).toIntOrNull(16) else null
        if (hex != null) {
            out += hex.toByte(); i += 3
        } else {
            s[i].toString().encodeToByteArray().forEach { out += it }; i++
        }
    }
    return out.toByteArray().decodeToString()
}

/** Required fields still empty in a client form; empty when the config can be sent for validation. */
fun ClientConfig.missingFields(): List<MissingField> = buildList {
    if (uuid.isBlank()) add(MissingField.UUID)
    if (servers.isEmpty()) add(MissingField.SERVER)
    servers.forEach { (_, s) ->
        if (type == "relay" && s.pubKey.isBlank()) add(MissingField.SERVER_PUBLIC_KEY)
        if (s.gateway.isBlank()) add(MissingField.GATEWAY)
        if (s.platforms.isEmpty()) add(MissingField.PLATFORM_ENTRY)
        s.platforms.values.forEach { if (it.platform.isBlank()) add(MissingField.PLATFORM) }
    }
    if (routes.isEmpty()) add(MissingField.ROUTE_ID)
    routes.forEach { (id, _) -> if (id.isBlank()) add(MissingField.ROUTE_ID) }
}

/** Required fields still empty in a server form. */
fun ServerConfig.missingFields(): List<MissingField> = buildList {
    if (provider.isBlank()) add(MissingField.PROVIDER)
    if (platforms.isEmpty()) add(MissingField.PLATFORM_ENTRY)
    platforms.values.forEach { if (it.platform.isBlank()) add(MissingField.PLATFORM) }
    if (listenAddr.isBlank()) add(MissingField.LISTEN_ADDRESS)
    if (pubKey.isBlank() || privKey.isBlank()) add(MissingField.KEY_PAIR)
}

/** The platform's section for [platform], keeping only the one that applies. */
fun ClientPlatformEntry.normalized(): ClientPlatformEntry = copy(
    vk = if (platform == "vk") vk ?: PlatformSection("turn") else null,
    vkteams = if (platform == "vkteams") vkteams ?: PlatformSection() else null,
    turn = if (platform == "vk" || platform == "vkteams") turn else null,
)
