package com.curio.app.data

import android.content.Context
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.data.supabase.PersonalBackupApi
import com.curio.app.data.supabase.PersonalBackupRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID

/** What one restore brought back. */
data class AccountRestoreReport(
    /** Journal days, book notes and reviews written back onto this phone. */
    val notesRestored: Int,
    /** Captures the account holds (their files stay where they were made). */
    val capturesHeld: Int
)

/**
 * v520 — THE ACCOUNT'S COPY OF THE MEMBER'S OWN WRITING.
 *
 * The file backup (`CurioBackupManager`) is the complete archive and needs a
 * folder the member picks. This is the other half: a copy that follows the
 * ACCOUNT, so a lost phone is not a lost diary. It backs up `personal_notes`
 * (journal days, book notes, chapter reviews) and `captures`, as TEXT — see
 * [PersonalBackupRow] for why the pictures are not in it.
 *
 * The switch is the member's (`AppPreferences.isAccountBackupEnabled`) and it
 * is OFF until they turn it on: nothing leaves the phone because of a default.
 */
object PersonalBackup {

    /** The app-lifetime scope an automatic backup runs on. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** A page as the account stores it: the words, and where they go back. */
    suspend fun snapshot(context: Context): List<PersonalBackupRow> =
        withContext(Dispatchers.IO) {
            val db = CurioDatabase.getInstance(context)

            val notes = db.personalDao().personalPagesForBackup().map { note ->
                PersonalBackupRow(
                    kind = PersonalBackupApi.KIND_NOTE,
                    localId = note.id,
                    title = note.title,
                    // `preview` is the entity's own plain-text projection: it
                    // is exactly what the member would read, and it costs the
                    // backup no document decoding at all.
                    body = note.preview.ifBlank { note.title },
                    atMillis = note.dateMillis,
                    updatedMillis = maxOf(note.updatedAtMillis, note.createdAtMillis),
                    deleted = note.deletedAt != null,
                    extraJson = JSONObject()
                        .put("page", note.kind)
                        .put("mood", note.mood)
                        .put("book", note.bookId ?: "")
                        .put("chapter", note.chapterIndex ?: 0)
                        .put("topic", note.topicName)
                        .put("lane", note.categoryId)
                        .toString()
                )
            }

            val captures = db.captureDao().capturesForBackup().map { capture ->
                PersonalBackupRow(
                    kind = PersonalBackupApi.KIND_CAPTURE,
                    localId = capture.id,
                    title = capture.title ?: capture.topicName,
                    body = buildString {
                        append(capture.topicName)
                        val note = capture.sessionNote?.takeIf { it.isNotBlank() }
                        if (note != null) append("\n\n").append(note)
                    },
                    atMillis = capture.capturedAtMillis,
                    updatedMillis = capture.capturedAtMillis,
                    deleted = capture.deletedAt != null,
                    extraJson = JSONObject()
                        .put("format", capture.format)
                        .put("topic", capture.topicName)
                        .put("lane", capture.categoryId)
                        .put("tags", capture.tagsJson)
                        .toString()
                )
            }

            notes + captures
        }

    /**
     * Copies the phone's writing to the account. Returns how many pages were
     * sent; [AppPreferences] keeps the timestamp and the count for the row.
     */
    suspend fun backupNow(context: Context, accessToken: String): Result<Int> {
        val rows = snapshot(context)
        return PersonalBackupApi.push(accessToken, rows).onSuccess { count ->
            AppPreferences.setAccountBackupLastAtMillis(context, System.currentTimeMillis())
            AppPreferences.setAccountBackupLastCount(context, count)
        }
    }

    /**
     * The quiet path: a save already happened, and this copies it in the
     * background when the member asked for it. Never throws, never blocks the
     * frame — a backup that fails is not allowed to interrupt writing.
     */
    fun requestQuietBackup(context: Context) {
        if (!AppPreferences.isAccountBackupEnabled(context)) return
        val token = OnlineAccount.state.session?.accessToken ?: return
        val app = context.applicationContext
        scope.launch { runCatching { backupNow(app, token) } }
    }

    /**
     * Brings back the writing this phone does NOT have.
     *
     * Only missing pages are written: a live local page always wins, because a
     * restore must never overwrite what the member has been writing since the
     * backup (its text here is the plain projection, and replacing a document
     * with its own preview would lose every photo and voice note in it).
     */
    suspend fun restore(context: Context, accessToken: String): Result<AccountRestoreReport> =
        withContext(Dispatchers.IO) {
            PersonalBackupApi.pull(accessToken).mapCatching { rows ->
                val db = CurioDatabase.getInstance(context)
                var restored = 0
                rows.filter { it.kind == PersonalBackupApi.KIND_NOTE && !it.deleted }
                    .forEach { row ->
                        if (db.personalDao().note(row.localId) == null) {
                            val extra = runCatching { JSONObject(row.extraJson) }.getOrNull()
                            db.personalDao().upsertNote(
                                PersonalNoteEntity(
                                    id = row.localId,
                                    title = row.title,
                                    bodyJson = PersonalDocCodec.encode(
                                        PersonalDoc(
                                            blocks = listOf(
                                                PersonalBlock(
                                                    id = UUID.randomUUID().toString(),
                                                    text = row.body
                                                )
                                            )
                                        )
                                    ),
                                    preview = row.body.take(160),
                                    dateMillis = row.atMillis,
                                    mood = extra?.optString("mood").orEmpty(),
                                    kind = extra?.optString("page")
                                        ?.takeIf { it.isNotBlank() }
                                        ?: PAGE_KIND_JOURNAL,
                                    createdAtMillis = row.atMillis,
                                    updatedAtMillis = row.updatedMillis
                                )
                            )
                            restored++
                        }
                    }
                AccountRestoreReport(
                    notesRestored = restored,
                    capturesHeld = rows.count {
                        it.kind == PersonalBackupApi.KIND_CAPTURE && !it.deleted
                    }
                )
            }
        }
}
