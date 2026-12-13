@file:OptIn(ExperimentalSerializationApi::class)

package ru.theairblow.turnable.proto

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber
import kotlinx.serialization.protobuf.ProtoOneOf

// Mirrors turnable/pkg/service/proto/service.proto (service protocol v4).
// Field numbers MUST match the .proto file exactly.

// ─── Enums ────────────────────────────────────────────────────────────────────

@Serializable
enum class InstanceType {
    @ProtoNumber(0) INSTANCE_TYPE_UNSPECIFIED,
    @ProtoNumber(1) INSTANCE_TYPE_SERVER,
    @ProtoNumber(2) INSTANCE_TYPE_CLIENT,
}

@Serializable
enum class InstanceEventType {
    @ProtoNumber(0) INSTANCE_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(1) INSTANCE_EVENT_TYPE_CREATED,
    @ProtoNumber(2) INSTANCE_EVENT_TYPE_FAILED,
    @ProtoNumber(3) INSTANCE_EVENT_TYPE_STARTED,
    @ProtoNumber(4) INSTANCE_EVENT_TYPE_STOPPED,
    @ProtoNumber(5) INSTANCE_EVENT_TYPE_UPDATED,
}

@Serializable
enum class InstanceStatus {
    @ProtoNumber(0) INSTANCE_STATUS_UNSPECIFIED,
    @ProtoNumber(1) INSTANCE_STATUS_STARTING,
    @ProtoNumber(2) INSTANCE_STATUS_STARTED,
    @ProtoNumber(3) INSTANCE_STATUS_STOPPED,
    @ProtoNumber(4) INSTANCE_STATUS_FAILED,
}

@Serializable
enum class SessionEventType {
    @ProtoNumber(0) SESSION_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(1) SESSION_EVENT_TYPE_CONNECT,
    @ProtoNumber(2) SESSION_EVENT_TYPE_DISCONNECT,
}

@Serializable
enum class GroupEventType {
    @ProtoNumber(0) GROUP_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(1) GROUP_EVENT_TYPE_CREATED,
    @ProtoNumber(2) GROUP_EVENT_TYPE_UPDATED,
    @ProtoNumber(3) GROUP_EVENT_TYPE_DELETED,
}

@Serializable
enum class VkAccountEventType {
    @ProtoNumber(0) VK_ACCOUNT_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(1) VK_ACCOUNT_EVENT_TYPE_ADDED,
    @ProtoNumber(2) VK_ACCOUNT_EVENT_TYPE_MARKED_BAD,
    @ProtoNumber(3) VK_ACCOUNT_EVENT_TYPE_RESTORED,
    @ProtoNumber(4) VK_ACCOUNT_EVENT_TYPE_DELETED,
    @ProtoNumber(5) VK_ACCOUNT_EVENT_TYPE_REORDERED,
}

// ─── Instances ────────────────────────────────────────────────────────────────

@Serializable
data class InstanceInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val type: InstanceType = InstanceType.INSTANCE_TYPE_UNSPECIFIED,
    @ProtoNumber(3) val status: InstanceStatus = InstanceStatus.INSTANCE_STATUS_UNSPECIFIED,
    @ProtoNumber(4) val name: String = "",
    @ProtoNumber(5) val autostart: Boolean = false,
    @ProtoNumber(6) val groupId: String = "",
    @ProtoNumber(7) val error: String = "",
    @ProtoNumber(8) val activeServerId: String = "",
    @ProtoNumber(9) val activePlatformId: String = "",
    @ProtoNumber(10) val client: ClientDetails? = null,
)

/** Settings of a client instance and what its config offers. */
@Serializable
data class ClientDetails(
    @ProtoNumber(1) val configName: String = "",
    @ProtoNumber(2) val listenAddrs: List<String> = emptyList(),
    @ProtoNumber(3) val serverId: String = "",
    @ProtoNumber(4) val platformId: String = "",
    @ProtoNumber(5) val forcePlatform: Boolean = false,
    @ProtoNumber(6) val retries: Int? = null,
    @ProtoNumber(7) val subscriptionOption: Int = 0,
    @ProtoNumber(8) val platforms: List<PlatformPreview> = emptyList(),
    @ProtoNumber(9) val routes: List<ClientRouteInfo> = emptyList(),
)

@Serializable
data class PlatformPreview(
    @ProtoNumber(1) val serverId: String = "",
    @ProtoNumber(2) val id: String = "",
    @ProtoNumber(3) val platform: String = "",
    @ProtoNumber(4) val name: String = "",
    @ProtoNumber(5) val priority: Int = 0,
    @ProtoNumber(6) val signalingOnly: Boolean = false,
)

@Serializable
data class ClientRouteInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val socket: String = "",
    @ProtoNumber(4) val portHint: Int = 0,
    @ProtoNumber(5) val listenAddr: String = "",
)

@Serializable
data class InstanceEvent(
    @ProtoNumber(1) val instanceId: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val instanceType: InstanceType = InstanceType.INSTANCE_TYPE_UNSPECIFIED,
    @ProtoNumber(4) val eventType: InstanceEventType = InstanceEventType.INSTANCE_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(5) val info: InstanceInfo? = null,
    @ProtoNumber(6) val removed: Boolean = false,
)

