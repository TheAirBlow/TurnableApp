package ru.theairblow.turnable.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import turnable.composeapp.generated.resources.*

/** Returns a function that lets the user pick a Turnable binary; [onPicked] receives the path of the picked file. */
@Composable
expect fun rememberCorePicker(serviceId: String, onPicked: (path: String) -> Unit): () -> Unit

/** Full-width buttons to choose or clear the custom core, warning when it is [missing]. */
@Composable
fun CustomCoreButtons(serviceId: String, custom: Boolean, missing: Boolean, onPick: (path: String) -> Unit, onClear: () -> Unit) {
    val pick = rememberCorePicker(serviceId, onPick)
    if (missing) WarningText(stringResource(Res.string.vm_core_missing))
    OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (custom) Res.string.core_change_core else Res.string.core_use_custom))
    }
    if (custom) TextButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.core_use_releases))
    }
}
