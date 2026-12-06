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
import java.util.concurrent.TimeUnit

/** What one restore brought back. */
data class AccountRestoreReport(
    /** Journal days, book notes and reviews written back onto this phone. */
    val notesRestored: Int,
    /** Captures the account holds (their files stay where they were made). */
    val capturesHeld: Int,
    /** Captures written back onto this phone. */
    val capturesRestored: Int = 0,
    /** Cabinet, quests, progress or settings groups written back. */
    val groupsRestored: Int = 0
)

/**
 * WHAT A CLOUD BACKUP MAY CARRY (v522).
 *
 * Six independent groups, so the member can copy the Cabinet without their
 * settings, or their writing without the pet. Every group is TEXT or plain
 * numbers: a photo stays a reference to a file on the phone, never image bytes.
 */
enum class BackupCategory(val id: String, val label: String, val detail: String) {
    WRITING("writing", "Journal and notes", "Journal days, book notes and chapter reviews"),
    CAPTURES("captures", "Captures", "Saved entries, session notes and their metadata"),
    CABINET("cabinet", "Cabinet", "Folders, saved topics and shelves"),
    QUESTS("quests", "Quests and level", "Missions, XP, streak and badges"),
    PROGRESS("progress", "Progress and memories", "Passport, pet, recall, capsules and reader marks"),
    SETTINGS("settings", "Settings", "Appearance, audio and app preferences");

    companion object {
        val all: Set<String> = entries.map { it.id }.toSet()

        fun byId(id: String): BackupCategory? = entries.firstOrNull { it.id == id }
    }
}

/**
 * v520, widened in v522: THE ACCOUNT'S COPY OF THE MEMBER'S DATA.
 *
 * The file backup ([CurioBackupManager]) is the complete archive, images and
 * audio included, and needs a folder the member picks. This is the other half:
 * a copy that follows the ACCOUNT, so a lost phone is not a lost diary, a lost
 * Cabinet or a lost level.
 *
 * What travels:
 * - `personal_notes` with their full [PersonalDoc] (photo blocks keep their
 *   reference; the image file itself does not travel);
 * - `captures` with their format JSON (the same rule for pictures and audio);
 * - the Cabinet, quests/level, progress and settings as typed preferences.
 *
 * What does not: image and audio bytes, the topic catalog, downloaded books.
 *
 * The switch is the member's (`AppPreferences.isAccountBackupEnabled`) and it
 * is OFF until they turn it on: nothing leaves the phone because of a default.
 */
object PersonalBackup {

    /** The app-lifetime scope an automatic backup runs on. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One automatic copy a day is enough for data that changes by hand. */
    private const val DAILY_GAP_MS = 24L * 60L * 60L * 1000L

    /**
     * A complete text snapshot of the selected groups.
     *
     * Notes and captures are one row each, so a restore can skip a page the
     * phone already has. The four preference groups are one row each, holding
     * the typed values of that group.
     */
    suspend fun snapshot(
        context: Context,
        categories: Set<String> = BackupCategory.all
    ): List<PersonalBackupRow> = withContext(Dispatchers.IO) {
        val db = CurioDatabase.getInstance(context)
        val rows = mutableListOf<PersonalBackupRow>()

        if (BackupCategory.WRITING.id in categories) {
            db.personalDao().personalPagesForBackup().forEach { note ->
                rows += PersonalBackupRow(
                    kind = PersonalBackupApi.KIND_NOTE,
                    localId = note.id,
                    title = note.title,
                    // The preview is the readable projection; the full document
                    // rides in `extra` so photo positions and captions survive.
                    body = note.preview.ifBlank { note.title },
                    atMillis = note.dateMillis,
                    updatedMillis = maxOf(note.updatedAtMillis, note.createdAtMillis),
                    deleted = note.deletedAt != null,
                    extraJson = JSONObject()
                        .put("doc", note.bodyJson)
                        .put("page", note.kind)
                        .put("mood", note.mood)
                        .put("book", note.bookId ?: "")
                        .put("chapter", note.chapterIndex ?: 0)
                        .put("chapterTitle", note.chapterTitle)
                        .put("topicId", note.topicId)
                        .put("topic", note.topicName)
                        .put("lane", note.categoryId)
                        .put("accent", note.accentArgb)
                        .toString()
                )
            }
        }

        if (BackupCategory.CAPTURES.id in categories) {
            db.captureDao().capturesForBackup().forEach { capture ->
                rows += PersonalBackupRow(
                    kind = PersonalBackupApi.KIND_CAPTURE,
                    localId = capture.id,
                    title = capture.title ?: capture.topicName,
                    body = capture.topicName,
                    atMillis = capture.capturedAtMillis,
                    updatedMillis = capture.capturedAtMillis,
                    deleted = capture.deletedAt != null,
                    extraJson = JSONObject()
                        .put("topicId", capture.topicId)
                        .put("subtype", capture.topicSubtype)
                        .put("teaser", capture.topicTeaser)
                        .put("format", capture.format)
                        .put("formatData", capture.formatDataJson)
                        .put("tags", capture.tagsJson)
                        .put("legacy", capture.isLegacy)
                        .put("sessionTime", capture.sessionTimeMillis)
                        .put("sessionNote", capture.sessionNote ?: "")
                        .put("screenshots", capture.sessionScreenshotsJson)
                        .put("pageCount", capture.pageCount ?: 0)
                        .put("episodeCount", capture.episodeCount ?: 0)
                        .put("topic", capture.topicName)
                        .put("lane", capture.categoryId)
                        .toString()
                )
            }
        }

        if (BackupCategory.CABINET.id in categories) {
            rows += groupRow(
                kind = PersonalBackupApi.KIND_CABINET,
                body = BackupPrefs.appPrefs(context) { it.startsWith("cabinet_") }
            )
        }
        if (BackupCategory.QUESTS.id in categories) {
            rows += groupRow(
                kind = PersonalBackupApi.KIND_QUESTS,
                body = BackupPrefs.snapshotFiles(
                    context,
                    listOf("curio_quests", "curio_streak")
                )
            )
        }
        if (BackupCategory.PROGRESS.id in categories) {
            rows += groupRow(
                kind = PersonalBackupApi.KIND_PROGRESS,
                body = BackupPrefs.snapshotFiles(
                    context,
                    listOf(
                        "curio_passport",
                        "curio_pet",
                        "curio_recall",
                        "curio_time_capsules",
                        "curio_reader_margin",
                        // Explore sessions, done topics and saved capture drafts.
                        "curio_prefs"
                    )
                )
            )
        }
        if (BackupCategory.SETTINGS.id in categories) {
            rows += groupRow(
                kind = PersonalBackupApi.KIND_SETTINGS,
                body = BackupPrefs.appPrefs(context, BackupPrefs::isSettingKey)
            )
        }
        rows
    }