@Serializable
data class LogAttr(@ProtoNumber(1) val key: String = "", @ProtoNumber(2) val value: String = "")

@Serializable
data class LogRecord(
    @ProtoNumber(1) val time: Long = 0L, // unix nanoseconds
    @ProtoNumber(2) val level: Int = 0,  // slog level: -4 debug, 0 info, 4 warn, 8 error
    @ProtoNumber(3) val message: String = "",
    @ProtoNumber(4) val attrs: List<LogAttr> = emptyList(),
)

// ─── Handshake ────────────────────────────────────────────────────────────────

@Serializable
class ServerHello(
    @ProtoNumber(1) val magic: String = "",
    @ProtoNumber(2) val version: Int = 0,
    @ProtoNumber(3) val authRequired: Boolean = false,
    @ProtoNumber(4) val publicKey: ByteArray = ByteArray(0),
    @ProtoNumber(5) val appVersion: String = "",
)

@Serializable
class ClientHello(
    @ProtoNumber(1) val ciphertext: ByteArray = ByteArray(0),
    @ProtoNumber(2) val publicKey: ByteArray = ByteArray(0),
)

@Serializable
class ServerAuth(@ProtoNumber(1) val ciphertext: ByteArray = ByteArray(0))

// ─── Providers ────────────────────────────────────────────────────────────────

@Serializable
data class ProviderInfo(
    @ProtoNumber(1) val uuid: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val config: String = "",
    @ProtoNumber(4) val inUse: Boolean = false,
)

@Serializable
data class RouteInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val target: String = "",
    @ProtoNumber(3) val socket: String = "",
    @ProtoNumber(5) val portHint: Int = 0,
    @ProtoNumber(6) val name: String = "",
    @ProtoNumber(7) val nameMultiple: NameMultipleInfo? = null,
    @ProtoNumber(8) val public: Boolean = false,
)

@Serializable
data class NameMultipleInfo(
    @ProtoNumber(1) val strategy: String = "",
    @ProtoNumber(2) val delimiter: String = "",
    @ProtoNumber(3) val priority: Int = 0,
    @ProtoNumber(4) val override: String = "",
)

/** What a user may reach: [allowed] even without being public, [disallowed] never. */
@Serializable
data class AccessInfo(
    @ProtoNumber(1) val allowed: List<String> = emptyList(),
    @ProtoNumber(2) val disallowed: List<String> = emptyList(),
    @ProtoNumber(3) val overrides: Map<String, String> = emptyMap(),
)

/** Platform entry access of one server; an empty [serverId] is the server the user means to reach. */
@Serializable
data class ServerAccessInfo(
    @ProtoNumber(1) val serverId: String = "",
    @ProtoNumber(2) val access: AccessInfo? = null,
)

@Serializable
data class UserInfo(
    @ProtoNumber(1) val uuid: String = "",
    @ProtoNumber(2) val routes: AccessInfo? = null,
    @ProtoNumber(3) val servers: List<ServerAccessInfo> = emptyList(),
)

// ─── Stats ────────────────────────────────────────────────────────────────────

/** Traffic in bytes from the server's point of view. */
@Serializable
data class Usage(@ProtoNumber(1) val up: Long = 0L, @ProtoNumber(2) val down: Long = 0L)

@Serializable
data class UserStats(
    @ProtoNumber(1) val uuid: String = "",
    @ProtoNumber(2) val usage: Usage? = null,
    @ProtoNumber(3) val channels: Int = 0,
    @ProtoNumber(4) val sessions: Int = 0,
    @ProtoNumber(5) val ips: List<String> = emptyList(),
    @ProtoNumber(6) val online: Boolean = false,
    @ProtoNumber(7) val lastSeen: Long = 0L, // unix seconds, 0 if never
)

@Serializable
data class SessionStats(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val userUuid: String = "",
    @ProtoNumber(3) val routeId: String = "",
    @ProtoNumber(4) val addr: String = "",
    @ProtoNumber(5) val since: Long = 0L, // unix seconds
    @ProtoNumber(6) val usage: Usage? = null,
    @ProtoNumber(7) val channels: Int = 0,
)

@Serializable
data class ServerTotals(
    @ProtoNumber(1) val started: Long = 0L, // unix seconds
    @ProtoNumber(2) val usage: Usage? = null,
    @ProtoNumber(3) val channels: Int = 0,
    @ProtoNumber(4) val sessions: Int = 0,
    @ProtoNumber(5) val users: Int = 0,
)

@Serializable
data class SessionEvent(
    @ProtoNumber(1) val instanceId: String = "",
    @ProtoNumber(2) val eventType: SessionEventType = SessionEventType.SESSION_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(3) val userUuid: String = "",
    @ProtoNumber(4) val sessionId: String = "",
    @ProtoNumber(5) val routeId: String = "",
    @ProtoNumber(6) val addr: String = "",
    @ProtoNumber(7) val time: Long = 0L, // unix seconds
    @ProtoNumber(8) val usage: Usage? = null,
    @ProtoNumber(9) val online: Int = 0,
)

// ─── Runtime flags ────────────────────────────────────────────────────────────

