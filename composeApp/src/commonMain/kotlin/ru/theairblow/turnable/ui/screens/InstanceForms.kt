package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.config.Choices
import ru.theairblow.turnable.config.ClientConfig
import ru.theairblow.turnable.config.ClientPlatformEntry
import ru.theairblow.turnable.config.ClientRoute
import ru.theairblow.turnable.config.ClientServer
import ru.theairblow.turnable.config.ConfigJson
import ru.theairblow.turnable.config.Fallback
import ru.theairblow.turnable.config.MissingField
import ru.theairblow.turnable.config.PlatformSection
import ru.theairblow.turnable.config.ServerConfig
import ru.theairblow.turnable.config.TurnSection
import ru.theairblow.turnable.config.configDisplayName
import ru.theairblow.turnable.config.listenAddrPattern
import ru.theairblow.turnable.config.missingFields
import ru.theairblow.turnable.config.parseClientConfig
import ru.theairblow.turnable.config.parseServerConfig
import ru.theairblow.turnable.config.splitConfigs
import ru.theairblow.turnable.proto.ClientRouteInfo
import ru.theairblow.turnable.proto.GetInstanceResponse
import ru.theairblow.turnable.proto.GroupInfo
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.PlatformPreview
import ru.theairblow.turnable.proto.StartServerRequest
import ru.theairblow.turnable.proto.displayName
import ru.theairblow.turnable.service.generateServiceKeyPair
import ru.theairblow.turnable.ui.components.DropdownField
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.FormSection
import ru.theairblow.turnable.ui.components.InfoRow
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.components.rememberClipboardReader
import ru.theairblow.turnable.ui.theme.TurnableTheme
import ru.theairblow.turnable.viewmodel.AppViewModel
import turnable.composeapp.generated.resources.*
import kotlin.io.encoding.Base64

private enum class ConfigMode { FORM, RAW }

data class ClientEditPayload(
    val name: String,
    val autostart: Boolean?,
    val addrs: List<String>,
    val resetAddrs: Boolean,
    val config: String?,
    val groupId: String?,
    val serverId: String?,
    val spec: String?,
    val force: Boolean?,
    val retries: Int?,
    val resetRetries: Boolean,
    val option: Int?,
    val optionName: String?,
)

data class ServerEditPayload(
    val name: String?,
    val autostart: Boolean?,
    val serverId: String?,
    val providerUuid: String?,
    val config: String?,
)

@Composable
private fun ModeSwitch(mode: ConfigMode, rawLabel: String, onChange: (ConfigMode) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ConfigMode.entries.forEachIndexed { i, m ->
            SegmentedButton(mode == m, { onChange(m) }, SegmentedButtonDefaults.itemShape(i, ConfigMode.entries.size)) {
                Text(if (m == ConfigMode.RAW) rawLabel else stringResource(Res.string.form_mode_form))
            }
        }
    }
}

/** Shared name / instance ID / autostart fields. */
@Composable
private fun InstanceIdentityFields(
    name: String, onName: (String) -> Unit,
    id: String, onId: (String) -> Unit,
    autostart: Boolean, onAutostart: (Boolean) -> Unit,
) {
    TextInput(name, onName, stringResource(Res.string.form_name))
    TextInput(
        id, { onId(it.filterNot { c -> c == '/' || c == '\\' }) }, stringResource(Res.string.form_instance_id),
        mono = true,
    )
    SwitchRow(
        stringResource(Res.string.form_autostart), autostart, onAutostart,
        stringResource(Res.string.form_autostart_hint),
    )
}

private fun MissingField.labelRes(): StringResource = when (this) {
    MissingField.UUID -> Res.string.missing_user_uuid
    MissingField.GATEWAY -> Res.string.missing_gateway
    MissingField.SERVER_PUBLIC_KEY -> Res.string.missing_server_public_key
    MissingField.ROUTE_ID -> Res.string.missing_route_id
    MissingField.ROUTE_TARGET -> Res.string.missing_route_target
    MissingField.PLATFORM -> Res.string.missing_platform
    MissingField.PLATFORM_ENTRY -> Res.string.missing_platform_entry
    MissingField.LISTEN_ADDRESS -> Res.string.missing_listen_address
    MissingField.KEY_PAIR -> Res.string.missing_key_pair
    MissingField.PROVIDER -> Res.string.missing_provider
    MissingField.SERVER -> Res.string.missing_server
}

/** Scrolling form body with a fixed note under the top bar. */
@Composable
private fun FormBody(padding: PaddingValues, note: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding)) {
        if (note != null) Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

/** Note listing required fields that are still empty, or null when none are. */
@Composable
private fun missingSubtitle(missing: List<MissingField>): String? {
    if (missing.isEmpty()) return null
    val labels = missing.distinct().map { stringResource(it.labelRes()) }
    return stringResource(Res.string.form_still_needed, labels.joinToString(", "))
}

/** A banner stating whether the service accepted the config. */
@Composable
internal fun ValidationResult(valid: Boolean?, error: String?) {
    when {
        error != null -> ErrorBanner(error)
        valid == true -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.CheckCircle, null, tint = TurnableTheme.status.online, modifier = Modifier.size(18.dp))
            Text(
                stringResource(Res.string.form_config_accepted),
                style = MaterialTheme.typography.bodyMedium, color = TurnableTheme.status.online,
            )
        }
    }
}

