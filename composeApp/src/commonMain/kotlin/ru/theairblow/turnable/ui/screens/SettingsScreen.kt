package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.data.AppPreferencesData
import ru.theairblow.turnable.data.DEFAULT_SERVICE_ID
import ru.theairblow.turnable.data.Backup
import ru.theairblow.turnable.data.BackupPart
import ru.theairblow.turnable.data.decodeBackup
import ru.theairblow.turnable.proto.FlagInfo
import ru.theairblow.turnable.service.isSupportedCore
import ru.theairblow.turnable.data.ServiceConfig
import ru.theairblow.turnable.data.ServiceType
import ru.theairblow.turnable.data.ThemeMode
import ru.theairblow.turnable.service.APP_VERSION
import ru.theairblow.turnable.service.IS_DEV_BUILD
import ru.theairblow.turnable.service.MIN_CORE_VERSION
import ru.theairblow.turnable.service.SERVICE_PROTOCOL_VERSION
import ru.theairblow.turnable.ui.components.AppUpdateActions
import ru.theairblow.turnable.ui.components.ConfirmDialog
import ru.theairblow.turnable.ui.components.rememberTextFileExporter
import ru.theairblow.turnable.ui.components.rememberTextFileImporter
import ru.theairblow.turnable.ui.components.CustomCoreButtons
import ru.theairblow.turnable.ui.components.DownloadBar
import ru.theairblow.turnable.ui.components.DropdownField
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.InfoRow
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.StatusBadge
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.components.WarningText
import ru.theairblow.turnable.ui.util.asTag
import ru.theairblow.turnable.ui.util.formatAgo
import ru.theairblow.turnable.viewmodel.AppViewModel
import ru.theairblow.turnable.viewmodel.ConnectionState
import ru.theairblow.turnable.viewmodel.LOG_LEVELS
import ru.theairblow.turnable.viewmodel.LOG_LEVEL_FLAG
import ru.theairblow.turnable.viewmodel.VK_MANAGED_MODE_FLAG
import turnable.composeapp.generated.resources.*

/** Flags managed internally by the service or CLI that should never clutter the UI. */
private val HIDDEN_FLAGS = setOf(
    "non_interactive",
    "quit_after_auth",
    VK_MANAGED_MODE_FLAG,
    // The app gives each local service its own data directory
    "data_path",
)

/** Width from which settings split into two columns. */
private val TWO_COLUMNS_FROM = 760.dp

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val prefs by vm.prefsData.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val flags by vm.flags.collectAsStateWithLifecycle()
    val local = prefs.services.firstOrNull { it.id == DEFAULT_SERVICE_ID }
    val advanced = prefs.advancedMode
    val connected = connection is ConnectionState.Connected

    LaunchedEffect(connection.activeServiceId, connected) {
        if (connected && flags.isEmpty()) vm.refreshFlags()
    }

    val primary: @Composable ColumnScope.() -> Unit = {
        UpdatesCard(vm, prefs)
        AppearanceCard(prefs.themeMode, vm::updateThemeMode)
        GeneralCard(vm, prefs)
    }
    val secondary: @Composable ColumnScope.() -> Unit = {
        if (!advanced && local != null) {
            LocalServiceCard(vm, local)
        }
        if (connected) {
            FlagsCard(vm, flags)
        }
        BackupCard(vm)
        AboutCard()
    }

    Scaffold(topBar = { PaneTopBar(stringResource(Res.string.settings_title)) }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val columns = if (maxWidth >= TWO_COLUMNS_FROM) 2 else 1
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (columns == 2) Row(Modifier.widthIn(max = 1040.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp), content = primary)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp), content = secondary)
                } else Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    primary()
                    secondary()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AppearanceCard(mode: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    SectionCard(title = stringResource(Res.string.settings_appearance), icon = Icons.Default.DarkMode) {
        val modes = listOf(
            Triple(ThemeMode.SYSTEM, Res.string.settings_theme_system, Icons.Default.BrightnessAuto),
            Triple(ThemeMode.LIGHT, Res.string.settings_theme_light, Icons.Default.LightMode),
            Triple(ThemeMode.DARK, Res.string.settings_theme_dark, Icons.Default.DarkMode),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { i, (value, label, icon) ->
                SegmentedButton(
                    mode == value, { onSelect(value) }, SegmentedButtonDefaults.itemShape(i, modes.size),
                    icon = { Icon(icon, null, Modifier.size(SegmentedButtonDefaults.IconSize)) },
                ) { Text(stringResource(label), maxLines = 1) }
            }
        }
    }
}