@Serializable
data class FlagInfo(
    @ProtoNumber(1) val key: String = "",
    @ProtoNumber(2) val kind: String = "", // "bool", "int" or "string"
    @ProtoNumber(3) val value: String = "",
    @ProtoNumber(4) val default: String = "",
    @ProtoNumber(5) val locked: Boolean = false,
    @ProtoNumber(6) val description: String = "",
)

// ─── VK accounts ──────────────────────────────────────────────────────────────

@Serializable
data class VkAccountInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val addedAt: Long = 0L, // unix seconds
    @ProtoNumber(4) val lastRefresh: Long = 0L, // unix seconds, 0 for never
    @ProtoNumber(5) val bad: String = "", // why the account is unusable, empty while it is good
)

@Serializable
data class VkAccountEvent(
    @ProtoNumber(1) val eventType: VkAccountEventType = VkAccountEventType.VK_ACCOUNT_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(2) val account: VkAccountInfo? = null,
)

// ─── Groups and subscriptions ─────────────────────────────────────────────────

@Serializable
data class SubscriptionOption(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val platforms: List<PlatformPreview> = emptyList(),
)

@Serializable
data class SubscriptionInfo(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val title: String = "",
    @ProtoNumber(3) val announce: String = "",
    @ProtoNumber(4) val supportUrl: String = "",
    @ProtoNumber(5) val webPageUrl: String = "",
    @ProtoNumber(6) val filename: String = "",
    @ProtoNumber(7) val upload: Long = 0L,
    @ProtoNumber(8) val download: Long = 0L,
    @ProtoNumber(9) val total: Long = 0L, // byte quota, 0 means unlimited
    @ProtoNumber(10) val expire: Long = 0L, // unix seconds, 0 means never
    @ProtoNumber(11) val updateIntervalHours: Int = 0,
    @ProtoNumber(12) val routing: String = "",
    @ProtoNumber(13) val headers: Map<String, String> = emptyMap(),
    @ProtoNumber(14) val fetchedAt: Long = 0L, // unix seconds of the last successful fetch
    @ProtoNumber(15) val options: List<SubscriptionOption> = emptyList(),
    @ProtoNumber(17) val autoRefresh: Boolean = false,
    @ProtoNumber(18) val refreshMinutes: Int = 0,
    @ProtoNumber(19) val nextRefresh: Long = 0L, // unix seconds, 0 when auto refresh is off
    @ProtoNumber(20) val error: String = "",
)

@Serializable
data class GroupInfo(
    @ProtoNumber(1) val id: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val type: String = "", // empty for a plain group, "subscription" for a subscription
    @ProtoNumber(4) val instanceIds: List<String> = emptyList(),
    @ProtoNumber(5) val subscription: SubscriptionInfo? = null,
)

@Serializable
data class GroupEvent(
    @ProtoNumber(1) val eventType: GroupEventType = GroupEventType.GROUP_EVENT_TYPE_UNSPECIFIED,
    @ProtoNumber(2) val group: GroupInfo? = null,
)

/** A probe still running; [result] is a JSON line of a service that just finished, empty otherwise. */
@Serializable
data class ProbeProgress(
    @ProtoNumber(1) val done: Int = 0,
    @ProtoNumber(2) val total: Int = 0,
    @ProtoNumber(3) val result: String = "",
)

// ─── Requests ─────────────────────────────────────────────────────────────────

@Serializable data class StartServerRequest(
    @ProtoNumber(1) val config: String = "",
    @ProtoNumber(2) val instanceId: String = "",
    @ProtoNumber(3) val name: String = "",
    @ProtoNumber(4) val autostart: Boolean = false,
    @ProtoNumber(5) val providerUuid: String = "",
    @ProtoNumber(6) val serverId: String = "",
)

