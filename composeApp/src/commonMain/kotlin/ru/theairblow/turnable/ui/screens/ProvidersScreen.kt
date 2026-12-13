package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.config.Choices
import ru.theairblow.turnable.config.ConfigJson
import ru.theairblow.turnable.config.ProviderConfig
import ru.theairblow.turnable.config.RouteConfig
import ru.theairblow.turnable.config.prettyJson
import ru.theairblow.turnable.proto.AccessInfo
import ru.theairblow.turnable.proto.NameMultipleInfo
import ru.theairblow.turnable.proto.ProviderInfo
import ru.theairblow.turnable.proto.RouteInfo
import ru.theairblow.turnable.proto.ServerAccessInfo
import ru.theairblow.turnable.proto.UserInfo
import ru.theairblow.turnable.ui.components.AdaptiveListDetail
import ru.theairblow.turnable.ui.components.ConfirmDialog
import ru.theairblow.turnable.ui.components.DropdownField
import ru.theairblow.turnable.ui.components.EmptyState
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.FormSection
import ru.theairblow.turnable.ui.components.FullScreenDialog
import ru.theairblow.turnable.ui.components.IconTile
import ru.theairblow.turnable.ui.components.InfoRow
import ru.theairblow.turnable.ui.components.ListCard
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.StatusBadge
import ru.theairblow.turnable.ui.components.StatusKind
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.components.avoidSnackbar
import ru.theairblow.turnable.ui.components.rememberCopier
import ru.theairblow.turnable.ui.theme.MonoFamily
import ru.theairblow.turnable.ui.util.shortId
import ru.theairblow.turnable.viewmodel.AppViewModel
import turnable.composeapp.generated.resources.*
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private sealed interface ProviderPane {
    data object Add : ProviderPane
    data class Detail(val uuid: String) : ProviderPane
}

@OptIn(ExperimentalUuidApi::class)
private fun newUuid() = Uuid.random().toString()

