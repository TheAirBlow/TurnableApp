package ru.theairblow.turnable.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import turnable.composeapp.generated.resources.*
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@Composable
actual fun rememberTextFileImporter(
    onLoaded: (fileName: String, content: String) -> Unit,
    onError: (String) -> Unit,
): () -> Unit {
    val scope = rememberCoroutineScope()
    val loaded by rememberUpdatedState(onLoaded)
    val error by rememberUpdatedState(onError)
    val title = stringResource(Res.string.tools_probe_pick_file)
    return {
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD).apply {
                        setFilenameFilter { _, name -> name.endsWith(".txt", ignoreCase = true) || '.' !in name }
                        isVisible = true
                    }
                    val fileName = dialog.file ?: return@withContext null
                    val file = File(dialog.directory, fileName)
                    file.name to file.readText(Charsets.UTF_8)
                }
            }.onSuccess { pair -> if (pair != null) loaded(pair.first, pair.second) }
                .onFailure { error(it.message ?: "Failed to read file") }
        }
    }
}

@Composable
actual fun rememberTextFileExporter(
    onSaved: (fileName: String) -> Unit,
    onError: (String) -> Unit,
): (defaultFileName: String, content: String) -> Unit {
    val scope = rememberCoroutineScope()
    val saved by rememberUpdatedState(onSaved)
    val error by rememberUpdatedState(onError)
    val title = stringResource(Res.string.tools_probe_export_title)
    return { defaultFileName, content ->
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE).apply {
                        file = defaultFileName
                        isVisible = true
                    }
                    val fileName = dialog.file ?: return@withContext null
                    val file = File(dialog.directory, fileName)
                    file.writeText(content, Charsets.UTF_8)
                    file.name
                }
            }.onSuccess { name -> if (name != null) saved(name) }
                .onFailure { error(it.message ?: "Failed to save file") }
        }
    }
}
