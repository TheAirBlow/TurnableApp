@file:OptIn(ExperimentalSerializationApi::class)

package ru.theairblow.turnable.service

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import ru.theairblow.turnable.proto.AddClientRequest
import ru.theairblow.turnable.proto.AddProviderRequest
import ru.theairblow.turnable.proto.AddProviderRouteRequest
import ru.theairblow.turnable.proto.AddProviderUserRequest
import ru.theairblow.turnable.proto.AddVkAccountRequest
import ru.theairblow.turnable.proto.CacheDnsRequest
import ru.theairblow.turnable.proto.CalculateMtuRequest
import ru.theairblow.turnable.proto.CalculateMtuResponse
import ru.theairblow.turnable.proto.CancelRequest
import ru.theairblow.turnable.proto.ConvertClientConfigRequest
import ru.theairblow.turnable.proto.CreateGroupRequest
import ru.theairblow.turnable.proto.DeleteGroupRequest
import ru.theairblow.turnable.proto.DeleteProviderRequest
import ru.theairblow.turnable.proto.DeleteProviderRouteRequest
import ru.theairblow.turnable.proto.DeleteProviderUserRequest
import ru.theairblow.turnable.proto.DeleteVkAccountRequest
import ru.theairblow.turnable.proto.FetchSubscriptionRequest
import ru.theairblow.turnable.proto.GenerateClientConfigRequest
import ru.theairblow.turnable.proto.GenerateKeypairRequest
import ru.theairblow.turnable.proto.GenerateKeypairResponse
import ru.theairblow.turnable.proto.GetInstanceRequest
import ru.theairblow.turnable.proto.GetInstanceResponse
import ru.theairblow.turnable.proto.GetProviderRequest
import ru.theairblow.turnable.proto.GetStatsRequest
import ru.theairblow.turnable.proto.GetStatsResponse
import ru.theairblow.turnable.proto.GetVersionRequest
import ru.theairblow.turnable.proto.GroupInfo
import ru.theairblow.turnable.proto.InstanceEvent
import ru.theairblow.turnable.proto.InstanceInfo
import ru.theairblow.turnable.proto.KickRequest
import ru.theairblow.turnable.proto.ListFlagsRequest
import ru.theairblow.turnable.proto.ListFlagsResponse
import ru.theairblow.turnable.proto.ListInstancesRequest
import ru.theairblow.turnable.proto.ListProviderRoutesRequest
import ru.theairblow.turnable.proto.ListProviderUsersRequest
import ru.theairblow.turnable.proto.ListProvidersRequest
import ru.theairblow.turnable.proto.ListSessionsRequest
import ru.theairblow.turnable.proto.ListVkAccountsRequest
import ru.theairblow.turnable.proto.ListVkAccountsResponse
import ru.theairblow.turnable.proto.LogRecord
import ru.theairblow.turnable.proto.ProbeProgress
import ru.theairblow.turnable.proto.ProbeRequest
import ru.theairblow.turnable.proto.ProviderInfo
import ru.theairblow.turnable.proto.RefreshGroupRequest
import ru.theairblow.turnable.proto.RefreshGroupResponse
import ru.theairblow.turnable.proto.RefreshVkAccountsRequest
import ru.theairblow.turnable.proto.RefreshVkAccountsResponse
import ru.theairblow.turnable.proto.ReorderVkAccountsRequest
import ru.theairblow.turnable.proto.ReorderVkAccountsResponse
import ru.theairblow.turnable.proto.Request
import ru.theairblow.turnable.proto.RequestPayload
import ru.theairblow.turnable.proto.Response
import ru.theairblow.turnable.proto.ResponsePayload
import ru.theairblow.turnable.proto.RestartInstanceRequest
import ru.theairblow.turnable.proto.RouteInfo
import ru.theairblow.turnable.proto.SessionEvent
import ru.theairblow.turnable.proto.SessionStats
import ru.theairblow.turnable.proto.SetFlagRequest
import ru.theairblow.turnable.proto.StartClientRequest
import ru.theairblow.turnable.proto.StartServerRequest
import ru.theairblow.turnable.proto.StopInstanceRequest
import ru.theairblow.turnable.proto.SubscriptionInfo
import ru.theairblow.turnable.proto.UpdateGroupRequest
import ru.theairblow.turnable.proto.UpdateInstanceRequest
import ru.theairblow.turnable.proto.UpdateProviderRequest
import ru.theairblow.turnable.proto.UserInfo
import ru.theairblow.turnable.proto.ValidateClientConfigRequest
import ru.theairblow.turnable.proto.ValidateClientConfigResponse
import ru.theairblow.turnable.proto.ValidateProviderConfigRequest
import ru.theairblow.turnable.proto.ValidateProviderConfigResponse
import ru.theairblow.turnable.proto.ValidateServerConfigRequest
import ru.theairblow.turnable.proto.ValidateServerConfigResponse
import ru.theairblow.turnable.proto.VkAccountEvent
import ru.theairblow.turnable.proto.VkAccountInfo

