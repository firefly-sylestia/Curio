package com.curio.app.data.supabase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

/**
 * One page as it travels to the account: the member's TEXT, plus the few facts
 * that put it back where it belongs.
 *
 * Deliberately not the whole entity: a backup is the words. Photos, audio and
 * the catalog are the phone's business, and a row that tried to carry them
 * would be a download of the whole library rather than a backup of a diary.
 */
data class PersonalBackupRow(
    /** [PersonalBackupApi.KIND_NOTE] (personal_notes) or [PersonalBackupApi.KIND_CAPTURE]. */
    val kind: String,
    /** The Room id — the row's identity on every device. */
    val localId: String,
    val title: String,
    val body: String,
    /** note: its day; capture: when it was captured. */
    val atMillis: Long,
    /** The device's own stamp: the newer copy wins a restore. */
    val updatedMillis: Long,
    /** A page deleted on the phone must not return from the cloud. */
    val deleted: Boolean,
    /** mood, page kind, topic, format, tags — a flat object, never the document. */
    val extraJson: String = "{}"
)

/**
 * The account's copy of the member's own writing (`public.personal_backups`).
 *
 * Every rule is enforced in `supabase/schema.sql` §7: one account's rows are
 * the only rows its token can see or write, and the primary key is
 * `(owner_id, kind, local_id)`, so a push is an UPSERT rather than a second
 * copy of the same page. This layer never assumes the client is the guard.
 */
object PersonalBackupApi {

    const val KIND_NOTE = "note"
    const val KIND_CAPTURE = "capture"
    const val KIND_CABINET = "cabinet"
    const val KIND_QUESTS = "quests"
    const val KIND_PROGRESS = "progress"
    const val KIND_SETTINGS = "settings"

    private const val TABLE = "/rest/v1/personal_backups"
    private const val COLUMNS =
        "kind,local_id,title,body,at_millis,updated_millis,deleted,extra"

    /** Rows per request: a POST body stays small enough to fail cheaply. */
    private const val CHUNK = 200

    /** How many rows one restore reads — more than any phone will hold. */
    private const val PAGE = 5000

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Upserts [rows] into the account. Returns how many were sent.
     *
     * `resolution=merge-duplicates` is what makes a second backup of the same
     * day an UPDATE instead of a duplicate-key refusal, so backing up twice in
     * a row is a no-op rather than an error the member has to read.
     */
    suspend fun push(accessToken: String, rows: List<PersonalBackupRow>): Result<Int> =
        withContext(Dispatchers.IO) {
            mapped {
                if (rows.isEmpty()) return@mapped 0
                val owner = SupabaseClient.userIdFromAccessToken(accessToken)
                var written = 0
                rows.chunked(CHUNK).forEach { chunk ->
                    val payload = JSONArray()
                    chunk.forEach { row ->
                        payload.put(
                            JSONObject()
                                .put("owner_id", owner)
                                .put("kind", row.kind)
                                .put("local_id", row.localId)
                                .put("title", row.title)
                                .put("body", row.body)
                                .put("at_millis", row.atMillis)
                                .put("updated_millis", row.updatedMillis)
                                .put("deleted", row.deleted)
                                .put("extra", JSONObject(row.extraJson.ifBlank { "{}" }))
                        )
                    }
                    val request = SupabaseClient.requestBuilder(TABLE, accessToken)
                        .header("Prefer", "resolution=merge-duplicates,return=minimal")
                        .post(payload.toString().toRequestBody(jsonMediaType))
                        .build()
                    SupabaseClient.executeBody(request)
                    written += chunk.size
                }
                written
            }
        }

    /** Everything the account holds, oldest change first. */
    suspend fun pull(accessToken: String): Result<List<PersonalBackupRow>> =
        withContext(Dispatchers.IO) {
            mapped {
                val path = "$TABLE?select=$COLUMNS&order=updated_millis.asc&limit=$PAGE"
                val request = SupabaseClient.requestBuilder(path, accessToken).get().build()
                val array = JSONArray(SupabaseClient.executeBody(request))
                (0 until array.length()).map { index ->
                    val row = array.getJSONObject(index)
                    PersonalBackupRow(
                        kind = row.optString("kind"),
                        localId = row.optString("local_id"),
                        title = row.optString("title"),
                        body = row.optString("body"),
                        atMillis = row.optLong("at_millis"),
                        updatedMillis = row.optLong("updated_millis"),
                        deleted = row.optBoolean("deleted"),
                        extraJson = row.optJSONObject("extra")?.toString() ?: "{}"
                    )
                }
            }
        }

    /** The sentences a failed backup is allowed to show a member. */
    private fun <T> mapped(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: Throwable) {
        Result.failure(error)
    }
}
