package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.config.prettyJson
import ru.theairblow.turnable.proto.GetInstanceResponse
import ru.theairblow.turnable.config.parseClientConfig
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.displayName
import ru.theairblow.turnable.proto.isClient
import ru.theairblow.turnable.proto.isRunning
import ru.theairblow.turnable.proto.InstanceStatus
import ru.theairblow.turnable.proto.InstanceType
import ru.theairblow.turnable.ui.components.AdaptiveListDetail
import ru.theairblow.turnable.ui.components.ConfirmDialog
import ru.theairblow.turnable.ui.components.EmptyState
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.FullScreenDialog
import ru.theairblow.turnable.ui.components.IconTile
import ru.theairblow.turnable.ui.components.InfoRow
import ru.theairblow.turnable.ui.components.ListCard
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.StatusBadge
import ru.theairblow.turnable.ui.components.StatusDot
import ru.theairblow.turnable.ui.components.color
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.components.avoidSnackbar
import ru.theairblow.turnable.ui.components.rememberCopier
import ru.theairblow.turnable.ui.theme.MonoFamily
import ru.theairblow.turnable.ui.util.formatBytes
import ru.theairblow.turnable.ui.util.shortId
import ru.theairblow.turnable.viewmodel.AppViewModel
import ru.theairblow.turnable.viewmodel.ConnectionState
import turnable.composeapp.generated.resources.*

private sealed interface InstancePane {
    data object Create : InstancePane
    data class Detail(val id: String) : InstancePane
    data class Edit(val id: String, val details: GetInstanceResponse) : InstancePane
    data class Logs(val id: String) : InstancePane
}

/** Servers of the connected service. */
@Composable
fun ServersScreen(vm: AppViewModel, openServices: () -> Unit) {
    val all by vm.instances.collectAsStateWithLifecycle()
    val instances = all.filter { it.type == InstanceType.INSTANCE_TYPE_SERVER }
    var pane by remember { mutableStateOf<InstancePane?>(null) }
    val scope = rememberCoroutineScope()

    ConnectionGate(vm, openServices) {
        AdaptiveListDetail(
            detailKey = pane,
            onCloseDetail = {
                pane = when (val p = pane) {
                    is InstancePane.Logs -> InstancePane.Detail(p.id)
                    is InstancePane.Edit -> InstancePane.Detail(p.id)
                    else -> null
                }
            },
            parent = {
                when (it) {
                    is InstancePane.Logs -> InstancePane.Detail(it.id)
                    is InstancePane.Edit -> InstancePane.Detail(it.id)
                    else -> null
                }
            },
            list = {
                ServerList(vm, instances, selectedId = (pane as? InstancePane.Detail)?.id,
                    onOpen = { pane = InstancePane.Detail(it.id) }, onCreate = { pane = InstancePane.Create })
            },
            placeholder = { EmptyState(Icons.Default.Dns, stringResource(Res.string.servers_select)) },
        ) { p ->
            when (p) {
                InstancePane.Create -> CreateServerPane(vm, onClose = { pane = null }, onCreated = { pane = InstancePane.Detail(it) })
                is InstancePane.Detail -> {
                    val info = instances.firstOrNull { it.id == p.id }
                    if (info == null) {
                        // Stopped elsewhere (or just removed): nothing left to show
                        LaunchedEffect(p.id) { pane = null }
                    } else {
                        InstanceDetail(
                            vm, info, onBack = { pane = null },
                            onLogs = { pane = InstancePane.Logs(info.id) },
                            onEditServer = { pane = InstancePane.Edit(info.id, it) },
                        )
                    }
                }
                is InstancePane.Edit -> {
                    val info = instances.firstOrNull { it.id == p.id }
                    if (info == null) LaunchedEffect(p.id) { pane = null }
                    else EditServerPane(vm, info, p.details, onClose = { pane = InstancePane.Detail(p.id) }) { payload ->
                        pane = InstancePane.Detail(p.id)
                        scope.launch {
                            vm.mutate {
                                updateInstance(
                                    info.id,
                                    name = payload.name,
                                    autostart = payload.autostart,
                                    config = payload.config,
                                    serverId = payload.serverId,
                                    providerUuid = payload.providerUuid,
                                )
                            }
                        }
                    }
                }
                is InstancePane.Logs -> LogsPane(
                    vm, title = stringResource(Res.string.clients_logs_title, instances.firstOrNull { it.id == p.id }?.displayName ?: p.id),
                    onBack = { pane = InstancePane.Detail(p.id) }, instanceId = p.id,
                )
            }
        }
    }
}