/** Validates [config] with the service after typing pauses. */
@Composable
internal fun rememberValidation(config: String, validate: suspend (String) -> Pair<Boolean, String>): Pair<Boolean?, String?> {
    var state by remember { mutableStateOf<Pair<Boolean?, String?>>(null to null) }
    LaunchedEffect(config) {
        if (config.isBlank()) { state = null to null; return@LaunchedEffect }
        delay(500)
        val (ok, err) = validate(config)
        state = ok to err.ifBlank { null }?.takeIf { !ok }
    }
    return state
}

// ─── Platform entries ─────────────────────────────────────────────────────────

/** One platform entry of a client or server config. */
@Composable
private fun PlatformEntryFields(
    id: String,
    entry: ClientPlatformEntry,
    onId: (String) -> Unit,
    onChange: (ClientPlatformEntry) -> Unit,
    onRemove: (() -> Unit)?,
    index: Int,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.form_platform_n, index + 1),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (onRemove != null) IconButton(onClick = onRemove, Modifier.size(32.dp)) {
                Icon(Icons.Default.RemoveCircleOutline, stringResource(Res.string.form_remove_platform), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
        TextInput(id, { onId(it.trim()) }, stringResource(Res.string.form_platform_id), mono = true)
        DropdownField(stringResource(Res.string.form_platform), entry.platform, Choices.platforms, {
            onChange(entry.copy(platform = it, vk = null, vkteams = null).normalize())
        })
        TextInput(entry.name, { onChange(entry.copy(name = it)) }, stringResource(Res.string.form_platform_name))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(
                entry.priority.takeIf { it != 0 }?.toString().orEmpty(),
                { onChange(entry.copy(priority = it.filter { c -> c.isDigit() || c == '-' }.take(4).toIntOrNull() ?: 0)) },
                stringResource(Res.string.form_priority), Modifier.weight(1f), numeric = true,
            )
            TextInput(
                entry.turn?.peers?.takeIf { it > 0 }?.toString().orEmpty(),
                {
                    val peers = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0
                    onChange(entry.copy(turn = if (peers > 0) TurnSection(peers) else null))
                },
                stringResource(Res.string.form_peers), Modifier.weight(1f), numeric = true,
            )
        }
        SwitchRow(
            stringResource(Res.string.form_signaling_only), entry.signalingOnly, { onChange(entry.copy(signalingOnly = it)) },
            stringResource(Res.string.form_signaling_only_hint),
        )
    }
}

private fun ClientPlatformEntry.normalize(): ClientPlatformEntry = copy(
    vk = if (platform == "vk") PlatformSection("turn") else null,
    vkteams = if (platform == "vkteams") PlatformSection() else null,
)

/** Adds platform entries to a map keyed by entry ID. */
@Composable
private fun PlatformMapEditor(
    entries: Map<String, ClientPlatformEntry>,
    onChange: (Map<String, ClientPlatformEntry>) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.form_platforms),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    var n = entries.size + 1
                    while (entries.containsKey("platform-$n")) n++
                    onChange(LinkedHashMap(entries).also { it["platform-$n"] = ClientPlatformEntry().normalize() })
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(Icons.Default.Add, stringResource(Res.string.form_add_platform), Modifier.size(20.dp))
            }
        }
        entries.entries.forEachIndexed { i, (id, entry) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PlatformEntryFields(
                id, entry,
                onId = { next ->
                    if (next == id) return@PlatformEntryFields
                    onChange(entries.keys.toList().let { keys ->
                        LinkedHashMap<String, ClientPlatformEntry>().apply {
                            keys.forEach { k -> put(if (k == id) next else k, entries.getValue(k)) }
                        }
                    })
                },
                onChange = { updated -> onChange(LinkedHashMap(entries).also { it[id] = updated }) },
                onRemove = { onChange(LinkedHashMap(entries).also { it.remove(id) }) },
                index = i,
            )
        }
    }
}

// ─── Server ───────────────────────────────────────────────────────────────────

