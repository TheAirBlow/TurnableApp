package ru.theairblow.turnable.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import ru.theairblow.turnable.data.AppPreferences
import ru.theairblow.turnable.data.AppPreferencesData
import ru.theairblow.turnable.data.Backup
import ru.theairblow.turnable.data.BackupPart
import ru.theairblow.turnable.data.encodeBackup
import ru.theairblow.turnable.data.mergeServiceData
import ru.theairblow.turnable.data.DEFAULT_SERVICE_ID
import ru.theairblow.turnable.data.ServiceConfig
import ru.theairblow.turnable.data.ServiceType
import ru.theairblow.turnable.data.ThemeMode
import ru.theairblow.turnable.platform.CaptchaRequest
import ru.theairblow.turnable.platform.CoreUpdate
import ru.theairblow.turnable.platform.PlatformNotifier
import ru.theairblow.turnable.config.configDisplayName
import ru.theairblow.turnable.config.listenAddrsFor
import ru.theairblow.turnable.config.randomLocalPort
import ru.theairblow.turnable.config.PORTS_PER_ENTRY
import ru.theairblow.turnable.proto.AddClientRequest
import ru.theairblow.turnable.proto.FlagInfo
import ru.theairblow.turnable.proto.GroupInfo
import ru.theairblow.turnable.proto.InstanceEventType
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.displayName
import ru.theairblow.turnable.proto.isClient
import ru.theairblow.turnable.proto.isRunning
import ru.theairblow.turnable.proto.InstanceStatus
import ru.theairblow.turnable.proto.InstanceType
import ru.theairblow.turnable.proto.LogAttr
import ru.theairblow.turnable.proto.LogRecord
import ru.theairblow.turnable.proto.ProviderInfo
import ru.theairblow.turnable.proto.SessionEvent
import ru.theairblow.turnable.proto.SubscriptionInfo
import ru.theairblow.turnable.proto.VkAccountEventType
import ru.theairblow.turnable.proto.VkAccountInfo
import ru.theairblow.turnable.service.AppInstallException
import ru.theairblow.turnable.service.AppInstallFailure
import ru.theairblow.turnable.service.AppInstaller
import ru.theairblow.turnable.service.AppUpdate
import ru.theairblow.turnable.service.ClientKeys
import ru.theairblow.turnable.service.DEFAULT_CORE_VERSION
import ru.theairblow.turnable.service.DownloadProgress
import ru.theairblow.turnable.service.LocalServiceHost
import ru.theairblow.turnable.service.MIN_CORE_VERSION
import ru.theairblow.turnable.service.ServiceEndpoint
import ru.theairblow.turnable.service.ServiceEvent
import ru.theairblow.turnable.service.TurnableServiceClient
import ru.theairblow.turnable.service.compareVersions
import ru.theairblow.turnable.service.fetchAppUpdate
import ru.theairblow.turnable.service.isSupportedCore
import ru.theairblow.turnable.ui.util.nowUnixSeconds
import turnable.composeapp.generated.resources.Res
import turnable.composeapp.generated.resources.*
import kotlin.io.encoding.Base64

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data class Connecting(val serviceId: String, val attempt: Int = 1) : ConnectionState
    data class Connected(val serviceId: String) : ConnectionState
    /** [retryInSec] is set while an automatic reconnect is scheduled. */
    data class Failed(val serviceId: String, val message: String, val retryInSec: Int? = null) : ConnectionState

    val activeServiceId: String?
        get() = when (this) {
            Idle -> null
            is Connecting -> serviceId
            is Connected -> serviceId
            is Failed -> serviceId
        }
}

data class LogEntry(val id: Long, val timeNs: Long, val level: Int, val message: String, val attrs: List<LogAttr>)

/** Saved scroll position for a logs pane across tab switches. */
data class LogScrollState(val pinned: Boolean = true, val anchorId: Long? = null, val anchorOffset: Int = 0)

/** What one update check found; either side may be missing. */
data class UpdateCheck(val core: CoreUpdate?, val app: AppUpdate?)

/** Live state of a reachability probe running on the connected service. */
data class ProbeState(
    val serviceId: String? = null,
    val running: Boolean = false,
    val canceling: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val results: List<String> = emptyList(),
    val error: String? = null,
)

/** Runtime flag holding the minimum log level. */
const val LOG_LEVEL_FLAG = "logging.min_level"
/** Runtime flag telling Turnable that the frontend supplies VK `p` cookies. */
const val VK_MANAGED_MODE_FLAG = "vk.managed_mode"
val LOG_LEVELS = listOf("debug", "info", "warn", "error")

private const val MAX_LOGS = 2000
private const val LOG_FLUSH_MS = 150L
private const val DEFAULT_CAPTCHA_PORT = 1984
private const val UPDATE_CHECK_INTERVAL_MS = 6 * 60 * 60_000L

/** Log messages older cores emitted around a manual captcha solve; current cores never send them. */
private const val CAPTCHA_REQUIRED_LOG = "manual captcha solve required"
private const val CAPTCHA_AUTH_DONE_LOG = "vk authorize completed"
private const val CAPTCHA_AUTH_FAILED_LOG = "vk authorize anonymous flow failed"
private const val INSTANCE_START_FAILED_LOG = "instance start failed"
private const val INSTANCE_STOPPED_LOG = "client instance stopped unexpectedly"

private val RECONNECT_DELAYS_SEC = listOf(2, 4, 8, 15, 30)