/** Saves a client without connecting it; [StartClientRequest] connects it. */
@Serializable data class AddClientRequest(
    @ProtoNumber(1) val config: String = "",
    @ProtoNumber(2) val listenAddrs: List<String> = emptyList(),
    @ProtoNumber(3) val instanceId: String = "",
    @ProtoNumber(4) val name: String = "",
    @ProtoNumber(5) val autostart: Boolean = false,
    @ProtoNumber(6) val serverId: String = "",
    @ProtoNumber(7) val platformId: String = "",
    @ProtoNumber(8) val forcePlatform: Boolean = false,
    @ProtoNumber(9) val retries: Int? = null,
    @ProtoNumber(10) val subscriptionAutoRefresh: Boolean? = null,
    @ProtoNumber(11) val subscriptionRefreshMinutes: Int? = null,
    @ProtoNumber(12) val subscriptionOption: Int = 0,
    @ProtoNumber(13) val groupId: String = "",
    @ProtoNumber(15) val subscriptionOptionName: String = "",
)
@Serializable data class StartClientRequest(@ProtoNumber(3) val instanceId: String = "")
/** With [keep] the instance stays listed as stopped instead of being removed with its saved config. */
@Serializable data class StopInstanceRequest(@ProtoNumber(1) val instanceId: String = "", @ProtoNumber(2) val keep: Boolean = false)
@Serializable data class RestartInstanceRequest(@ProtoNumber(1) val instanceId: String = "")
/** Unset fields are left alone; a changed config or listen address list restarts the instance. */
@Serializable data class UpdateInstanceRequest(
    @ProtoNumber(1) val instanceId: String = "",
    @ProtoNumber(2) val name: String? = null,
    @ProtoNumber(3) val autostart: Boolean? = null,
    @ProtoNumber(4) val config: String? = null,
    @ProtoNumber(5) val listenAddrs: List<String> = emptyList(), // clients only, replaces the list when not empty
    @ProtoNumber(6) val groupId: String? = null, // moves a client to this plain group
    @ProtoNumber(7) val platformId: String? = null,
    @ProtoNumber(8) val forcePlatform: Boolean? = null,
    @ProtoNumber(9) val retries: Int? = null,
    @ProtoNumber(10) val resetRetries: Boolean = false,
    @ProtoNumber(11) val subscriptionOption: Int? = null,
    @ProtoNumber(12) val serverId: String? = null,
    @ProtoNumber(13) val providerUuid: String? = null,
    @ProtoNumber(14) val subscriptionOptionName: String? = null,
    @ProtoNumber(15) val resetListenAddrs: Boolean = false,
)
@Serializable data class UpdateProviderRequest(
    @ProtoNumber(1) val uuid: String = "",
    @ProtoNumber(2) val name: String? = null,
    @ProtoNumber(3) val config: String? = null,
)
@Serializable class ListInstancesRequest
@Serializable data class GetInstanceRequest(@ProtoNumber(1) val instanceId: String = "")
@Serializable data class ValidateServerConfigRequest(@ProtoNumber(1) val config: String = "")
@Serializable data class ValidateClientConfigRequest(@ProtoNumber(1) val config: String = "")
@Serializable data class ConvertClientConfigRequest(@ProtoNumber(1) val config: String = "")
@Serializable data class AddProviderRequest(
    @ProtoNumber(1) val uuid: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(3) val config: String = "",
)
@Serializable data class GetProviderRequest(@ProtoNumber(1) val uuid: String = "")
@Serializable class ListProvidersRequest
@Serializable data class DeleteProviderRequest(@ProtoNumber(1) val uuid: String = "")
@Serializable data class ValidateProviderConfigRequest(@ProtoNumber(1) val config: String = "")
@Serializable data class AddProviderRouteRequest(@ProtoNumber(1) val providerUuid: String = "", @ProtoNumber(2) val route: RouteInfo? = null)
@Serializable data class DeleteProviderRouteRequest(@ProtoNumber(1) val providerUuid: String = "", @ProtoNumber(2) val routeId: String = "")
@Serializable data class ListProviderRoutesRequest(@ProtoNumber(1) val providerUuid: String = "")
@Serializable data class AddProviderUserRequest(@ProtoNumber(1) val providerUuid: String = "", @ProtoNumber(2) val user: UserInfo? = null)
@Serializable data class DeleteProviderUserRequest(@ProtoNumber(1) val providerUuid: String = "", @ProtoNumber(2) val userUuid: String = "")
@Serializable data class ListProviderUsersRequest(@ProtoNumber(1) val providerUuid: String = "")
@Serializable data class GetStatsRequest(
    @ProtoNumber(1) val instanceId: String = "",
    @ProtoNumber(2) val collect: Boolean = false,
    @ProtoNumber(3) val ackToken: Long? = null,
)
@Serializable data class ListSessionsRequest(@ProtoNumber(1) val instanceId: String = "")
/** Set exactly one of [userUuid] / [sessionId]. */
@Serializable data class KickRequest(
    @ProtoNumber(1) val instanceId: String = "",
    @ProtoNumber(2) val userUuid: String = "",
    @ProtoNumber(3) val sessionId: String = "",
)
@Serializable class ListFlagsRequest
@Serializable data class SetFlagRequest(@ProtoNumber(1) val key: String = "", @ProtoNumber(2) val value: String = "")
@Serializable data class AddVkAccountRequest(@ProtoNumber(1) val cookie: String = "")
@Serializable data class FetchSubscriptionRequest(@ProtoNumber(1) val url: String = "")
@Serializable class ListVkAccountsRequest
@Serializable data class ReorderVkAccountsRequest(@ProtoNumber(1) val accountIds: List<String> = emptyList())
@Serializable data class CreateGroupRequest(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val subscriptionUrl: String = "",
    @ProtoNumber(3) val subscriptionAutoRefresh: Boolean? = null,
    @ProtoNumber(4) val subscriptionRefreshMinutes: Int? = null,
)
@Serializable class ListGroupsRequest
@Serializable data class UpdateGroupRequest(
    @ProtoNumber(1) val groupId: String = "",
    @ProtoNumber(2) val name: String? = null,
    @ProtoNumber(3) val subscriptionAutoRefresh: Boolean? = null,
    @ProtoNumber(4) val subscriptionRefreshMinutes: Int? = null,
    @ProtoNumber(5) val subscriptionUrl: String? = null,
)
@Serializable data class DeleteGroupRequest(@ProtoNumber(1) val groupId: String = "", @ProtoNumber(2) val deleteInstances: Boolean = false)
@Serializable data class RefreshGroupRequest(@ProtoNumber(1) val groupId: String = "")
@Serializable data class DeleteVkAccountRequest(@ProtoNumber(1) val accountId: String = "")
@Serializable data class RefreshVkAccountsRequest(@ProtoNumber(1) val accountIds: List<String> = emptyList())
@Serializable class GetVersionRequest
@Serializable data class GenerateClientConfigRequest(
    @ProtoNumber(1) val userUuid: String = "",
    @ProtoNumber(2) val routeIds: List<String> = emptyList(),
    @ProtoNumber(3) val serverIds: List<String> = emptyList(),
    @ProtoNumber(4) val json: Boolean = false,
)
@Serializable class GenerateKeypairRequest
@Serializable data class CalculateMtuRequest(@ProtoNumber(1) val config: String = "", @ProtoNumber(2) val baseMtu: Int = 0)
@Serializable class CacheDnsRequest
@Serializable data class ProbeRequest(
    @ProtoNumber(1) val services: String = "",
    @ProtoNumber(2) val parallel: Int = 0,
    @ProtoNumber(3) val timeoutSeconds: Int = 0,
    @ProtoNumber(4) val force: Boolean = false,
)
/** Stops a request still running on this connection. */
@Serializable data class CancelRequest(@ProtoNumber(1) val targetRequestId: Long = 0L)

