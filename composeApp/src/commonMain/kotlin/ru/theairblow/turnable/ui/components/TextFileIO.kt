package ru.theairblow.turnable.ui.components

import androidx.compose.runtime.Composable

/** Picks a plain text file and delivers its filename and UTF-8 content to [onLoaded]. */
@Composable
expect fun rememberTextFileImporter(
    onLoaded: (fileName: String, content: String) -> Unit,
    onError: (String) -> Unit = {},
): () -> Unit

/** Prompts for a destination file and writes UTF-8 text to it. Returns a lambda taking `(defaultFileName, content)`. */
@Composable
expect fun rememberTextFileExporter(
    onSaved: (fileName: String) -> Unit = {},
    onError: (String) -> Unit = {},
): (defaultFileName: String, content: String) -> Unit
