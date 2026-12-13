package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.proto.GroupInfo
import ru.theairblow.turnable.proto.SubscriptionInfo
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.FullScreenDialog
import ru.theairblow.turnable.ui.components.SwitchRow
import ru.theairblow.turnable.ui.components.TextInput
import ru.theairblow.turnable.ui.util.formatBytes
import ru.theairblow.turnable.viewmodel.AppViewModel
import turnable.composeapp.generated.resources.*

/** Every client belongs to a group; a plain group holds configs of its own, a subscription group follows a URL. */
@Composable
fun GroupDialog(
    vm: AppViewModel,
    initialUrl: String = "",
    existing: GroupInfo? = null,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val subscription = existing?.subscription
    var isSubscription by remember { mutableStateOf(existing?.type == "subscription" || (existing == null && initialUrl.isNotBlank())) }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var url by remember { mutableStateOf(existing?.subscription?.url ?: initialUrl) }
    var autoRefresh by remember { mutableStateOf(subscription?.autoRefresh ?: true) }
    var minutes by remember { mutableStateOf((subscription?.refreshMinutes ?: 30).takeIf { it > 0 }?.toString() ?: "30") }
    var populate by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val minutesValue = minutes.toIntOrNull()
    val canSave = !busy && if (isSubscription) {
        url.isNotBlank() && (!autoRefresh || (minutesValue ?: 0) in 1..10080)
    } else {
        name.isNotBlank()
    }

    FullScreenDialog(
        title = stringResource(if (existing == null) Res.string.group_new_plain_title else Res.string.group_edit_title),
        onDismiss = onDismiss,
        busy = busy,
        actions = {
            TextButton(enabled = canSave, onClick = {
                scope.launch {
                    busy = true; error = null
                    val result = if (existing == null) {
                        val subUrl = if (isSubscription) url else ""
                        vm.createGroup(name, subUrl, autoRefresh, minutesValue ?: 30).map { group ->
                            if (populate && group.type == "subscription") vm.populateSubscriptionGroup(group)
                            Unit
                        }
                    } else {
                        vm.updateGroup(
                            existing.id,
                            name = name,
                            autoRefresh = autoRefresh.takeIf { existing.type == "subscription" },
                            refreshMinutes = minutesValue.takeIf { existing.type == "subscription" && autoRefresh },
                            // An existing plain group takes no URL; a subscription keeps its URL unless it changed
                            url = url.takeIf { url != existing.subscription?.url && existing.type == "subscription" },
                        )
                    }
                    busy = false
                    result.fold({ onDismiss() }, { error = it.message ?: getString(Res.string.vm_request_failed) })
                }
            }) { Text(stringResource(Res.string.action_save)) }
        },
    ) {
        if (existing == null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isSubscription,
                    onClick = { isSubscription = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { SegmentedButtonDefaults.Icon(!isSubscription) { Icon(Icons.Default.Folder, null, Modifier.size(18.dp)) } },
                ) { Text(stringResource(Res.string.group_type_regular)) }
                SegmentedButton(
                    selected = isSubscription,
                    onClick = { isSubscription = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { SegmentedButtonDefaults.Icon(isSubscription) { Icon(Icons.Default.RssFeed, null, Modifier.size(18.dp)) } },
                ) { Text(stringResource(Res.string.group_type_subscription)) }
            }
        }
        if (isSubscription) {
            TextInput(
                url, { url = it.trim() }, stringResource(Res.string.group_subscription_url),
                mono = true, singleLine = false, minLines = 2,
            )
            TextInput(
                name, { name = it }, stringResource(Res.string.group_name),
                supporting = if (existing == null) stringResource(Res.string.group_name_optional_hint) else null,
            )
            SwitchRow(
                title = stringResource(Res.string.group_auto_refresh),
                checked = autoRefresh,
                onCheckedChange = { autoRefresh = it },
                subtitle = stringResource(Res.string.group_auto_refresh_hint),
            )
            if (autoRefresh) TextInput(
                minutes, { minutes = it.filter(Char::isDigit).take(5) }, stringResource(Res.string.group_refresh_minutes),
                numeric = true,
                isError = minutes.isNotEmpty() && (minutesValue == null || minutesValue !in 1..10080),
                supporting = stringResource(Res.string.group_refresh_minutes_hint),
            )
            if (existing == null) SwitchRow(
                title = stringResource(Res.string.group_populate),
                checked = populate,
                onCheckedChange = { populate = it },
            )
        } else {
            TextInput(name, { name = it }, stringResource(Res.string.group_name))
            if (existing == null) Text(
                stringResource(Res.string.group_plain_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let { ErrorBanner(it) { error = null } }
    }
}

/** Removes a group, asking whether its clients should go with it. */
@Composable
fun DeleteGroupDialog(vm: AppViewModel, group: GroupInfo, onDismiss: () -> Unit) {
    var deleteClients by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val count = group.instanceIds.size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.group_delete_title, group.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (group.type == "subscription") stringResource(Res.string.group_delete_subscription_body)
                    else stringResource(Res.string.group_delete_plain_body),
                )
                if (count > 0) Row(
                    Modifier.fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .toggleable(deleteClients, role = Role.Checkbox, onValueChange = { deleteClients = it })
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Checkbox(checked = deleteClients, onCheckedChange = null)
                    Text(stringResource(Res.string.group_delete_clients, count))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { scope.launch { vm.deleteGroup(group.id, deleteClients); onDismiss() } },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(stringResource(Res.string.action_delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** Shows what a subscription offers before anything is started. */
@Composable
fun SubscriptionPreviewDialog(subscription: SubscriptionInfo, onDismiss: () -> Unit) {
    FullScreenDialog(
        title = subscription.title.ifBlank { subscription.url },
        onDismiss = onDismiss,
    ) {
        if (subscription.announce.isNotBlank()) Text(subscription.announce)
        Text(
            stringResource(
                if (subscription.total > 0) Res.string.clients_usage_of
                else Res.string.clients_usage_used,
                formatBytes(subscription.upload + subscription.download),
                formatBytes(subscription.total),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(Res.string.group_connections_n, subscription.options.size),
            style = MaterialTheme.typography.titleSmall,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            subscription.options.forEachIndexed { i, option ->
                Text(
                    "${i + 1}. ${option.name.ifBlank { stringResource(Res.string.clients_connection_n, i + 1) }}" +
                        option.platforms.joinToString("") { p -> "  ·  ${p.name.ifBlank { p.id }}" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
