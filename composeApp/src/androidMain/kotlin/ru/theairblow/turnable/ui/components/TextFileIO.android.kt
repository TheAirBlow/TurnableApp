package ru.theairblow.turnable.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun android.content.Context.displayName(uri: Uri): String {
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx) ?: uri.lastPathSegment.orEmpty()
        }
    }
    return uri.lastPathSegment.orEmpty()
}

@Composable
actual fun rememberTextFileImporter(
    title: String,
    extension: String,
    onLoaded: (fileName: String, content: String) -> Unit,
    onError: (String) -> Unit,
): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val loaded by rememberUpdatedState(onLoaded)
    val reportError by rememberUpdatedState(onError)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = context.displayName(uri)
                    val stream = context.contentResolver.openInputStream(uri) ?: error("Could not read file")
                    val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    name to text
                }
            }.onSuccess { (name, text) -> loaded(name, text) }
                .onFailure { reportError(it.message ?: "Failed to read file") }
        }
    }
    return { launcher.launch(arrayOf("*/*")) }
}

@Composable
actual fun rememberTextFileExporter(
    title: String,
    mimeType: String,
    onSaved: (fileName: String) -> Unit,
    onError: (String) -> Unit,
): (defaultFileName: String, content: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved by rememberUpdatedState(onSaved)
    val reportError by rememberUpdatedState(onError)
    var pendingContent by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mimeType)) { uri: Uri? ->
        val content = pendingContent
        pendingContent = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("Could not write file")
                    out.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    context.displayName(uri)
                }
            }.onSuccess { saved(it) }
                .onFailure { reportError(it.message ?: "Failed to save file") }
        }
    }
    return { defaultFileName, content ->
        pendingContent = content
        launcher.launch(defaultFileName)
    }
}