    private fun groupRow(kind: String, body: String) = PersonalBackupRow(
        kind = kind,
        localId = kind,
        title = kind,
        body = body,
        atMillis = System.currentTimeMillis(),
        updatedMillis = System.currentTimeMillis(),
        deleted = false,
        extraJson = "{}"
    )

    /**
     * Copies the phone's selected groups to the account. Returns how many rows
     * were sent; [AppPreferences] keeps the timestamp and the count for the row.
     */
    suspend fun backupNow(
        context: Context,
        accessToken: String,
        categories: Set<String> = AppPreferences.backupCategories(context)
    ): Result<Int> {
        val rows = snapshot(context, categories)
        return PersonalBackupApi.push(accessToken, rows).onSuccess { count ->
            AppPreferences.setAccountBackupLastAtMillis(context, System.currentTimeMillis())
            AppPreferences.setAccountBackupLastCount(context, count)
        }
    }

    /**
     * The quiet path: a save already happened, and this copies it in the
     * background when the member asked for it. Never throws, never blocks the
     * frame: a backup that fails is not allowed to interrupt writing.
     */
    fun requestQuietBackup(context: Context) {
        if (!AppPreferences.isAccountBackupEnabled(context)) return
        val token = OnlineAccount.state.session?.accessToken ?: return
        val app = context.applicationContext
        val categories = AppPreferences.backupCategories(app)
        scope.launch { runCatching { backupNow(app, token, categories) } }
    }

    /**
     * The once-a-day path for data that changes outside the writing page:
     * the Cabinet, quests and settings. Cheap when nothing is due.
     */
    fun requestDailyBackup(context: Context) {
        if (!AppPreferences.isAccountBackupEnabled(context)) return
        val app = context.applicationContext
        val last = AppPreferences.getAccountBackupLastAtMillis(app)
        if (last > 0L && System.currentTimeMillis() - last < DAILY_GAP_MS) return
        val token = OnlineAccount.state.session?.accessToken ?: return
        val categories = AppPreferences.backupCategories(app)
        scope.launch { runCatching { backupNow(app, token, categories) } }
    }

    suspend fun restore(
        context: Context,
        accessToken: String,
        categories: Set<String> = AppPreferences.backupCategories(context)
    ): Result<AccountRestoreReport> = withContext(Dispatchers.IO) {
        PersonalBackupApi.pull(accessToken).mapCatching { rows ->
            applyRows(context, rows, categories)
        }
    }