@Composable
private fun GeneralCard(vm: AppViewModel, prefs: AppPreferencesData) {
    SectionCard(title = stringResource(Res.string.settings_general), icon = Icons.Default.Tune) {
        Column {
            SwitchRow(
                stringResource(Res.string.settings_restore_running), prefs.restoreRunning, vm::updateRestoreRunning,
                stringResource(Res.string.settings_restore_running_hint),
            )
            if (prefs.advancedMode) SwitchRow(
                stringResource(Res.string.settings_auto_connect), prefs.autoConnect, vm::updateAutoConnect,
                stringResource(Res.string.settings_auto_connect_hint),
            )
            SwitchRow(
                stringResource(Res.string.settings_advanced_mode), prefs.advancedMode, vm::updateAdvancedMode,
                stringResource(Res.string.settings_advanced_mode_hint),
            )
            if (prefs.advancedMode) SwitchRow(
                stringResource(Res.string.settings_server_management), prefs.serverManagement, vm::updateServerManagement,
                stringResource(Res.string.settings_server_management_hint),
            )
        }
    }
}

/** The on-device service in simple mode: state, release and the controls that would otherwise live in Services. */
@Composable
private fun LocalServiceCard(vm: AppViewModel, svc: ServiceConfig) {
    val status = rememberServiceStatus(vm, svc)
    val connection by vm.connection.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val download by vm.coreDownload.collectAsStateWithLifecycle()
    val customCore = svc.customCore
    val coreVersion = rememberCoreVersion(vm, svc)
    SectionCard(
        title = stringResource(Res.string.settings_service_section), icon = Icons.Default.Hub,
        action = { StatusBadge(status.kind, status.label) },
    ) {
        val reported by vm.serviceVersion.collectAsStateWithLifecycle()
        InfoRow(
            stringResource(Res.string.settings_version),
            reported ?: if (customCore) stringResource(Res.string.service_custom_core) else coreVersion,
        )
        if (!customCore && reported == null && !isSupportedCore(coreVersion)) WarningText(stringResource(Res.string.settings_needs_min, MIN_CORE_VERSION))
        download?.let { DownloadBar(it, stringResource(Res.string.download_version, it.version)) }
        (connection as? ConnectionState.Failed)?.let { ErrorBanner(it.message) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { vm.restartLocalService(svc.id) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.action_restart))
            }
            CustomCoreButtons(
                svc.id, customCore, missing = customCore && !vm.hasCustomCore(svc.id),
                onPick = { path -> scope.launch { vm.saveService(svc.copy(customCore = true), path) } },
                onClear = { scope.launch { vm.saveService(svc.copy(customCore = false)) } },
            )
        }
    }
}

// ─── Runtime flags ────────────────────────────────────────────────────────────

