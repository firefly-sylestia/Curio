package com.curio.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.curio.app.data.AppPreferences
import com.curio.app.data.CurioTranslate
import com.curio.app.data.CurioTranslation
import com.curio.app.data.TranslateCheck
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import kotlinx.coroutines.launch

/**
 * TEXT WITH A TRANSLATE DOOR UNDER IT.
 *
 * One composable is used by posts, pull-quotes, replies and (through its own
 * bubble) direct messages, so the control, the "Translated from …" line and
 * the language-pack dialog can never read differently on two surfaces.
 *
 * The button is deliberately quiet: a small word under the body, not a filled
 * pill competing with Like and Reply. Translation is only ever started by a
 * tap — nothing is sent anywhere, because ML Kit runs on this phone.
 *
 * @param maxLines/overflow passed through to the body so a preview keeps the
 *   shape it had before it learned to translate.
 * @param compact tighter spacing for a reply bubble.
 */
@Composable
fun CurioTranslatedText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    compact: Boolean = false
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var target by remember { mutableStateOf(AppPreferences.getTranslationTarget(context)) }
    var showLanguages by remember { mutableStateOf(false) }
    var translation by remember(text) { mutableStateOf<CurioTranslation?>(null) }
    var showOriginal by remember(text) { mutableStateOf(false) }
    var busy by remember(text) { mutableStateOf(false) }
    var note by remember(text) { mutableStateOf<String?>(null) }
    var pendingDownload by remember(text) { mutableStateOf<TranslateCheck.Download?>(null) }
    var downloading by remember(text) { mutableStateOf(false) }
    var downloadError by remember(text) { mutableStateOf<String?>(null) }

    fun apply(check: TranslateCheck) {
        when (check) {
            is TranslateCheck.Ready -> scope.launch {
                busy = true
                note = null
                CurioTranslate.translate(text, check.source, check.target).fold(
                    onSuccess = { translation = it; showOriginal = false },
                    onFailure = { note = "This could not be translated." }
                )
                busy = false
            }
            is TranslateCheck.Download -> {
                downloadError = null
                pendingDownload = check
            }
            is TranslateCheck.SameLanguage -> note = "Already in ${check.label}."
            is TranslateCheck.Unsupported -> note = if (check.language.isBlank()) {
                "There is nothing to translate."
            } else {
                "This language is not available offline yet."
            }
        }
    }

    fun begin(chosen: String = target) {
        if (busy) return
        scope.launch {
            busy = true
            note = null
            val check = CurioTranslate.prepare(text, chosen.ifBlank { null })
            busy = false
            apply(check)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
    ) {
        Text(
            text = translation?.takeUnless { showOriginal }?.text ?: text,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow
        )

        if (translation != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Translated from ${translation?.sourceLabel.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.66f)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = if (showOriginal) "Show translation" else "See original",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.82f),
                    modifier = Modifier.clickable { showOriginal = !showOriginal }
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "Language",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.72f),
                    modifier = Modifier.clickable { showLanguages = true }
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = if (busy) "Translating…" else "Translate",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.72f),
                    modifier = Modifier.clickable(enabled = !busy) { begin() }
                )
                Text(
                    text = "·",
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.45f)
                )
                Text(
                    text = if (target.isBlank()) "Auto" else CurioTranslate.label(target),
                    style = MaterialTheme.typography.labelSmall,
                    color = color.copy(alpha = 0.82f),
                    modifier = Modifier.clickable(enabled = !busy) { showLanguages = true }
                )
            }
        }

        note?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = 0.66f)
            )
        }
    }

    if (showLanguages) {
        CurioLanguagePickerDialog(
            selected = target,
            onPick = { code ->
                target = code
                AppPreferences.setTranslationTarget(context, code)
                showLanguages = false
                begin(code)
            },
            onDismiss = { showLanguages = false }
        )
    }

    pendingDownload?.let { download ->
        CurioTranslationDownloadDialog(
            sourceLabel = download.sourceLabel,
            targetLabel = download.targetLabel,
            downloading = downloading,
            error = downloadError,
            onDownload = {
                scope.launch {
                    downloading = true
                    downloadError = null
                    CurioTranslate.download(download.source, download.target).fold(
                        onSuccess = {
                            downloading = false
                            pendingDownload = null
                            apply(TranslateCheck.Ready(download.source, download.target))
                        },
                        onFailure = {
                            downloading = false
                            downloadError = "The language pack did not download. Check your connection and try again."
                        }
                    )
                }
            },
            onDismiss = { if (!downloading) pendingDownload = null }
        )
    }
}

/**
 * THE TARGET LANGUAGE, CHOSEN ONCE (v522).
 *
 * The automatic rule (non-English to English, English to the phone's
 * language) stays the default. This list is the override: every language ML
 * Kit can translate into, searchable, plus Automatic at the top. The choice is
 * kept on the phone and used by every Translate door.
 */
@Composable
fun CurioLanguagePickerDialog(
    selected: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val all = remember { listOf("" to "Automatic") + CurioTranslate.languages() }
    val shown = remember(query, all) {
        if (query.isBlank()) all else all.filter { it.second.contains(query.trim(), true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = { Text("Translate to") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Automatic uses English for other languages, and your phone's language for English text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text("Search languages") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.first.ifBlank { "auto" } }) { (code, name) ->
                        val active = if (code.isBlank()) selected.isBlank() else code == selected
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPick(code) }
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (active) {
                                Text(
                                    text = "Selected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                colors = curioDialogActionButtonColors(),
                onClick = onDismiss
            ) { Text("Close") }
        }
    )
}

/**
 * THE ONE-TIME LANGUAGE PACK DIALOG.
 *
 * ML Kit downloads its models on demand, so the first translate on a phone can
 * need a few dozen megabytes. This says exactly what will happen, why it is
 * worth it (offline afterwards), and which two languages the pack covers — and
 * it can be dismissed without changing anything.
 */
@Composable
fun CurioTranslationDownloadDialog(
    sourceLabel: String,
    targetLabel: String,
    downloading: Boolean,
    error: String?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = { Text("Translate $sourceLabel") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Curio translates on this phone. The $sourceLabel language pack is " +
                        "a one-time download of a few dozen megabytes, then it works offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$sourceLabel → $targetLabel",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                colors = curioDialogActionButtonColors(),
                onClick = onDownload
            ) {
                Text(if (downloading) "Downloading…" else "Download")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !downloading,
                colors = curioDialogActionButtonColors(),
                onClick = onDismiss
            ) { Text("Not now") }
        }
    )
}
