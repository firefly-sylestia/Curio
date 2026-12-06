package com.curio.app.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * GOOGLE DRIVE, AS A FOLDER THE MEMBER PICKS (v522).
 *
 * There is no Google sign-in here on purpose. Android's document picker is
 * already signed into the member's Drive, and a persisted folder grant lets
 * Curio write one text file there every day without a client id, a consent
 * screen or a token of its own.
 *
 * The file is the SAME text snapshot the account backup stores: writing,
 * captures, Cabinet, quests, progress and settings, depending on what the
 * member selected. Images and audio are references, never bytes.
 */
object DriveTextBackup {

    const val FILE_NAME = "curio-backup.json"

    private const val FORMAT = "curio-cloud"
    private const val FORMAT_VERSION = 1
    private const val DAILY_GAP_MS = 24L * 60L * 60L * 1000L
    private const val MIME = "application/json"

    /** Writes the selected groups into the chosen folder. Returns rows sent. */
    suspend fun export(
        context: Context,
        treeUri: Uri,
        categories: Set<String> = AppPreferences.backupCategories(context)
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val rows = PersonalBackup.snapshot(context, categories)
            val archive = JSONObject()
                .put("format", FORMAT)
                .put("version", FORMAT_VERSION)
                .put("exportedAt", System.currentTimeMillis())
                .put("rows", rowsJson(rows))
            writeFile(context, treeUri, archive.toString())
            AppPreferences.setDriveBackupLastAtMillis(context, System.currentTimeMillis())
            rows.size
        }
    }

    /** Reads the folder's backup and restores the selected groups. */
    suspend fun restore(
        context: Context,
        treeUri: Uri,
        categories: Set<String> = AppPreferences.backupCategories(context)
    ): Result<AccountRestoreReport> = withContext(Dispatchers.IO) {
        runCatching {
            val text = readFile(context, treeUri)
                ?: error("There is no Curio backup in that folder yet.")
            val archive = runCatching { JSONObject(text) }
                .getOrElse { error("That file is not a Curio backup.") }
            if (archive.optString("format") != FORMAT) {
                error("That file is not a Curio backup.")
            }
            val array = archive.optJSONArray("rows") ?: JSONArray()
            PersonalBackup.applyRows(context, rowsFrom(array), categories)
        }
    }

    /**
     * The daily copy. Runs only when the member switched it on, a folder is
     * saved and a day has passed. Failures stay silent on purpose: a lost
     * folder grant must not interrupt the app.
     */
    suspend fun autoBackupIfDue(context: Context) {
        if (!AppPreferences.isDriveBackupEnabled(context)) return
        val uri = AppPreferences.getDriveBackupUri(context)
        if (uri.isBlank()) return
        val last = AppPreferences.getDriveBackupLastAtMillis(context)
        if (last > 0L && System.currentTimeMillis() - last < DAILY_GAP_MS) return
        runCatching {
            export(context.applicationContext, Uri.parse(uri))
        }
    }

    // ── the document ─────────────────────────────────────────────────────

    private fun rowsJson(rows: List<com.curio.app.data.supabase.PersonalBackupRow>): JSONArray {
        val array = JSONArray()
        rows.forEach { row ->
            array.put(
                JSONObject()
                    .put("kind", row.kind)
                    .put("localId", row.localId)
                    .put("title", row.title)
                    .put("body", row.body)
                    .put("atMillis", row.atMillis)
                    .put("updatedMillis", row.updatedMillis)
                    .put("deleted", row.deleted)
                    .put("extra", JSONObject(row.extraJson.ifBlank { "{}" }))
            )
        }
        return array
    }

    private fun rowsFrom(array: JSONArray): List<com.curio.app.data.supabase.PersonalBackupRow> =
        buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                add(
                    com.curio.app.data.supabase.PersonalBackupRow(
                        kind = row.optString("kind"),
                        localId = row.optString("localId"),
                        title = row.optString("title"),
                        body = row.optString("body"),
                        atMillis = row.optLong("atMillis"),
                        updatedMillis = row.optLong("updatedMillis"),
                        deleted = row.optBoolean("deleted"),
                        extraJson = row.optJSONObject("extra")?.toString() ?: "{}"
                    )
                )
            }
        }

    private fun writeFile(context: Context, treeUri: Uri, text: String) {
        val resolver = context.contentResolver
        val existing = findFile(context, treeUri)
        val target = existing ?: createFile(context, treeUri)
            ?: error("That folder did not accept the backup file.")
        val stream = resolver.openOutputStream(target, "wt")
            ?: error("That folder could not be written.")
        stream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    private fun readFile(context: Context, treeUri: Uri): String? {
        val uri = findFile(context, treeUri) ?: return null
        return context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.readBytes().toString(Charsets.UTF_8)
        }
    }

    /** The backup document inside the picked folder, or null when absent. */
    private fun findFile(context: Context, treeUri: Uri): Uri? {
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .getOrNull() ?: return null
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == FILE_NAME) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(0))
                }
            }
        }
        return null
    }

    private fun createFile(context: Context, treeUri: Uri): Uri? {
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .getOrNull() ?: return null
        val parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        return runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parent,
                MIME,
                FILE_NAME
            )
        }.getOrNull()
    }
}