@Composable
private fun flagLabel(flag: FlagInfo): String = when (flag.key) {
    "http_proxy" -> stringResource(Res.string.flag_http_proxy_name)
    "http_proxy_insecure" -> stringResource(Res.string.flag_http_proxy_insecure_name)
    "link_mtu" -> stringResource(Res.string.flag_link_mtu_name)
    LOG_LEVEL_FLAG -> stringResource(Res.string.flag_log_level_name)
    else -> flag.key.replace('.', ' ').replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun flagDescription(flag: FlagInfo): String? = when (flag.key) {
    "http_proxy" -> stringResource(Res.string.flag_http_proxy_desc)
    "http_proxy_insecure" -> null
    "link_mtu" -> stringResource(Res.string.flag_link_mtu_desc)
    LOG_LEVEL_FLAG -> stringResource(Res.string.flag_log_level_desc)
    else -> flag.description.ifBlank { null }
}

@Composable
internal fun logLevelLabel(level: String): String = when (level) {
    "debug" -> stringResource(Res.string.log_level_debug)
    "info" -> stringResource(Res.string.log_level_info)
    "warn" -> stringResource(Res.string.log_level_warn)
    "error" -> stringResource(Res.string.log_level_error)
    else -> level
}

@Composable
private fun FlagsCard(vm: AppViewModel, flags: List<FlagInfo>) {
    val scope = rememberCoroutineScope()
    val visible = remember(flags) {
        flags.filterNot { it.key in HIDDEN_FLAGS }
    }
    var drafts by remember(flags) { mutableStateOf(flags.associate { it.key to it.value }) }
    var saving by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var showRefreshSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) {
        if (refreshing) {
            delay(200)
            showRefreshSpinner = true
        } else {
            showRefreshSpinner = false
        }
    }
    val changed = remember(visible, drafts) {
        visible.filter { !it.locked && (drafts[it.key] ?: it.value).trim() != it.value }
    }

    SectionCard(
        title = stringResource(Res.string.tools_flags),
        icon = Icons.Default.Tune,
        action = {
            IconButton(
                enabled = !refreshing && !saving,
                onClick = {
                    scope.launch {
                        refreshing = true
                        vm.refreshFlags()
                        refreshing = false
                    }
                },
                modifier = Modifier.size(32.dp),
            ) {
                if (showRefreshSpinner) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, stringResource(Res.string.action_reload), Modifier.size(18.dp))
            }
        },
    ) {
        Text(
            stringResource(Res.string.tools_flags_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (visible.isEmpty()) {
            Text(
                stringResource(Res.string.tools_flags_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        visible.forEach { flag ->
            val label = flagLabel(flag)
            val desc = flagDescription(flag)?.let {
                if (flag.locked) "$it · ${stringResource(Res.string.tools_flag_locked)}" else it
            } ?: if (flag.locked) stringResource(Res.string.tools_flag_locked) else null
            val draft = drafts[flag.key] ?: flag.value

            when {
                flag.key == LOG_LEVEL_FLAG -> {
                    val current = draft.ifBlank { flag.default }.lowercase().takeIf { it in LOG_LEVELS } ?: "info"
                    val levelLabels = LOG_LEVELS.associateWith { logLevelLabel(it) }
                    DropdownField(
                        label = label,
                        value = current,
                        options = LOG_LEVELS,
                        enabled = !flag.locked && !saving,
                        onSelect = { next ->
                            if (!flag.locked) drafts = drafts + (flag.key to next)
                        },
                        describe = { levelLabels[it] ?: it },
                        hint = { desc },
                    )
                }
                flag.kind == "bool" -> SwitchRow(
                    title = label,
                    checked = draft == "true" || draft == "1",
                    onCheckedChange = { on ->
                        if (!flag.locked) drafts = drafts + (flag.key to if (on) "true" else "false")
                    },
                    subtitle = desc,
                    enabled = !flag.locked && !saving,
                )
                else -> TextInput(
                    value = draft,
                    onValueChange = { next ->
                        val cleaned = if (flag.kind == "int") next.filter { it.isDigit() || it == '-' } else next
                        drafts = drafts + (flag.key to cleaned)
                    },
                    label = label,
                    mono = true,
                    numeric = flag.kind == "int",
                    enabled = !flag.locked && !saving,
                    supporting = desc,
                )
            }
        }
        Button(
            enabled = changed.isNotEmpty() && !saving,
            onClick = {
                scope.launch {
                    saving = true
                    changed.forEach { flag ->
                        val nextVal = (drafts[flag.key] ?: flag.value).trim()
                        vm.setFlag(flag.key, nextVal)
                    }
                    saving = false
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (saving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            else Text(stringResource(Res.string.action_apply_changes))
        }
    }
}

/** App and core updates in one place: what is current, what is waiting, and how often to look. */
@Composable
private fun UpdatesCard(vm: AppViewModel, prefs: AppPreferencesData) {
    val appUpdate by vm.appUpdate.collectAsStateWithLifecycle()
    val coreUpdate by vm.update.collectAsStateWithLifecycle()
    val appInstalling by vm.installingApp.collectAsStateWithLifecycle()
    val appDownload by vm.appDownload.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val coreService = prefs.services.firstOrNull { it.id == coreUpdate?.serviceId }
        ?: prefs.services.firstOrNull { it.type == ServiceType.LOCAL }
    val scheme = MaterialTheme.colorScheme

    SectionCard(title = stringResource(Res.string.update_title), icon = Icons.Default.SystemUpdate) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(
                        when {
                            failure != null -> Res.string.update_status_failed
                            appUpdate != null || coreUpdate != null -> Res.string.update_status_available
                            else -> Res.string.update_status_current
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    failure ?: stringResource(Res.string.update_last_checked, formatAgo(prefs.lastUpdateCheckSec)),
                    style = MaterialTheme.typography.bodySmall, color = if (failure != null) scheme.error else scheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(enabled = !checking, onClick = {
                scope.launch {
                    checking = true
                    failure = null
                    vm.checkForUpdates(manual = true).onFailure { failure = it.message ?: getString(Res.string.vm_request_failed) }
                    checking = false
                }
            }) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (checking) Res.string.update_checking else Res.string.update_check_now))
            }
        }

        Column {
            UpdateRow(
                Icons.Default.PhoneAndroid, stringResource(Res.string.update_app_name), APP_VERSION.asTag(), appUpdate?.version,
                subtitle = if (IS_DEV_BUILD) stringResource(Res.string.update_version_dev, APP_VERSION.asTag()) else null,
                busy = if (appInstalling) ({ DownloadBar(appDownload, stringResource(Res.string.update_downloading_installer)) }) else null,
            ) { appUpdate?.let { AppUpdateActions(it, vm::installAppUpdate) } }

            if (coreService != null) {
                val pinnedCore = rememberCoreVersion(vm, coreService)
                val reportedCore by vm.serviceVersion.collectAsStateWithLifecycle()
                val coreVersion = reportedCore ?: pinnedCore
                val updating by vm.updating.collectAsStateWithLifecycle()
                val download by vm.coreDownload.collectAsStateWithLifecycle()
                UpdateRow(
                    Icons.Default.Hub, stringResource(Res.string.update_core_name), coreVersion, coreUpdate?.version,
                    subtitle = if (coreService.customCore && reportedCore == null) stringResource(Res.string.service_custom_core) else null,
                    hint = if (appUpdate != null && coreUpdate != null) stringResource(Res.string.update_app_first) else null,
                    busy = if (updating) ({
                        DownloadBar(
                            download,
                            download?.let { stringResource(Res.string.download_version, it.version) } ?: stringResource(Res.string.update_installing),
                        )
                    }) else null,
                ) { Button(onClick = vm::applyUpdate) { Text(stringResource(Res.string.action_update)) } }
            }
        }

        SwitchRow(
            stringResource(Res.string.update_auto), prefs.autoUpdate || prefs.autoUpdateApp, vm::updateAutoCheck,
            stringResource(Res.string.update_auto_hint),
        )
    }
}

/** One updatable component on a single line; with [newVersion] it shows the jump and the [actions] to take it. */
@Composable
private fun UpdateRow(
    icon: ImageVector,
    title: String,
    version: String,
    newVersion: String?,
    subtitle: String? = null,
    hint: String? = null,
    busy: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val accent = if (newVersion != null) scheme.primary else scheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.padding(end = 16.dp).size(24.dp), tint = accent)
            Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    when {
                        newVersion != null -> stringResource(Res.string.update_version_change, version, newVersion)
                        subtitle != null -> subtitle
                        else -> stringResource(Res.string.update_version_current, version)
                    },
                    style = MaterialTheme.typography.bodySmall, color = accent,
                )
            }
            if (newVersion != null && busy == null) actions()
        }
        if (newVersion != null && hint != null) WarningText(hint)
        if (newVersion != null) busy?.invoke()
    }
}

