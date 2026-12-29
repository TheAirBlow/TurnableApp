package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.proto.FlagInfo
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.MtuReport
import ru.theairblow.turnable.proto.displayName
import ru.theairblow.turnable.proto.isClient
import ru.theairblow.turnable.ui.components.DropdownField
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.InfoRow
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.components.rememberCopier
import ru.theairblow.turnable.ui.components.rememberTextFileExporter
import ru.theairblow.turnable.ui.components.rememberTextFileImporter
import ru.theairblow.turnable.ui.theme.MonoFamily
import ru.theairblow.turnable.ui.util.PredictiveBack
import ru.theairblow.turnable.viewmodel.AppViewModel
import turnable.composeapp.generated.resources.*

/** Tools tab (simple mode), connected to the local service. */
@Composable
fun ToolsScreen(vm: AppViewModel, openServices: () -> Unit) {
    ConnectionGate(vm, openServices) {
        ToolsPane(vm = vm, subtitle = null, onBack = null)
    }
}

/** Per-service tools pane; used both as the simple-mode Tools tab and inside ServiceDetail in advanced mode. */
@Composable
fun ToolsPane(vm: AppViewModel, subtitle: String? = null, onBack: (() -> Unit)? = null) {
    val connection by vm.connection.collectAsStateWithLifecycle()
    val prefs by vm.prefsData.collectAsStateWithLifecycle()
    val flags by vm.flags.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val serviceId = connection.activeServiceId
    val hasServers = remember(instances) { instances.any { !it.isClient } }

    PredictiveBack(enabled = onBack != null, onBack = { onBack?.invoke() }, modifier = Modifier.fillMaxSize()) {
        Scaffold(topBar = {
            PaneTopBar(stringResource(Res.string.tools_title), subtitle, onBack = onBack)
        }) { padding ->
            key(serviceId) {
                Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if ((prefs.advancedMode && prefs.serverManagement) || hasServers) ConfigGeneratorCard(vm)
                    VkAccountsCard(vm)
                    ProbeCard(vm)
                    MtuCard(vm, instances, flags)
                    SmallToolsCard(vm)
                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }
}

// ─── Config generator ─────────────────────────────────────────────────────────

@Composable
private fun ConfigGeneratorCard(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val copy = rememberCopier()
    var userUuid by remember { mutableStateOf("") }
    var routeIds by remember { mutableStateOf("") }
    var serverIds by remember { mutableStateOf("") }
    var json by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val label = stringResource(Res.string.share_client_link_label)

    SectionCard(title = stringResource(Res.string.tools_generate), icon = Icons.Default.Link) {
        Text(
            stringResource(Res.string.tools_generate_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextInput(userUuid, { userUuid = it.trim() }, stringResource(Res.string.client_user_uuid), mono = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(routeIds, { routeIds = it }, stringResource(Res.string.tools_route_ids), Modifier.weight(1f))
            TextInput(serverIds, { serverIds = it }, stringResource(Res.string.tools_server_ids), Modifier.weight(1f))
        }
        SwitchRow(stringResource(Res.string.share_as_json), json, { json = it })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = userUuid.isNotBlank(),
                onClick = {
                    scope.launch {
                        error = null
                        fun ids(text: String) = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        vm.generateClientConfig(userUuid, ids(routeIds), ids(serverIds), json)
                            .onSuccess { result = it; copy(it, label) }.onFailure { error = it.message }
                    }
                },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) { Text(stringResource(Res.string.tools_generate_action)) }
            if (result.isNotBlank()) TextButton(onClick = { copy(result, label) }, modifier = Modifier.fillMaxHeight()) {
                Text(stringResource(Res.string.share_copy_again))
            }
        }
        if (result.isNotBlank()) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
            SelectionContainer {
                Text(
                    result, fontFamily = MonoFamily, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
        }
    }
}

// ─── MTU calculator ───────────────────────────────────────────────────────────

private sealed interface MtuSource {
    data object Generic : MtuSource
    data class Client(val id: String, val name: String) : MtuSource
    data object Other : MtuSource
}

@Composable
private fun MtuCard(vm: AppViewModel, instances: List<InstanceInfo>, flags: List<FlagInfo>) {
    val scope = rememberCoroutineScope()
    val clients = remember(instances) { instances.filter { it.isClient } }
    val options = remember(clients) {
        buildList<MtuSource> {
            add(MtuSource.Generic)
            clients.forEach { add(MtuSource.Client(it.id, it.displayName)) }
            add(MtuSource.Other)
        }
    }
    var selected by remember { mutableStateOf<MtuSource>(MtuSource.Generic) }
    // Keep selection valid if a client is removed
    val currentSource = if (selected is MtuSource.Client && options.none { it == selected }) MtuSource.Generic else selected
    var customConfig by remember { mutableStateOf("") }
    val defaultMtu = remember(flags) {
        flags.firstOrNull { it.key == "link_mtu" }?.value?.toIntOrNull()?.takeIf { it in 576..65535 }?.toString() ?: "1500"
    }
    var base by remember(defaultMtu) { mutableStateOf(defaultMtu) }
    var reports by remember { mutableStateOf<List<MtuReport>>(emptyList()) }
    var wireguard by remember { mutableStateOf(0) }
    var datagram by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val genericLabel = stringResource(Res.string.tools_mtu_source_generic)
    val otherLabel = stringResource(Res.string.tools_mtu_source_other)

    SectionCard(title = stringResource(Res.string.tools_mtu), icon = Icons.Default.Speed) {
        Text(
            stringResource(Res.string.tools_mtu_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DropdownField(
            label = stringResource(Res.string.tools_mtu_source),
            value = currentSource,
            options = options,
            onSelect = { selected = it; error = null },
            describe = { src ->
                when (src) {
                    MtuSource.Generic -> genericLabel
                    is MtuSource.Client -> src.name
                    MtuSource.Other -> otherLabel
                }
            },
        )
        if (currentSource == MtuSource.Other) {
            TextInput(
                customConfig, { customConfig = it }, stringResource(Res.string.tools_mtu_config),
                mono = true, singleLine = false, minLines = 3,
            )
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(
                base, { base = it.filter(Char::isDigit).take(5) },
                stringResource(Res.string.tools_mtu_base), Modifier.weight(1f), numeric = true,
            )
            Button(
                enabled = !busy && (base.toIntOrNull() ?: 0) in 576..65535 &&
                    (currentSource != MtuSource.Other || customConfig.isNotBlank()),
                onClick = {
                    scope.launch {
                        busy = true
                        error = null
                        val cfgResult = when (val src = currentSource) {
                            MtuSource.Generic -> Result.success("")
                            MtuSource.Other -> Result.success(customConfig.trim())
                            is MtuSource.Client -> vm.request { getInstance(src.id) }.map { it.config.trim() }
                        }
                        cfgResult.fold(
                            onSuccess = { cfg ->
                                vm.calculateMtu(cfg, base.toInt())
                                    .onSuccess {
                                        reports = it.reports
                                        wireguard = it.wireguardMtu
                                        datagram = it.datagram
                                    }
                                    .onFailure { error = it.message }
                            },
                            onFailure = { error = it.message },
                        )
                        busy = false
                    }
                },
                modifier = Modifier.padding(top = 8.dp).fillMaxHeight(),
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text(stringResource(Res.string.tools_mtu_action))
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (wireguard > 0 || datagram > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            if (wireguard > 0) InfoRow(stringResource(Res.string.tools_mtu_wireguard), wireguard.toString(), mono = true, copyable = true)
            if (datagram > 0) InfoRow(stringResource(Res.string.tools_mtu_datagram), datagram.toString(), mono = true, copyable = true)
        }
        reports.forEach { report ->
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        listOfNotNull(report.serverId.ifBlank { null }, report.platformId.ifBlank { null }).joinToString("/")
                            .ifBlank { stringResource(Res.string.tools_mtu_generic) },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    report.layers.forEach { layer ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                layer.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "-${layer.overhead} B",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = MonoFamily,
                            )
                        }
                    }
                    Text(
                        stringResource(Res.string.tools_mtu_report, report.datagram, report.linkMtu),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

// ─── Other tools ──────────────────────────────────────────────────────────────

@Composable
private fun SmallToolsCard(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val copy = rememberCopier()
    val done = stringResource(Res.string.tools_cache_dns_done)
    val keyLabel = stringResource(Res.string.tools_keygen_label)
    SectionCard(title = stringResource(Res.string.tools_other), icon = Icons.Default.Key) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        vm.generateKeypair().onSuccess { (pub, priv) ->
                            copy("priv_key=$priv\npub_key=$pub", keyLabel)
                        }.onFailure { vm.notify(it.message ?: getString(Res.string.vm_request_failed)) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(Res.string.tools_keygen)) }
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        vm.cacheDns()
                            .onSuccess { vm.notify(done) }
                            .onFailure { vm.notify(it.message ?: getString(Res.string.vm_request_failed)) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(Res.string.tools_cache_dns)) }
        }
    }
}

// ─── Probe services ───────────────────────────────────────────────────────────

@Composable
private fun ProbeCard(vm: AppViewModel) {
    val probe by vm.probeState.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf("") }
    var loadedFile by remember { mutableStateOf<String?>(null) }
    var parallel by remember { mutableStateOf("64") }
    var timeout by remember { mutableStateOf("5") }
    var force by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }
    val copy = rememberCopier()

    val pickFile = rememberTextFileImporter(
        title = stringResource(Res.string.tools_probe_pick_file),
        extension = "txt",
        onLoaded = { name, content ->
            services = content
            loadedFile = name
            localError = null
        },
        onError = { localError = it },
    )
    val exportFile = rememberTextFileExporter(
        title = stringResource(Res.string.tools_probe_export_title),
        mimeType = "text/plain",
        onSaved = { name ->
            scope.launch { vm.notify(getString(Res.string.tools_probe_exported, name)) }
        },
        onError = { localError = it },
    )

    val reportText = remember(probe.results) { probe.results.joinToString("\n") }
    val copyLabel = stringResource(Res.string.tools_probe_report_label)

    SectionCard(
        title = stringResource(Res.string.tools_probe),
        icon = Icons.Default.Dns,
    ) {
        Text(
            stringResource(Res.string.tools_probe_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextInput(
            value = services,
            onValueChange = { services = it; loadedFile = null },
            label = stringResource(Res.string.tools_probe_services),
            mono = true,
            singleLine = false,
            minLines = 4,
            enabled = !probe.running,
            supporting = loadedFile?.let { stringResource(Res.string.tools_probe_loaded_file, it) }
                ?: stringResource(Res.string.tools_probe_format),
        )
        OutlinedButton(enabled = !probe.running, onClick = pickFile, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.tools_probe_load_file))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextInput(
                parallel, { parallel = it.filter(Char::isDigit).take(3) },
                stringResource(Res.string.tools_probe_parallel), Modifier.weight(1f), numeric = true, enabled = !probe.running,
            )
            TextInput(
                timeout, { timeout = it.filter(Char::isDigit).take(2) },
                stringResource(Res.string.tools_probe_timeout), Modifier.weight(1f), numeric = true, enabled = !probe.running,
            )
        }
        SwitchRow(
            title = stringResource(Res.string.tools_probe_force),
            checked = force,
            onCheckedChange = { force = it },
            subtitle = null,
            enabled = !probe.running,
        )
        (localError ?: probe.error)?.let {
            ErrorBanner(it) { localError = null; vm.clearProbeError() }
        }
        if (probe.running || probe.total > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (probe.running && probe.total <= 0) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        stringResource(Res.string.tools_probe_starting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (probe.total > 0) {
                    LinearProgressIndicator(
                        progress = { (probe.done.toFloat() / probe.total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        stringResource(Res.string.tools_probe_progress, probe.done, probe.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = services.isNotBlank() && !probe.running,
                onClick = {
                    localError = null
                    vm.startProbe(
                        services = services,
                        parallel = parallel.toIntOrNull() ?: 0,
                        timeoutSeconds = timeout.toIntOrNull() ?: 0,
                        force = force,
                    )
                },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.action_start))
            }
            if (probe.running) OutlinedButton(
                enabled = !probe.canceling,
                onClick = vm::cancelProbe,
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Default.Cancel, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.action_cancel))
            }
        }
        if (probe.results.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { copy(reportText, copyLabel) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.action_copy))
                }
                OutlinedButton(onClick = { exportFile("turnable-probe-report.txt", reportText) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.tools_probe_export))
                }
            }
        }
        if (probe.results.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.medium) {
                Box(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    SelectionContainer {
                        Text(
                            reportText,
                            fontFamily = MonoFamily,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}
