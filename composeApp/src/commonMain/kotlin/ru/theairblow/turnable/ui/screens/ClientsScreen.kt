package ru.theairblow.turnable.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.config.splitConfigs
import ru.theairblow.turnable.platform.CaptchaRequest
import ru.theairblow.turnable.proto.GetInstanceResponse
import ru.theairblow.turnable.proto.GroupInfo
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.displayName
import ru.theairblow.turnable.proto.isClient
import ru.theairblow.turnable.proto.isRunning
import ru.theairblow.turnable.proto.InstanceStatus
import ru.theairblow.turnable.ui.components.AdaptiveListDetail
import ru.theairblow.turnable.ui.components.AppUpdateBanner
import ru.theairblow.turnable.ui.components.CoreUpdateBanner
import ru.theairblow.turnable.ui.components.EmptyState
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.StatusDot
import ru.theairblow.turnable.ui.components.StatusKind
import ru.theairblow.turnable.ui.components.ListCard
import ru.theairblow.turnable.ui.components.avoidSnackbar
import ru.theairblow.turnable.ui.components.rememberClipboardReader
import ru.theairblow.turnable.ui.util.formatBytes
import ru.theairblow.turnable.ui.util.formatDuration
import ru.theairblow.turnable.ui.util.nowUnixSeconds
import ru.theairblow.turnable.viewmodel.AppViewModel
import ru.theairblow.turnable.viewmodel.ConnectionState
import turnable.composeapp.generated.resources.*

private sealed interface ClientPane {
    data object Create : ClientPane
    data class Detail(val id: String) : ClientPane
    data class Logs(val id: String) : ClientPane
    data class Edit(val id: String, val details: GetInstanceResponse) : ClientPane
}

/** Rows of a stack join into one block with small gaps; only the outer corners of the block are fully round. */
@Composable
private fun stackShape(first: Boolean, last: Boolean): Shape {
    val radius = 18.dp
    val small = 4.dp
    return RoundedCornerShape(
        topStart = CornerSize(if (first) radius else small),
        topEnd = CornerSize(if (first) radius else small),
        bottomStart = CornerSize(if (last) radius else small),
        bottomEnd = CornerSize(if (last) radius else small),
    )
}

