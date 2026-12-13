package ru.theairblow.turnable.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource
import turnable.composeapp.generated.resources.*

/** Returns a function that lets the user pick a Turnable binary; [onPicked] receives a path the app can execute. */
@Composable
expect fun rememberCorePicker(serviceId: String, onPicked: (path: String) -> Unit): () -> Unit

/** Full-width buttons to choose or clear the custom core. */
@Composable
fun CustomCoreButtons(serviceId: String, path: String, onChange: (String) -> Unit) {
    val pick = rememberCorePicker(serviceId, onChange)
    OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (path.isBlank()) Res.string.core_use_custom else Res.string.core_change_core))
    }
    if (path.isNotBlank()) TextButton(onClick = { onChange("") }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.core_use_releases))
    }
}

@Composable
fun CustomCoreRow(serviceId: String, path: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CustomCoreButtons(serviceId, path, onChange)
    }
}