/** Error reported by the service for a single request. */
class ServiceException(message: String) : Exception(message)

/** A probe still running, tagged with the request ID it was started under. */
data class ProbeProgressUpdate(val requestId: Long, val progress: ProbeProgress)

/** Messages the service pushes without being asked. */
sealed interface ServiceEvent {
    data class Log(val record: LogRecord) : ServiceEvent
    data class Instance(val event: InstanceEvent) : ServiceEvent
    data class Session(val event: SessionEvent) : ServiceEvent
    data class VkAccount(val event: VkAccountEvent) : ServiceEvent
    data class Group(val group: GroupInfo, val removed: Boolean) : ServiceEvent
    data class Disconnected(val reason: String) : ServiceEvent
}

private val proto = ProtoBuf

private const val REQUEST_TIMEOUT_MS = 30_000L
private const val SUBSCRIPTION_TIMEOUT_MS = 60_000L
private const val VK_REFRESH_TIMEOUT_MS = 120_000L
private const val PROBE_TIMEOUT_MS = 15 * 60_000L

/**
 * Client for the Turnable service protocol (see service.proto).
 * Pushed logs and events are interleaved with replies; responses can come back in any order, so every request
 * carries its own ID and is matched by it. Slow requests (probes, subscriptions, VK accounts) run alongside others.
 */
