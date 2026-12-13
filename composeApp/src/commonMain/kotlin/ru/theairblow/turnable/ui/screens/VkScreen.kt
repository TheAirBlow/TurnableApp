package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.platform.VkLoginWebView
import ru.theairblow.turnable.platform.vkWebLogin
import ru.theairblow.turnable.proto.VkAccountInfo
import ru.theairblow.turnable.ui.components.ConfirmDialog
import ru.theairblow.turnable.ui.components.ErrorBanner
import ru.theairblow.turnable.ui.components.FullScreenDialog
import ru.theairblow.turnable.ui.components.IconTile
import ru.theairblow.turnable.ui.components.PaneTopBar
import ru.theairblow.turnable.ui.components.SectionCard
import ru.theairblow.turnable.ui.components.rememberCopier
import ru.theairblow.turnable.ui.util.formatAgo
import ru.theairblow.turnable.viewmodel.AppViewModel
import turnable.composeapp.generated.resources.*

/**
 * Pulls the `p` cookie out of pasted text: a bare value, `p=...`, or a whole Cookie header from DevTools.
 * The service takes just the value.
 */
fun parseVkCookie(text: String): String {
    val trimmed = text.trim()
    if (!trimmed.contains('=') && !trimmed.contains(';')) return trimmed
    val part = trimmed.split(';').map { it.trim() }.firstOrNull { it.startsWith("p=") }
        ?: return trimmed.substringAfter("p=", trimmed).trim()
    return part.removePrefix("p=").trim().trim('"')
}

