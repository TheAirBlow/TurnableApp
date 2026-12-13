package ru.theairblow.turnable.proto

/** Clients are the instances that carry traffic; servers accept it. */
val InstanceInfo.isClient: Boolean get() = type == InstanceType.INSTANCE_TYPE_CLIENT

/** True while a client is connected or connecting. */
val InstanceInfo.isRunning: Boolean
    get() = status == InstanceStatus.INSTANCE_STATUS_STARTED || status == InstanceStatus.INSTANCE_STATUS_STARTING

val InstanceInfo.displayName: String
    get() = name.takeIf { it.isNotBlank() && it != "Unnamed" }
        ?: client?.configName?.ifBlank { null }
        ?: name.ifBlank { id }