@Composable
fun ClientsScreen(vm: AppViewModel, openServices: () -> Unit) {
    val all by vm.instances.collectAsStateWithLifecycle()
    val clients = remember(all) { all.filter { it.isClient } }
    var pane by remember { mutableStateOf<ClientPane?>(null) }

    ConnectionGate(vm, openServices) {
        AdaptiveListDetail(
            detailKey = pane,
            onCloseDetail = {
                pane = when (val p = pane) {
                    is ClientPane.Logs -> ClientPane.Detail(p.id)
                    is ClientPane.Edit -> ClientPane.Detail(p.id)
                    else -> null
                }
            },
            list = {
                ClientList(
                    vm, clients, selectedId = (pane as? ClientPane.Detail)?.id,
                    onOpen = { pane = ClientPane.Detail(it.id) }, onCreate = { pane = ClientPane.Create },
                )
            },
            placeholder = { EmptyState(Icons.Default.SettingsEthernet, stringResource(Res.string.clients_select)) },
            parent = { if (it is ClientPane.Edit) ClientPane.Detail(it.id) else if (it is ClientPane.Logs) ClientPane.Detail(it.id) else null },
        ) { p ->
            when (p) {
                ClientPane.Create -> CreateClientPane(vm, onClose = { pane = null }, onCreated = { pane = ClientPane.Detail(it) })
                is ClientPane.Detail -> {
                    val info = clients.firstOrNull { it.id == p.id }
                    if (info == null) LaunchedEffect(p.id) { pane = null }
                    else InstanceDetail(
                        vm, info, onBack = { pane = null }, onLogs = { pane = ClientPane.Logs(info.id) },
                        onEditClient = { pane = ClientPane.Edit(info.id, it) },
                    )
                }
                is ClientPane.Edit -> {
                    val info = clients.firstOrNull { it.id == p.id }
                    if (info == null) LaunchedEffect(p.id) { pane = null }
                    else EditClientScreen(vm, info, p.details, onClose = { pane = ClientPane.Detail(p.id) })
                }
                is ClientPane.Logs -> LogsPane(
                    vm, title = stringResource(Res.string.clients_logs_title, clients.firstOrNull { it.id == p.id }?.displayName ?: p.id),
                    onBack = { pane = ClientPane.Detail(p.id) }, instanceId = p.id,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClientList(vm: AppViewModel, clients: List<InstanceInfo>, selectedId: String?, onOpen: (InstanceInfo) -> Unit, onCreate: () -> Unit) {
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val prefs by vm.prefsData.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val groups by vm.groups.collectAsStateWithLifecycle()
    val captchas by vm.captchas.collectAsStateWithLifecycle()
    val update by vm.update.collectAsStateWithLifecycle()
    val appUpdate by vm.appUpdate.collectAsStateWithLifecycle()
    val installing by vm.updating.collectAsStateWithLifecycle()
    val download by vm.coreDownload.collectAsStateWithLifecycle()
    val appInstalling by vm.installingApp.collectAsStateWithLifecycle()
    val appDownload by vm.appDownload.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val readClipboard = rememberClipboardReader()
    val shownAppUpdate = appUpdate?.takeIf { it.version != prefs.dismissedAppUpdate }
    val banners: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shownAppUpdate?.let { AppUpdateBanner(it, appInstalling, appDownload, vm::installAppUpdate, vm::dismissAppUpdate) }
            update?.let { CoreUpdateBanner(it, installing, download, shownAppUpdate != null, vm::applyUpdate, vm::dismissUpdate) }
        }
    }
    val grouped = groups.isNotEmpty()
    val ungrouped = remember(clients, groups) { vm.ungroupedClients() }
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    var addMenu by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var showGroupDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<GroupInfo?>(null) }
    var removing by remember { mutableStateOf<GroupInfo?>(null) }
    val updating = syncing.isNotEmpty() || importing
    val subscriptionGroups = groups.filter { it.type == "subscription" }

    fun importClipboard() = scope.launch {
        val text = readClipboard().trim()
        val configs = splitConfigs(text).filter { it.startsWith("turnable://", ignoreCase = true) || it.startsWith("{") }
        val subUrl = text.lines().map { it.trim() }.firstOrNull {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        when {
            configs.isNotEmpty() -> {
                importing = true
                val (added, failures) = vm.addClientsFromConfigs(configs, groupId = "", autostart = false)
                importing = false
                vm.notify(
                    if (failures.isEmpty()) getPluralString(Res.plurals.clients_added, added, added)
                    else failures.first(),
                )
            }
            subUrl != null -> {
                importing = true
                vm.createGroup(name = "", url = subUrl, autoRefresh = true, refreshMinutes = 30).onSuccess { group ->
                    val added = if (group.type == "subscription") vm.populateSubscriptionGroup(group) else 0
                    vm.notify(getPluralString(Res.plurals.clients_added, added, added))
                }
                importing = false
            }
            else -> vm.notify(getString(Res.string.clients_clipboard_none))
        }
    }

    Scaffold(
        topBar = {
            PaneTopBar(
                stringResource(Res.string.clients_title),
                if (clients.isEmpty()) null else stringResource(
                    Res.string.clients_connected_of,
                    clients.count { it.status == InstanceStatus.INSTANCE_STATUS_STARTED }, clients.size,
                ),
                busy = refreshing || updating,
            ) {
                if (subscriptionGroups.isNotEmpty()) IconButton(onClick = {
                    scope.launch {
                        subscriptionGroups.forEach { vm.refreshGroup(it.id) }
                        vm.notify(getString(Res.string.clients_subscriptions_updated))
                    }
                }, enabled = !updating) {
                    Icon(Icons.Default.Sync, stringResource(Res.string.clients_update_all_desc))
                }
            }
        },
        floatingActionButton = {
            Box(Modifier.avoidSnackbar()) {
                ExtendedFloatingActionButton(onClick = { addMenu = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text(stringResource(Res.string.clients_add)) })
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.clients_menu_import)) }, leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                        onClick = { addMenu = false; importClipboard() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.clients_menu_manual)) }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = { addMenu = false; onCreate() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.clients_menu_group)) }, leadingIcon = { Icon(Icons.Default.CreateNewFolder, null) },
                        onClick = { addMenu = false; showGroupDialog = true },
                    )
                }
            }
        },
    ) { padding ->
        if (clients.isEmpty() && !grouped) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                EmptyState(
                    Icons.Default.SettingsEthernet, stringResource(Res.string.clients_empty_title),
                    body = null,
                ) {
                    Button(onClick = { importClipboard() }) {
                        Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text(stringResource(Res.string.clients_menu_import))
                    }
                }
                banners(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).padding(16.dp))
            }
        } else LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (shownAppUpdate != null || update != null) item(key = "updates") { banners(Modifier.animateItem().padding(bottom = 6.dp)) }
            items(captchas, key = { "captcha-${it.id}" }) { c ->
                CaptchaBanner(c, onSolve = { vm.openCaptcha(c.instanceId) }, modifier = Modifier.animateItem().padding(bottom = 6.dp))
            }
            val membersByGroup = groups.associate { it.id to clients.filter { c -> c.id in it.instanceIds } }
            groups.forEach { group ->
                val members = membersByGroup[group.id].orEmpty()
                val isSubscription = group.type == "subscription"
                item(key = "group-${group.id}") {
                    GroupHeader(
                        group, members,
                        expanded = group.id !in collapsed,
                        syncing = isSubscription && group.id in syncing,
                        onToggle = { collapsed = if (group.id in collapsed) collapsed - group.id else collapsed + group.id },
                        onSync = if (isSubscription) ({ scope.launch { vm.refreshGroup(group.id) } }) else null,
                        onConnectAll = { scope.launch { vm.setGroupRunning(members, true) } },
                        onDisconnectAll = { scope.launch { vm.setGroupRunning(members, false) } },
                        onEdit = { editing = group },
                        onRemove = { removing = group },
                        shape = stackShape(first = true, last = group.id in collapsed || members.isEmpty()),
                        modifier = Modifier.animateItem().padding(top = 8.dp),
                    )
                }
                if (group.id !in collapsed) {
                    if (members.isEmpty()) item(key = "empty-${group.id}") {
                        Text(
                            stringResource(if (isSubscription) Res.string.clients_group_empty else Res.string.clients_group_plain_empty),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    itemsIndexed(members, key = { _, it -> it.id }) { index, info ->
                        ClientRow(
                            info, info.client?.listenAddrs?.joinToString(", ")?.ifEmpty { null },
                            selected = info.id == selectedId,
                            needsCaptcha = captchas.any { it.instanceId == info.id },
                            onClick = { onOpen(info) },
                            onToggle = { scope.launch { vm.toggleInstance(info) } },
                            shape = stackShape(first = false, last = index == members.lastIndex),
                            modifier = Modifier.animateItem().padding(top = if (index == 0) 0.dp else 0.dp),
                        )
                    }
                }
            }
            if (ungrouped.isNotEmpty()) {
                item(key = "group-other") {
                    GroupHeader(
                        null, ungrouped,
                        expanded = "other" !in collapsed,
                        syncing = false,
                        onToggle = { collapsed = if ("other" in collapsed) collapsed - "other" else collapsed + "other" },
                        onSync = null,
                        onConnectAll = { scope.launch { vm.setGroupRunning(ungrouped, true) } },
                        onDisconnectAll = { scope.launch { vm.setGroupRunning(ungrouped, false) } },
                        onEdit = null, onRemove = null,
                        shape = stackShape(first = true, last = "other" in collapsed || ungrouped.isEmpty()),
                        modifier = Modifier.animateItem().padding(top = 8.dp),
                    )
                }
                if ("other" !in collapsed) itemsIndexed(ungrouped, key = { _, it -> it.id }) { index, info ->
                    ClientRow(
                        info, info.client?.listenAddrs?.joinToString(", ")?.ifEmpty { null },
                        selected = info.id == selectedId,
                        needsCaptcha = captchas.any { it.instanceId == info.id },
                        onClick = { onOpen(info) },
                        onToggle = { scope.launch { vm.toggleInstance(info) } },
                        shape = stackShape(first = false, last = index == ungrouped.lastIndex),
                    )
                }
            }
            if (!grouped && clients.isEmpty()) item(key = "no-groups-hint") {
                Text(
                    stringResource(Res.string.clients_no_groups_hint),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }
    }

    if (showGroupDialog) GroupDialog(vm, onDismiss = { showGroupDialog = false })
    editing?.let { group -> GroupDialog(vm, existing = group, onDismiss = { editing = null }) }
    removing?.let { group -> DeleteGroupDialog(vm, group, onDismiss = { removing = null }) }
}

@Composable
private fun ClientRow(
    info: InstanceInfo,
    address: String?,
    selected: Boolean,
    needsCaptcha: Boolean,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val status = if (needsCaptcha) stringResource(Res.string.status_captcha_needed) else info.statusLabel
    // A client that is reconnecting says why, which is the most useful line it has
    val detail = info.error.takeIf { it.isNotBlank() }
    ListCard(
        title = info.displayName,
        subtitle = listOfNotNull(status, detail ?: address).joinToString(" · "),
        selected = selected,
        onClick = onClick,
        shape = shape,
        verticalPadding = 10.dp,
        leadingGap = 12.dp,
        leading = { Box(Modifier.size(20.dp), Alignment.Center) { StatusDot(if (needsCaptcha) StatusKind.Failed else info.statusKind, size = 14.dp) } },
        trailing = { Switch(checked = info.isRunning, onCheckedChange = { onToggle() }) },
        modifier = modifier,
    )
}

/** Heading of a group with its subscription details and bulk actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupHeader(
    group: GroupInfo?,
    members: List<InstanceInfo>,
    expanded: Boolean,
    syncing: Boolean,
    onToggle: () -> Unit,
    onSync: (() -> Unit)?,
    onConnectAll: () -> Unit,
    onDisconnectAll: () -> Unit,
    onEdit: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val sub = group?.subscription
    val uriHandler = LocalUriHandler.current
    var menu by remember { mutableStateOf(false) }
    val online = members.count { it.status == InstanceStatus.INSTANCE_STATUS_STARTED }
    Surface(onClick = onToggle, modifier = modifier.fillMaxWidth().animateContentSize(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (sub != null) Icons.Default.RssFeed else Icons.Default.SettingsEthernet, null,
                    Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary,
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        group?.name?.ifBlank { null } ?: stringResource(Res.string.clients_other_group),
                        style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        pluralStringResource(Res.plurals.clients_group_summary, members.size, members.size, online),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (syncing) CircularProgressIndicator(Modifier.size(40.dp).padding(10.dp), strokeWidth = 2.dp)
                if (group != null) Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.clients_group_actions)) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (onSync != null) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.clients_update_now)) }, leadingIcon = { Icon(Icons.Default.Sync, null) },
                            onClick = { menu = false; onSync() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.clients_connect_all)) }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) },
                            onClick = { menu = false; onConnectAll() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.clients_disconnect_all)) }, leadingIcon = { Icon(Icons.Default.Stop, null) },
                            onClick = { menu = false; onDisconnectAll() },
                        )
                        if (onEdit != null) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.action_edit)) },
                            leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onEdit() },
                        )
                        if (onRemove != null) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.action_remove)) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onRemove() },
                        )
                    }
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    stringResource(if (expanded) Res.string.clients_collapse else Res.string.clients_expand),
                    Modifier.padding(end = 12.dp),
                )
            }
            if (sub != null && expanded) Column(Modifier.padding(end = 12.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val used = sub.upload + sub.download
                if (used > 0 || sub.total > 0) {
                    val now = nowUnixSeconds()
                    val totalText = if (sub.total > 0) formatBytes(sub.total) else "∞"
                    val usedText = stringResource(Res.string.clients_usage_of, formatBytes(used), totalText)
                    val expiry = when {
                        sub.expire <= 0 -> null
                        sub.expire <= now -> stringResource(Res.string.clients_usage_expired)
                        else -> stringResource(Res.string.clients_usage_expires_in, formatDuration(sub.expire - now))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(usedText, style = MaterialTheme.typography.bodySmall)
                        if (expiry != null) Text(
                            expiry,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (sub.expire <= now) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { if (sub.total > 0) (used.toFloat() / sub.total).coerceIn(0f, 1f) else 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (sub.announce.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Campaign, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(sub.announce, style = MaterialTheme.typography.bodySmall)
                }
                if (sub.webPageUrl.isNotBlank() || sub.supportUrl.isNotBlank()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sub.webPageUrl.isNotBlank()) AssistChip(
                        onClick = { runCatching { uriHandler.openUri(sub.webPageUrl) } },
                        label = { Text(stringResource(Res.string.clients_account_page)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) },
                    )
                    if (sub.supportUrl.isNotBlank()) AssistChip(
                        onClick = { runCatching { uriHandler.openUri(sub.supportUrl) } },
                        label = { Text(stringResource(Res.string.clients_support)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.HelpOutline, null, Modifier.size(18.dp)) },
                    )
                }
                if (sub.error.isNotBlank()) Text(sub.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Pinned above the list while a client waits for a hand-solved captcha. */
@Composable
internal fun CaptchaBanner(request: CaptchaRequest, onSolve: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    stringResource(Res.string.status_captcha_needed),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    request.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Button(onClick = onSolve) { Text(stringResource(Res.string.action_solve)) }
        }
    }
}
