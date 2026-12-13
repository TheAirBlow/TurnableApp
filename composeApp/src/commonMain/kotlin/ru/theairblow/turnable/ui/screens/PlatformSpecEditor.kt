package ru.theairblow.turnable.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.stringResource
import ru.theairblow.turnable.config.PlatformKey
import ru.theairblow.turnable.config.PlatformSelection
import ru.theairblow.turnable.config.parsePlatformSpec
import ru.theairblow.turnable.config.qualifier
import ru.theairblow.turnable.proto.PlatformPreview
import ru.theairblow.turnable.ui.components.SwitchRow
import turnable.composeapp.generated.resources.*

/** What a platform entry is called, preferring its display name over its raw ID. */
internal fun PlatformPreview.label(showServer: Boolean): String {
    val base = name.ifBlank { id }
    return if (showServer && serverId.isNotBlank()) "$base ($serverId)" else base
}

/** Orders and excludes the platforms a client config offers. */
@Composable
fun PlatformSpecEditor(
    platforms: List<PlatformPreview>,
    spec: String,
    onSpecChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (platforms.isEmpty()) return
    val selection = parsePlatformSpec(spec, platforms)
    val qualifies = qualifier(selection)
    val multipleServers = remember(platforms) {
        platforms.map { it.serverId }.filter { it.isNotBlank() }.distinct().size > 1
    }
    val overridden = spec.isNotBlank()
    fun emit(next: PlatformSelection) = onSpecChange(next.toSpec(qualifies))

    var ordered by remember(selection.included) { mutableStateOf(selection.included) }
    var draggingKey by remember { mutableStateOf<PlatformKey?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowHeights = remember { mutableStateMapOf<PlatformKey, Int>() }
    val latestSelection by rememberUpdatedState(selection)
    val latestQualifies by rememberUpdatedState(qualifies)
    val latestOnSpecChange by rememberUpdatedState(onSpecChange)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        SwitchRow(
            stringResource(Res.string.platforms_override),
            overridden,
            { on ->
                onSpecChange(if (on) selection.toSpec(qualifies) else "")
            },
            stringResource(Res.string.platforms_override_hint),
        )
        if (!overridden) return@Column

        ordered.forEach { itemKey ->
            val preview = platforms.firstOrNull { it.id == itemKey.id && it.serverId == itemKey.serverId } ?: return@forEach
            key(itemKey) {
                val isDragging = draggingKey == itemKey
                Row(
                    Modifier.fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            alpha = if (isDragging) 0.92f else 1f
                        }
                        .onSizeChanged { rowHeights[itemKey] = it.height }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (ordered.size > 1) {
                        Box(
                            Modifier
                                .padding(end = 6.dp)
                                .size(36.dp, 42.dp)
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        down.consume()
                                        draggingKey = itemKey
                                        dragOffsetY = 0f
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
                                                dragOffsetY += deltaY
                                                val currentIndex = ordered.indexOf(itemKey)
                                                if (currentIndex >= 0) {
                                                    val h = (rowHeights[itemKey] ?: 100).coerceAtLeast(40).toFloat()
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
                                            }
                                        } finally {
                                            val committed = ordered
                                            draggingKey = null
                                            dragOffsetY = 0f
                                            if (committed != latestSelection.included) {
                                                latestOnSpecChange(latestSelection.copy(included = committed).toSpec(latestQualifies))
                                            }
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
                    Text(
                        preview.label(multipleServers),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = { emit(selection.toggle(itemKey)) }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Default.VisibilityOff, stringResource(Res.string.platforms_exclude), Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        if (selection.excluded.isNotEmpty()) {
            Text(
                stringResource(Res.string.platforms_excluded),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            selection.excluded.forEach { itemKey ->
                val preview = platforms.firstOrNull { it.id == itemKey.id && it.serverId == itemKey.serverId } ?: return@forEach
                key(itemKey) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            preview.label(multipleServers),
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(end = 4.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { emit(selection.toggle(itemKey)) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Visibility, stringResource(Res.string.platforms_include), Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