@Composable
private fun BackupCard(vm: AppViewModel) {
    val scope = rememberCoroutineScope()
    val starting by vm.localStarting.collectAsStateWithLifecycle()
    var pending by remember { mutableStateOf<Backup?>(null) }
    var parts by remember { mutableStateOf(BackupPart.entries.toSet()) }
    val exportFile = rememberTextFileExporter(
        title = stringResource(Res.string.settings_export_backup),
        mimeType = "application/json",
        onSaved = { name -> scope.launch { vm.notify(getString(Res.string.settings_backup_saved, name)) } },
        onError = vm::notify,
    )
    val importFile = rememberTextFileImporter(
        title = stringResource(Res.string.settings_restore_backup),
        extension = "json",
        onLoaded = { _, content ->
            pending = decodeBackup(content)
            if (pending == null) scope.launch { vm.notify(getString(Res.string.settings_no_backup)) }
        },
        onError = vm::notify,
    )
    SectionCard(title = stringResource(Res.string.settings_backup), icon = Icons.Default.Backup) {
        BackupPart.entries.forEach { part ->
            SwitchRow(
                title = stringResource(
                    when (part) {
                        BackupPart.SETTINGS -> Res.string.settings_backup_part_settings
                        BackupPart.CLIENTS -> Res.string.settings_backup_part_clients
                        BackupPart.SERVERS -> Res.string.settings_backup_part_servers
                    },
                ),
                checked = part in parts,
                onCheckedChange = { on -> parts = if (on) parts + part else parts - part },
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        runCatching { vm.createBackup(parts) }
                            .onSuccess { exportFile("turnable-backup.json", it) }
                            .onFailure { vm.notify(it.message.orEmpty()) }
                    }
                },
                enabled = parts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Backup, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.settings_export_backup))
            }
            OutlinedButton(onClick = importFile, enabled = parts.isNotEmpty() && starting.isEmpty(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Restore, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.settings_restore_backup))
            }
        }
    }
    pending?.let { backup ->
        ConfirmDialog(
            title = stringResource(Res.string.settings_restore_confirm_title),
            text = stringResource(Res.string.settings_restore_confirm_text),
            confirmLabel = stringResource(Res.string.settings_restore_confirm),
            onConfirm = {
                // The view model's scope outlives this card, which the restore can recompose away
                vm.viewModelScope.launch {
                    runCatching { vm.restoreBackup(backup, parts) }
                        .onSuccess {
                            vm.notify(getString(if (it) Res.string.settings_restored else Res.string.settings_nothing_to_restore))
                        }
                        .onFailure { vm.notify(it.message.orEmpty()) }
                }
            },
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun AboutCard() {
    SectionCard(title = "Turnable", icon = Icons.Default.Info) {
        Text(
            stringResource(Res.string.settings_app_description),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        InfoRow(stringResource(Res.string.settings_version), APP_VERSION.asTag())
        InfoRow(stringResource(Res.string.settings_service_protocol), "v$SERVICE_PROTOCOL_VERSION")
    }
}