@Serializable sealed interface RequestPayload {
    @Serializable class StartServer(@ProtoNumber(1) val v: StartServerRequest) : RequestPayload
    @Serializable class StartClient(@ProtoNumber(2) val v: StartClientRequest) : RequestPayload
    @Serializable class StopInstance(@ProtoNumber(3) val v: StopInstanceRequest) : RequestPayload
    @Serializable class ListInstances(@ProtoNumber(5) val v: ListInstancesRequest) : RequestPayload
    @Serializable class ValidateServerConfig(@ProtoNumber(6) val v: ValidateServerConfigRequest) : RequestPayload
    @Serializable class ValidateClientConfig(@ProtoNumber(7) val v: ValidateClientConfigRequest) : RequestPayload
    @Serializable class ConvertClientConfig(@ProtoNumber(8) val v: ConvertClientConfigRequest) : RequestPayload
    @Serializable class GetInstance(@ProtoNumber(9) val v: GetInstanceRequest) : RequestPayload
    @Serializable class AddProvider(@ProtoNumber(15) val v: AddProviderRequest) : RequestPayload
    @Serializable class GetProvider(@ProtoNumber(16) val v: GetProviderRequest) : RequestPayload
    @Serializable class ListProviders(@ProtoNumber(17) val v: ListProvidersRequest) : RequestPayload
    @Serializable class DeleteProvider(@ProtoNumber(18) val v: DeleteProviderRequest) : RequestPayload
    @Serializable class ValidateProviderConfig(@ProtoNumber(19) val v: ValidateProviderConfigRequest) : RequestPayload
    @Serializable class AddProviderRoute(@ProtoNumber(20) val v: AddProviderRouteRequest) : RequestPayload
    @Serializable class DeleteProviderRoute(@ProtoNumber(21) val v: DeleteProviderRouteRequest) : RequestPayload
    @Serializable class ListProviderRoutes(@ProtoNumber(22) val v: ListProviderRoutesRequest) : RequestPayload
    @Serializable class AddProviderUser(@ProtoNumber(23) val v: AddProviderUserRequest) : RequestPayload
    @Serializable class DeleteProviderUser(@ProtoNumber(24) val v: DeleteProviderUserRequest) : RequestPayload
    @Serializable class ListProviderUsers(@ProtoNumber(25) val v: ListProviderUsersRequest) : RequestPayload
    @Serializable class GetStats(@ProtoNumber(26) val v: GetStatsRequest) : RequestPayload
    @Serializable class ListSessions(@ProtoNumber(27) val v: ListSessionsRequest) : RequestPayload
    @Serializable class Kick(@ProtoNumber(28) val v: KickRequest) : RequestPayload
    @Serializable class RestartInstance(@ProtoNumber(29) val v: RestartInstanceRequest) : RequestPayload
    @Serializable class UpdateInstance(@ProtoNumber(30) val v: UpdateInstanceRequest) : RequestPayload
    @Serializable class UpdateProvider(@ProtoNumber(31) val v: UpdateProviderRequest) : RequestPayload
    @Serializable class ListFlags(@ProtoNumber(32) val v: ListFlagsRequest) : RequestPayload
    @Serializable class SetFlag(@ProtoNumber(33) val v: SetFlagRequest) : RequestPayload
    @Serializable class AddVkAccount(@ProtoNumber(34) val v: AddVkAccountRequest) : RequestPayload
    @Serializable class FetchSubscription(@ProtoNumber(35) val v: FetchSubscriptionRequest) : RequestPayload
    @Serializable class RefreshGroup(@ProtoNumber(36) val v: RefreshGroupRequest) : RequestPayload
    @Serializable class ListVkAccounts(@ProtoNumber(37) val v: ListVkAccountsRequest) : RequestPayload
    @Serializable class ReorderVkAccounts(@ProtoNumber(38) val v: ReorderVkAccountsRequest) : RequestPayload
    @Serializable class CreateGroup(@ProtoNumber(39) val v: CreateGroupRequest) : RequestPayload
    @Serializable class ListGroups(@ProtoNumber(40) val v: ListGroupsRequest) : RequestPayload
    @Serializable class UpdateGroup(@ProtoNumber(41) val v: UpdateGroupRequest) : RequestPayload
    @Serializable class DeleteGroup(@ProtoNumber(42) val v: DeleteGroupRequest) : RequestPayload
    @Serializable class DeleteVkAccount(@ProtoNumber(43) val v: DeleteVkAccountRequest) : RequestPayload
    @Serializable class RefreshVkAccounts(@ProtoNumber(44) val v: RefreshVkAccountsRequest) : RequestPayload
    @Serializable class GetVersion(@ProtoNumber(45) val v: GetVersionRequest) : RequestPayload
    @Serializable class GenerateClientConfig(@ProtoNumber(46) val v: GenerateClientConfigRequest) : RequestPayload
    @Serializable class GenerateKeypair(@ProtoNumber(47) val v: GenerateKeypairRequest) : RequestPayload
    @Serializable class CalculateMtu(@ProtoNumber(48) val v: CalculateMtuRequest) : RequestPayload
    @Serializable class CacheDns(@ProtoNumber(49) val v: CacheDnsRequest) : RequestPayload
    @Serializable class Probe(@ProtoNumber(50) val v: ProbeRequest) : RequestPayload
    @Serializable class AddClient(@ProtoNumber(51) val v: AddClientRequest) : RequestPayload
    @Serializable class Cancel(@ProtoNumber(52) val v: CancelRequest) : RequestPayload
}