class AppViewModel(
    private val prefs: AppPreferences,
    private val localHost: LocalServiceHost,
    private val appInstaller: AppInstaller,
    private val notifier: PlatformNotifier = PlatformNotifier.None,
) : ViewModel() {
    val prefsData: StateFlow<AppPreferencesData> =
        prefs.data.stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferencesData())

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val _instances = MutableStateFlow<List<InstanceInfo>>(emptyList())
    /** Instances of the connected service as the service lists them; InstanceInfo.client carries a client's settings. */
    val instances: StateFlow<List<InstanceInfo>> = _instances.asStateFlow()

    private val _providers = MutableStateFlow<List<ProviderInfo>>(emptyList())
    val providers: StateFlow<List<ProviderInfo>> = _providers.asStateFlow()

    private val _groups = MutableStateFlow<List<GroupInfo>>(emptyList())
    val groups: StateFlow<List<GroupInfo>> = _groups.asStateFlow()

    private val _vkAccounts = MutableStateFlow<List<VkAccountInfo>>(emptyList())
    val vkAccounts: StateFlow<List<VkAccountInfo>> = _vkAccounts.asStateFlow()

    private val _flags = MutableStateFlow<List<FlagInfo>>(emptyList())
    val flags: StateFlow<List<FlagInfo>> = _flags.asStateFlow()

    private val _serviceVersion = MutableStateFlow<String?>(null)
    /** The Turnable version the service announced when this app connected to it. */
    val serviceVersion: StateFlow<String?> = _serviceVersion.asStateFlow()

    private val _syncing = MutableStateFlow<Set<String>>(emptySet())
    /** IDs of subscription groups being refreshed. */
    val syncing: StateFlow<Set<String>> = _syncing.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    val logScrollStates: MutableMap<String, LogScrollState> = mutableMapOf()

    private val _sessionEvents = MutableSharedFlow<SessionEvent>(extraBufferCapacity = 64)
    /** Tunnel connects/disconnects of server instances on the connected service. */
    val sessionEvents: SharedFlow<SessionEvent> = _sessionEvents.asSharedFlow()

    private val _probeProgress = MutableSharedFlow<ru.theairblow.turnable.service.ProbeProgressUpdate>(
        extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    /** Progress of a probe running on the connected service, tagged with the request ID to cancel it. */
    val probeProgress: SharedFlow<ru.theairblow.turnable.service.ProbeProgressUpdate> = _probeProgress.asSharedFlow()

    private val _probeState = MutableStateFlow(ProbeState())
    /** Live state of the active or most recent probe for the connected service. */
    val probeState: StateFlow<ProbeState> = _probeState.asStateFlow()
    private var activeProbeRequestId: Long = 0L
    private var probeJob: Job? = null

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Short user-facing notices (shown as snackbars). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val localRunning: StateFlow<Set<String>> = localHost.running

    /** Set once running clients were restored, so the empty list at startup doesn't erase them. */
    private var restoreArmed = false

    private val _captchas = MutableStateFlow<List<CaptchaRequest>>(emptyList())
    /** Clients waiting for the user to solve a captcha by hand; current cores never ask for one. */
    val captchas: StateFlow<List<CaptchaRequest>> = _captchas.asStateFlow()

    private val _update = MutableStateFlow<CoreUpdate?>(null)
    /** A newer core release waiting for the user's answer. */
    val update: StateFlow<CoreUpdate?> = _update.asStateFlow()

    private val _appUpdate = MutableStateFlow<AppUpdate?>(null)
    /** A newer app release than this build, when the last check found one. */
    val appUpdate: StateFlow<AppUpdate?> = _appUpdate.asStateFlow()

    /** The app installer download in flight, if any. */
    val appDownload: StateFlow<DownloadProgress?> = appInstaller.download

    private val _installingApp = MutableStateFlow(false)
    val installingApp: StateFlow<Boolean> = _installingApp.asStateFlow()

    private val _captchaToSolve = MutableStateFlow<String?>(null)
    /** Instance whose captcha screen is open. */
    val captchaToSolve: StateFlow<String?> = _captchaToSolve.asStateFlow()

    private val _localStarting = MutableStateFlow<Set<String>>(emptySet())
    val localStarting: StateFlow<Set<String>> = _localStarting.asStateFlow()

    /** The core release being downloaded right now, for first-run setup and updates. */
    val coreDownload: StateFlow<DownloadProgress?> = localHost.download

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    private var client: TurnableServiceClient? = null
    private var connectionJob: Job? = null
    private var refreshJob: Job? = null
    private val pendingLogs = ArrayList<LogEntry>()
    private var logSeq = 0L

    init {
        viewModelScope.launch {
            ensureDefaultService()
            migrateCustomCores()
            val p = prefs.data.first()
            // Check right away, but don't hold up the connection while the network is busy
            if (p.autoUpdate || p.autoUpdateApp) viewModelScope.launch { checkForUpdates(ignoreInterval = true) }
            connectOnLaunch(p)
        }
        viewModelScope.launch {
            while (true) {
                delay(LOG_FLUSH_MS)
                flushLogs()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(UPDATE_CHECK_INTERVAL_MS)
                val p = prefsData.value
                if (p.autoUpdate || p.autoUpdateApp) checkForUpdates()
            }
        }
        // A local service process can die while the socket still looks open for a moment
        viewModelScope.launch {
            localHost.running.collect { running ->
                val state = _connection.value
                val active = state.activeServiceId ?: return@collect
                if (state is ConnectionState.Failed) return@collect
                val svc = prefsData.value.services.firstOrNull { it.id == active } ?: return@collect
                if (svc.type != ServiceType.LOCAL || active in running) return@collect
                connectionJob?.cancel()
                connectionJob = null
                closeClient()
                _connection.value = ConnectionState.Failed(active, getString(Res.string.vm_service_stopped))
            }
        }
    }

    /** First launch: create the on-device service that simple mode runs. */
    private suspend fun ensureDefaultService() {
        val defaultName = getString(Res.string.vm_default_service_name)
        prefs.update { it.withDefaultService(defaultName) }
    }

    private fun AppPreferencesData.withDefaultService(name: String) =
        if (services.isNotEmpty()) this
        else copy(
            services = listOf(ServiceConfig(DEFAULT_SERVICE_ID, name, ServiceType.LOCAL)),
            selectedServiceId = DEFAULT_SERVICE_ID,
        )

    private suspend fun migrateCustomCores() {
        val legacy = prefs.data.first().services.filter { it.legacyCorePath.isNotBlank() }
        if (legacy.isEmpty()) return
        // A core that is gone leaves the flag set, so the user is told to pick it again
        legacy.forEach { runCatching { localHost.installCore(it.id, it.legacyCorePath) } }
        prefs.update { d ->
            d.copy(services = d.services.map {
                if (it.legacyCorePath.isBlank()) it else it.copy(customCore = true, legacyCorePath = "")
            })
        }
        prefsData.first { d -> d.services.isNotEmpty() && d.services.none { it.legacyCorePath.isNotBlank() } }
    }

    private fun connectOnLaunch(p: AppPreferencesData) {
        // Simple mode only ever uses the on-device service, so it always comes up with the app
        val target = if (p.advancedMode) p.services.firstOrNull { it.id == p.selectedServiceId }?.takeIf { p.autoConnect }
        else p.services.firstOrNull { it.id == DEFAULT_SERVICE_ID }
        if (target == null) return
        if (target.type == ServiceType.LOCAL && target.id !in localHost.running.value) startLocalService(target.id)
        else connect(target.id)
    }

    fun notify(message: String) {
        _messages.tryEmit(message)
    }

    // ─── Connection ───────────────────────────────────────────────────────────

    /** Makes [serviceId] the active service and connects to it. */
    fun selectService(serviceId: String) {
        viewModelScope.launch { prefs.update { it.copy(selectedServiceId = serviceId) } }
        val svc = prefsData.value.services.firstOrNull { it.id == serviceId } ?: return
        if (svc.type == ServiceType.LOCAL && serviceId !in localHost.running.value) {
            disconnect()
            startLocalService(serviceId)
        } else {
            connect(serviceId)
        }
    }

    fun reconnect() {
        _connection.value.activeServiceId?.let(::connect)
    }

    private fun connect(serviceId: String) {
        disconnect()
        connectionJob = viewModelScope.launch {
            var attempt = 0
            while (true) {
                attempt++
                _connection.value = ConnectionState.Connecting(serviceId, attempt)
                val reason = try {
                    runSession(serviceId)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.message ?: getString(Res.string.vm_connection_failed)
                }
                if (client != null) attempt = 1 // we were connected; restart the backoff
                closeClient()
                val retry = RECONNECT_DELAYS_SEC.getOrNull(attempt - 1)
                val svc = prefsData.value.services.firstOrNull { it.id == serviceId }
                // A stopped local service won't come back on its own
                val canRetry = retry != null && svc != null &&
                    (svc.type == ServiceType.REMOTE || serviceId in localHost.running.value)
                if (!canRetry) {
                    _connection.value = ConnectionState.Failed(serviceId, reason)
                    return@launch
                }
                for (left in retry downTo 1) {
                    _connection.value = ConnectionState.Failed(serviceId, reason, retryInSec = left)
                    delay(1000)
                }
            }
        }
    }

    /** Connects and processes events until the connection drops; returns why it ended. */
    private suspend fun runSession(serviceId: String): String {
        val svc = prefsData.value.services.firstOrNull { it.id == serviceId }
            ?: error(getString(Res.string.vm_service_gone))
        val endpoint = when (svc.type) {
            ServiceType.LOCAL -> ServiceEndpoint.Unix(localHost.socketPath(svc.id))
            ServiceType.REMOTE -> ServiceEndpoint.Tcp(svc.host, svc.port)
        }
        val keys = svc.clientPubKeyB64.takeIf { it.isNotBlank() }
            ?.let { ClientKeys(Base64.decode(it.trim()), Base64.decode(svc.clientPrivKeyB64.trim())) }
        val c = TurnableServiceClient.connect(endpoint, keys, svc.serverPubKeyB64.takeIf { it.isNotBlank() }?.let { Base64.decode(it.trim()) })
        client = c
        _serviceVersion.value = c.appVersion.ifBlank { null }
        _connection.value = ConnectionState.Connected(serviceId)
        _logs.value = emptyList()
        viewModelScope.launch { initFlags(c) }
        refresh()
        restoreArmed = false
        viewModelScope.launch { restoreRunningClients(c) }
        val progressJob = viewModelScope.launch {
            c.probeProgress.collect { update ->
                _probeProgress.tryEmit(update)
                if (update.requestId == activeProbeRequestId && activeProbeRequestId != 0L) {
                    _probeState.update { state ->
                        val nextResults = if (update.progress.result.isNotBlank()) state.results + update.progress.result else state.results
                        state.copy(
                            done = update.progress.done,
                            total = update.progress.total,
                            results = nextResults,
                        )
                    }
                }
            }
        }
        val eventsJob = viewModelScope.launch {
            c.events.collect { event ->
                when (event) {
                    is ServiceEvent.Log -> {
                        pendingLogs += event.record.let { LogEntry(logSeq++, it.time, it.level, it.message, it.attrs) }
                        if (svcIsLocal(serviceId)) trackCaptcha(event.record)
                    }
                    is ServiceEvent.Instance -> {
                        // Only a starting client can wait for a captcha; every other state ends the request
                        when (event.event.eventType) {
                            InstanceEventType.INSTANCE_EVENT_TYPE_STARTED,
                            InstanceEventType.INSTANCE_EVENT_TYPE_STOPPED,
                            InstanceEventType.INSTANCE_EVENT_TYPE_FAILED -> clearCaptcha(event.event.instanceId)
                            else -> Unit
                        }
                        if (event.event.eventType == InstanceEventType.INSTANCE_EVENT_TYPE_UPDATED) {
                            val id = event.event.instanceId
                            val before = _instances.value.firstOrNull { it.id == id }
                            if (before != null) {
                                viewModelScope.launch {
                                    val after = runCatching { c.listInstances() }.getOrNull()?.firstOrNull { it.id == id }
                                    if (after != null && !before.metadataEqual(after)) notifyChanged(after)
                                }
                            }
                        }
                        refresh()
                    }
                    is ServiceEvent.Session -> _sessionEvents.tryEmit(event.event)
                    is ServiceEvent.VkAccount -> {
                        refreshVkAccounts()
                        if (event.event.eventType == VkAccountEventType.VK_ACCOUNT_EVENT_TYPE_MARKED_BAD) {
                            val acc = event.event.account
                            val name = acc?.name?.ifBlank { acc.id } ?: "VK"
                            notify(getString(Res.string.vk_account_expired_notice, name))
                        }
                    }
                    is ServiceEvent.Group -> refreshGroups()
                    is ServiceEvent.Disconnected -> Unit
                }
            }
        }
        try {
            return c.closedReason.filterNotNull().first()
        } finally {
            eventsJob.cancel()
            progressJob.cancel()
        }
    }

    private fun InstanceInfo.metadataEqual(other: InstanceInfo): Boolean =
        name == other.name &&
            autostart == other.autostart &&
            groupId == other.groupId &&
            client == other.client

    private fun notifyChanged(info: InstanceInfo) {
        val label = info.name.ifBlank { info.id }
        viewModelScope.launch { notify(getString(Res.string.vm_instance_updated, label)) }
    }

    /** Starts the clients that were running last time, then begins tracking which ones are running. */
    private suspend fun restoreRunningClients(c: TurnableServiceClient) {
        try {
            val p = prefsData.value
            if (!p.restoreRunning || p.runningClients.isEmpty()) return
            c.listInstances()
                .filter { it.type == InstanceType.INSTANCE_TYPE_CLIENT && it.id in p.runningClients }
                .filter { it.status != InstanceStatus.INSTANCE_STATUS_STARTED && it.status != InstanceStatus.INSTANCE_STATUS_STARTING }
                .forEach { runCatching { c.startClient(it.id) } }
        } finally {
            if (client === c) { restoreArmed = true; refresh() }
        }
    }

    fun disconnect() {
        connectionJob?.cancel()
        connectionJob = null
        closeClient()
        _connection.value = ConnectionState.Idle
    }

    private fun closeClient() {
        probeJob?.cancel()
        probeJob = null
        activeProbeRequestId = 0L
        _probeState.value = ProbeState()
        client?.close()
        client = null
        _instances.value = emptyList()
        _providers.value = emptyList()
        _groups.value = emptyList()
        _vkAccounts.value = emptyList()
        _flags.value = emptyList()
        _serviceVersion.value = null
        resetCaptchas()
        notifier.status(0, 0)
    }

    /** Loads runtime flags on connect independently of refresh(), and enables vk.managed_mode. */
    private suspend fun initFlags(c: TurnableServiceClient) {
        val loaded = runCatching { c.listFlags() }.getOrNull() ?: return
        if (client !== c) return
        _flags.value = loaded
        val managed = loaded.firstOrNull { it.key == VK_MANAGED_MODE_FLAG }
        if (managed != null && managed.value != "true" && managed.value != "1" && !managed.locked) {
            runCatching { c.setFlag(VK_MANAGED_MODE_FLAG, "true") }
            val updated = runCatching { c.listFlags() }.getOrNull()
            if (updated != null && client === c) _flags.value = updated
        }
    }

    private fun flushLogs() {
        // Producer and flusher both run on the main dispatcher
        if (pendingLogs.isEmpty()) return
        val batch = pendingLogs.toList()
        pendingLogs.clear()
        _logs.update { (it + batch).takeLast(MAX_LOGS) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    // ─── Captcha (dormant: current cores never require one) ───────────────────

    private fun svcIsLocal(serviceId: String) =
        prefsData.value.services.firstOrNull { it.id == serviceId }?.type == ServiceType.LOCAL

    /** Older cores logged every manual captcha transition: the request with its page and port, then its outcome. */
    private fun trackCaptcha(record: LogRecord) {
        val attrs = record.attrs.associate { it.key to it.value }
        when (record.message) {
            CAPTCHA_REQUIRED_LOG -> {
                val instanceId = attrs["client_id"] ?: return
                val url = attrs["url"] ?: return
                val request = CaptchaRequest(
                    instanceId = instanceId,
                    name = _instances.value.firstOrNull { it.id == instanceId }?.name?.ifBlank { null } ?: instanceId,
                    port = attrs["port"]?.toIntOrNull() ?: DEFAULT_CAPTCHA_PORT,
                    url = url,
                )
                _captchas.update { list -> list.filter { it.instanceId != instanceId } + request }
                notifier.captchaRequired(request)
            }
            CAPTCHA_AUTH_DONE_LOG, CAPTCHA_AUTH_FAILED_LOG -> attrs["client_id"]?.let(::clearCaptcha)
            INSTANCE_START_FAILED_LOG, INSTANCE_STOPPED_LOG -> attrs["id"]?.let(::clearCaptcha)
        }
    }

    fun openCaptcha(instanceId: String) {
        if (_captchas.value.any { it.instanceId == instanceId }) _captchaToSolve.value = instanceId
    }

    fun closeCaptcha() {
        _captchaToSolve.value = null
    }

    /** The service got the tokens; the client carries on connecting by itself. */
    fun captchaSolved(instanceId: String) {
        clearCaptcha(instanceId)
        viewModelScope.launch { notify(getString(Res.string.vm_captcha_solved)) }
    }

    fun clearCaptcha(instanceId: String) {
        _captchas.update { list -> list.filter { it.instanceId != instanceId } }
        if (_captchaToSolve.value == instanceId) _captchaToSolve.value = null
        notifier.captchaCleared(instanceId)
    }

    /** Drops every pending request, e.g. when the service that asked for them goes away. */
    private fun resetCaptchas() {
        _captchas.value.forEach { clearCaptcha(it.instanceId) }
    }

    private fun rememberRunning(clients: List<InstanceInfo>) {
        val running = clients.filter {
            it.status == InstanceStatus.INSTANCE_STATUS_STARTED || it.status == InstanceStatus.INSTANCE_STATUS_STARTING
        }.map { it.id }.toSet()
        val listed = clients.map { it.id }.toSet()
        val next = prefsData.value.runningClients.let { (it - listed) + running }
        if (next != prefsData.value.runningClients) viewModelScope.launch { prefs.update { it.copy(runningClients = next) } }
    }

    private fun publishStatus(list: List<InstanceInfo>) {
        val clients = list.filter { it.type == InstanceType.INSTANCE_TYPE_CLIENT }
        if (restoreArmed) rememberRunning(clients)
        notifier.status(clients.count { it.status == InstanceStatus.INSTANCE_STATUS_STARTED }, clients.size)
        // An instance the service no longer lists cannot be waiting for a captcha
        val listed = list.map { it.id }.toSet()
        _captchas.value.filter { it.instanceId !in listed }.forEach { clearCaptcha(it.instanceId) }
    }

    // ─── Requests ─────────────────────────────────────────────────────────────

    /** Runs [block] against the connected service. */
    suspend fun <T> request(block: suspend TurnableServiceClient.() -> T): Result<T> {
        val c = client ?: return Result.failure(IllegalStateException(getString(Res.string.vm_not_connected)))
        return try {
            Result.success(c.block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Like [request], then reloads instances and providers; reports failures as a message. */
    suspend fun <T> mutate(block: suspend TurnableServiceClient.() -> T): Result<T> =
        request(block).also { result ->
            result.exceptionOrNull()?.let { notify(it.message ?: getString(Res.string.vm_request_failed)) }
            refresh()
        }

    fun refresh() {
        val c = client ?: return
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _refreshing.value = true
            try {
                coroutineScope {
                    val instancesJob = async { runCatching { c.listInstances().sortedBy { it.name.lowercase() } } }
                    val providersJob = async { runCatching { c.listProviders().sortedBy { it.name.lowercase() } } }
                    val groupsJob = async { runCatching { c.listGroups() } }
                    val vkJob = async { runCatching { c.listVkAccounts() } }
                    val flagsJob = async { runCatching { c.listFlags() } }

                    instancesJob.await().onSuccess { list ->
                        _instances.value = list
                        publishStatus(list)
                    }
                    providersJob.await().onSuccess { _providers.value = it }
                    groupsJob.await().onSuccess { _groups.value = it }
                    vkJob.await().onSuccess { _vkAccounts.value = it }
                    flagsJob.await().onSuccess { _flags.value = it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // a broken connection is reported through the Disconnected event
            } finally {
                _refreshing.value = false
            }
        }
    }

    private fun refreshGroups() {
        val c = client ?: return
        viewModelScope.launch { _groups.value = runCatching { c.listGroups() }.getOrDefault(_groups.value) }
    }

    private fun refreshVkAccounts() {
        val c = client ?: return
        viewModelScope.launch { _vkAccounts.value = runCatching { c.listVkAccounts() }.getOrDefault(_vkAccounts.value) }
    }

    suspend fun refreshFlags(): Result<Unit> = request { listFlags() }
        .map { _flags.value = it }

    /** The version the service reports right now, which also covers a service that restarted under us. */
    suspend fun refreshServiceVersion(): Result<String> = request { getVersion() }
        .onSuccess { _serviceVersion.value = it }

    // ─── Clients ──────────────────────────────────────────────────────────────

    /** Every local port some client may listen on: each known address plus the ports following it for extra routes. */
    private fun takenPorts(): Set<Int> =
        _instances.value.filter { it.isClient }
            .flatMap { it.client?.listenAddrs.orEmpty() }
            .mapNotNull { it.substringAfterLast(':').toIntOrNull() }
            .flatMap { it until it + PORTS_PER_ENTRY }
            .toSet()

    /**
     * A loopback address on a random port. Picked once when a client is created and passed explicitly,
     * so the service persists it and the port stays the same across restarts and subscription updates.
     */
    fun newClientListenAddr(): String = "127.0.0.1:${randomLocalPort(takenPorts())}"

    /** Listen addresses a config asks for, from the `port_hint` of each of its routes. */
    suspend fun listenAddrsForConfig(config: String): List<String> {
        val routes = request { validateClientConfig(config) }.getOrNull()?.routes.orEmpty()
        return listenAddrsFor(routes.map { it.portHint }, newClientListenAddr().substringAfterLast(':').toInt())
    }

    /**
     * Saves a client into [groupId] and optionally connects it. A subscription group ignores [config];
     * the connection is picked by [optionName] or [subscriptionOption].
     */
    suspend fun addClient(
        groupId: String,
        config: String = "",
        name: String = "",
        instanceId: String = "",
        autostart: Boolean = true,
        startNow: Boolean = true,
        listenAddrs: List<String> = emptyList(),
        serverId: String = "",
        platformId: String = "",
        forcePlatform: Boolean = false,
        retries: Int? = null,
        subscriptionOption: Int = 0,
        optionName: String = "",
    ): Result<String> {
        // Every client belongs to a group, so the first paste into an empty service gets its own plain one
        val target = groupId.ifBlank {
            _groups.value.firstOrNull { it.type != "subscription" }?.id
                ?: request { createGroup(getString(Res.string.clients_default_group_name), "") }.getOrNull()?.id.orEmpty()
        }
        // Turnable's service defaults an empty name to "Unnamed" instead of reading config.name, so resolve it here
        val resolvedName = name.trim().ifEmpty {
            configDisplayName(config)
                ?: if (config.isNotBlank() && !config.trimStart().startsWith("{")) {
                    request { convertClientConfig(config) }.getOrNull()?.let(::configDisplayName)
                } else null
        }.orEmpty()
        return request {
            val id = addClient(
                AddClientRequest(
                    config = config,
                    listenAddrs = listenAddrs,
                    instanceId = instanceId.trim(),
                    name = resolvedName,
                    autostart = autostart,
                    serverId = serverId,
                    platformId = platformId,
                    forcePlatform = forcePlatform,
                    retries = retries,
                    subscriptionOption = subscriptionOption,
                    groupId = target,
                    subscriptionOptionName = optionName,
                ),
            )
            if (startNow) startClient(id)
            id
        }.also {
            it.exceptionOrNull()?.let { e -> notify(e.message ?: getString(Res.string.vm_request_failed)) }
            refresh()
        }
    }

    /** Starts one client per pasted turnable:// link in [groupId]. Returns how many started and the failure messages. */
    suspend fun addClientsFromConfigs(configs: List<String>, groupId: String, autostart: Boolean): Pair<Int, List<String>> {
        var started = 0
        val failures = mutableListOf<String>()
        configs.forEach { config ->
            addClient(groupId = groupId, config = config, autostart = autostart, startNow = autostart)
                .onSuccess { started++ }.onFailure { failures += it.message.orEmpty() }
        }
        refresh()
        return started to failures.distinct()
    }

    /** Starts a stopped client, or stops a running one while keeping it listed. */
    suspend fun toggleInstance(info: InstanceInfo) {
        val running = info.status == InstanceStatus.INSTANCE_STATUS_STARTED || info.status == InstanceStatus.INSTANCE_STATUS_STARTING
        mutate { if (running) stopInstance(info.id, keep = true) else startClient(info.id) }
    }

    /** Connects or disconnects every client of a group at once. */
    suspend fun setGroupRunning(clients: List<InstanceInfo>, run: Boolean) {
        clients.forEach { info ->
            val running = info.status == InstanceStatus.INSTANCE_STATUS_STARTED || info.status == InstanceStatus.INSTANCE_STATUS_STARTING
            if (run && !running) request { startClient(info.id) }
            else if (!run && running) request { stopInstance(info.id, keep = true) }
        }
        refresh()
    }

    /** Clients of one group, in listing order. */
    fun clientsOf(group: GroupInfo): List<InstanceInfo> {
        val ids = group.instanceIds.toSet()
        return _instances.value.filter { it.isClient && it.id in ids }
    }

    /** Clients without a group, which a service older than groups would hold. */
    fun ungroupedClients(): List<InstanceInfo> {
        val grouped = _groups.value.flatMap { it.instanceIds }.toSet()
        return _instances.value.filter { it.isClient && it.id !in grouped }
    }

    fun groupOf(instanceId: String): GroupInfo? =
        _groups.value.firstOrNull { instanceId in it.instanceIds }

    // ─── Groups ───────────────────────────────────────────────────────────────

    /** Creates a plain group, or a subscription group when [url] is set. */
    suspend fun createGroup(name: String, url: String = "", autoRefresh: Boolean = true, refreshMinutes: Int = 30): Result<GroupInfo> =
        request {
            createGroup(
                name.trim(),
                url.trim(),
                autoRefresh.takeIf { url.isNotBlank() },
                refreshMinutes.takeIf { url.isNotBlank() },
            )
        }.also {
            it.exceptionOrNull()?.let { e -> notify(e.message ?: getString(Res.string.vm_request_failed)) }
            refresh()
        }

    suspend fun updateGroup(id: String, name: String? = null, url: String? = null, autoRefresh: Boolean? = null, refreshMinutes: Int? = null) =
        mutate { updateGroup(id, name?.trim()?.takeIf { it.isNotEmpty() }, autoRefresh, refreshMinutes, url?.trim()?.takeIf { it.isNotEmpty() }) }

    /** Deletes a group; with [deleteInstances] its clients are stopped and removed too. */
    suspend fun deleteGroup(id: String, deleteInstances: Boolean) =
        mutate { deleteGroup(id, deleteInstances) }

    /** Fetches the subscription behind [url] without starting anything. */
    suspend fun fetchSubscription(url: String): Result<SubscriptionInfo> =
        request { fetchSubscription(url.trim()) }

    /** Refreshes a subscription group now and imports any subscription options that don't have clients yet. */
    suspend fun refreshGroup(id: String) {
        if (id in _syncing.value) return
        _syncing.update { it + id }
        try {
            val res = request { refreshGroup(id) }
            res.exceptionOrNull()?.let { e -> notify(e.message ?: getString(Res.string.vm_request_failed)) }
            val group = res.getOrNull()
            if (group != null && group.type == "subscription" && !group.subscription?.options.isNullOrEmpty()) {
                populateSubscriptionGroup(group)
            } else {
                refresh()
            }
        } finally {
            _syncing.update { it - id }
        }
    }

    /**
     * Creates one client per connection a subscription group offers that isn't already present,
     * all stopped, so the user only has to flip the ones they want. Returns how many were created.
     */
    suspend fun populateSubscriptionGroup(group: GroupInfo): Int {
        val options = group.subscription?.options.orEmpty()
        val existing = _instances.value.filter { it.id in group.instanceIds }
        var created = 0
        options.forEachIndexed { i, option ->
            val alreadyPresent = existing.any { inst ->
                (option.name.isNotBlank() && inst.name == option.name) ||
                    (inst.client?.subscriptionOption == i && (option.name.isBlank() || inst.name.isBlank()))
            }
            if (alreadyPresent) return@forEachIndexed
            val label = option.name.ifBlank { getString(Res.string.clients_connection_n, i + 1) }
            addClient(
                groupId = group.id,
                name = label,
                autostart = false,
                startNow = false,
                subscriptionOption = i,
                optionName = option.name,
            ).onSuccess { created++ }
        }
        refresh()
        return created
    }

    // ─── VK accounts ──────────────────────────────────────────────────────────

    /** Pushes a `p` cookie from login.vk.ru. Adding an account that is already stored reauthenticates it. */
    suspend fun addVkAccount(cookie: String): Result<Pair<String, String>> =
        request { addVkAccount(cookie.trim()) }.also {
            it.exceptionOrNull()?.let { e -> notify(e.message ?: getString(Res.string.vm_request_failed)) }
            refreshVkAccounts()
        }

    /** Moves the listed accounts to the front in that order. */
    suspend fun reorderVkAccounts(ids: List<String>) =
        mutate { reorderVkAccounts(ids) }

    suspend fun deleteVkAccount(id: String) =
        mutate { deleteVkAccount(id) }

    /** Refreshes the listed accounts' cookies now, every account when [ids] is empty. */
    suspend fun refreshVkAccountsNow(ids: List<String> = emptyList()): Result<Unit> =
        request { refreshVkAccounts(ids) }.onSuccess { _vkAccounts.value = it.accounts }
            .also { it.exceptionOrNull()?.let { e -> notify(e.message ?: getString(Res.string.vm_request_failed)) } }
            .map { }

    // ─── Runtime flags ────────────────────────────────────────────────────────

    suspend fun setFlag(key: String, value: String): Result<Unit> =
        request { setFlag(key, value) }.also { res ->
            res.exceptionOrNull()?.let { notify(it.message ?: getString(Res.string.vm_request_failed)) }
            if (res.isSuccess && key == LOG_LEVEL_FLAG && value in LOG_LEVELS) {
                val activeId = _connection.value.activeServiceId
                if (activeId != null) {
                    prefs.update { d ->
                        d.copy(services = d.services.map {
                            if (it.id == activeId && it.type == ServiceType.LOCAL) it.copy(logLevel = value, verbose = value == "debug") else it
                        })
                    }
                }
            }
            request { listFlags() }.onSuccess { _flags.value = it }
        }

    // ─── Tools ────────────────────────────────────────────────────────────────

    suspend fun cacheDns(): Result<Unit> = request { cacheDns() }

    suspend fun generateKeypair(): Result<Pair<String, String>> =
        request { generateKeypair() }.map { it.pubKey to it.privKey }

    suspend fun calculateMtu(config: String, baseMtu: Int) = request { calculateMtu(config, baseMtu) }

    suspend fun generateClientConfig(userUuid: String, routeIds: List<String>, serverIds: List<String>, json: Boolean) =
        request { generateClientConfig(userUuid, routeIds, serverIds, json) }

    fun startProbe(services: String, parallel: Int, timeoutSeconds: Int, force: Boolean) {
        if (_probeState.value.running) return
        val svcId = _connection.value.activeServiceId
        probeJob = viewModelScope.launch {
            activeProbeRequestId = 0L
            _probeState.value = ProbeState(serviceId = svcId, running = true)
            try {
                val res = request {
                    probe(
                        services = services,
                        parallel = parallel,
                        timeoutSeconds = timeoutSeconds,
                        force = force,
                        onStarted = { activeProbeRequestId = it },
                    )
                }
                res.onSuccess { text ->
                    val finalLines = text.lines().filter { it.isNotBlank() }
                    _probeState.update { s ->
                        val lines = finalLines.ifEmpty { s.results }
                        s.copy(
                            running = false,
                            canceling = false,
                            results = lines,
                            done = maxOf(s.done, lines.size),
                            total = maxOf(s.total, lines.size),
                        )
                    }
                }.onFailure { e ->
                    _probeState.update { it.copy(running = false, canceling = false, error = e.message) }
                }
            } finally {
                activeProbeRequestId = 0L
                _probeState.update { it.copy(running = false, canceling = false) }
            }
        }
    }

    fun cancelProbe() {
        val id = activeProbeRequestId
        if (!_probeState.value.running || _probeState.value.canceling) return
        _probeState.update { it.copy(canceling = true) }
        viewModelScope.launch {
            if (id != 0L) request { cancel(id) }
        }
    }

    fun clearProbeError() {
        _probeState.update { it.copy(error = null) }
    }

    // ─── Local services ───────────────────────────────────────────────────────

    suspend fun fetchAvailableVersions(): Result<List<String>> = runCatching { localHost.fetchAvailableVersions() }

    fun startLocalService(serviceId: String) {
        val svc = prefsData.value.services.firstOrNull { it.id == serviceId && it.type == ServiceType.LOCAL } ?: return
        if (serviceId in _localStarting.value) return
        viewModelScope.launch {
            _localStarting.update { it + serviceId }
            try {
                if (svc.customCore) check(localHost.hasCore(svc.id)) { getString(Res.string.vm_core_missing) }
                localHost.start(svc.id, if (svc.customCore) "" else resolveVersion(svc), env(), svc.customCore, svc.effectiveLogLevel)
                if (prefsData.value.selectedServiceId == serviceId) connect(serviceId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val output = localHost.readOutput(serviceId).lines().lastOrNull { it.isNotBlank() }
                val message = listOfNotNull(e.message, output).joinToString("\n")
                if (prefsData.value.selectedServiceId == serviceId) {
                    _connection.value = ConnectionState.Failed(serviceId, message)
                }
                notify(getString(Res.string.vm_could_not_start, svc.name, e.message.orEmpty()))
            } finally {
                _localStarting.update { it - serviceId }
            }
        }
    }

    /** The release a local service actually runs: its pin, or the newest installed binary. */
    suspend fun localCoreVersion(serviceId: String): String? {
        val svc = prefsData.value.services.firstOrNull { it.id == serviceId } ?: return null
        return svc.version.ifBlank { localHost.installedVersions().firstOrNull() ?: DEFAULT_CORE_VERSION }
    }

    /** A pinned version wins, then the newest installed release, then the default one, which gets downloaded. */
    private suspend fun resolveVersion(svc: ServiceConfig): String {
        if (svc.version.isNotBlank()) {
            check(isSupportedCore(svc.version)) {
                getString(Res.string.vm_core_too_old, svc.version, MIN_CORE_VERSION)
            }
            return svc.version
        }
        return localHost.installedVersions().firstOrNull() ?: DEFAULT_CORE_VERSION
    }

    /** Captcha handling is dormant; older cores read this to hand every solve to the app. */
    private fun env(): Map<String, String> = mapOf("VK_MANUAL_MANAGED" to "1")

    /**
     * Looks for a newer app release and a core release newer than what a local service runs.
     * [manual] is the user asking, which ignores the toggles and the recent-check window;
     * [ignoreInterval] alone only skips that window, for the check on launch.
     */
    suspend fun checkForUpdates(manual: Boolean = false, ignoreInterval: Boolean = manual): Result<UpdateCheck> = runCatching {
        val now = nowUnixSeconds()
        val p = prefs.data.first()
        if (!ignoreInterval && now - p.lastUpdateCheckSec < UPDATE_CHECK_INTERVAL_MS / 1000) {
            return@runCatching UpdateCheck(_update.value, _appUpdate.value)
        }
        // Asking by hand brings back releases that were dismissed
        prefs.update {
            if (manual) it.copy(lastUpdateCheckSec = now, dismissedUpdate = "", dismissedAppUpdate = "")
            else it.copy(lastUpdateCheckSec = now)
        }
        val dismissed = if (manual) "" else p.dismissedUpdate
        // A failed app check keeps the previous answer; a failed core check still fails the whole check
        val app = if (manual || p.autoUpdateApp) runCatching { fetchAppUpdate() }.getOrElse { _appUpdate.value }
        else _appUpdate.value
        val appChanged = app != _appUpdate.value
        _appUpdate.value = app
        val versions = if (manual || p.autoUpdate) localHost.fetchAvailableVersions() else emptyList()
        val latest = versions.firstOrNull() ?: return@runCatching UpdateCheck(_update.value, app)
        val found = p.services.filter { it.type == ServiceType.LOCAL && !it.customCore }.firstNotNullOfOrNull { svc ->
            val current = svc.version.ifBlank { localHost.installedVersions().firstOrNull() ?: DEFAULT_CORE_VERSION }
            CoreUpdate(svc.id, svc.name, latest).takeIf { compareVersions(latest, current) > 0 }
        }?.takeIf { it.version != dismissed }
        if (found != _update.value || appChanged) {
            _update.value = found
            if (found != null) notifier.updateAvailable(found, app != null) else notifier.updateCleared()
        }
        UpdateCheck(found, app)
    }

    /** Installs the offered release and restarts that service. */
    fun applyUpdate() {
        val offered = _update.value ?: return
        if (_updating.value) return
        viewModelScope.launch {
            _updating.value = true
            updateLocalService(offered.serviceId)
                .onSuccess { notify(getString(Res.string.vm_updated_to, it)) }
                .onFailure { notify(getString(Res.string.vm_update_failed_detail, it.message.orEmpty())) }
            _updating.value = false
            clearUpdate()
        }
    }

    /** The user said no; the same release isn't offered again. */
    fun dismissUpdate() {
        val offered = _update.value ?: return
        viewModelScope.launch { prefs.update { it.copy(dismissedUpdate = offered.version) } }
        clearUpdate()
    }

    private fun clearUpdate() {
        _update.value = null
        notifier.updateCleared()
    }

    /** The app's own release is offered on the Clients tab until the user says later. */
    fun dismissAppUpdate() {
        val offered = _appUpdate.value ?: return
        viewModelScope.launch { prefs.update { it.copy(dismissedAppUpdate = offered.version) } }
    }

    fun updateAutoCheck(value: Boolean) {
        viewModelScope.launch { prefs.update { it.copy(autoUpdate = value, autoUpdateApp = value) } }
        if (!value) {
            clearUpdate()
            _appUpdate.value = null
        }
    }

    /** Downloads the offered app release and hands it to the platform installer. */
    fun installAppUpdate() {
        val offered = _appUpdate.value ?: return
        if (_installingApp.value) return
        viewModelScope.launch {
            _installingApp.value = true
            try {
                appInstaller.install(offered)
                notify(getString(Res.string.vm_app_update_opened))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppInstallException) {
                notify(
                    when (e.failure) {
                        AppInstallFailure.NO_INSTALLER -> getString(Res.string.vm_app_update_no_installer)
                        AppInstallFailure.PERMISSION -> getString(Res.string.vm_app_update_permission)
                        AppInstallFailure.DOWNLOAD_FAILED -> getString(Res.string.vm_app_update_download_failed)
                        AppInstallFailure.OPEN_FAILED -> getString(Res.string.vm_app_update_open_failed)
                    },
                )
            } catch (e: Exception) {
                notify(getString(Res.string.vm_app_update_failed, e.message.orEmpty()))
            } finally {
                _installingApp.value = false
            }
        }
    }

    /** Switches [serviceId] to the newest release and restarts it if running; returns the version now in use. */
    private suspend fun updateLocalService(serviceId: String): Result<String> = runCatching {
        val latest = localHost.fetchAvailableVersions().firstOrNull()
            ?: error(getString(Res.string.vm_no_release))
        val svc = prefsData.value.services.first { it.id == serviceId }
        check(!svc.customCore) { getString(Res.string.vm_custom_core_in_use) }
        if (svc.version != latest) {
            localHost.install(latest)
            prefs.update { d -> d.copy(services = d.services.map { if (it.id == serviceId) it.copy(version = latest) else it }) }
            if (serviceId in localHost.running.value) restartLocalService(serviceId)
        }
        latest
    }

    fun restartLocalService(serviceId: String) {
        viewModelScope.launch {
            val wasActive = _connection.value.activeServiceId == serviceId
            if (wasActive) disconnect()
            localHost.stop(serviceId)
            if (wasActive) prefs.update { it.copy(selectedServiceId = serviceId) }
            startLocalService(serviceId)
        }
    }

    fun stopLocalService(serviceId: String) {
        viewModelScope.launch {
            if (_connection.value.activeServiceId == serviceId) disconnect()
            localHost.stop(serviceId)
        }
    }

    suspend fun localServiceOutput(serviceId: String): String = localHost.readOutput(serviceId)

    fun localSocketPath(serviceId: String): String = localHost.socketPath(serviceId)

    // ─── Saved services ───────────────────────────────────────────────────────

    fun hasCustomCore(serviceId: String): Boolean = localHost.hasCore(serviceId)

    /** Saves [cfg]; a [coreSource] file is first installed as its custom core. */
    suspend fun saveService(cfg: ServiceConfig, coreSource: String? = null) {
        if (coreSource != null) {
            runCatching { localHost.installCore(cfg.id, coreSource) }
                .onFailure { notify(it.message.orEmpty()); return }
        }
        val previous = prefsData.value.services.firstOrNull { it.id == cfg.id }
        val existed = previous != null
        prefs.update { d ->
            if (existed) d.copy(services = d.services.map { if (it.id == cfg.id) cfg else it })
            else d.copy(services = d.services + cfg, selectedServiceId = d.selectedServiceId.ifEmpty { cfg.id })
        }
        // Log level is a runtime flag now, so changing only that must not bounce a running service
        val connectionChanged = previous == null || coreSource != null ||
            cfg.copy(verbose = previous.verbose, logLevel = previous.logLevel) != previous
        val logLevelChanged = previous != null && cfg.effectiveLogLevel != previous.effectiveLogLevel
        if (existed && logLevelChanged && !connectionChanged && _connection.value.activeServiceId == cfg.id) {
            request { setFlag(LOG_LEVEL_FLAG, cfg.effectiveLogLevel) }
                .onSuccess { request { listFlags() }.onSuccess { flags -> _flags.value = flags } }
                .onFailure { notify(it.message ?: getString(Res.string.vm_request_failed)) }
        }
        // Reconnect so edited connection settings take effect
        if (existed && connectionChanged && _connection.value.activeServiceId == cfg.id) {
            if (cfg.type == ServiceType.LOCAL && cfg.id in localHost.running.value) {
                restartLocalService(cfg.id)
            } else {
                connect(cfg.id)
            }
        }
    }

    suspend fun removeService(id: String) {
        if (_connection.value.activeServiceId == id) disconnect()
        localHost.stop(id)
        prefs.update { d ->
            val remaining = d.services.filter { it.id != id }
            d.copy(
                services = remaining,
                selectedServiceId = if (d.selectedServiceId == id) "" else d.selectedServiceId,
            )
        }
    }

    /** The text of a backup file holding [parts] of the app's settings and local service data. */
    suspend fun createBackup(parts: Set<BackupPart>): String {
        val preferences = prefs.data.first()
        val data = preferences.services.filter { it.type == ServiceType.LOCAL }
            .associate { it.id to localHost.exportData(it.id) }
        return encodeBackup(parts, preferences, data)
    }

    /**
     * Replaces [parts] with what [backup] holds for them, then connects as on launch.
     * Returns false when nothing in the file applies.
     */
    suspend fun restoreBackup(backup: Backup, parts: Set<BackupPart>): Boolean {
        val chosen = parts intersect backup.parts
        val settings = backup.preferences?.takeIf { BackupPart.SETTINGS in chosen }
        val defaultName = getString(Res.string.vm_default_service_name)
        val restored = settings?.withDefaultService(defaultName) ?: prefs.data.first()
        // Without settings, only data of services this device already has can be placed
        val targets = restored.services.filter { it.type == ServiceType.LOCAL && it.id in backup.data }
        if (settings == null && (chosen.isEmpty() || targets.isEmpty())) return false
        disconnect()
        prefsData.value.services.filter { it.type == ServiceType.LOCAL }.forEach { localHost.stop(it.id) }
        restoreArmed = false
        targets.forEach { svc ->
            val incoming = backup.data.getValue(svc.id).mapValues { it.value.toString() }
            localHost.importData(svc.id, mergeServiceData(localHost.exportData(svc.id), incoming, chosen))
        }
        if (settings != null) prefs.update { restored }
        // Starting a service reads prefsData, which trails the store
        prefsData.first { it.services == restored.services && it.selectedServiceId == restored.selectedServiceId }
        connectOnLaunch(restored)
        restored.services.filter { it.customCore && !localHost.hasCore(it.id) }
            .forEach { notify("${it.name}: ${getString(Res.string.vm_core_missing)}") }
        return true
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.update { it.copy(themeMode = mode) } }
    }

    fun updateAdvancedMode(value: Boolean) {
        viewModelScope.launch { prefs.update { it.copy(advancedMode = value) } }
    }

    fun updateServerManagement(value: Boolean) {
        viewModelScope.launch { prefs.update { it.copy(serverManagement = value) } }
    }

    fun updateRestoreRunning(value: Boolean) {
        viewModelScope.launch { prefs.update { it.copy(restoreRunning = value) } }
    }

    fun updateAutoConnect(value: Boolean) {
        viewModelScope.launch { prefs.update { it.copy(autoConnect = value) } }
    }

    override fun onCleared() {
        disconnect()
    }
}
