package ru.theairblow.turnable.ui.components

import androidx.compose.runtime.Composable

/** Picks a text file and delivers its filename and UTF-8 content to [onLoaded]. Only desktop shows [title]. */
@Composable
expect fun rememberTextFileImporter(
    title: String,
    extension: String,
    onLoaded: (fileName: String, content: String) -> Unit,
    onError: (String) -> Unit = {},
): () -> Unit

/** Prompts for a destination file and writes UTF-8 text to it. Returns a lambda taking `(defaultFileName, content)`. */
@Composable
expect fun rememberTextFileExporter(
    title: String,
    mimeType: String,
    onSaved: (fileName: String) -> Unit = {},
    onError: (String) -> Unit = {},
): (defaultFileName: String, content: String) -> Unit