/** The service copies [requestId] into its reply; pushed logs and events carry 0. */
@Serializable data class Request(
    @ProtoOneOf val payload: RequestPayload? = null,
    @ProtoNumber(100) val requestId: Long = 0L,
)

// ─── Responses ────────────────────────────────────────────────────────────────

@Serializable data class StartServerResponse(@ProtoNumber(1) val instanceId: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class StartClientResponse(@ProtoNumber(1) val instanceId: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class StopInstanceResponse(
    @ProtoNumber(1) val error: String = "",
    @ProtoNumber(2) val usage: Map<String, Usage> = emptyMap(), // usage nobody collected yet, user UUID to usage
)
@Serializable data class RestartInstanceResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class UpdateInstanceResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class UpdateProviderResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class ListInstancesResponse(@ProtoNumber(1) val instances: List<InstanceInfo> = emptyList())
@Serializable data class ValidateServerConfigResponse(@ProtoNumber(1) val valid: Boolean = false, @ProtoNumber(2) val error: String = "")
@Serializable data class ValidateClientConfigResponse(
    @ProtoNumber(1) val valid: Boolean = false,
    @ProtoNumber(2) val error: String = "",
    @ProtoNumber(3) val configName: String = "",
    @ProtoNumber(4) val platforms: List<PlatformPreview> = emptyList(),
    @ProtoNumber(5) val routes: List<ClientRouteInfo> = emptyList(),
)
@Serializable data class ConvertClientConfigResponse(@ProtoNumber(1) val config: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class GetInstanceResponse(
    @ProtoNumber(1) val info: InstanceInfo? = null,
    @ProtoNumber(2) val config: String = "",
    @ProtoNumber(3) val listenAddrs: List<String> = emptyList(),
    @ProtoNumber(4) val error: String = "",
    @ProtoNumber(5) val groupId: String = "",
    @ProtoNumber(6) val subscriptionOption: Int = 0,
    @ProtoNumber(7) val platformId: String = "",
    @ProtoNumber(8) val forcePlatform: Boolean = false,
    @ProtoNumber(9) val retries: Int? = null,
    @ProtoNumber(10) val serverId: String = "",
    @ProtoNumber(11) val providerUuid: String = "",
)
@Serializable data class AddProviderResponse(@ProtoNumber(1) val uuid: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class GetProviderResponse(@ProtoNumber(1) val provider: ProviderInfo? = null, @ProtoNumber(2) val error: String = "")
@Serializable data class ListProvidersResponse(@ProtoNumber(1) val providers: List<ProviderInfo> = emptyList())
@Serializable data class DeleteProviderResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class ValidateProviderConfigResponse(@ProtoNumber(1) val valid: Boolean = false, @ProtoNumber(2) val error: String = "")
@Serializable data class AddProviderRouteResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class DeleteProviderRouteResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class ListProviderRoutesResponse(@ProtoNumber(1) val routes: List<RouteInfo> = emptyList(), @ProtoNumber(2) val error: String = "")
@Serializable data class AddProviderUserResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class DeleteProviderUserResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class ListProviderUsersResponse(@ProtoNumber(1) val users: List<UserInfo> = emptyList(), @ProtoNumber(2) val error: String = "")
@Serializable data class GetStatsResponse(
    @ProtoNumber(1) val totals: ServerTotals? = null,
    @ProtoNumber(2) val users: List<UserStats> = emptyList(),
    @ProtoNumber(3) val collected: Map<String, Usage> = emptyMap(),
    @ProtoNumber(4) val error: String = "",
    /** Identifies the collected batch; send it back as `ackToken` once processed. */
    @ProtoNumber(5) val collectToken: Long = 0L,
)
@Serializable data class ListSessionsResponse(@ProtoNumber(1) val sessions: List<SessionStats> = emptyList(), @ProtoNumber(2) val error: String = "")
@Serializable data class KickResponse(@ProtoNumber(1) val kicked: Int = 0, @ProtoNumber(2) val error: String = "")
@Serializable data class ErrorResponse(@ProtoNumber(1) val message: String = "")
@Serializable data class ListFlagsResponse(@ProtoNumber(1) val flags: List<FlagInfo> = emptyList())
@Serializable data class SetFlagResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class AddVkAccountResponse(@ProtoNumber(1) val error: String = "", @ProtoNumber(2) val accountId: String = "", @ProtoNumber(3) val name: String = "")
@Serializable data class FetchSubscriptionResponse(@ProtoNumber(1) val subscription: SubscriptionInfo? = null, @ProtoNumber(2) val error: String = "")
@Serializable data class RefreshGroupResponse(@ProtoNumber(1) val group: GroupInfo? = null, @ProtoNumber(2) val error: String = "")
@Serializable data class ListVkAccountsResponse(@ProtoNumber(1) val accounts: List<VkAccountInfo> = emptyList(), @ProtoNumber(2) val error: String = "")
@Serializable data class ReorderVkAccountsResponse(@ProtoNumber(1) val accounts: List<VkAccountInfo> = emptyList(), @ProtoNumber(2) val error: String = "")
@Serializable data class CreateGroupResponse(@ProtoNumber(1) val group: GroupInfo? = null, @ProtoNumber(2) val error: String = "")
@Serializable data class ListGroupsResponse(@ProtoNumber(1) val groups: List<GroupInfo> = emptyList())
@Serializable data class UpdateGroupResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class DeleteGroupResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class DeleteVkAccountResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class RefreshVkAccountsResponse(
    @ProtoNumber(1) val accounts: List<VkAccountInfo> = emptyList(),
    @ProtoNumber(2) val errors: Map<String, String> = emptyMap(), // account ID to why its refresh failed
    @ProtoNumber(3) val error: String = "",
)
@Serializable data class GetVersionResponse(@ProtoNumber(1) val version: String = "")
@Serializable data class GenerateClientConfigResponse(@ProtoNumber(1) val config: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class GenerateKeypairResponse(@ProtoNumber(1) val pubKey: String = "", @ProtoNumber(2) val privKey: String = "", @ProtoNumber(3) val error: String = "")
@Serializable data class MtuLayer(@ProtoNumber(1) val name: String = "", @ProtoNumber(2) val overhead: Int = 0)
@Serializable data class MtuReport(
    @ProtoNumber(1) val serverId: String = "",
    @ProtoNumber(2) val platformId: String = "",
    @ProtoNumber(3) val linkMtu: Int = 0,
    @ProtoNumber(4) val layers: List<MtuLayer> = emptyList(),
    @ProtoNumber(5) val datagram: Int = 0,
)
@Serializable data class CalculateMtuResponse(
    @ProtoNumber(1) val reports: List<MtuReport> = emptyList(),
    @ProtoNumber(2) val datagram: Int = 0,
    @ProtoNumber(3) val wireguardMtu: Int = 0,
    @ProtoNumber(4) val error: String = "",
)
@Serializable data class CacheDnsResponse(@ProtoNumber(1) val error: String = "")
@Serializable data class ProbeResponse(@ProtoNumber(1) val results: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class AddClientResponse(@ProtoNumber(1) val instanceId: String = "", @ProtoNumber(2) val error: String = "")
@Serializable data class CancelResponse(@ProtoNumber(1) val canceled: Boolean = false)

@Serializable sealed interface ResponsePayload {
    @Serializable class StartServer(@ProtoNumber(1) val v: StartServerResponse) : ResponsePayload
    @Serializable class StartClient(@ProtoNumber(2) val v: StartClientResponse) : ResponsePayload
    @Serializable class StopInstance(@ProtoNumber(3) val v: StopInstanceResponse) : ResponsePayload
    @Serializable class ListInstances(@ProtoNumber(5) val v: ListInstancesResponse) : ResponsePayload
    @Serializable class Log(@ProtoNumber(6) val v: LogRecord) : ResponsePayload
    @Serializable class Error(@ProtoNumber(7) val v: ErrorResponse) : ResponsePayload
    @Serializable class ValidateServerConfig(@ProtoNumber(8) val v: ValidateServerConfigResponse) : ResponsePayload
    @Serializable class ValidateClientConfig(@ProtoNumber(9) val v: ValidateClientConfigResponse) : ResponsePayload
    @Serializable class ConvertClientConfig(@ProtoNumber(10) val v: ConvertClientConfigResponse) : ResponsePayload
    @Serializable class GetInstance(@ProtoNumber(11) val v: GetInstanceResponse) : ResponsePayload
    @Serializable class InstanceEventPayload(@ProtoNumber(12) val v: InstanceEvent) : ResponsePayload
    @Serializable class AddProvider(@ProtoNumber(18) val v: AddProviderResponse) : ResponsePayload
    @Serializable class GetProvider(@ProtoNumber(19) val v: GetProviderResponse) : ResponsePayload
    @Serializable class ListProviders(@ProtoNumber(20) val v: ListProvidersResponse) : ResponsePayload
    @Serializable class DeleteProvider(@ProtoNumber(21) val v: DeleteProviderResponse) : ResponsePayload
    @Serializable class ValidateProviderConfig(@ProtoNumber(22) val v: ValidateProviderConfigResponse) : ResponsePayload
    @Serializable class AddProviderRoute(@ProtoNumber(23) val v: AddProviderRouteResponse) : ResponsePayload
    @Serializable class DeleteProviderRoute(@ProtoNumber(24) val v: DeleteProviderRouteResponse) : ResponsePayload
    @Serializable class ListProviderRoutes(@ProtoNumber(25) val v: ListProviderRoutesResponse) : ResponsePayload
    @Serializable class AddProviderUser(@ProtoNumber(26) val v: AddProviderUserResponse) : ResponsePayload
    @Serializable class DeleteProviderUser(@ProtoNumber(27) val v: DeleteProviderUserResponse) : ResponsePayload
    @Serializable class ListProviderUsers(@ProtoNumber(28) val v: ListProviderUsersResponse) : ResponsePayload
    @Serializable class GetStats(@ProtoNumber(29) val v: GetStatsResponse) : ResponsePayload
    @Serializable class ListSessions(@ProtoNumber(30) val v: ListSessionsResponse) : ResponsePayload
    @Serializable class Kick(@ProtoNumber(31) val v: KickResponse) : ResponsePayload
    @Serializable class SessionEventPayload(@ProtoNumber(32) val v: SessionEvent) : ResponsePayload
    @Serializable class RestartInstance(@ProtoNumber(33) val v: RestartInstanceResponse) : ResponsePayload
    @Serializable class UpdateInstance(@ProtoNumber(34) val v: UpdateInstanceResponse) : ResponsePayload
    @Serializable class UpdateProvider(@ProtoNumber(35) val v: UpdateProviderResponse) : ResponsePayload
    @Serializable class ListFlags(@ProtoNumber(36) val v: ListFlagsResponse) : ResponsePayload
    @Serializable class SetFlag(@ProtoNumber(37) val v: SetFlagResponse) : ResponsePayload
    @Serializable class AddVkAccount(@ProtoNumber(38) val v: AddVkAccountResponse) : ResponsePayload
    @Serializable class FetchSubscription(@ProtoNumber(39) val v: FetchSubscriptionResponse) : ResponsePayload
    @Serializable class RefreshGroup(@ProtoNumber(40) val v: RefreshGroupResponse) : ResponsePayload
    @Serializable class ListVkAccounts(@ProtoNumber(41) val v: ListVkAccountsResponse) : ResponsePayload
    @Serializable class ReorderVkAccounts(@ProtoNumber(42) val v: ReorderVkAccountsResponse) : ResponsePayload
    @Serializable class VkAccountEventPayload(@ProtoNumber(43) val v: VkAccountEvent) : ResponsePayload
    @Serializable class CreateGroup(@ProtoNumber(44) val v: CreateGroupResponse) : ResponsePayload
    @Serializable class ListGroups(@ProtoNumber(45) val v: ListGroupsResponse) : ResponsePayload
    @Serializable class UpdateGroup(@ProtoNumber(46) val v: UpdateGroupResponse) : ResponsePayload
    @Serializable class DeleteGroup(@ProtoNumber(47) val v: DeleteGroupResponse) : ResponsePayload
    @Serializable class GroupEventPayload(@ProtoNumber(48) val v: GroupEvent) : ResponsePayload
    @Serializable class DeleteVkAccount(@ProtoNumber(49) val v: DeleteVkAccountResponse) : ResponsePayload
    @Serializable class RefreshVkAccounts(@ProtoNumber(50) val v: RefreshVkAccountsResponse) : ResponsePayload
    @Serializable class GetVersion(@ProtoNumber(51) val v: GetVersionResponse) : ResponsePayload
    @Serializable class GenerateClientConfig(@ProtoNumber(52) val v: GenerateClientConfigResponse) : ResponsePayload
    @Serializable class GenerateKeypair(@ProtoNumber(53) val v: GenerateKeypairResponse) : ResponsePayload
    @Serializable class CalculateMtu(@ProtoNumber(54) val v: CalculateMtuResponse) : ResponsePayload
    @Serializable class CacheDns(@ProtoNumber(55) val v: CacheDnsResponse) : ResponsePayload
    @Serializable class Probe(@ProtoNumber(56) val v: ProbeResponse) : ResponsePayload
    @Serializable class AddClient(@ProtoNumber(57) val v: AddClientResponse) : ResponsePayload
    @Serializable class ProbeProgressPayload(@ProtoNumber(58) val v: ProbeProgress) : ResponsePayload
    @Serializable class Cancel(@ProtoNumber(59) val v: CancelResponse) : ResponsePayload
}

@Serializable data class Response(
    @ProtoOneOf val payload: ResponsePayload? = null,
    @ProtoNumber(100) val requestId: Long = 0L,
)