@Composable
fun ProvidersScreen(vm: AppViewModel, openServices: () -> Unit) {
    val providers by vm.providers.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    var pane by remember { mutableStateOf<ProviderPane?>(null) }

    ConnectionGate(vm, openServices) {
        AdaptiveListDetail(
            detailKey = pane,
            onCloseDetail = { pane = null },
            list = {
                Scaffold(
                    topBar = {
                        PaneTopBar(stringResource(Res.string.providers_title), busy = refreshing) {
                            IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, stringResource(Res.string.action_refresh)) }
                        }
                    },
                    floatingActionButton = {
                        ExtendedFloatingActionButton(
                            onClick = { pane = ProviderPane.Add }, icon = { Icon(Icons.Default.Add, null) },
                            text = { Text(stringResource(Res.string.providers_new)) },
                            modifier = Modifier.avoidSnackbar(),
                        )
                    },
                ) { padding ->
                    if (providers.isEmpty()) {
                        EmptyState(
                            Icons.Default.Inventory2, stringResource(Res.string.providers_empty_title),
                            stringResource(Res.string.providers_empty_body), Modifier.padding(padding),
                        )
                        return@Scaffold
                    }
                    LazyColumn(
                        Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(providers, key = { it.uuid }) { p ->
                            ListCard(
                                title = p.name.ifBlank { p.uuid }, subtitle = p.uuid.shortId(),
                                selected = (pane as? ProviderPane.Detail)?.uuid == p.uuid,
                                onClick = { pane = ProviderPane.Detail(p.uuid) },
                                leading = { IconTile(Icons.Default.Inventory2) },
                                trailing = {
                                    if (p.inUse) StatusBadge(StatusKind.Online, stringResource(Res.string.status_in_use))
                                },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            },
            placeholder = { EmptyState(Icons.Default.Inventory2, stringResource(Res.string.providers_select)) },
        ) { p ->
            when (p) {
                ProviderPane.Add -> AddProviderPane(vm, onClose = { pane = null }, onCreated = { pane = ProviderPane.Detail(it) })
                is ProviderPane.Detail -> {
                    val info = providers.firstOrNull { it.uuid == p.uuid }
                    if (info == null) LaunchedEffect(p.uuid) { pane = null }
                    else ProviderDetail(vm, info, onBack = { pane = null })
                }
            }
        }
    }
}

// ─── Add ──────────────────────────────────────────────────────────────────────

@Composable
private fun AddProviderPane(vm: AppViewModel, onClose: () -> Unit, onCreated: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var uuid by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("raw") }
    var path by remember { mutableStateOf("") }
    var raw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val config = when (type) {
        "json" -> ConfigJson.encodeToString(ProviderConfig.serializer(), ProviderConfig("json", path = path.trim()))
        else -> raw.trim().ifBlank { """{"type":"raw","routes":{},"users":{}}""" }
    }

    Scaffold(topBar = {
        PaneTopBar(stringResource(Res.string.provider_new_title), onBack = onClose, busy = submitting) {
            TextButton(enabled = name.isNotBlank() && !submitting && (type != "json" || path.isNotBlank()), onClick = {
                scope.launch {
                    submitting = true; error = null
                    val check = vm.request { validateProviderConfig(config) }.getOrNull()
                    if (check != null && !check.valid) {
                        error = check.error.ifBlank { getString(Res.string.provider_invalid_config) }
                    } else {
                        vm.request { addProvider(uuid.trim(), name.trim(), config) }
                            .onSuccess { vm.refresh(); onCreated(it) }.onFailure { error = it.message }
                    }
                    submitting = false
                }
            }) { Text(stringResource(Res.string.action_create)) }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            error?.let { ErrorBanner(it) { error = null } }
            TextInput(name, { name = it }, stringResource(Res.string.provider_name))
            TextInput(uuid, { uuid = it.trim() }, stringResource(Res.string.provider_uuid_optional), mono = true)
            DropdownField(stringResource(Res.string.provider_type), type, listOf("raw", "json"), { type = it })
            if (type == "json") TextInput(path, { path = it }, stringResource(Res.string.provider_path), mono = true)
            else TextInput(
                raw, { raw = it }, stringResource(Res.string.provider_initial_config),
                mono = true, singleLine = false, minLines = 5,
            )
        }
    }
}

// ─── Detail ───────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderDetail(vm: AppViewModel, provider: ProviderInfo, onBack: () -> Unit) {
    var routes by remember(provider.uuid) { mutableStateOf<List<RouteInfo>>(emptyList()) }
    var users by remember(provider.uuid) { mutableStateOf<List<UserInfo>>(emptyList()) }
    var config by remember(provider.uuid) { mutableStateOf("") }
    var error by remember(provider.uuid) { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    var editRoute by remember { mutableStateOf<RouteInfo?>(null) }
    var editUser by remember { mutableStateOf<UserInfo?>(null) }
    var shareUser by remember { mutableStateOf<UserInfo?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleteRoute by remember { mutableStateOf<RouteInfo?>(null) }
    var deleteUser by remember { mutableStateOf<UserInfo?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(provider.uuid, reloadTick) {
        vm.request { Triple(listRoutes(provider.uuid), listUsers(provider.uuid), getProvider(provider.uuid).config) }
            .onSuccess { (r, u, c) -> routes = r; users = u; config = c; error = null }
            .onFailure { error = it.message }
    }
    fun mutate(block: suspend ru.theairblow.turnable.service.TurnableServiceClient.() -> Unit) = scope.launch {
        vm.mutate(block)
        reloadTick++
    }

    Scaffold(topBar = {
        PaneTopBar(
            provider.name.ifBlank { provider.uuid },
            stringResource(if (provider.inUse) Res.string.provider_used_by_server else Res.string.provider_not_used),
            onBack = onBack,
        ) {
            IconButton(onClick = { reloadTick++ }) { Icon(Icons.Default.Refresh, stringResource(Res.string.action_reload)) }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, stringResource(Res.string.provider_rename)) }
            IconButton(onClick = { confirmDelete = true }, enabled = !provider.inUse) {
                Icon(
                    Icons.Default.Delete, stringResource(Res.string.action_delete),
                    tint = if (provider.inUse) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.error,
                )
            }
        }
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            error?.let { ErrorBanner(it) }
            SectionCard { InfoRow(stringResource(Res.string.provider_uuid), provider.uuid, mono = true, copyable = true) }

            SectionCard(title = stringResource(Res.string.provider_routes_n, routes.size), icon = Icons.AutoMirrored.Filled.AltRoute, action = {
                IconButton(onClick = { editRoute = RouteInfo() }, Modifier.size(32.dp)) {
                    Icon(Icons.Default.Add, stringResource(Res.string.provider_add_route))
                }
            }) {
                if (routes.isEmpty()) Text(
                    stringResource(Res.string.provider_no_routes),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                routes.forEachIndexed { i, r ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    EntityRow(
                        title = r.name.ifBlank { r.id },
                        lines = listOf(
                            "${r.id} · ${r.target}",
                            "${r.socket} · ${if (r.public) stringResource(Res.string.provider_public) else stringResource(Res.string.provider_private)}" +
                                (r.portHint.takeIf { it > 0 }?.let { " · $it" } ?: ""),
                        ),
                        onEdit = { editRoute = r }, onDelete = { deleteRoute = r },
                    )
                }
            }

            SectionCard(title = stringResource(Res.string.provider_users_n, users.size), icon = Icons.Default.Person, action = {
                IconButton(onClick = { editUser = UserInfo(uuid = newUuid()) }, Modifier.size(32.dp)) {
                    Icon(Icons.Default.PersonAdd, stringResource(Res.string.provider_add_user))
                }
            }) {
                if (users.isEmpty()) Text(
                    stringResource(Res.string.provider_no_users),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                users.forEachIndexed { i, u ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val routeNames = u.routes?.allowed.orEmpty().joinToString(", ")
                    val routesValue = if (routeNames.isEmpty()) stringResource(Res.string.provider_routes_none) else routeNames
                    val servers = u.servers.filter { it.serverId.isNotBlank() }
                        .joinToString(", ") { it.serverId }
                        .ifBlank { stringResource(Res.string.provider_routes_none) }
                    EntityRow(
                        title = u.uuid, mono = true,
                        lines = listOf(
                            stringResource(Res.string.provider_routes_prefix, routesValue),
                            stringResource(Res.string.provider_servers_prefix, servers),
                        ),
                        onEdit = { editUser = u }, onDelete = { deleteUser = u },
                        extra = {
                            IconButton(onClick = { shareUser = u }) {
                                Icon(Icons.Default.Share, stringResource(Res.string.provider_share_config))
                            }
                        },
                    )
                }
            }

            if (config.isNotBlank()) SectionCard(title = stringResource(Res.string.provider_raw_config)) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                    SelectionContainer {
                        Text(
                            remember(config) { prettyJson(config) }, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (renaming) EditProviderDialog(
        currentName = provider.name,
        currentConfig = config,
        onDismiss = { renaming = false },
        onSave = { name, newConfig ->
            renaming = false
            mutate {
                updateProvider(
                    provider.uuid,
                    name = name.takeIf { it != provider.name },
                    config = newConfig.takeIf { it != config },
                )
            }
        },
    )
    editRoute?.let { r ->
        RouteDialog(r, onDismiss = { editRoute = null }) { route ->
            editRoute = null
            mutate { addRoute(provider.uuid, route) }
        }
    }
    editUser?.let { u ->
        UserDialog(u, routes, onDismiss = { editUser = null }) { user ->
            editUser = null
            mutate { addUser(provider.uuid, user) }
        }
    }
    shareUser?.let { u -> ShareConfigDialog(vm, u, onDismiss = { shareUser = null }) }
    deleteRoute?.let { r ->
        ConfirmDialog(
            stringResource(Res.string.provider_delete_route_title, r.id),
            stringResource(Res.string.provider_delete_route_body),
            stringResource(Res.string.action_delete),
            onConfirm = { deleteRoute = null; mutate { deleteRoute(provider.uuid, r.id) } }, onDismiss = { deleteRoute = null },
        )
    }
    deleteUser?.let { u ->
        ConfirmDialog(
            stringResource(Res.string.provider_delete_user_title),
            stringResource(Res.string.provider_delete_user_body, u.uuid),
            stringResource(Res.string.action_delete),
            onConfirm = { deleteUser = null; mutate { deleteUser(provider.uuid, u.uuid) } }, onDismiss = { deleteUser = null },
        )
    }
    if (confirmDelete) ConfirmDialog(
        stringResource(Res.string.provider_delete_title, provider.name),
        stringResource(Res.string.provider_delete_body),
        stringResource(Res.string.action_delete),
        onConfirm = { scope.launch { vm.mutate { deleteProvider(provider.uuid) }.onSuccess { onBack() } } },
        onDismiss = { confirmDelete = false },
    )
}

@Composable
private fun EditProviderDialog(currentName: String, currentConfig: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(currentName) }
    var config by remember { mutableStateOf(prettyJson(currentConfig)) }
    val changed = name.trim() != currentName || config.trim() != prettyJson(currentConfig).trim()
    FullScreenDialog(
        title = stringResource(Res.string.provider_edit_title),
        onDismiss = onDismiss,
        actions = {
            TextButton(enabled = name.isNotBlank() && changed, onClick = { onSave(name.trim(), config.trim()) }) {
                Text(stringResource(Res.string.action_save))
            }
        },
    ) {
        TextInput(name, { name = it }, stringResource(Res.string.provider_name))
        TextInput(
            config, { config = it }, stringResource(Res.string.provider_raw_config),
            mono = true, singleLine = false, minLines = 6,
        )
    }
}

@Composable
private fun EntityRow(
    title: String,
    lines: List<String>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    mono: Boolean = false,
    extra: @Composable () -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontFamily = if (mono) MonoFamily else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        extra()
        IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, stringResource(Res.string.action_edit)) }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, stringResource(Res.string.action_delete), tint = MaterialTheme.colorScheme.error)
        }
    }
}

// ─── Dialogs ──────────────────────────────────────────────────────────────────

@Composable
private fun RouteDialog(initial: RouteInfo, onDismiss: () -> Unit, onSave: (RouteInfo) -> Unit) {
    var r by remember { mutableStateOf(initial.copy(socket = initial.socket.ifBlank { "udp" })) }
    var portHint by remember { mutableStateOf(initial.portHint.takeIf { it > 0 }?.toString().orEmpty()) }
    var multiple by remember { mutableStateOf(initial.nameMultiple != null) }
    var multipleInfo by remember { mutableStateOf(initial.nameMultiple ?: NameMultipleInfo()) }
    val targetOk = r.target.contains(':') && r.target.substringAfterLast(':').toIntOrNull() != null
    FullScreenDialog(
        title = stringResource(if (initial.id.isBlank()) Res.string.route_add_title else Res.string.route_edit_title),
        onDismiss = onDismiss,
        actions = {
            TextButton(enabled = r.id.isNotBlank() && targetOk, onClick = {
                onSave(
                    r.copy(
                        portHint = portHint.toIntOrNull() ?: 0,
                        nameMultiple = multipleInfo.takeIf { multiple },
                    ),
                )
            }) { Text(stringResource(Res.string.action_save)) }
        },
    ) {
        TextInput(r.id, { r = r.copy(id = it.trim()) }, stringResource(Res.string.route_id), mono = true)
        TextInput(
            r.target, { r = r.copy(target = it.trim()) }, stringResource(Res.string.route_target),
            mono = true, isError = r.target.isNotBlank() && !targetOk,
            supporting = stringResource(Res.string.route_target_hint),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DropdownField(
                stringResource(Res.string.form_socket), r.socket, Choices.sockets, { r = r.copy(socket = it) },
                Modifier.weight(0.6f),
            )
            TextInput(
                portHint, { portHint = it.filter(Char::isDigit).take(5) }, stringResource(Res.string.route_port_hint),
                Modifier.weight(0.4f), numeric = true,
            )
        }
        TextInput(r.name, { r = r.copy(name = it) }, stringResource(Res.string.route_display_name))
        SwitchRow(stringResource(Res.string.route_public), r.public, { r = r.copy(public = it) })
        SwitchRow(
            stringResource(Res.string.route_name_multiple), multiple, { multiple = it },
            stringResource(Res.string.route_name_multiple_hint),
        )
        if (multiple) {
            DropdownField(
                stringResource(Res.string.route_name_strategy), multipleInfo.strategy.ifBlank { "concat" },
                Choices.nameStrategies, { multipleInfo = multipleInfo.copy(strategy = it) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput(
                    multipleInfo.delimiter, { multipleInfo = multipleInfo.copy(delimiter = it) },
                    stringResource(Res.string.route_name_delimiter), Modifier.weight(0.6f),
                )
                TextInput(
                    multipleInfo.priority.takeIf { it != 0 }?.toString().orEmpty(),
                    { multipleInfo = multipleInfo.copy(priority = it.filter { c -> c.isDigit() || c == '-' }.take(4).toIntOrNull() ?: 0) },
                    stringResource(Res.string.form_priority), Modifier.weight(0.4f), numeric = true,
                )
            }
            TextInput(
                multipleInfo.override, { multipleInfo = multipleInfo.copy(override = it) },
                stringResource(Res.string.route_name_override),
            )
        }
    }
}

private fun formatOverrides(map: Map<String, String>): String =
    map.entries.joinToString("\n") { "${it.key}=${it.value}" }

private fun parseOverrides(text: String): Map<String, String> =
    text.lines().mapNotNull { line ->
        val idx = line.indexOf('=')
        if (idx <= 0) return@mapNotNull null
        val k = line.substring(0, idx).trim()
        val v = line.substring(idx + 1).trim()
        if (k.isNotEmpty() && v.isNotEmpty()) k to v else null
    }.toMap()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserDialog(initial: UserInfo, routes: List<RouteInfo>, onDismiss: () -> Unit, onSave: (UserInfo) -> Unit) {
    var u by remember { mutableStateOf(initial) }
    var routeOverridesText by remember { mutableStateOf(formatOverrides(initial.routes?.overrides.orEmpty())) }
    var serverId by remember { mutableStateOf("") }
    var serverAllowed by remember { mutableStateOf("") }
    var serverDisallowed by remember { mutableStateOf("") }
    var serverOverrides by remember { mutableStateOf("") }
    val access = u.routes ?: AccessInfo()
    fun setRoutes(next: AccessInfo) = run { u = u.copy(routes = next) }
    FullScreenDialog(
        title = stringResource(Res.string.user_title),
        onDismiss = onDismiss,
        actions = {
            TextButton(enabled = u.uuid.isNotBlank(), onClick = { onSave(u) }) {
                Text(stringResource(Res.string.action_save))
            }
        },
    ) {
        TextInput(
            u.uuid, { u = u.copy(uuid = it.trim()) }, stringResource(Res.string.user_uuid), mono = true,
            trailing = {
                IconButton(onClick = { u = u.copy(uuid = newUuid()) }) {
                    Icon(Icons.Default.Shuffle, stringResource(Res.string.action_generate))
                }
            },
        )
        FormSection(stringResource(Res.string.user_allowed_routes))
        if (routes.isEmpty()) Text(stringResource(Res.string.user_add_routes_first), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            routes.forEach { r ->
                val state = when {
                    r.id in access.disallowed -> -1
                    r.id in access.allowed || r.public -> 1
                    else -> 0
                }
                FilterChip(
                    selected = state != 0, onClick = {
                        setRoutes(
                            when (state) {
                                0 -> access.copy(allowed = access.allowed + r.id)
                                1 -> access.copy(allowed = access.allowed - r.id, disallowed = access.disallowed + r.id)
                                else -> access.copy(disallowed = access.disallowed - r.id)
                            },
                        )
                    },
                    label = { Text(r.name.ifBlank { r.id } + if (state == -1) " (never)" else "") },
                )
            }
        }
        Text(
            stringResource(Res.string.user_routes_cycle_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextInput(
            routeOverridesText,
            {
                routeOverridesText = it
                setRoutes(access.copy(overrides = parseOverrides(it)))
            },
            stringResource(Res.string.user_overrides),
            mono = true, singleLine = false, minLines = 2,
            supporting = stringResource(Res.string.user_overrides_hint),
        )

        FormSection(stringResource(Res.string.user_servers))
        u.servers.forEachIndexed { i, s ->
            val currentAccess = s.access ?: AccessInfo()
            var sOverrides by remember(s.serverId, i) { mutableStateOf(formatOverrides(currentAccess.overrides)) }
            SectionCard(title = s.serverId.ifBlank { stringResource(Res.string.user_default_server) }) {
                TextInput(
                    currentAccess.allowed.joinToString(", "), {
                        val next = it.split(',').map { x -> x.trim() }.filter { x -> x.isNotEmpty() }
                        u = u.copy(servers = u.servers.toMutableList().also { list -> list[i] = s.copy(access = currentAccess.copy(allowed = next)) })
                    }, stringResource(Res.string.user_server_allowed),
                    supporting = stringResource(Res.string.user_platform_ids_hint),
                )
                TextInput(
                    currentAccess.disallowed.joinToString(", "), {
                        val next = it.split(',').map { x -> x.trim() }.filter { x -> x.isNotEmpty() }
                        u = u.copy(servers = u.servers.toMutableList().also { list -> list[i] = s.copy(access = currentAccess.copy(disallowed = next)) })
                    }, stringResource(Res.string.user_server_disallowed),
                )
                TextInput(
                    sOverrides, {
                        sOverrides = it
                        u = u.copy(servers = u.servers.toMutableList().also { list -> list[i] = s.copy(access = currentAccess.copy(overrides = parseOverrides(it))) })
                    }, stringResource(Res.string.user_overrides),
                    mono = true, singleLine = false, minLines = 2,
                )
                TextButton(onClick = { u = u.copy(servers = u.servers.filterIndexed { j, _ -> j != i }) }) {
                    Text(stringResource(Res.string.action_remove))
                }
            }
        }
        TextInput(
            serverId, { serverId = it.trim() }, stringResource(Res.string.user_server_id), mono = true,
            supporting = stringResource(Res.string.user_server_id_hint),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(serverAllowed, { serverAllowed = it }, stringResource(Res.string.user_server_allowed), Modifier.weight(1f))
            TextInput(serverDisallowed, { serverDisallowed = it }, stringResource(Res.string.user_server_disallowed), Modifier.weight(1f))
        }
        TextInput(
            serverOverrides, { serverOverrides = it }, stringResource(Res.string.user_overrides),
            mono = true, singleLine = false, minLines = 2,
        )
        TextButton(
            enabled = u.servers.none { it.serverId == serverId } &&
                (serverId.isNotBlank() || serverAllowed.isNotBlank() || serverDisallowed.isNotBlank() || serverOverrides.isNotBlank()),
            onClick = {
                fun ids(text: String) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                u = u.copy(
                    servers = u.servers + ServerAccessInfo(
                        serverId, AccessInfo(ids(serverAllowed), ids(serverDisallowed), parseOverrides(serverOverrides)),
                    ),
                )
                serverId = ""; serverAllowed = ""; serverDisallowed = ""; serverOverrides = ""
            },
        ) { Text(stringResource(Res.string.user_add_server)) }
    }
}

/** Builds a client config for [user] through the service, like `turnable config generate`. */
@Composable
private fun ShareConfigDialog(vm: AppViewModel, user: UserInfo, onDismiss: () -> Unit) {
    var config by remember { mutableStateOf("") }
    var routeIds by remember { mutableStateOf("") }
    var serverIds by remember { mutableStateOf("") }
    var json by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val copy = rememberCopier()
    val scope = rememberCoroutineScope()

    fun generateAndCopy() = scope.launch {
        busy = true; error = null
        fun ids(text: String) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        vm.generateClientConfig(user.uuid, ids(routeIds), ids(serverIds), json)
            .onSuccess {
                config = it
                copy(it, getString(Res.string.share_client_link_label))
            }
            .onFailure { error = it.message }
        busy = false
    }

    FullScreenDialog(
        title = stringResource(Res.string.share_title),
        onDismiss = onDismiss,
        busy = busy,
    ) {
        Text(user.uuid, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(routeIds, { routeIds = it; config = "" }, stringResource(Res.string.tools_route_ids), Modifier.weight(1f))
            TextInput(serverIds, { serverIds = it; config = "" }, stringResource(Res.string.tools_server_ids), Modifier.weight(1f))
        }
        SwitchRow(
            stringResource(Res.string.share_as_json), json, { json = it; config = "" },
            stringResource(Res.string.share_as_json_hint),
        )
        error?.let { ErrorBanner(it) { error = null } }
        Button(
            enabled = !busy,
            onClick = {
                if (config.isBlank()) generateAndCopy()
                else scope.launch { copy(config, getString(Res.string.share_client_link_label)) }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (config.isBlank()) Res.string.share_generate_copy else Res.string.share_copy_again))
        }
        if (config.isNotBlank()) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
            SelectionContainer {
                Text(
                    config, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }
    }
}