@Composable
fun CreateServerPane(vm: AppViewModel, onClose: () -> Unit, onCreated: (String) -> Unit) {
    val providers by vm.providers.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(ConfigMode.FORM) }
    var name by remember { mutableStateOf("") }
    var instanceId by remember { mutableStateOf("") }
    var autostart by remember { mutableStateOf(true) }
    var serverId by remember { mutableStateOf("main") }
    var providerUuid by remember { mutableStateOf(providers.firstOrNull()?.uuid ?: "") }
    var form by remember { mutableStateOf(ServerConfig()) }
    var raw by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(providers) {
        if (providerUuid.isBlank()) providers.firstOrNull()?.uuid?.let { providerUuid = it }
    }

    val config = if (mode == ConfigMode.FORM) ConfigJson.encodeToString(ServerConfig.serializer(), form.copy(provider = providerUuid)) else raw.trim()
    val missing = if (mode == ConfigMode.FORM) form.copy(provider = providerUuid.ifBlank { " " }).missingFields().filterNot { it == MissingField.PLATFORM } else emptyList()
    val (valid, validationError) = rememberValidation(if (missing.isEmpty()) config else "") { c ->
        vm.request { validateServerConfig(c) }.fold({ it.valid to it.error }, { false to (it.message ?: "") })
    }
    val canStart = providerUuid.isNotBlank() && config.isNotBlank() && missing.isEmpty() && !submitting
    val selectPlaceholder = stringResource(Res.string.form_select_placeholder)

    Scaffold(topBar = {
        PaneTopBar(stringResource(Res.string.form_server_new_title), onBack = onClose, busy = submitting) {
            TextButton(enabled = canStart, onClick = {
                scope.launch {
                    submitting = true; error = null
                    vm.request { startServer(StartServerRequest(config, instanceId.trim(), name.trim(), autostart, providerUuid, serverId.trim())) }
                        .onSuccess { vm.refresh(); onCreated(it) }.onFailure { error = it.message }
                    submitting = false
                }
            }) { Text(stringResource(Res.string.action_start)) }
        }
    }) { padding ->
        FormBody(padding, missingSubtitle(missing)) {
            error?.let { ErrorBanner(it) { error = null } }
            InstanceIdentityFields(
                name, { name = it }, instanceId, { instanceId = it }, autostart, { autostart = it },
            )
            TextInput(
                serverId, { serverId = it.trim() }, stringResource(Res.string.form_server_id),
                mono = true, supporting = stringResource(Res.string.form_server_id_hint),
            )

            FormSection(stringResource(Res.string.form_provider_section))
            if (providers.isEmpty()) {
                ErrorBanner(stringResource(Res.string.form_no_provider_error))
            } else {
                DropdownField(
                    stringResource(Res.string.form_provider), providers.firstOrNull { it.uuid == providerUuid }, providers,
                    { providerUuid = it?.uuid.orEmpty() },
                    describe = { it?.name ?: selectPlaceholder },
                )
            }

            FormSection(stringResource(Res.string.form_configuration))
            ModeSwitch(mode, stringResource(Res.string.form_mode_json)) { target ->
                if (target == ConfigMode.FORM && mode == ConfigMode.RAW) parseServerConfig(raw)?.let { form = it }
                if (target == ConfigMode.RAW && mode == ConfigMode.FORM) raw = ConfigJson.encodeToString(ServerConfig.serializer(), form.copy(provider = providerUuid))
                mode = target
            }
            if (mode == ConfigMode.FORM) ServerConfigFields(form) { form = it }
            else TextInput(
                raw, { raw = it }, stringResource(Res.string.form_server_config_json),
                mono = true, singleLine = false, minLines = 8,
            )
            ValidationResult(valid, validationError)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun EditServerPane(
    vm: AppViewModel,
    info: InstanceInfo,
    details: GetInstanceResponse,
    onClose: () -> Unit,
    onSave: (ServerEditPayload) -> Unit,
) {
    val providers by vm.providers.collectAsStateWithLifecycle()
    val original = details.config.trim()
    val parsed = remember(original) { parseServerConfig(original) }
    val initialName = info.name.takeIf { it.isNotBlank() && it != "Unnamed" } ?: info.client?.configName.orEmpty()
    var name by remember { mutableStateOf(initialName) }
    var autostart by remember { mutableStateOf(info.autostart) }
    var serverId by remember { mutableStateOf(details.serverId) }
    var providerUuid by remember { mutableStateOf(details.providerUuid.ifBlank { parsed?.provider.orEmpty() }) }
    var form by remember { mutableStateOf(parsed ?: ServerConfig()) }
    var busy by remember { mutableStateOf(false) }

    val encoded = ConfigJson.encodeToString(ServerConfig.serializer(), form.copy(provider = providerUuid))
    val configChanged = parsed != null && form.copy(provider = providerUuid) != parsed
    val (valid, validationError) = rememberValidation(if (configChanged) encoded else "") { c ->
        vm.request { validateServerConfig(c) }.fold({ it.valid to it.error }, { false to (it.message ?: "") })
    }
    val canSave = name.isNotBlank() && !busy && (!configChanged || valid != false) && (
        name.trim() != info.name || autostart != info.autostart ||
            serverId.trim() != details.serverId || providerUuid != details.providerUuid || configChanged
        )
    val selectPlaceholder = stringResource(Res.string.form_select_placeholder)

    Scaffold(topBar = {
        PaneTopBar(stringResource(Res.string.instance_edit_title, info.displayName), onBack = onClose, busy = busy) {
            TextButton(enabled = canSave, onClick = {
                busy = true
                onSave(
                    ServerEditPayload(
                        name = name.trim().takeIf { it != info.name },
                        autostart = autostart.takeIf { it != info.autostart },
                        serverId = serverId.trim().takeIf { it != details.serverId },
                        providerUuid = providerUuid.takeIf { it != details.providerUuid && it.isNotBlank() },
                        config = encoded.takeIf { configChanged },
                    ),
                )
            }) { Text(stringResource(Res.string.action_save)) }
        }
    }) { padding ->
        FormBody(padding, null) {
            FormSection(stringResource(Res.string.form_instance_section))
            TextInput(name, { name = it }, stringResource(Res.string.form_name), isError = name.isBlank())
            SwitchRow(
                stringResource(Res.string.form_autostart), autostart, { autostart = it },
                stringResource(Res.string.form_autostart_hint),
            )
            TextInput(
                serverId, { serverId = it.trim() }, stringResource(Res.string.form_server_id),
                mono = true, supporting = stringResource(Res.string.form_server_id_hint),
            )
            if (providers.isNotEmpty()) {
                FormSection(stringResource(Res.string.form_provider_section))
                DropdownField(
                    stringResource(Res.string.form_provider), providers.firstOrNull { it.uuid == providerUuid }, providers,
                    { providerUuid = it?.uuid.orEmpty() },
                    describe = { it?.name ?: selectPlaceholder },
                )
            }
            FormSection(stringResource(Res.string.form_configuration))
            ServerConfigFields(form) { form = it }
            if (configChanged) ValidationResult(valid, validationError)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ServerConfigFields(c: ServerConfig, onChange: (ServerConfig) -> Unit) {
    DropdownField(stringResource(Res.string.client_connection_type), c.type.ifBlank { "relay" }, Choices.clientTypes, { onChange(c.copy(type = it)) })

    PlatformMapEditor(c.platforms) { onChange(c.copy(platforms = it)) }

    FormSection(stringResource(Res.string.form_instance_section))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextInput(
            c.gateway, { onChange(c.copy(gateway = it.trim())) }, stringResource(Res.string.form_gateway),
            Modifier.weight(0.55f), mono = true, supporting = stringResource(Res.string.form_gateway_hint),
        )
        TextInput(
            c.listenAddr, { onChange(c.copy(listenAddr = it.trim())) }, stringResource(Res.string.form_listen_address),
            Modifier.weight(0.45f), mono = true,
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DropdownField(
            stringResource(Res.string.form_cloak), c.cloak.ifBlank { "none" }, Choices.cloaks,
            { onChange(c.copy(cloak = it)) }, Modifier.weight(0.5f),
        )
        TextInput(
            c.grace, { onChange(c.copy(grace = it.trim())) }, stringResource(Res.string.form_grace),
            Modifier.weight(0.5f), mono = true, supporting = stringResource(Res.string.form_grace_hint),
        )
    }
    TextInput(
        c.fallback?.retries?.takeIf { it != 0 }?.toString().orEmpty(),
        {
            val retriesVal = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3).toIntOrNull() ?: 0
            onChange(c.copy(fallback = (c.fallback ?: Fallback()).copy(retries = retriesVal)))
        },
        stringResource(Res.string.form_retries), numeric = true,
        supporting = stringResource(Res.string.form_retries_hint),
    )
    SwitchRow(
        stringResource(Res.string.form_public), c.public, { onChange(c.copy(public = it)) },
        stringResource(Res.string.form_public_hint),
    )
    SwitchRow(
        stringResource(Res.string.form_signaling_only), c.signalingOnly, { onChange(c.copy(signalingOnly = it)) },
        stringResource(Res.string.form_signaling_only_hint),
    )
    SwitchRow(
        stringResource(Res.string.form_randomize_order), c.fallback?.randomizeOrder == true,
        { on -> onChange(c.copy(fallback = (c.fallback ?: Fallback()).copy(randomizeOrder = on))) },
        stringResource(Res.string.form_randomize_order_hint),
    )
    SectionCard(title = stringResource(Res.string.form_server_key_pair), icon = Icons.Default.Key) {
        Text(
            stringResource(Res.string.form_server_key_pair_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(
            onClick = {
                val (pub, priv) = generateServiceKeyPair()
                onChange(c.copy(pubKey = Base64.encode(pub), privKey = Base64.encode(priv)))
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (c.pubKey.isBlank()) Res.string.action_generate else Res.string.form_regenerate))
        }
        TextInput(c.pubKey, { onChange(c.copy(pubKey = it.trim())) }, stringResource(Res.string.form_public_key), mono = true)
        TextInput(c.privKey, { onChange(c.copy(privKey = it.trim())) }, stringResource(Res.string.form_private_key), mono = true)
    }
}

// ─── Client ───────────────────────────────────────────────────────────────────

@Composable
fun CreateClientPane(vm: AppViewModel, onClose: () -> Unit, onCreated: (String) -> Unit) {
    val readClipboard = rememberClipboardReader()
    val groups by vm.groups.collectAsStateWithLifecycle()
    var mode by remember { mutableStateOf(ConfigMode.RAW) }
    var name by remember { mutableStateOf("") }
    var instanceId by remember { mutableStateOf("") }
    var autostart by remember { mutableStateOf(true) }
    var groupId by remember { mutableStateOf(groups.firstOrNull()?.id.orEmpty()) }
    var addrText by remember { mutableStateOf("") }
    var addrEdited by remember { mutableStateOf(false) }
    var raw by remember { mutableStateOf(readClipboard().takeIf { "turnable://" in it || it.trimStart().startsWith("{") }.orEmpty()) }
    var form by remember {
        mutableStateOf(
            ClientConfig(
                servers = mapOf("main" to ClientServer(platforms = mapOf("vk-turn" to ClientPlatformEntry(vk = PlatformSection("turn"))))),
                routes = mapOf("route-1" to ClientRoute(routeId = "route-1")),
            ),
        )
    }
    var serverId by remember { mutableStateOf("") }
    var platformSpec by remember { mutableStateOf("") }
    var forcePlatform by remember { mutableStateOf(false) }
    var retries by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var platforms by remember { mutableStateOf<List<PlatformPreview>>(emptyList()) }
    var validatedRoutes by remember { mutableStateOf<List<ClientRouteInfo>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(groups) {
        if (groupId.isBlank()) groups.firstOrNull()?.id?.let { groupId = it }
    }

    val group = groups.firstOrNull { it.id == groupId }
    val subscription = group?.takeIf { it.type == "subscription" }
    val groupPlaceholder = stringResource(Res.string.form_select_placeholder)
    var option by remember(groupId) { mutableStateOf(0) }
    val subOptions = subscription?.subscription?.options.orEmpty()
    val activePlatforms = if (subscription != null) subOptions.getOrNull(option)?.platforms.orEmpty() else platforms
    val availableServers = remember(activePlatforms) { activePlatforms.map { it.serverId }.filter { it.isNotBlank() }.distinct() }

    val pasted = if (mode == ConfigMode.RAW) splitConfigs(raw) else emptyList()
    val bulk = pasted.size > 1
    val config = if (mode == ConfigMode.FORM) ConfigJson.encodeToString(ClientConfig.serializer(), form) else pasted.firstOrNull().orEmpty()
    val missing = if (mode == ConfigMode.FORM) form.missingFields() else emptyList()
    val (valid, validationError) = rememberValidation(if (bulk || missing.isNotEmpty() || subscription != null) "" else config) { c ->
        vm.request { validateClientConfig(c) }.fold({ it.valid to it.error }, { false to (it.message ?: "") })
    }
    LaunchedEffect(valid, config) {
        if (valid == true) {
            vm.request { validateClientConfig(config) }.onSuccess {
                platforms = it.platforms
                validatedRoutes = it.routes
            }
        } else {
            platforms = emptyList()
            validatedRoutes = emptyList()
        }
    }

    val addrs = addrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val addrsOk = addrs.all { listenAddrPattern.matches(it) && it.substringAfterLast(':').toInt() in 0..65535 }
    val canAdd = (config.isNotBlank() && missing.isEmpty() && (bulk || addrsOk) && (groups.isEmpty() || group != null) && !submitting) ||
        (subscription != null && !submitting && addrsOk)

    fun add() = scope.launch {
        submitting = true; error = null
        if (bulk) {
            val (started, failures) = vm.addClientsFromConfigs(pasted, groupId, autostart)
            vm.notify(getString(Res.string.client_started_of, started, pasted.size))
            if (failures.isEmpty()) onClose() else error = failures.joinToString("\n")
        } else {
            val finalName = name.trim().ifEmpty {
                if (subscription != null) subOptions.getOrNull(option)?.name.orEmpty() else ""
            }
            val finalAddrs = if (addrEdited) addrs else emptyList()
            vm.addClient(
                groupId = groupId,
                config = if (subscription != null) "" else config,
                name = finalName,
                instanceId = instanceId,
                autostart = autostart,
                startNow = autostart,
                listenAddrs = finalAddrs,
                serverId = serverId.trim(),
                platformId = platformSpec.trim(),
                forcePlatform = forcePlatform,
                retries = retries.toIntOrNull(),
                subscriptionOption = option,
                optionName = if (subscription != null) subOptions.getOrNull(option)?.name.orEmpty() else "",
            ).onSuccess { onCreated(it) }.onFailure { error = it.message }
        }
        submitting = false
    }

    Scaffold(topBar = {
        PaneTopBar(stringResource(Res.string.client_new_title), onBack = onClose, busy = submitting) {
            TextButton(enabled = canAdd, onClick = { add() }) {
                Text(if (bulk) stringResource(Res.string.client_start_count, pasted.size) else stringResource(Res.string.action_start))
            }
        }
    }) { padding ->
        FormBody(padding, if (subscription == null) missingSubtitle(missing) else null) {
            error?.let { ErrorBanner(it) { error = null } }

            FormSection(stringResource(Res.string.form_group_section))
            if (groups.isEmpty()) {
                ErrorBanner(stringResource(Res.string.form_no_group_error))
            } else {
                DropdownField(
                    stringResource(Res.string.form_group), groups.firstOrNull { it.id == groupId }, groups,
                    { groupId = it?.id.orEmpty() },
                    describe = { g -> g?.name?.ifBlank { g.id } ?: groupPlaceholder },
                    hint = { stringResource(Res.string.form_group_hint) },
                )
            }
            if (subscription != null) {
                val labels = subOptions.mapIndexed { i, o -> o.name.ifBlank { stringResource(Res.string.clients_connection_n, i + 1) } }
                DropdownField(
                    stringResource(Res.string.form_connection), subOptions.getOrNull(option), subOptions,
                    { o -> option = subOptions.indexOf(o).coerceAtLeast(0) },
                    describe = { o -> labels.getOrElse(subOptions.indexOf(o).coerceAtLeast(0)) { "" } },
                    hint = { stringResource(Res.string.form_connection_hint) },
                )
            } else {
                ModeSwitch(mode, stringResource(Res.string.form_mode_link_json)) { target ->
                    if (target == ConfigMode.FORM && mode == ConfigMode.RAW) parseClientConfig(raw)?.let { form = it }
                    if (target == ConfigMode.RAW && mode == ConfigMode.FORM) raw = ConfigJson.encodeToString(ClientConfig.serializer(), form)
                    mode = target
                }
                if (mode == ConfigMode.RAW) {
                    TextInput(
                        raw, { raw = it }, stringResource(Res.string.client_raw_label),
                        mono = true, singleLine = false, minLines = 5,
                        trailing = {
                            IconButton(onClick = { raw = readClipboard() }) {
                                Icon(Icons.Default.ContentPaste, stringResource(Res.string.action_paste))
                            }
                        },
                    )
                } else {
                    ClientConfigFields(form) { form = it }
                }
                if (!bulk) ValidationResult(valid, validationError)
                if (validatedRoutes.isNotEmpty()) SectionCard(title = stringResource(Res.string.form_routes)) {
                    validatedRoutes.forEach { r ->
                        val hintText = if (r.portHint > 0) " · ${stringResource(Res.string.route_port_hint)}: ${r.portHint}" else ""
                        InfoRow(
                            r.name.ifBlank { r.id },
                            "${r.socket.uppercase()}$hintText",
                            mono = true,
                        )
                    }
                }
            }

            if (!bulk) {
                FormSection(stringResource(Res.string.form_instance_section))
                InstanceIdentityFields(name, { name = it }, instanceId, { instanceId = it }, autostart, { autostart = it })

                if (availableServers.size > 1) {
                    val autoServer = stringResource(Res.string.form_server_auto)
                    DropdownField(
                        stringResource(Res.string.form_pin_server),
                        serverId,
                        listOf("") + availableServers,
                        { serverId = it },
                        describe = { it.ifBlank { autoServer } },
                        hint = { stringResource(Res.string.form_pin_server_hint) },
                    )
                }

                TextInput(
                    addrText, { addrText = it; addrEdited = true }, stringResource(Res.string.instance_listen_addresses),
                    mono = true, singleLine = false, minLines = 2, isError = !addrsOk && addrs.isNotEmpty(),
                    supporting = stringResource(if (addrsOk || addrs.isEmpty()) Res.string.instance_listen_hint else Res.string.instance_listen_error),
                )
                TextInput(
                    retries, { retries = it.filter { c -> c.isDigit() || c == '-' }.take(3) },
                    stringResource(Res.string.form_retries), numeric = true,
                    supporting = stringResource(Res.string.form_retries_hint),
                )

                FormSection(stringResource(Res.string.form_platforms))
                if (activePlatforms.isNotEmpty()) {
                    PlatformSpecEditor(activePlatforms, platformSpec, { platformSpec = it })
                } else {
                    TextInput(
                        platformSpec, { platformSpec = it }, stringResource(Res.string.platforms_spec_label),
                        mono = true, supporting = stringResource(Res.string.platforms_override_hint),
                    )
                }
                SwitchRow(
                    stringResource(Res.string.form_force_platform), forcePlatform, { forcePlatform = it },
                    stringResource(Res.string.form_force_platform_hint),
                )
            } else {
                FormSection(stringResource(Res.string.form_instance_section))
                Text(
                    stringResource(Res.string.client_bulk_detected, pasted.size),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SwitchRow(
                    stringResource(Res.string.form_autostart), autostart, { autostart = it },
                    stringResource(Res.string.client_bulk_autostart_hint),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ClientConfigFields(c: ClientConfig, onChange: (ClientConfig) -> Unit) {
    DropdownField(stringResource(Res.string.client_connection_type), c.type.ifBlank { "relay" }, Choices.clientTypes, { onChange(c.copy(type = it)) })
    TextInput(
        c.uuid, { onChange(c.copy(uuid = it.trim())) }, stringResource(Res.string.client_user_uuid), mono = true,
        supporting = stringResource(Res.string.client_user_uuid_hint),
    )
    TextInput(c.name, { onChange(c.copy(name = it)) }, stringResource(Res.string.client_display_name))

    FormSection(stringResource(Res.string.client_servers_section))
    val servers = c.servers.ifEmpty { mapOf("main" to ClientServer()) }
    servers.entries.forEachIndexed { idx, (srvId, server) ->
        fun setServer(next: ClientServer) = onChange(c.copy(servers = LinkedHashMap(servers).also { it[srvId] = next }))
        SectionCard(
            title = srvId.ifBlank { stringResource(Res.string.form_server_n, idx + 1) },
            action = {
                if (servers.size > 1) IconButton(
                    onClick = { onChange(c.copy(servers = LinkedHashMap(servers).also { it.remove(srvId) })) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.RemoveCircleOutline, stringResource(Res.string.action_remove), tint = MaterialTheme.colorScheme.error)
                }
            },
        ) {
            TextInput(
                srvId,
                { nextId ->
                    val trimmed = nextId.trim()
                    if (trimmed == srvId) return@TextInput
                    val renamed = LinkedHashMap<String, ClientServer>()
                    servers.forEach { (k, v) -> renamed[if (k == srvId) trimmed else k] = v }
                    onChange(c.copy(servers = renamed))
                },
                stringResource(Res.string.form_server_id),
                mono = true,
            )
            TextInput(
                server.gateway, { setServer(server.copy(gateway = it.trim())) }, stringResource(Res.string.client_gateway),
                mono = true, supporting = stringResource(Res.string.form_gateway_hint),
            )
            TextInput(
                server.pubKey, { setServer(server.copy(pubKey = it.trim())) }, stringResource(Res.string.client_server_public_key),
                mono = true,
            )
            DropdownField(
                stringResource(Res.string.form_cloak), server.cloak.ifBlank { "none" }, Choices.cloaks,
                { setServer(server.copy(cloak = it)) },
            )
            TextInput(
                server.fallback?.retries?.takeIf { it != 0 }?.toString().orEmpty(),
                {
                    val r = it.filter { ch -> ch.isDigit() || ch == '-' }.take(3).toIntOrNull() ?: 0
                    setServer(server.copy(fallback = (server.fallback ?: Fallback()).copy(retries = r)))
                },
                stringResource(Res.string.form_retries), numeric = true,
                supporting = stringResource(Res.string.form_retries_hint),
            )
            SwitchRow(
                stringResource(Res.string.form_randomize_order),
                server.fallback?.randomizeOrder == true,
                { on -> setServer(server.copy(fallback = (server.fallback ?: Fallback()).copy(randomizeOrder = on))) },
                stringResource(Res.string.form_randomize_order_hint),
            )
            PlatformMapEditor(server.platforms) { setServer(server.copy(platforms = it)) }
        }
    }
    TextButton(onClick = {
        var n = servers.size + 1
        while (servers.containsKey("server-$n")) n++
        onChange(c.copy(servers = LinkedHashMap(servers).also {
            it["server-$n"] = ClientServer(platforms = mapOf("vk-turn" to ClientPlatformEntry(vk = PlatformSection("turn"))))
        }))
    }) {
        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.user_add_server))
    }

    FormSection(stringResource(Res.string.form_routes))
    c.routes.entries.forEachIndexed { idx, (id, route) ->
        SectionCard(
            title = stringResource(Res.string.form_route_n, idx + 1),
            action = {
                if (c.routes.size > 1) IconButton(
                    onClick = { onChange(c.copy(routes = LinkedHashMap(c.routes).also { it.remove(id) })) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.RemoveCircleOutline, stringResource(Res.string.form_remove_route), tint = MaterialTheme.colorScheme.error)
                }
            },
        ) {
            TextInput(route.routeId.ifBlank { id }, {
                val trimmed = it.trim()
                val renamed = LinkedHashMap<String, ClientRoute>()
                c.routes.forEach { (k, v) -> renamed[if (k == id) trimmed else k] = if (k == id) v.copy(routeId = trimmed) else v }
                onChange(c.copy(routes = renamed))
            }, stringResource(Res.string.form_route_id), mono = true)
            TextInput(
                route.name,
                { text -> onChange(c.copy(routes = LinkedHashMap(c.routes).also { it[id] = route.copy(name = text) })) },
                stringResource(Res.string.route_display_name),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DropdownField(
                    stringResource(Res.string.form_socket), route.socket.ifBlank { "udp" }, Choices.sockets,
                    { s -> onChange(c.copy(routes = LinkedHashMap(c.routes).also { it[id] = route.copy(socket = s) })) },
                    Modifier.weight(0.5f),
                )
                TextInput(
                    route.portHint.takeIf { it > 0 }?.toString().orEmpty(),
                    { text ->
                        onChange(c.copy(routes = LinkedHashMap(c.routes).also { m ->
                            m[id] = route.copy(portHint = text.filter(Char::isDigit).take(5).toIntOrNull() ?: 0)
                        }))
                    },
                    stringResource(Res.string.route_port_hint), Modifier.weight(0.5f), numeric = true,
                )
            }
        }
    }
    TextButton(onClick = {
        var n = c.routes.size + 1
        while (c.routes.containsKey("route-$n")) n++
        onChange(c.copy(routes = LinkedHashMap(c.routes).also { it["route-$n"] = ClientRoute(routeId = "route-$n") }))
    }) {
        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
        Text(stringResource(Res.string.form_add_route))
    }
}

/** Edits a client's name, listen addresses and config; a changed config takes effect on the next reconnect. */
@Composable
fun EditClientPane(
    vm: AppViewModel,
    info: InstanceInfo,
    details: GetInstanceResponse,
    onClose: () -> Unit,
    onSave: (ClientEditPayload) -> Unit,
    groups: List<GroupInfo>,
) {
    val original = details.config.trim()
    val initialParsed = remember(original) { if (original.startsWith("{")) parseClientConfig(original) else null }
    var decodedInitial by remember(original) { mutableStateOf(initialParsed) }
    var form by remember(original) { mutableStateOf(initialParsed ?: ClientConfig()) }
    var decoding by remember(original) { mutableStateOf(original.isNotBlank() && initialParsed == null) }
    var decodeError by remember(original) { mutableStateOf<String?>(null) }
    val initialName = info.name.takeIf { it.isNotBlank() && it != "Unnamed" } ?: info.client?.configName.orEmpty()
    var name by remember { mutableStateOf(initialName) }
    var autostart by remember { mutableStateOf(info.autostart) }
    var addrText by remember { mutableStateOf(details.listenAddrs.ifEmpty { details.info?.client?.listenAddrs.orEmpty() }.joinToString("\n")) }
    var serverId by remember { mutableStateOf(details.serverId) }
    var platformSpec by remember { mutableStateOf(details.platformId) }
    var forcePlatform by remember { mutableStateOf(details.forcePlatform) }
    var retries by remember { mutableStateOf(details.retries?.toString().orEmpty()) }
    var groupId by remember { mutableStateOf(details.groupId) }
    var platforms by remember { mutableStateOf(details.info?.client?.platforms.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    val group = groups.firstOrNull { it.id == groupId }
    val subscription = group?.takeIf { group.type == "subscription" }
    val subOptions = subscription?.subscription?.options.orEmpty()
    var option by remember { mutableStateOf(details.subscriptionOption) }
    val editGroupPlaceholder = stringResource(Res.string.form_select_placeholder)

    LaunchedEffect(original) {
        if (original.isBlank()) return@LaunchedEffect
        val json = if (original.startsWith("{")) {
            original
        } else {
            decoding = true
            val res = vm.request { convertClientConfig(original) }
            decoding = false
            res.onFailure { decodeError = it.message }.getOrNull()
        }
        if (json != null) {
            if (decodedInitial == null) {
                parseClientConfig(json)?.let {
                    decodedInitial = it
                    form = it
                }
            }
            if (platforms.isEmpty()) {
                vm.request { validateClientConfig(json) }.onSuccess { platforms = it.platforms }
            }
        }
    }

    val formPlatforms = remember(form, decodedInitial) {
        if (decodedInitial == null) emptyList()
        else form.servers.flatMap { (srvId, srv) ->
            srv.platforms.map { (entryId, entry) ->
                PlatformPreview(
                    serverId = srvId,
                    id = entryId,
                    platform = entry.platform,
                    name = entry.name,
                    priority = entry.priority,
                    signalingOnly = entry.signalingOnly,
                )
            }
        }
    }
    val activePlatforms = when {
        subscription != null -> subOptions.getOrNull(option)?.platforms.orEmpty().ifEmpty { platforms }
        formPlatforms.isNotEmpty() -> formPlatforms
        else -> platforms
    }
    val availableServers = remember(activePlatforms) { activePlatforms.map { it.serverId }.filter { it.isNotBlank() }.distinct() }

    val config = ConfigJson.encodeToString(ClientConfig.serializer(), form)
    val configChanged = subscription == null && decodedInitial != null && form != decodedInitial
    val initialAddrs = details.listenAddrs.ifEmpty { details.info?.client?.listenAddrs.orEmpty() }
    val addrs = addrText.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val addrsValid = addrs.all { listenAddrPattern.matches(it) && it.substringAfterLast(':').toInt() in 0..65535 }
    val specChanged = platformSpec != details.platformId || forcePlatform != details.forcePlatform ||
        retries != details.retries?.toString().orEmpty()
    val serverChanged = serverId.trim() != details.serverId
    val groupChanged = groupId != details.groupId
    val autostartChanged = autostart != info.autostart
    val optionChanged = subscription != null && option != details.subscriptionOption
    val canSave = name.isNotBlank() && addrsValid && !busy && !decoding && (
        name.trim() != initialName || autostartChanged || configChanged || addrs != initialAddrs ||
            specChanged || serverChanged || groupChanged || optionChanged
        )

    Scaffold(topBar = {
        PaneTopBar(stringResource(Res.string.instance_edit_title, info.displayName), onBack = onClose, busy = busy || decoding) {
            TextButton(enabled = canSave, onClick = {
                busy = true
                // A new config restarts the client, so the addresses are passed along to keep them
                onSave(
                    ClientEditPayload(
                        name = name.trim(),
                        autostart = autostart.takeIf { autostartChanged },
                        addrs = if (addrs != initialAddrs || configChanged) addrs else emptyList(),
                        resetAddrs = addrs.isEmpty() && initialAddrs.isNotEmpty(),
                        config = if (configChanged) config else null,
                        groupId = groupId.takeIf { groupChanged && it.isNotBlank() },
                        serverId = serverId.trim().takeIf { serverChanged },
                        spec = if (specChanged) platformSpec.trim() else null,
                        force = if (specChanged) forcePlatform else null,
                        retries = retries.toIntOrNull(),
                        resetRetries = specChanged && retries.isBlank() && details.retries != null,
                        option = if (optionChanged) option else null,
                        optionName = if (optionChanged) subOptions.getOrNull(option)?.name.orEmpty() else null,
                    ),
                )
            }) { Text(stringResource(Res.string.action_save)) }
        }
    }) { padding ->
        FormBody(padding, null) {
            FormSection(stringResource(Res.string.form_instance_section))
            TextInput(name, { name = it }, stringResource(Res.string.form_name), isError = name.isBlank())
            SwitchRow(
                stringResource(Res.string.form_autostart), autostart, { autostart = it },
                stringResource(Res.string.form_autostart_hint),
            )

            if (groups.isNotEmpty()) DropdownField(
                stringResource(Res.string.form_group), groups.firstOrNull { it.id == groupId },
                if (subscription != null) listOfNotNull(group) else groups.filter { it.type != "subscription" },
                { g -> groupId = g?.id.orEmpty() },
                describe = { g -> g?.name?.ifBlank { g.id } ?: editGroupPlaceholder },
                hint = {
                    stringResource(if (subscription != null) Res.string.form_group_subscribed_hint else Res.string.form_group_hint)
                },
            )
            if (subscription != null && subOptions.isNotEmpty()) {
                val labels = subOptions.mapIndexed { i, o -> o.name.ifBlank { stringResource(Res.string.clients_connection_n, i + 1) } }
                DropdownField(
                    stringResource(Res.string.form_connection), subOptions.getOrNull(option), subOptions,
                    { o -> option = subOptions.indexOf(o).coerceAtLeast(0) },
                    describe = { o -> labels.getOrElse(subOptions.indexOf(o).coerceAtLeast(0)) { "" } },
                )
            }

            if (availableServers.size > 1) {
                val autoServer = stringResource(Res.string.form_server_auto)
                DropdownField(
                    stringResource(Res.string.form_pin_server),
                    serverId,
                    listOf("") + availableServers,
                    { serverId = it },
                    describe = { it.ifBlank { autoServer } },
                    hint = { stringResource(Res.string.form_pin_server_hint) },
                )
            }

            TextInput(
                addrText, { addrText = it }, stringResource(Res.string.instance_listen_addresses),
                mono = true, singleLine = false, minLines = 2, isError = !addrsValid,
                supporting = stringResource(if (addrsValid) Res.string.instance_listen_hint else Res.string.instance_listen_error),
            )
            TextInput(
                retries, { retries = it.filter { c -> c.isDigit() || c == '-' }.take(3) },
                stringResource(Res.string.form_retries), numeric = true,
                supporting = stringResource(Res.string.form_retries_empty_hint),
            )

            FormSection(stringResource(Res.string.form_platforms))
            if (activePlatforms.isNotEmpty()) {
                PlatformSpecEditor(activePlatforms, platformSpec, { platformSpec = it })
            } else {
                TextInput(
                    platformSpec, { platformSpec = it }, stringResource(Res.string.platforms_spec_label),
                    mono = true, supporting = stringResource(Res.string.platforms_override_hint),
                )
            }
            SwitchRow(
                stringResource(Res.string.form_force_platform), forcePlatform, { forcePlatform = it },
                stringResource(Res.string.form_force_platform_hint),
            )

            if (subscription == null) {
                FormSection(stringResource(Res.string.form_configuration))
                decodeError?.let { ErrorBanner(it) { decodeError = null } }
                if (decodedInitial != null) {
                    ClientConfigFields(form) { form = it }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