@Composable
private fun ServerList(vm: AppViewModel, instances: List<InstanceInfo>, selectedId: String?, onOpen: (InstanceInfo) -> Unit, onCreate: () -> Unit) {
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            PaneTopBar(stringResource(Res.string.servers_title), busy = refreshing) {
                IconButton(onClick = vm::refresh) { Icon(Icons.Default.Refresh, stringResource(Res.string.action_refresh)) }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate, icon = { Icon(Icons.Default.Add, null) },
                text = { Text(stringResource(Res.string.servers_new)) },
                modifier = Modifier.avoidSnackbar(),
            )
        },
    ) { padding ->
        if (instances.isEmpty()) {
            EmptyState(
                Icons.Default.Dns, stringResource(Res.string.servers_empty_title),
                stringResource(Res.string.servers_empty_body), Modifier.padding(padding),
            )
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(instances, key = { it.id }) { info ->
                ListCard(
                    title = info.displayName,
                    subtitle = info.id.shortId() + if (info.autostart) stringResource(Res.string.instance_autostart_suffix) else "",
                    selected = info.id == selectedId,
                    onClick = { onOpen(info) },
                    leading = { IconTile(Icons.Default.Dns) },
                    trailing = { StatusBadge(info.statusKind, info.statusLabel) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
internal fun InstanceDetail(
    vm: AppViewModel,
    info: InstanceInfo,
    onBack: () -> Unit,
    onLogs: () -> Unit,
    onEditClient: ((GetInstanceResponse) -> Unit)? = null,
    onEditServer: ((GetInstanceResponse) -> Unit)? = null,
) {
    var details by remember(info.id) { mutableStateOf<GetInstanceResponse?>(null) }
    var error by remember(info.id) { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val copy = rememberCopier()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val group = remember(groups, info.id) { vm.groupOf(info.id) }

    // Status changes arrive as new InstanceInfo; reload the details with them
    LaunchedEffect(info) {
        vm.request { getInstance(info.id) }.onSuccess { details = it; error = null }.onFailure { error = it.message }
    }

    fun run(block: suspend ru.theairblow.turnable.service.TurnableServiceClient.() -> Unit) = scope.launch {
        busy = true
        vm.mutate(block)
        busy = false
    }

    val running = info.status == InstanceStatus.INSTANCE_STATUS_STARTED || info.status == InstanceStatus.INSTANCE_STATUS_STARTING
    val configLabel = stringResource(Res.string.config_label)

    Scaffold(
        topBar = {
            PaneTopBar(
                info.displayName,
                stringResource(if (info.isClient) Res.string.instance_kind_client else Res.string.instance_kind_server),
                onBack = onBack, busy = busy,
            ) {
                IconButton(onClick = onLogs) { Icon(Icons.AutoMirrored.Filled.Article, stringResource(Res.string.instance_logs)) }
                IconButton(
                    onClick = {
                        when {
                            info.isClient && onEditClient != null -> details?.let(onEditClient)
                            !info.isClient && onEditServer != null -> details?.let(onEditServer)
                            else -> editing = true
                        }
                    },
                    enabled = (!info.isClient || onEditClient == null || details != null) &&
                        (info.isClient || onEditServer == null || details != null),
                ) { Icon(Icons.Default.Edit, stringResource(Res.string.action_edit)) }
                IconButton(onClick = { confirmRemove = true }) {
                    Icon(Icons.Default.Delete, stringResource(Res.string.action_remove), tint = MaterialTheme.colorScheme.error)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(if (info.isClient) Icons.Default.SettingsEthernet else Icons.Default.Dns)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(info.displayName, style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusDot(info.statusKind, size = 8.dp)
                            Text(info.statusLabel, style = MaterialTheme.typography.labelMedium, color = info.statusKind.color(), fontWeight = FontWeight.SemiBold)
                        }
                        if (group != null) Text(
                            stringResource(Res.string.instance_from_group, group.name.ifBlank { group.id }),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (running) {
                        OutlinedButton(onClick = { run { restartInstance(info.id) } }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Icon(Icons.Default.Sync, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_restart), maxLines = 1)
                        }
                        FilledTonalButton(onClick = { run { stopInstance(info.id, keep = true) } }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Icon(Icons.Default.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_stop), maxLines = 1)
                        }
                    } else {
                        Button(onClick = { run { restartInstance(info.id) } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.action_start))
                        }
                    }
                }
                SwitchRow(
                    stringResource(Res.string.form_autostart), info.autostart, { on -> run { updateInstance(info.id, autostart = on) } },
                    stringResource(Res.string.instance_autostart_hint),
                )
                InfoRow(stringResource(Res.string.instance_id), info.id, mono = true, copyable = true)
                if (info.activeServerId.isNotBlank()) InfoRow(stringResource(Res.string.instance_active_server), info.activeServerId, mono = true)
                if (info.activePlatformId.isNotBlank()) InfoRow(stringResource(Res.string.instance_active_platform), info.activePlatformId, mono = true)
                if (info.error.isNotBlank()) ErrorBanner(info.error)
            }
            error?.let { ErrorBanner(it) }

            val d = details
            if (info.isClient && d != null) ClientEndpointsCard(d)
            if (!info.isClient && running) ServerStatsSection(vm, info)

            if (d != null && d.config.isNotBlank()) {
                SectionCard(title = stringResource(Res.string.instance_configuration), icon = Icons.Default.Description, action = {
                    if (info.isClient) ConfigCopyChips(vm, d.config)
                    else IconButton(onClick = { copy(d.config, configLabel) }, Modifier.size(32.dp)) {
                        Icon(Icons.Default.ContentCopy, stringResource(Res.string.instance_copy_config), Modifier.size(18.dp))
                    }
                }) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                        SelectionContainer {
                            Text(
                                remember(d.config) { prettyJson(d.config) }, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (editing) EditNameDialog(
        info, onDismiss = { editing = false },
        onSave = { name -> editing = false; run { updateInstance(info.id, name = name.takeIf { it != info.name }) } },
    )
    if (confirmRemove) ConfirmDialog(
        title = stringResource(Res.string.instance_remove_title, info.displayName),
        text = stringResource(Res.string.instance_remove_body) +
            (if (group != null) stringResource(Res.string.instance_remove_group_suffix, group.name.ifBlank { group.id }) else "") +
            stringResource(Res.string.instance_remove_stop_hint),
        confirmLabel = stringResource(Res.string.action_remove),
        onConfirm = { scope.launch { vm.mutate { stopInstance(info.id) }.onSuccess { onBack() } } },
        onDismiss = { confirmRemove = false },
    )
}

/** Edits a client in a full pane; [details] come from the view it was opened from so the pane is complete while it slides in. */
@Composable
internal fun EditClientScreen(vm: AppViewModel, info: InstanceInfo, details: GetInstanceResponse, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val groups by vm.groups.collectAsStateWithLifecycle()
    EditClientPane(
        vm, info, details, onClose = onClose, groups = groups,
        onSave = { payload ->
            onClose()
            scope.launch {
                vm.mutate {
                    updateInstance(
                        info.id,
                        name = payload.name.takeIf { it != info.name },
                        autostart = payload.autostart,
                        config = payload.config,
                        listenAddrs = payload.addrs,
                        resetListenAddrs = payload.resetAddrs,
                        groupId = payload.groupId,
                        serverId = payload.serverId,
                        platformId = payload.spec,
                        forcePlatform = payload.force,
                        retries = payload.retries,
                        resetRetries = payload.resetRetries,
                        subscriptionOption = payload.option,
                        subscriptionOptionName = payload.optionName,
                    )
                }
            }
        },
    )
}

/** Renames a server instance. */
@Composable
private fun EditNameDialog(info: InstanceInfo, onDismiss: () -> Unit, onSave: (name: String) -> Unit) {
    var name by remember { mutableStateOf(info.name) }
    FullScreenDialog(
        title = stringResource(Res.string.instance_edit_title, info.displayName),
        onDismiss = onDismiss,
        actions = {
            TextButton(enabled = name.isNotBlank() && name != info.name, onClick = { onSave(name.trim()) }) {
                Text(stringResource(Res.string.action_save))
            }
        },
    ) {
        TextInput(name, { name = it }, stringResource(Res.string.form_name))
    }
}

/** Mirrors Turnable's `-l` route address resolution when a client is stopped; uses `:*` when no port is fixed. */
private fun previewRouteAddr(listenAddrs: List<String>, index: Int, portHint: Int): String {
    val base = listenAddrs.firstOrNull().orEmpty()
    val baseHost = base.substringBeforeLast(':', "").ifBlank { "127.0.0.1" }
    val basePort = base.substringAfterLast(':', "").toIntOrNull() ?: 0
    if (index < listenAddrs.size) {
        val raw = listenAddrs[index]
        val h = raw.substringBeforeLast(':', "").ifBlank { baseHost }
        val p = raw.substringAfterLast(':', "")
        if (p.isNotEmpty() && p != "0") return raw
        return if (portHint > 0) "$h:$portHint" else "$h:*"
    }
    if (portHint > 0) return "$baseHost:$portHint"
    if (basePort != 0) return "$baseHost:${basePort + index}"
    return "$baseHost:*"
}

/** Local ports a client listens on, plus its route details and client overrides. */
@Composable
private fun ClientEndpointsCard(d: GetInstanceResponse) {
    val addrs = d.listenAddrs.ifEmpty { d.info?.client?.listenAddrs.orEmpty() }
    val routes = d.info?.client?.routes.orEmpty()
    SectionCard(title = stringResource(Res.string.instance_local_endpoints), icon = Icons.Default.Link) {
        if (addrs.isEmpty() && routes.isEmpty()) {
            Text(
                stringResource(Res.string.instance_default_endpoint),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val copy = rememberCopier()
        val count = maxOf(addrs.size, routes.size)
        for (i in 0 until count) {
            val route = routes.getOrNull(i)
            val addr = route?.listenAddr?.ifBlank { null }
                ?: previewRouteAddr(addrs, i, route?.portHint ?: 0)
            val label = route?.let { it.name.ifBlank { it.id } } ?: stringResource(Res.string.instance_route_n, i + 1)
            val proto = route?.socket?.trim()?.uppercase().orEmpty()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (proto.isNotEmpty()) Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                proto,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        Text(addr, style = MaterialTheme.typography.bodyMedium, fontFamily = MonoFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!addr.endsWith(":*")) IconButton(onClick = { copy(addr, label) }, Modifier.size(32.dp)) {
                    Icon(
                        Icons.Default.ContentCopy, stringResource(Res.string.action_copy_label, label),
                        Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (d.serverId.isNotBlank()) InfoRow(stringResource(Res.string.form_pin_server), d.serverId, mono = true)
        if (d.platformId.isNotBlank()) InfoRow(stringResource(Res.string.platforms_spec_label), d.platformId, mono = true)
        if (d.forcePlatform) InfoRow(stringResource(Res.string.form_force_platform), stringResource(Res.string.status_enabled))
        d.retries?.let { InfoRow(stringResource(Res.string.form_retries), it.toString(), mono = true) }
    }
}

/** Copies a client's config as a turnable:// link or as JSON, converting through the service when needed. */
@Composable
private fun ConfigCopyChips(vm: AppViewModel, config: String) {
    val copy = rememberCopier()
    val scope = rememberCoroutineScope()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        AssistChip(onClick = {
            scope.launch {
                vm.request { convertClientConfig(config) }
                    .onSuccess {
                        copy(
                            if (config.trimStart().startsWith("{")) it else config,
                            getString(Res.string.config_url_label),
                        )
                    }
                    .onFailure { vm.notify(it.message ?: getString(Res.string.instance_conversion_failed)) }
            }
        }, label = { Text("URL") }, leadingIcon = { Icon(Icons.Default.Link, null, Modifier.size(18.dp)) })
        AssistChip(onClick = {
            scope.launch {
                val jsonLabel = getString(Res.string.config_json_label)
                if (config.trimStart().startsWith("{")) copy(config, jsonLabel)
                else vm.request { convertClientConfig(config) }
                    .onSuccess { copy(prettyJson(it), jsonLabel) }
                    .onFailure { vm.notify(it.message ?: getString(Res.string.instance_conversion_failed)) }
            }
        }, label = { Text("JSON") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp)) })
    }
}

@Composable
internal fun OutlinedIconButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text)
    }
}