/** VK accounts panel embedded inside Tools. */
@Composable
fun VkAccountsCard(vm: AppViewModel) {
    val accounts by vm.vkAccounts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<VkAccountInfo?>(null) }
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

    var ordered by remember(accounts) { mutableStateOf(accounts) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<String, Int>() }

    SectionCard(
        title = stringResource(Res.string.vk_title),
        icon = Icons.Default.Person,
        action = {
            if (ordered.isNotEmpty()) {
                IconButton(
                    enabled = !refreshing,
                    onClick = {
                        scope.launch {
                            refreshing = true
                            vm.refreshVkAccountsNow().onSuccess { vm.notify(getString(Res.string.vk_refreshed)) }
                            refreshing = false
                        }
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    if (showRefreshSpinner) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Default.Refresh, stringResource(Res.string.vk_refresh_all), Modifier.size(18.dp))
                }
            }
            IconButton(onClick = { adding = true }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Add, stringResource(Res.string.vk_add), Modifier.size(20.dp))
            }
        },
    ) {
        if (ordered.isEmpty()) {
            Text(
                stringResource(Res.string.vk_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.AutoMirrored.Filled.Login, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.vk_add))
            }
        } else {
            val latestAccounts by rememberUpdatedState(accounts)
            ordered.forEach { account ->
                key(account.id) {
                    val isDragging = draggingId == account.id
                    AccountRow(
                        account = account,
                        draggable = ordered.size > 1,
                        dragging = isDragging,
                        dragOffsetY = if (isDragging) dragOffsetY else 0f,
                        onMeasuredHeight = { rowHeights[account.id] = it },
                        onDragStart = {
                            draggingId = account.id
                            dragOffsetY = 0f
                        },
                        onDrag = { deltaY ->
                            dragOffsetY += deltaY
                            val currentIndex = ordered.indexOfFirst { it.id == account.id }
                            if (currentIndex >= 0) {
                                val h = (rowHeights[account.id] ?: 120).coerceAtLeast(40).toFloat()
                                if (dragOffsetY > h * 0.5f && currentIndex < ordered.lastIndex) {
                                    val next = ordered.toMutableList()
                                    val item = next.removeAt(currentIndex)
                                    next.add(currentIndex + 1, item)
                                    ordered = next
                                    dragOffsetY -= h
                                } else if (dragOffsetY < -h * 0.5f && currentIndex > 0) {
                                    val next = ordered.toMutableList()
                                    val item = next.removeAt(currentIndex)
                                    next.add(currentIndex - 1, item)
                                    ordered = next
                                    dragOffsetY += h
                                }
                            }
                        },
                        onDragEnd = {
                            val finalOrder = ordered.map { it.id }
                            val initialOrder = latestAccounts.map { it.id }
                            draggingId = null
                            dragOffsetY = 0f
                            if (finalOrder != initialOrder) {
                                scope.launch { vm.reorderVkAccounts(finalOrder) }
                            }
                        },
                        onDelete = { deleting = account },
                    )
                }
            }
        }
    }

    if (adding) VkLoginDialog(
        vm, reauth = null, onDismiss = { adding = false },
    )
    deleting?.let { account ->
        ConfirmDialog(
            title = stringResource(Res.string.vk_delete_title, account.name.ifBlank { account.id }),
            text = stringResource(Res.string.vk_delete_body),
            confirmLabel = stringResource(Res.string.action_delete),
            onConfirm = { deleting = null; scope.launch { vm.deleteVkAccount(account.id) } },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun AccountRow(
    account: VkAccountInfo,
    draggable: Boolean,
    dragging: Boolean,
    dragOffsetY: Float,
    onMeasuredHeight: (Int) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onDelete: () -> Unit,
) {
    val bad = account.bad.isNotBlank()
    Column(
        Modifier.fillMaxWidth()
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer {
                translationY = dragOffsetY
                alpha = if (dragging) 0.92f else 1f
            }
            .onSizeChanged { onMeasuredHeight(it.height) }
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (draggable) {
                val latestStart by rememberUpdatedState(onDragStart)
                val latestDrag by rememberUpdatedState(onDrag)
                val latestEnd by rememberUpdatedState(onDragEnd)
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(36.dp, 42.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                down.consume()
                                latestStart()
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val deltaY = change.positionChange().y
                                        change.consume()
                                        latestDrag(deltaY)
                                    }
                                } finally {
                                    latestEnd()
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.DragIndicator,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconTile(
                Icons.Default.Person,
                tint = if (bad) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                container = if (bad) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
            )
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                Text(
                    account.name.ifBlank { account.id },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(if (bad) stringResource(Res.string.vk_marked_bad) else stringResource(Res.string.vk_ok))
                        if (account.lastRefresh > 0) append(" · ").append(formatAgo(account.lastRefresh))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Default.Delete, stringResource(Res.string.action_delete), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
        if (bad) Text(
            account.bad,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = if (draggable) 88.dp else 54.dp),
        )
    }
}

/** Signs an account in: a full-screen browser dialog on Android, DevTools steps everywhere else. */
@Suppress("DEPRECATION")
@Composable
private fun VkLoginDialog(vm: AppViewModel, reauth: VkAccountInfo?, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val copy = rememberCopier()
    val uriHandler = LocalUriHandler.current
    var paste by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val cookieLabel = stringResource(Res.string.vk_cookie_label)
    val clipboard = LocalClipboardManager.current

    fun submit(cookie: String) = scope.launch {
        busy = true; error = null
        vm.addVkAccount(parseVkCookie(cookie)).fold(
            { (id, name) ->
                val target = reauth
                if (target != null && id != target.id) {
                    vm.notify(getString(Res.string.vk_reauth_other_account, name, target.name.ifBlank { target.id }))
                }
                onDismiss()
            },
            { error = it.message },
        )
        busy = false
    }

    if (vkWebLogin) Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Scaffold(topBar = {
                PaneTopBar(
                    stringResource(if (reauth == null) Res.string.vk_login_title else Res.string.vk_reauth_title),
                    onBack = { if (!busy) onDismiss() },
                    busy = busy,
                )
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    error?.let {
                        ErrorBanner(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { error = null }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        VkLoginWebView(onCookie = { if (!busy) submit(it) }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    } else FullScreenDialog(
        title = stringResource(if (reauth == null) Res.string.vk_login_title else Res.string.vk_reauth_title),
        onDismiss = onDismiss,
        busy = busy,
        actions = {
            TextButton(enabled = paste.isNotBlank() && !busy, onClick = { submit(paste) }) {
                Text(stringResource(Res.string.action_add))
            }
        },
    ) {
        Text(stringResource(Res.string.vk_login_steps), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalButton(
                onClick = { runCatching { uriHandler.openUri("https://login.vk.ru/blank") } },
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(Res.string.vk_open_login_page))
            }
            OutlinedButton(onClick = { copy("https://login.vk.ru/blank", "URL") }) {
                Text("URL")
            }
        }
        OutlinedTextField(
            value = paste,
            onValueChange = { paste = it },
            label = { Text(cookieLabel) },
            singleLine = false,
            minLines = 3,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { paste = clipboard.getText()?.text.orEmpty() }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.ContentPaste, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.action_paste))
        }
        error?.let { ErrorBanner(it) { error = null } }
    }
}
