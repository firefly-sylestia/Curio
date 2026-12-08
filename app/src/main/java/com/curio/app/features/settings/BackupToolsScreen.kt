package com.curio.app.features.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.BackupCategory
import com.curio.app.data.DriveTextBackup
import com.curio.app.data.CategoryId
import com.curio.app.data.CurioBackupManager
import com.curio.app.data.CurioCategories
import com.curio.app.data.FieldMindArchivePreview
import com.curio.app.data.FieldMindLegacyImport
import com.curio.app.ui.adaptive.isWide
import com.curio.app.ui.adaptive.wideContentEdgePadding
import com.curio.app.ui.adaptive.windowWidthSizeClass
import com.curio.app.ui.components.CurioWatermarkBackdrop
import com.curio.app.ui.components.liquidglass.CurioGlassWindowBlur
import com.curio.app.ui.components.CurioFloatingHeader
import com.curio.app.ui.components.FullBleedHeroItem
import com.curio.app.ui.components.heroFloatProgress
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Dedicated data workspace for Curio backups and additive FieldMind import. */
@Composable
fun BackupToolsScreen(navController: NavController) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    val scope = rememberCoroutineScope()
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var backupStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var lastBackupAt by remember { mutableStateOf(CurioBackupManager.lastBackupAtMillis(context)) }
    var legacyPreview by remember { mutableStateOf<FieldMindArchivePreview?>(null) }
    var legacyPendingUri by remember { mutableStateOf<Uri?>(null) }
    var legacyBusy by remember { mutableStateOf(false) }
    var legacyStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    // Auto backup — the opt-in daily backup to a location picked ONCE.
    var autoBackupEnabled by remember { mutableStateOf(AppPreferences.isAutoBackupEnabled(context)) }
    var autoBackupUriStr by remember { mutableStateOf(AppPreferences.getAutoBackupUri(context)) }
    var lastAutoBackupAt by remember { mutableStateOf(AppPreferences.getAutoBackupLastAtMillis(context)) }
    // What the auto-backup row said the last time one ran (or failed).
    var autoBackupStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var autoBackupBusy by remember { mutableStateOf(false) }
    // ── Account backup (v520) — the member's own writing, copied to the
    // account so a lost phone is not a lost diary. OFF until they say so.
    var accountBackupEnabled by remember {
        mutableStateOf(com.curio.app.data.AppPreferences.isAccountBackupEnabled(context))
    }
    var accountBackupBusy by remember { mutableStateOf(false) }
    var accountBackupStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var accountBackupLastAt by remember {
        mutableStateOf(com.curio.app.data.AppPreferences.getAccountBackupLastAtMillis(context))
    }
    // v522 — WHICH text groups may leave the phone. Both cloud copies use the
    // same selection, so the member chooses once.
    var categories by remember { mutableStateOf(AppPreferences.backupCategories(context)) }
    var showAccountRestoreConfirm by remember { mutableStateOf(false) }
    // Google Drive is a folder, not an account inside Curio: the system picker
    // is already signed into Drive, and its tree grant is the only credential.
    var driveEnabled by remember { mutableStateOf(AppPreferences.isDriveBackupEnabled(context)) }
    var driveUri by remember { mutableStateOf(AppPreferences.getDriveBackupUri(context)) }
    var driveLastAt by remember { mutableStateOf(AppPreferences.getDriveBackupLastAtMillis(context)) }
    var driveBusy by remember { mutableStateOf(false) }
    var driveStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showDriveRestoreConfirm by remember { mutableStateOf(false) }

    /**
     * Writes the SAME complete archive "Back up now" writes into the
     * auto-backup location, right away.
     *
     * Turning auto backup on used to only ARM it: the first file appeared
     * whenever the schedule next came due, which reads as "it did nothing".
     * One export runs the moment a destination exists (on the toggle and after
     * the picker), so the member sees the file and the timestamp immediately.
     */
    fun writeAutoBackupNow(uriString: String) {
        val trimmed = uriString.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            autoBackupBusy = true
            runCatching { CurioBackupManager.export(context, Uri.parse(trimmed)) }
                .onSuccess { result ->
                    AppPreferences.setAutoBackupLastAtMillis(context, result.exportedAtMillis)
                    lastAutoBackupAt = result.exportedAtMillis
                    autoBackupStatus = true to
                        "Saved ${result.captureCount} capture(s) to your location just now."
                }
                .onFailure { failure ->
                    autoBackupStatus = false to
                        "Couldn't write to that location: ${failure.message ?: "unknown error"}"
                }
            autoBackupBusy = false
        }
    }

    // Refresh the backup timestamps whenever the screen resumes — a backup
    // (manual or the background auto-backup) can complete while the screen
    // is away, and a stale read would otherwise keep showing "Never".
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                lastBackupAt = CurioBackupManager.lastBackupAtMillis(context)
                lastAutoBackupAt = AppPreferences.getAutoBackupLastAtMillis(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(CurioBackupManager.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val result = CurioBackupManager.export(context, uri)
                    // Drive the row from the export result itself (the exact
                    // write timestamp) instead of re-reading prefs — the meta
                    // write is applied asynchronously to disk, and a stale
                    // re-read could show "Never" right after a backup.
                    lastBackupAt = result.exportedAtMillis
                    backupStatus = true to (
                        "Backed up ${result.captureCount} capture(s), your settings and sound recordings.\n" +
                            "Keep the file somewhere safe. It brings everything back on a new device."
                        )
                } catch (e: Exception) {
                    backupStatus = false to "Backup failed: ${e.message ?: "unknown error"}"
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val result = CurioBackupManager.restore(context, uri)
                    com.curio.app.data.AppPreferences.initThemeMode(context)
                    // v461 — a restored backup re-seeds Home's rows too.
                    com.curio.app.data.AppPreferences.initHomeRows(context)
                    backupStatus = true to
                        "Restored ${result.captureCount} capture(s), your settings and sound recordings."
                } catch (e: Exception) {
                    backupStatus = false to "Restore failed: ${e.message ?: "unknown error"}"
                }
            }
        }
    }

    // Auto backup destination — CreateDocument ONCE. The chosen document URI
    // is persisted with a persistable permission grant so the background
    // auto-backup (MainActivity, throttled to ~once a day) can write to it
    // without re-asking. Tapping the "Backup location" row re-opens this
    // picker to change the destination.
    val autoBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(CurioBackupManager.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            // Some providers can't grant a persistable permission — best
            // effort only; the auto-backup then just falls back to manual.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            AppPreferences.setAutoBackupUri(context, uri.toString())
            AppPreferences.setAutoBackupEnabled(context, true)
            autoBackupUriStr = uri.toString()
            autoBackupEnabled = true
            // The file exists the moment the location is chosen.
            writeAutoBackupNow(uri.toString())
        }
    }

    val driveFolderLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        AppPreferences.setDriveBackupUri(context, uri.toString())
        AppPreferences.setDriveBackupEnabled(context, true)
        driveUri = uri.toString()
        driveEnabled = true
        scope.launch {
            driveBusy = true
            DriveTextBackup.export(context, uri, categories).fold(
                onSuccess = {
                    driveLastAt = AppPreferences.getDriveBackupLastAtMillis(context)
                    driveStatus = true to "Saved the text backup in that Drive folder."
                },
                onFailure = { failure ->
                    driveStatus = false to
                        (failure.message ?: "The folder could not be written.")
                }
            )
            driveBusy = false
        }
    }

    fun backupToDrive() {
        val target = driveUri.trim()
        if (target.isEmpty()) {
            driveFolderLauncher.launch(null)
            return
        }
        scope.launch {
            driveBusy = true
            DriveTextBackup.export(context, Uri.parse(target), categories).fold(
                onSuccess = {
                    driveLastAt = AppPreferences.getDriveBackupLastAtMillis(context)
                    driveStatus = true to "Saved the selected groups to Drive."
                },
                onFailure = { failure ->
                    driveStatus = false to (failure.message ?: "The backup did not go through.")
                }
            )
            driveBusy = false
        }
    }

    fun restoreFromDrive() {
        val target = driveUri.trim()
        if (target.isEmpty()) {
            driveFolderLauncher.launch(null)
            return
        }
        scope.launch {
            driveBusy = true
            DriveTextBackup.restore(context, Uri.parse(target), categories).fold(
                onSuccess = { report ->
                    driveStatus = true to buildString {
                        append("Restored ")
                        append(report.notesRestored)
                        append(" note(s) and ")
                        append(report.capturesRestored)
                        append(" capture(s). ")
                        append(report.groupsRestored)
                        append(" preference group(s) merged.")
                    }
                },
                onFailure = { failure ->
                    driveStatus = false to (failure.message ?: "The restore did not go through.")
                }
            )
            driveBusy = false
        }
    }

    val legacyPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && !legacyBusy) {
            scope.launch {
                legacyBusy = true
                try {
                    legacyPreview = FieldMindLegacyImport.preview(context, uri)
                    legacyPendingUri = uri
                } catch (e: Exception) {
                    legacyStatus = false to (
                        e.message?.let { "Couldn't read that file: $it" }
                            ?: "That file doesn't look like a FieldMind archive."
                        )
                } finally {
                    legacyBusy = false
                }
            }
        }
    }

    if (legacyPreview != null && legacyPendingUri != null) {
        val preview = legacyPreview!!
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { legacyPreview = null; legacyPendingUri = null },
            title = { Text("Import FieldMind data?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Found ${preview.observations} observation" +
                        (if (preview.observations == 1) "" else "s") +
                        ", ${preview.notes} note" +
                        (if (preview.notes == 1) "" else "s") +
                        " and ${preview.images} image" +
                        (if (preview.images == 1) "" else "s") +
                        ". ${preview.species} species " +
                        (if (preview.species == 1) "entry" else "entries") +
                        " go to the saved catalog.\n\n" +
                        "They'll be added to your Cabinet as legacy entries. Nothing currently in Curio is touched."
                )
            },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(onClick = {
                    val uri = legacyPendingUri
                    legacyPreview = null
                    legacyPendingUri = null
                    if (uri != null) {
                        scope.launch {
                            legacyBusy = true
                            try {
                                val result = FieldMindLegacyImport.restore(context, uri)
                                legacyStatus = true to buildString {
                                    append("Imported ${result.observations} observation")
                                    if (result.observations != 1) append("s")
                                    append(", ${result.notes} note")
                                    if (result.notes != 1) append("s")
                                    append(" and ${result.images} image")
                                    if (result.images != 1) append("s")
                                    append(". ${result.species} species saved to the catalog.")
                                    if (result.skipped > 0) {
                                        append(" Skipped ${result.skipped} already-imported record")
                                        if (result.skipped != 1) append("s")
                                        append(".")
                                    }
                                }
                            } catch (e: Exception) {
                                legacyStatus = false to "Import failed: ${e.message ?: "unknown error"}"
                            } finally {
                                legacyBusy = false
                            }
                        }
                    }
                },
                    colors = curioDialogActionButtonColors()
                ) { Text("Import", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { legacyPreview = null; legacyPendingUri = null },
                    colors = curioDialogActionButtonColors()
                ) { Text("Cancel") }
            }
        )
    }

    if (showRestoreConfirm) {
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Restore backup?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("This replaces all of your current captures and settings with the contents of the backup file. This can't be undone.") },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(
                    onClick = {
                        showRestoreConfirm = false
                        restoreLauncher.launch(arrayOf(CurioBackupManager.MIME_TYPE))
                    },
                    colors = curioDialogActionButtonColors()
                ) { Text("Continue", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }, colors = curioDialogActionButtonColors()) { Text("Cancel") }
            }
        )
    }

    legacyStatus?.let { (success, message) ->
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { legacyStatus = null },
            title = { Text(if (success) "Done" else "Couldn't do that", fontWeight = FontWeight.ExtraBold) },
            text = { Text(message) },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(onClick = { legacyStatus = null }, colors = curioDialogActionButtonColors()) { Text("OK", fontWeight = FontWeight.Bold) }
            }
        )
    }

    backupStatus?.let { (success, message) ->
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { backupStatus = null },
            title = { Text(if (success) "Done" else "Couldn't do that", fontWeight = FontWeight.ExtraBold) },
            text = { Text(message) },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(onClick = { backupStatus = null }, colors = curioDialogActionButtonColors()) { Text("OK", fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showAccountRestoreConfirm) {
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { showAccountRestoreConfirm = false },
            title = { Text("Restore from your account?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "This brings back only what this phone does not already have: notes, " +
                        "captures and the preference groups you selected. An existing page is " +
                        "never overwritten. Images and audio are not in the backup, so a photo " +
                        "appears only when its file is still readable on this phone."
                )
            },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(
                    onClick = {
                        showAccountRestoreConfirm = false
                        val token = com.curio.app.data.supabase.OnlineAccount
                            .state.session?.accessToken
                        if (token == null) {
                            accountBackupStatus = false to
                                "Sign in to restore from your account."
                        } else {
                            scope.launch {
                                accountBackupBusy = true
                                com.curio.app.data.PersonalBackup
                                    .restore(context, token, categories).fold(
                                        onSuccess = { report ->
                                            accountBackupStatus = true to buildString {
                                                append("Restored ")
                                                append(report.notesRestored)
                                                append(" note(s) and ")
                                                append(report.capturesRestored)
                                                append(" capture(s). ")
                                                append(report.groupsRestored)
                                                append(" preference group(s) merged.")
                                            }
                                        },
                                        onFailure = { failure ->
                                            accountBackupStatus = false to
                                                (failure.message
                                                    ?: "The restore did not go through.")
                                        }
                                    )
                                accountBackupBusy = false
                            }
                        }
                    },
                    colors = curioDialogActionButtonColors()
                ) { Text("Restore", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showAccountRestoreConfirm = false },
                    colors = curioDialogActionButtonColors()
                ) { Text("Cancel") }
            }
        )
    }

    if (showDriveRestoreConfirm) {
        AlertDialog(
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            onDismissRequest = { showDriveRestoreConfirm = false },
            title = { Text("Restore from Google Drive?", fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "This reads curio-backup.json from the chosen folder and brings back " +
                        "only what this phone does not already have. Existing pages are never " +
                        "overwritten. Images and audio are not in the file."
                )
            },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(
                    onClick = {
                        showDriveRestoreConfirm = false
                        restoreFromDrive()
                    },
                    colors = curioDialogActionButtonColors()
                ) { Text("Restore", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDriveRestoreConfirm = false },
                    colors = curioDialogActionButtonColors()
                ) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // v30 — "Hero follows Spin lane": the page wears the lane wash.
            // v31 — settings-family pages wear the soft page tint (a small
            // rose-lean of the background shade; the spin-lane wash when
            // Adaptive Hero is on) instead of the plain cream background.
            .background(heroPageBackground(androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.background, settingsRoseAccent(), 0.10f)))
    ) {
        // ── Watermark backdrop — muted category glyphs behind the content
        // (wildcard sparkle leads; the data workspace is category-neutral).
        // v7.76 — the flat rows below the hero sit directly on this
        // backdrop, so the glyphs drop to a faint whisper and the text,
        // headers and chips always read first.
        // Wide windows: the NavHost's full-bleed collage replaces the page's
        // own backdrop so there is ONE continuous collage, not a double.
        if (!windowWidthSizeClass().isWide) {
            CurioWatermarkBackdrop(
                activeCat = CurioCategories.byId(CategoryId.WILDCARD),
                alphaScale = 0.45f
            )
        }
        // v255 — SCROLLING HERO (the Home/Profile construction): the banner
        // lives INSIDE the list as the first item and scrolls away with the
        // page. It still runs up behind the status bar (the header applies
        // its own status-bar inset for the back pill).
        val listState = rememberLazyListState()
val glassBackdrop = rememberLayerBackdrop()
        // v-tablet — the torn hero is NOT sticky on wide windows (landscape
        // tablet): it leads the list as its first item and scrolls away with
        // it; the pinned glass overlay stays phone-only.
        val wide = windowWidthSizeClass().isWide
        LazyColumn(
            state = listState,
            modifier = Modifier.layerBackdrop(glassBackdrop).fillMaxSize(),
            contentPadding = PaddingValues(start = wideContentEdgePadding(), end = wideContentEdgePadding(), top = 0.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "hero", contentType = "hero") {
                FullBleedHeroItem {
                    SettingsHeroHeader(
                        title = "Backup & restore",
                        subtitle = "Keep your captures safe",
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            // v3xx — the shared settings nav rail: switch sections without
            // going back to the hub (the open page sits in the 2nd slot).
            item(key = "settings-nav", contentType = "settings-nav") {
                SettingsNavRail(
                    active = "backup",
                    onSelect = { navigateToSettingsSection(navController, it) },
                    navController = navController
                )
            }
                        item { SettingsSectionHeading("Your data") }
            item {
                // v115 — the backup rows sit in the shared settings card so
                // the workspace reads as settings options, not transparent
                // rows floating on the backdrop.
                SettingsOptionCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsOptionRow(CurioIcons.Backup, "Back up now", "Save captures, settings + recordings") {
                        backupLauncher.launch(CurioBackupManager.suggestedFileName())
                    }
                    SettingsOptionDivider()
                    SettingsOptionRow(CurioIcons.Restore, "Restore from backup", "Replace current data from a file") {
                        showRestoreConfirm = true
                    }
                    SettingsOptionDivider()
                    val backupLabel = if (lastBackupAt > 0L) {
                        SimpleDateFormat("MMM d, yyyy · h:mm a", locale).format(Date(lastBackupAt))
                    } else "Never"
                    SettingsOptionInfoRow(CurioIcons.History, "Last backup", backupLabel)
                    SettingsOptionDivider()
                    // ── AUTO BACKUP LIVES IN THIS CARD (user request: it was a
                    // separate "Auto backup" group, which read as a different
                    // feature). It is the SAME complete archive as "Back up
                    // now" — captures, settings and recordings — written on a
                    // schedule the member chooses below.
                    // Toggle row — pick the location the FIRST time it's
                    // switched on; afterwards the saved destination is reused.
                    SettingsOptionSwitchRow(
                        CurioIcons.Restore,
                        "Auto backup",
                        when {
                            !autoBackupEnabled ->
                                "Same complete backup, saved to a location you pick"
                            else -> "Saving the full backup " + when (AppPreferences.autoBackupFrequencyDaysState) {
                                1 -> "every day"
                                3 -> "every 3 days"
                                else -> "every week"
                            }
                        },
                        autoBackupEnabled
                    ) { enabled ->
                        if (enabled && autoBackupUriStr.isBlank()) {
                            // No destination yet — ask where first.
                            autoBackupLauncher.launch(CurioBackupManager.suggestedFileName())
                        } else {
                            AppPreferences.setAutoBackupEnabled(context, enabled)
                            autoBackupEnabled = enabled
                            // Turning it ON writes the first file immediately.
                            if (enabled) writeAutoBackupNow(autoBackupUriStr)
                        }
                    }
                    if (autoBackupEnabled) {
                        SettingsOptionDivider()
                        // v227c — HOW OFTEN: Daily / Every 3 days / Weekly.
                        // Selection reads through a solid primary fill with
                        // on-primary ink (the app's selection contract).
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Text("Backup frequency", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(9.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AppPreferences.autoBackupFrequencyDaysOptions.forEach { days ->
                                    val selected = AppPreferences.autoBackupFrequencyDaysState == days
                                    Surface(
                                        onClick = {
                                            AppPreferences.setAutoBackupFrequencyDays(context, days)
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surfaceContainerLow
                                    ) {
                                        Text(
                                            text = when (days) {
                                                1 -> "Daily"
                                                3 -> "Every 3 days"
                                                else -> "Weekly"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                        val locationName = autoBackupUriStr
                            .takeIf { it.isNotBlank() }
                            ?.let { runCatching { Uri.parse(it).lastPathSegment }.getOrNull() }
                            ?.substringAfterLast(':')
                            ?.takeIf { it.isNotBlank() }
                        SettingsOptionRow(
                            CurioIcons.Inventory2,
                            "Backup location",
                            locationName ?: "Choose a location"
                        ) {
                            autoBackupLauncher.launch(CurioBackupManager.suggestedFileName())
                        }
                        SettingsOptionDivider()
                        val autoLabel = if (lastAutoBackupAt > 0L) {
                            SimpleDateFormat("MMM d, yyyy · h:mm a", locale).format(Date(lastAutoBackupAt))
                        } else "Not yet"
                        SettingsOptionInfoRow(CurioIcons.History, "Last auto backup", autoLabel)
                    }
                    autoBackupStatus?.let { (ok, line) ->
                        SettingsOptionDivider()
                        SettingsOptionInfoRow(
                            if (ok) CurioIcons.Check else CurioIcons.Warning,
                            if (autoBackupBusy) "Auto backup…" else if (ok) "Auto backup saved" else "Auto backup failed",
                            line
                        )
                    }
                }
                }
            }
            item { SettingsSectionHeading("Account backup") }
            item {
                // THE ACCOUNT'S COPY (v520). Not a file the member has to keep
                // somewhere: their writing, as text, under their own account and
                // nobody else's (the table's every policy is `owner_id = auth.uid()`).
                SettingsOptionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsOptionSwitchRow(
                            CurioIcons.Public,
                            "Back up my data to my account",
                            if (accountBackupEnabled) {
                                "Journal, Cabinet, quests and settings, as text. Sign in required."
                            } else {
                                "Off. Nothing leaves this phone."
                            },
                            accountBackupEnabled
                        ) { enabled ->
                            accountBackupEnabled = enabled
                            com.curio.app.data.AppPreferences
                                .setAccountBackupEnabled(context, enabled)
                            accountBackupStatus = null
                            if (!enabled) return@SettingsOptionSwitchRow
                            val token = com.curio.app.data.supabase.OnlineAccount
                                .state.session?.accessToken
                            if (token == null) {
                                accountBackupStatus = false to
                                    "Sign in to back up to your account."
                                return@SettingsOptionSwitchRow
                            }
                            scope.launch {
                                accountBackupBusy = true
                                com.curio.app.data.PersonalBackup
                                    .backupNow(context, token, categories)
                                    .fold(
                                        onSuccess = { count ->
                                            accountBackupLastAt = com.curio.app.data.AppPreferences
                                                .getAccountBackupLastAtMillis(context)
                                            accountBackupStatus = true to
                                                "Backed up $count page(s) to your account."
                                        },
                                        onFailure = { failure ->
                                            accountBackupStatus = false to
                                                (failure.message ?: "The backup did not go through.")
                                        }
                                    )
                                accountBackupBusy = false
                            }
                        }
                        if (accountBackupEnabled) {
                            SettingsOptionDivider()
                            SettingsOptionInfoRow(
                                CurioIcons.Info,
                                "Text and metadata only",
                                "Images and audio stay on your phone. A note keeps its photo references, and a photo appears after a restore only when its file is still readable."
                            )
                            SettingsOptionDivider()
                            Text(
                                "What to back up",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                            )
                            BackupCategory.entries.forEach { category ->
                                SettingsOptionSwitchRow(
                                    icon = when (category) {
                                        BackupCategory.WRITING -> CurioIcons.Notes
                                        BackupCategory.CAPTURES -> CurioIcons.Inventory2
                                        BackupCategory.CABINET -> CurioIcons.Hub
                                        BackupCategory.QUESTS -> CurioIcons.Star
                                        BackupCategory.PROGRESS -> CurioIcons.History
                                        BackupCategory.SETTINGS -> CurioIcons.Settings
                                    },
                                    title = category.label,
                                    subtitle = category.detail,
                                    checked = category.id in categories
                                ) { on ->
                                    AppPreferences.setBackupCategory(context, category.id, on)
                                    categories = AppPreferences.backupCategories(context)
                                }
                                SettingsOptionDivider()
                            }
                            SettingsOptionRow(
                                CurioIcons.Backup,
                                "Back up now",
                                "Selected groups, as text"
                            ) {
                                val token = com.curio.app.data.supabase.OnlineAccount
                                    .state.session?.accessToken
                                if (token == null) {
                                    accountBackupStatus = false to
                                        "Sign in to back up to your account."
                                } else {
                                    scope.launch {
                                        accountBackupBusy = true
                                        com.curio.app.data.PersonalBackup
                                            .backupNow(context, token, categories).fold(
                                                onSuccess = { count ->
                                                    accountBackupLastAt =
                                                        com.curio.app.data.AppPreferences
                                                            .getAccountBackupLastAtMillis(context)
                                                    accountBackupStatus = true to
                                                        "Backed up $count page(s) to your account."
                                                },
                                                onFailure = { failure ->
                                                    accountBackupStatus = false to
                                                        (failure.message
                                                            ?: "The backup did not go through.")
                                                }
                                            )
                                        accountBackupBusy = false
                                    }
                                }
                            }
                            SettingsOptionDivider()
                            SettingsOptionRow(
                                CurioIcons.Restore,
                                "Restore from my account",
                                "Brings back pages, captures and groups this phone does not have"
                            ) {
                                val token = com.curio.app.data.supabase.OnlineAccount
                                    .state.session?.accessToken
                                if (token == null) {
                                    accountBackupStatus = false to
                                        "Sign in to restore from your account."
                                } else {
                                    showAccountRestoreConfirm = true
                                }
                            }
                            SettingsOptionDivider()
                            val accountLabel = if (accountBackupLastAt > 0L) {
                                SimpleDateFormat("MMM d, yyyy · h:mm a", locale)
                                    .format(Date(accountBackupLastAt))
                            } else "Never"
                            SettingsOptionInfoRow(
                                CurioIcons.History,
                                "Last account backup",
                                accountLabel
                            )
                        }
                        accountBackupStatus?.let { (ok, message) ->
                            SettingsOptionDivider()
                            SettingsOptionInfoRow(
                                if (ok) CurioIcons.Check else CurioIcons.Warning,
                                if (ok) "Done" else "Not done",
                                message
                            )
                        }
                    }
                }
            }

            item { SettingsSectionHeading("Google Drive") }
            item {
                SettingsOptionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsOptionSwitchRow(
                            CurioIcons.Public,
                            "Back up to Google Drive",
                            when {
                                !driveEnabled -> "One text file in a Drive folder you choose"
                                else -> "Saving the selected groups to Drive every day"
                            },
                            driveEnabled
                        ) { enabled ->
                            driveEnabled = enabled
                            AppPreferences.setDriveBackupEnabled(context, enabled)
                            driveStatus = null
                            if (enabled && driveUri.isBlank()) {
                                driveFolderLauncher.launch(null)
                            }
                            if (enabled && driveUri.isNotBlank()) {
                                backupToDrive()
                            }
                        }
                        if (driveEnabled) {
                            SettingsOptionDivider()
                            val folderName = driveUri
                                .takeIf { it.isNotBlank() }
                                ?.let { runCatching { Uri.parse(it).lastPathSegment }.getOrNull() }
                                ?.substringAfterLast(':')
                                ?.takeIf { it.isNotBlank() }
                            SettingsOptionRow(
                                CurioIcons.Hub,
                                "Drive folder",
                                folderName ?: "Choose a folder"
                            ) {
                                driveFolderLauncher.launch(null)
                            }
                            SettingsOptionDivider()
                            SettingsOptionRow(
                                CurioIcons.Backup,
                                if (driveBusy) "Working…" else "Back up now",
                                "Writes curio-backup.json to that folder"
                            ) {
                                backupToDrive()
                            }
                            SettingsOptionDivider()
                            SettingsOptionRow(
                                CurioIcons.Restore,
                                "Restore from Google Drive",
                                "Reads the backup file in that folder"
                            ) {
                                if (driveUri.isBlank()) {
                                    driveFolderLauncher.launch(null)
                                } else {
                                    showDriveRestoreConfirm = true
                                }
                            }
                            SettingsOptionDivider()
                            val driveLabel = if (driveLastAt > 0L) {
                                SimpleDateFormat("MMM d, yyyy · h:mm a", locale)
                                    .format(Date(driveLastAt))
                            } else "Never"
                            SettingsOptionInfoRow(
                                CurioIcons.History,
                                "Last Drive backup",
                                driveLabel
                            )
                        }
                        driveStatus?.let { (ok, message) ->
                            SettingsOptionDivider()
                            SettingsOptionInfoRow(
                                if (ok) CurioIcons.Check else CurioIcons.Warning,
                                if (ok) "Done" else "Not done",
                                message
                            )
                        }
                    }
                }
            }

            item { SettingsSectionHeading("Legacy import") }
            item {
                SettingsOptionCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    SettingsOptionRow(
                        CurioIcons.History,
                        "Restore from FieldMind backup",
                        if (legacyBusy) "Reading archive…" else "Import observations, notes + species"
                    ) {
                        legacyPickerLauncher.launch(
                            arrayOf(
                                "application/zip",
                                "application/json",
                                "application/octet-stream",
                                "application/x-zip-compressed"
                            )
                        )
                    }
                    SettingsOptionDivider()
                    SettingsOptionInfoRow(CurioIcons.Info, "Additive import", "Existing Curio captures are never replaced")
                }
                }
            }
        }
                // RESTORED (user request) — STICKY HERO drawn on TOP of the scroll
        // content: rows slide under the ragged tear as they scroll up, and
        // the back pill refracts them through REAL liquid glass.
        // v-tablet — pinned overlay is phone-only; wide windows scroll the
        // hero as the list's first item instead.
        CurioFloatingHeader(
            progress = heroFloatProgress(listState),
            restingFill = settingsRoseAccent(),
            title = "Backup & restore",
            onBack = { navController.popBackStack() },
            glassBackdrop = glassBackdrop
        )

    }
}