class TurnableServiceClient private constructor(conn: FrameConnection, val appVersion: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeMutex = Mutex()
    private val pendingMutex = Mutex()
    private val pending = mutableMapOf<Long, CompletableDeferred<ResponsePayload>>()
    private var lastId = 0L

    private val _closedReason = MutableStateFlow<String?>(null)
    /** Why the connection ended; null while it is open. */
    val closedReason: StateFlow<String?> = _closedReason.asStateFlow()

    private val _events = MutableSharedFlow<ServiceEvent>(
        extraBufferCapacity = 1024,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<ServiceEvent> = _events.asSharedFlow()

    private val _probeProgress = MutableSharedFlow<ProbeProgressUpdate>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val probeProgress: SharedFlow<ProbeProgressUpdate> = _probeProgress.asSharedFlow()

    @Volatile private var connection: FrameConnection? = conn

    init {
        scope.launch { readLoop(conn) }
    }

    private suspend fun readLoop(conn: FrameConnection) {
        val reason = try {
            readUntilError(conn)
        } catch (e: Throwable) {
            _closedReason.value ?: (e.message ?: e::class.simpleName ?: "Connection lost")
        }
        shutDown(reason)
    }

    /** Dispatches incoming frames; returns the message of a protocol-level error, after which the service hangs up. */
    private suspend fun readUntilError(conn: FrameConnection): String {
        while (true) {
            val response = proto.decodeFromByteArray<Response>(conn.readFrame())
            when (val p = response.payload) {
                is ResponsePayload.Log -> _events.tryEmit(ServiceEvent.Log(p.v))
                is ResponsePayload.InstanceEventPayload -> _events.tryEmit(ServiceEvent.Instance(p.v))
                is ResponsePayload.SessionEventPayload -> _events.tryEmit(ServiceEvent.Session(p.v))
                is ResponsePayload.VkAccountEventPayload -> _events.tryEmit(ServiceEvent.VkAccount(p.v))
                is ResponsePayload.GroupEventPayload -> p.v.group?.let {
                    _events.tryEmit(
                        ServiceEvent.Group(
                            it,
                            p.v.eventType == ru.theairblow.turnable.proto.GroupEventType.GROUP_EVENT_TYPE_DELETED,
                        ),
                    )
                }
                is ResponsePayload.ProbeProgressPayload ->
                    _probeProgress.tryEmit(ProbeProgressUpdate(response.requestId, p.v))
                is ResponsePayload.Error -> return p.v.message.ifBlank { "Protocol error" }
                null -> Unit // unknown payload from a newer service; never treat it as a reply
                else -> pendingMutex.withLock { pending.remove(response.requestId) }?.complete(p)
            }
        }
    }

    /** Sets [reason] once, fails every pending request and closes the socket; the caller cancels [scope]. */
    private suspend fun shutDown(reason: String) {
        if (_closedReason.value != null) return // already shut down
        _closedReason.value = reason
        val waiters = pendingMutex.withLock { pending.values.toList().also { pending.clear() } }
        waiters.forEach { it.completeExceptionally(ServiceException(reason)) }
        runCatching { connection?.close() }
        connection = null
        _events.tryEmit(ServiceEvent.Disconnected(reason))
        scope.cancel()
    }

    /** Closes the connection; any in-flight request fails. */
    fun close() {
        scope.launch { shutDown("Disconnected") }
    }

    /** Sends [payload] and awaits its reply. [onSent] receives the request ID while the reply is still awaited. */
    private suspend fun send(
        payload: RequestPayload,
        timeoutMs: Long = REQUEST_TIMEOUT_MS,
        onSent: ((Long) -> Unit)? = null,
    ): ResponsePayload {
        _closedReason.value?.let { throw ServiceException(it) }
        val deferred = CompletableDeferred<ResponsePayload>()
        val id = pendingMutex.withLock {
            val id = ++lastId
            pending[id] = deferred
            id
        }
        try {
            onSent?.invoke(id)
            val bytes = proto.encodeToByteArray(Request(payload, id))
            withContext(Dispatchers.IO) {
                writeMutex.withLock {
                    val c = connection ?: error("Disconnected")
                    c.writeFrame(bytes)
                }
            }
            return withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pendingMutex.withLock { pending.remove(id) }
        }
    }

    private suspend inline fun <reified T : ResponsePayload> call(payload: RequestPayload, timeoutMs: Long = REQUEST_TIMEOUT_MS): T {
        val resp = send(payload, timeoutMs)
        return resp as? T ?: throw ServiceException("Unexpected response ${resp::class.simpleName}")
    }

    private fun String.throwIfError() { if (isNotEmpty()) throw ServiceException(this) }

    /** Stops a request still running on this connection. Probes, subscription fetches, group and VK requests can be canceled. */
    suspend fun cancel(targetRequestId: Long): Boolean =
        call<ResponsePayload.Cancel>(RequestPayload.Cancel(CancelRequest(targetRequestId))).v.canceled

    // ─── Version and flags ────────────────────────────────────────────────────

    /** The version the service runs; [appVersion] from the handshake is the same and needs no request. */
    suspend fun getVersion(): String =
        call<ResponsePayload.GetVersion>(RequestPayload.GetVersion(GetVersionRequest())).v.version

    suspend fun listFlags(): List<ru.theairblow.turnable.proto.FlagInfo> =
        call<ResponsePayload.ListFlags>(RequestPayload.ListFlags(ListFlagsRequest())).v.flags

    suspend fun setFlag(key: String, value: String) =
        call<ResponsePayload.SetFlag>(RequestPayload.SetFlag(SetFlagRequest(key, value))).v.error.throwIfError()

    // ─── Instances ────────────────────────────────────────────────────────────

    suspend fun listInstances(): List<InstanceInfo> =
        call<ResponsePayload.ListInstances>(RequestPayload.ListInstances(ListInstancesRequest())).v.instances

    suspend fun getInstance(id: String): GetInstanceResponse =
        call<ResponsePayload.GetInstance>(RequestPayload.GetInstance(GetInstanceRequest(id))).v
            .also { it.error.throwIfError() }

    suspend fun startServer(req: StartServerRequest): String =
        call<ResponsePayload.StartServer>(RequestPayload.StartServer(req)).v
            .also { it.error.throwIfError() }.instanceId

    /** Saves a client without connecting it; [StartClient] connects it. */
    suspend fun addClient(req: AddClientRequest): String =
        call<ResponsePayload.AddClient>(RequestPayload.AddClient(req)).v
            .also { it.error.throwIfError() }.instanceId

    suspend fun startClient(id: String): String =
        call<ResponsePayload.StartClient>(RequestPayload.StartClient(StartClientRequest(id))).v
            .also { it.error.throwIfError() }.instanceId

    /** Stops an instance; it is removed with its saved config unless [keep] leaves it listed as stopped. */
    suspend fun stopInstance(id: String, keep: Boolean = false) =
        call<ResponsePayload.StopInstance>(RequestPayload.StopInstance(StopInstanceRequest(id, keep))).v.error.throwIfError()

    /** Restarts an instance from its stored config; also revives stopped and failed ones. */
    suspend fun restartInstance(id: String) =
        call<ResponsePayload.RestartInstance>(RequestPayload.RestartInstance(RestartInstanceRequest(id))).v.error.throwIfError()

    /** Unset arguments are left alone; a new [config] or [listenAddrs] takes effect on the next reconnect. */
    suspend fun updateInstance(
        id: String,
        name: String? = null,
        autostart: Boolean? = null,
        config: String? = null,
        listenAddrs: List<String> = emptyList(),
        groupId: String? = null,
        platformId: String? = null,
        forcePlatform: Boolean? = null,
        retries: Int? = null,
        resetRetries: Boolean = false,
        subscriptionOption: Int? = null,
        serverId: String? = null,
        providerUuid: String? = null,
        subscriptionOptionName: String? = null,
        resetListenAddrs: Boolean = false,
    ) = call<ResponsePayload.UpdateInstance>(
        RequestPayload.UpdateInstance(
            UpdateInstanceRequest(
                id, name, autostart, config, listenAddrs, groupId, platformId, forcePlatform,
                retries, resetRetries, subscriptionOption, serverId, providerUuid, subscriptionOptionName,
                resetListenAddrs,
            ),
        ),
    ).v.error.throwIfError()

    // ─── Configs ──────────────────────────────────────────────────────────────

    suspend fun validateServerConfig(config: String): ValidateServerConfigResponse =
        call<ResponsePayload.ValidateServerConfig>(RequestPayload.ValidateServerConfig(ValidateServerConfigRequest(config))).v

    suspend fun validateClientConfig(config: String): ValidateClientConfigResponse =
        call<ResponsePayload.ValidateClientConfig>(RequestPayload.ValidateClientConfig(ValidateClientConfigRequest(config))).v

    suspend fun validateProviderConfig(config: String): ValidateProviderConfigResponse =
        call<ResponsePayload.ValidateProviderConfig>(RequestPayload.ValidateProviderConfig(ValidateProviderConfigRequest(config))).v

    /** Converts a client config between JSON and URL form. */
    suspend fun convertClientConfig(config: String): String =
        call<ResponsePayload.ConvertClientConfig>(RequestPayload.ConvertClientConfig(ConvertClientConfigRequest(config))).v
            .also { it.error.throwIfError() }.config

    // ─── Providers ────────────────────────────────────────────────────────────

    suspend fun listProviders(): List<ProviderInfo> =
        call<ResponsePayload.ListProviders>(RequestPayload.ListProviders(ListProvidersRequest())).v.providers

    suspend fun getProvider(uuid: String): ProviderInfo =
        call<ResponsePayload.GetProvider>(RequestPayload.GetProvider(GetProviderRequest(uuid))).v
            .also { it.error.throwIfError() }.provider ?: throw ServiceException("Provider $uuid not found")

    /** Returns the UUID of the new provider (generated by the service when [uuid] is blank). */
    suspend fun addProvider(uuid: String, name: String, config: String): String =
        call<ResponsePayload.AddProvider>(RequestPayload.AddProvider(AddProviderRequest(uuid, name, config))).v
            .also { it.error.throwIfError() }.uuid

    /** Renames a provider and/or reloads it with a new config. */
    suspend fun updateProvider(uuid: String, name: String? = null, config: String? = null) =
        call<ResponsePayload.UpdateProvider>(RequestPayload.UpdateProvider(UpdateProviderRequest(uuid, name, config))).v.error.throwIfError()

    suspend fun deleteProvider(uuid: String) =
        call<ResponsePayload.DeleteProvider>(RequestPayload.DeleteProvider(DeleteProviderRequest(uuid))).v.error.throwIfError()

    suspend fun listRoutes(providerUuid: String): List<RouteInfo> =
        call<ResponsePayload.ListProviderRoutes>(RequestPayload.ListProviderRoutes(ListProviderRoutesRequest(providerUuid))).v
            .also { it.error.throwIfError() }.routes

    /** Adds or replaces a route (matched by id). */
    suspend fun addRoute(providerUuid: String, route: RouteInfo) =
        call<ResponsePayload.AddProviderRoute>(RequestPayload.AddProviderRoute(AddProviderRouteRequest(providerUuid, route))).v.error.throwIfError()

    suspend fun deleteRoute(providerUuid: String, routeId: String) =
        call<ResponsePayload.DeleteProviderRoute>(RequestPayload.DeleteProviderRoute(DeleteProviderRouteRequest(providerUuid, routeId))).v.error.throwIfError()

    suspend fun listUsers(providerUuid: String): List<UserInfo> =
        call<ResponsePayload.ListProviderUsers>(RequestPayload.ListProviderUsers(ListProviderUsersRequest(providerUuid))).v
            .also { it.error.throwIfError() }.users

    /** Adds or replaces a user (matched by uuid). */
    suspend fun addUser(providerUuid: String, user: UserInfo) =
        call<ResponsePayload.AddProviderUser>(RequestPayload.AddProviderUser(AddProviderUserRequest(providerUuid, user))).v.error.throwIfError()

    /** Removes a user; the service also closes their live tunnels. */
    suspend fun deleteUser(providerUuid: String, userUuid: String) =
        call<ResponsePayload.DeleteProviderUser>(RequestPayload.DeleteProviderUser(DeleteProviderUserRequest(providerUuid, userUuid))).v.error.throwIfError()

    // ─── Server stats ─────────────────────────────────────────────────────────

    suspend fun getStats(instanceId: String, collect: Boolean = false, ackToken: Long? = null): GetStatsResponse =
        call<ResponsePayload.GetStats>(RequestPayload.GetStats(GetStatsRequest(instanceId, collect, ackToken))).v
            .also { it.error.throwIfError() }

    suspend fun listSessions(instanceId: String): List<SessionStats> =
        call<ResponsePayload.ListSessions>(RequestPayload.ListSessions(ListSessionsRequest(instanceId))).v
            .also { it.error.throwIfError() }.sessions

    /** Closes all tunnels of a user; returns how many were closed. */
    suspend fun kickUser(instanceId: String, userUuid: String): Int =
        call<ResponsePayload.Kick>(RequestPayload.Kick(KickRequest(instanceId, userUuid = userUuid))).v
            .also { it.error.throwIfError() }.kicked

    /** Closes all tunnels of a session; returns how many were closed. */
    suspend fun kickSession(instanceId: String, sessionId: String): Int =
        call<ResponsePayload.Kick>(RequestPayload.Kick(KickRequest(instanceId, sessionId = sessionId))).v
            .also { it.error.throwIfError() }.kicked

    // ─── VK accounts ──────────────────────────────────────────────────────────

    /** Pushes a `p` cookie from login.vk.ru; adding an existing account again reauthenticates it in place. */
    suspend fun addVkAccount(cookie: String): Pair<String, String> {
        val r = call<ResponsePayload.AddVkAccount>(RequestPayload.AddVkAccount(AddVkAccountRequest(cookie)), VK_REFRESH_TIMEOUT_MS).v
        r.error.throwIfError()
        return r.accountId to r.name
    }

    suspend fun listVkAccounts(): List<VkAccountInfo> =
        call<ResponsePayload.ListVkAccounts>(RequestPayload.ListVkAccounts(ListVkAccountsRequest())).v
            .also { it.error.throwIfError() }.accounts

    /** Moves the listed accounts to the front in that order; the rest keep their order after them. */
    suspend fun reorderVkAccounts(ids: List<String>): List<VkAccountInfo> =
        call<ResponsePayload.ReorderVkAccounts>(RequestPayload.ReorderVkAccounts(ReorderVkAccountsRequest(ids)), VK_REFRESH_TIMEOUT_MS).v
            .also { it.error.throwIfError() }.accounts

    suspend fun deleteVkAccount(id: String) =
        call<ResponsePayload.DeleteVkAccount>(RequestPayload.DeleteVkAccount(DeleteVkAccountRequest(id))).v.error.throwIfError()

    /** Refreshes the listed accounts' cookies now, every account when [ids] is empty. */
    suspend fun refreshVkAccounts(ids: List<String> = emptyList()): RefreshVkAccountsResponse =
        call<ResponsePayload.RefreshVkAccounts>(RequestPayload.RefreshVkAccounts(RefreshVkAccountsRequest(ids)), VK_REFRESH_TIMEOUT_MS).v
            .also { it.error.throwIfError() }

    // ─── Groups and subscriptions ─────────────────────────────────────────────

    suspend fun listGroups(): List<GroupInfo> =
        call<ResponsePayload.ListGroups>(RequestPayload.ListGroups(ru.theairblow.turnable.proto.ListGroupsRequest())).v.groups

    /** Creates a plain group, or a subscription group when [subscriptionUrl] is set. */
    suspend fun createGroup(
        name: String,
        subscriptionUrl: String = "",
        autoRefresh: Boolean? = null,
        refreshMinutes: Int? = null,
    ): GroupInfo {
        val r = call<ResponsePayload.CreateGroup>(
            RequestPayload.CreateGroup(CreateGroupRequest(name, subscriptionUrl, autoRefresh, refreshMinutes)),
            SUBSCRIPTION_TIMEOUT_MS,
        ).v
        r.error.throwIfError()
        return r.group ?: throw ServiceException("No group returned")
    }

    suspend fun updateGroup(
        id: String,
        name: String? = null,
        autoRefresh: Boolean? = null,
        refreshMinutes: Int? = null,
        subscriptionUrl: String? = null,
    ) = call<ResponsePayload.UpdateGroup>(
        RequestPayload.UpdateGroup(UpdateGroupRequest(id, name, autoRefresh, refreshMinutes, subscriptionUrl)),
        SUBSCRIPTION_TIMEOUT_MS,
    ).v.error.throwIfError()

    /** Deletes a group; with [deleteInstances] its members are stopped and removed too. */
    suspend fun deleteGroup(id: String, deleteInstances: Boolean = false) =
        call<ResponsePayload.DeleteGroup>(RequestPayload.DeleteGroup(DeleteGroupRequest(id, deleteInstances))).v.error.throwIfError()

    /** Refreshes a subscription group now. */
    suspend fun refreshGroup(id: String): GroupInfo {
        val r = call<ResponsePayload.RefreshGroup>(RequestPayload.RefreshGroup(RefreshGroupRequest(id)), SUBSCRIPTION_TIMEOUT_MS).v
        r.error.throwIfError()
        return r.group ?: throw ServiceException("No group returned")
    }

    /** Fetches a subscription without starting anything. */
    suspend fun fetchSubscription(url: String): SubscriptionInfo {
        val r = call<ResponsePayload.FetchSubscription>(
            RequestPayload.FetchSubscription(FetchSubscriptionRequest(url)),
            SUBSCRIPTION_TIMEOUT_MS,
        ).v
        r.error.throwIfError()
        return r.subscription ?: throw ServiceException("No subscription returned")
    }

    // ─── Tools ────────────────────────────────────────────────────────────────

    /** Builds a client config for a user out of the server instances the service runs; [json] picks JSON over a URL. */
    suspend fun generateClientConfig(userUuid: String, routeIds: List<String> = emptyList(), serverIds: List<String> = emptyList(), json: Boolean = true): String {
        val r = call<ResponsePayload.GenerateClientConfig>(
            RequestPayload.GenerateClientConfig(GenerateClientConfigRequest(userUuid, routeIds, serverIds, json)),
        ).v
        r.error.throwIfError()
        return r.config
    }

    suspend fun generateKeypair(): GenerateKeypairResponse {
        val r = call<ResponsePayload.GenerateKeypair>(RequestPayload.GenerateKeypair(GenerateKeypairRequest())).v
        r.error.throwIfError()
        return r
    }

    /** Breaks down the per-packet overhead of a client config, or of a TURN platform with no cloak when [config] is blank. */
    suspend fun calculateMtu(config: String, baseMtu: Int): CalculateMtuResponse {
        val r = call<ResponsePayload.CalculateMtu>(RequestPayload.CalculateMtu(CalculateMtuRequest(config, baseMtu))).v
        r.error.throwIfError()
        return r
    }

    suspend fun cacheDns() =
        call<ResponsePayload.CacheDns>(RequestPayload.CacheDns(CacheDnsRequest())).v.error.throwIfError()

    /**
     * Checks which services are reachable from the service host. Progress is pushed on [probeProgress] under the
     * request ID [onStarted] receives, which [cancel] takes.
     */
    suspend fun probe(
        services: String,
        parallel: Int = 0,
        timeoutSeconds: Int = 0,
        force: Boolean = false,
        onStarted: ((Long) -> Unit)? = null,
    ): String {
        val r = send(
            RequestPayload.Probe(ProbeRequest(services, parallel, timeoutSeconds, force)),
            PROBE_TIMEOUT_MS,
            onStarted,
        )
        val p = r as? ResponsePayload.Probe ?: throw ServiceException("Unexpected response ${r::class.simpleName}")
        p.v.error.throwIfError()
        return p.v.results
    }

    companion object {
        suspend fun connect(endpoint: ServiceEndpoint, keys: ClientKeys? = null, serverKey: ByteArray? = null): TurnableServiceClient =
            withContext(Dispatchers.IO) {
                val h = openServiceConnection(endpoint, keys, serverKey)
                TurnableServiceClient(h.connection, h.appVersion)
            }
    }
}