    /**
     * Brings back the selected groups. A page or capture this phone already
     * has is left untouched: a restore must never overwrite what the member
     * has been writing since the backup. Preference groups merge key by key.
     */
    suspend fun applyRows(
        context: Context,
        rows: List<PersonalBackupRow>,
        categories: Set<String>
    ): AccountRestoreReport = withContext(Dispatchers.IO) {
        val db = CurioDatabase.getInstance(context)
        var notesRestored = 0
        var capturesRestored = 0
        var groupsRestored = 0

        if (BackupCategory.WRITING.id in categories) {
            rows.filter { it.kind == PersonalBackupApi.KIND_NOTE && !it.deleted }
                .forEach { row ->
                    if (db.personalDao().note(row.localId) == null) {
                        val extra = runCatching { JSONObject(row.extraJson) }.getOrNull()
                        val storedDoc = extra?.optString("doc").orEmpty()
                        val doc = runCatching { PersonalDocCodec.decode(storedDoc) }
                            .getOrNull()
                            ?.takeIf { storedDoc.isNotBlank() }
                        val bodyJson = if (doc != null) {
                            storedDoc
                        } else {
                            PersonalDocCodec.encode(
                                PersonalDoc(
                                    blocks = listOf(
                                        PersonalBlock(
                                            id = UUID.randomUUID().toString(),
                                            text = row.body
                                        )
                                    )
                                )
                            )
                        }
                        db.personalDao().upsertNote(
                            PersonalNoteEntity(
                                id = row.localId,
                                title = row.title,
                                bodyJson = bodyJson,
                                preview = row.body.take(160),
                                dateMillis = row.atMillis,
                                mood = extra?.optString("mood").orEmpty(),
                                kind = extra?.optString("page")
                                    ?.takeIf { it.isNotBlank() }
                                    ?: PAGE_KIND_JOURNAL,
                                createdAtMillis = row.atMillis,
                                updatedAtMillis = row.updatedMillis,
                                bookId = extra?.optString("book")?.takeIf { it.isNotBlank() },
                                chapterIndex = extra?.optInt("chapter", 0)?.takeIf { it > 0 },
                                chapterTitle = extra?.optString("chapterTitle").orEmpty(),
                                topicId = extra?.optString("topicId").orEmpty(),
                                topicName = extra?.optString("topic").orEmpty(),
                                categoryId = extra?.optString("lane").orEmpty(),
                                accentArgb = extra?.optInt("accent", 0) ?: 0
                            )
                        )
                        notesRestored++
                    }
                }
        }

        if (BackupCategory.CAPTURES.id in categories) {
            rows.filter { it.kind == PersonalBackupApi.KIND_CAPTURE && !it.deleted }
                .forEach { row ->
                    if (db.captureDao().getById(row.localId) == null) {
                        val extra = runCatching { JSONObject(row.extraJson) }.getOrNull()
                        val format = runCatching {
                            CaptureFormat.valueOf(extra?.optString("format").orEmpty())
                        }.getOrDefault(CaptureFormat.Marginalia)
                        db.captureDao().insert(
                            CaptureEntity(
                                id = row.localId,
                                topicId = extra?.optString("topicId").orEmpty(),
                                categoryId = extra?.optString("lane").orEmpty(),
                                topicName = extra?.optString("topic").orEmpty()
                                    .ifBlank { row.title },
                                topicSubtype = extra?.optString("subtype").orEmpty(),
                                topicTeaser = extra?.optString("teaser").orEmpty(),
                                format = format.name,
                                capturedAtMillis = row.atMillis,
                                title = row.title.takeIf { it.isNotBlank() },
                                formatDataJson = extra?.optString("formatData").orEmpty()
                                    .ifBlank { "{}" },
                                tagsJson = extra?.optString("tags").orEmpty()
                                    .ifBlank { "[]" },
                                isLegacy = extra?.optBoolean("legacy") ?: false,
                                sessionTimeMillis = extra?.optLong("sessionTime") ?: 0L,
                                sessionNote = extra?.optString("sessionNote")
                                    ?.takeIf { it.isNotBlank() },
                                pageCount = extra?.optInt("pageCount", 0)?.takeIf { it > 0 },
                                episodeCount = extra?.optInt("episodeCount", 0)?.takeIf { it > 0 },
                                sessionScreenshotsJson = extra?.optString("screenshots")
                                    .orEmpty()
                                    .ifBlank { "[]" }
                            )
                        )
                        capturesRestored++
                    }
                }
        }

        val groupKinds = mapOf(
            PersonalBackupApi.KIND_CABINET to BackupCategory.CABINET.id,
            PersonalBackupApi.KIND_QUESTS to BackupCategory.QUESTS.id,
            PersonalBackupApi.KIND_PROGRESS to BackupCategory.PROGRESS.id,
            PersonalBackupApi.KIND_SETTINGS to BackupCategory.SETTINGS.id
        )
        rows.filter { it.kind in groupKinds && it.body.isNotBlank() }
            .forEach { row ->
                if (groupKinds[row.kind] in categories) {
                    groupsRestored += BackupPrefs.restore(context, row.body)
                }
            }

        if (groupsRestored > 0) {
            // A preference group changed under the running app: re-seed the
            // in-memory state that was loaded at launch, or the restored theme
            // and quests would only appear after the next cold start.
            AppPreferences.initThemeMode(context)
            AppPreferences.initHomeRows(context)
            CurioQuests.seed(context)
        }

        AccountRestoreReport(
            notesRestored = notesRestored,
            capturesHeld = rows.count {
                it.kind == PersonalBackupApi.KIND_CAPTURE && !it.deleted
            },
            capturesRestored = capturesRestored,
            groupsRestored = groupsRestored
        )
    }
}
