package com.curio.app.data.supabase

import android.content.Context
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * v523 — WHAT HAPPENED SINCE YOU LAST LOOKED.
 *
 * The member: *"add better like and comment notifiactions friend requeend and all
 * and a notification hub like instagram"*. A hub is not a new table: everything it
 * lists already exists on the server and is already readable by the member it
 * concerns — a like is a `community_reactions` row on one of MY cards, a comment is
 * a `community_comments` row on one of them, and a friend request is a
 * `friend_requests` row addressed to me. So this asks those three and merges them
 * into one list ordered by time. **No schema change, nothing to paste.**
 *
 * The reads are bounded and shaped for a notification list, never a wall:
 *
 *  - my newest [LIMIT] cards, for their ids and their subjects;
 *  - likes on those cards, newest first, my own excluded (liking my own post is
 *    not news);
 *  - comments on those cards, newest first, my own excluded for the same reason;
 *  - incoming friend requests, which the social API already answers with the
 *    requester resolved.
 *
 * One request resolves every actor's name and portrait at the end, so a row shows
 * a person rather than a uuid even after a rename or an avatar change.
 */
internal data class SocialActivity(
    /** Unique per row: the reaction/comment/request id it came from. */
    val id: String,
    val kind: SocialActivityKind,
    val atMillis: Long,
    /** The person who did it, when they can still be read. */
    val actor: CurioPerson?,
    /** What it was about — a card's topic, or "your post". */
    val subject: String,
    /** The words to show: a comment's body, or the short verb line. */
    val text: String,
    /** The card it happened on ("" for a friend request). */
    val cardId: String,
    /** For a friend request: the id the accept/decline call needs. */
    val requestId: String = ""
) {
    /** A name that never renders empty, even for a member who is no longer readable. */
    val actorLabel: String get() = actor?.label?.takeIf { it.isNotBlank() } ?: "Someone"
}

/** The three kinds of thing a hub row can be. */
internal enum class SocialActivityKind { LIKE, COMMENT, FRIEND_REQUEST }

internal object SocialActivityApi {

    private const val CARDS = "/rest/v1/community_cards"
    private const val REACTIONS = "/rest/v1/community_reactions"
    private const val COMMENTS = "/rest/v1/community_comments"

    /** How many of each kind are read. A hub is a glance, not an archive. */
    private const val LIMIT = 40

    /**
     * Everything waiting in the hub, newest first. A failure is a failure — an
     * empty list means "nothing happened", which is a real and different answer.
     */
    suspend fun feed(
        accessToken: String,
        myUserId: String
    ): Result<List<SocialActivity>> = withContext(Dispatchers.IO) {
        runCatching {
            val cards = myCards(accessToken, myUserId)
            val ids = cards.keys.toList()
            val rows = ArrayList<SocialActivity>()
            if (ids.isNotEmpty()) {
                val inList = ids.joinToString(",")
                rows += likes(accessToken, myUserId, inList, cards)
                rows += comments(accessToken, myUserId, inList, cards)
            }
            rows += requests(accessToken, myUserId)
            val actors = rows.mapNotNull { it.actor?.userId }.toSet()
            val people = if (actors.isEmpty()) {
                emptyMap()
            } else {
                SocialApi.people(accessToken, actors).getOrDefault(emptyMap())
            }
            rows
                .map { row ->
                    if (row.actor == null) row else row.copy(actor = people[row.actor.userId] ?: row.actor)
                }
                .sortedByDescending { it.atMillis }
                .take(LIMIT * 2)
        }
    }

    /** My newest cards: id → the subject a hub row names ("your post about X"). */
    private fun myCards(accessToken: String, myUserId: String): Map<String, String> {
        val path = "$CARDS?select=id,kind,topic_name,fact_text,caption,created_at" +
            "&owner=eq.$myUserId&order=created_at.desc&limit=$LIMIT"
        val request = SupabaseClient.requestBuilder(path, accessToken).get().build()
        val body = SupabaseClient.executeBody(request)
        return runCatching {
            val root = org.json.JSONArray(body)
            buildMap {
                for (index in 0 until root.length()) {
                    val row = root.optJSONObject(index) ?: continue
                    val id = row.optString("id")
                    if (id.isBlank()) continue
                    put(id, subjectOf(row))
                }
            }
        }.getOrDefault(emptyMap())
    }

    /** A card's own words, trimmed to something a notification can wear. */
    private fun subjectOf(card: JSONObject): String {
        val topic = card.optString("topic_name").trim()
        if (topic.isNotBlank()) return topic
        val words = listOf(card.optString("caption"), card.optString("fact_text"))
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
            .trim()
            .replace(Regex("\\s+"), " ")
        return words.take(42).let { if (words.length > 42) "$it\u2026" else it }
    }

    /** Likes on my cards, mine excluded. */
    private fun likes(
        accessToken: String,
        myUserId: String,
        inList: String,
        cards: Map<String, String>
    ): List<SocialActivity> {
        val path = "$REACTIONS?select=card_id,user_id,created_at" +
            "&card_id=in.($inList)&kind=eq.like&user_id=neq.$myUserId" +
            "&order=created_at.desc&limit=$LIMIT"
        val request = SupabaseClient.requestBuilder(path, accessToken).get().build()
        val body = SupabaseClient.executeBody(request)
        return runCatching {
            val root = org.json.JSONArray(body)
            (0 until root.length()).mapNotNull { index ->
                val row = root.optJSONObject(index) ?: return@mapNotNull null
                val cardId = row.optString("card_id")
                SocialActivity(
                    id = "like:" + cardId + ":" + row.optString("user_id"),
                    kind = SocialActivityKind.LIKE,
                    atMillis = stamp(row.optString("created_at")),
                    actor = null,
                    subject = cards[cardId].orEmpty(),
                    text = "liked your post",
                    cardId = cardId
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Comments on my cards, mine excluded. */
    private fun comments(
        accessToken: String,
        myUserId: String,
        inList: String,
        cards: Map<String, String>
    ): List<SocialActivity> {
        val path = "$COMMENTS?select=id,card_id,author,body,created_at" +
            "&card_id=in.($inList)&author=neq.$myUserId" +
            "&order=created_at.desc&limit=$LIMIT"
        val request = SupabaseClient.requestBuilder(path, accessToken).get().build()
        val body = SupabaseClient.executeBody(request)
        return runCatching {
            val root = org.json.JSONArray(body)
            (0 until root.length()).mapNotNull { index ->
                val row = root.optJSONObject(index) ?: return@mapNotNull null
                val cardId = row.optString("card_id")
                val words = row.optString("body").trim().replace(Regex("\\s+"), " ")
                SocialActivity(
                    id = "comment:" + row.optString("id"),
                    kind = SocialActivityKind.COMMENT,
                    atMillis = stamp(row.optString("created_at")),
                    actor = null,
                    subject = cards[cardId].orEmpty(),
                    // The comment itself is the notification: it is the one row a
                    // member wants to READ in the list.
                    text = words.take(140).let { if (words.length > 140) "$it\u2026" else it },
                    cardId = cardId
                )
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Incoming friend requests, already resolved by the social API.
     *
     * `suspend` because [SocialApi.requests] is: it is the one call in this file
     * that goes through the shared social client instead of a raw PostgREST read,
     * so it has to be awaited like any other suspend call. It is only reached from
     * [feed], which already runs on [Dispatchers.IO].
     */
    private suspend fun requests(accessToken: String, myUserId: String): List<SocialActivity> =
        SocialApi.requests(accessToken, myUserId)
            .getOrDefault(emptyList())
            .filter { it.incoming }
            .map { request ->
                SocialActivity(
                    id = "request:" + request.id,
                    kind = SocialActivityKind.FRIEND_REQUEST,
                    atMillis = request.createdAtMillis,
                    actor = request.person,
                    subject = "",
                    text = "asked to be your friend",
                    cardId = "",
                    requestId = request.id
                )
            }

    /** A PostgREST timestamp, as millis. Never throws: a bad row sorts last. */
    private fun stamp(iso: String): Long =
        runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrDefault(0L)
}

/**
 * WHEN THE HUB WAS LAST OPENED (v523).
 *
 * The bell carries a dot while anything in the list is newer than this. It lives
 * on the phone rather than on the server on purpose: it is one member's read
 * position on one device, and a second device is a second glance. The stored value
 * is a millisecond stamp, so a row is unread by comparison rather than by a row id
 * that could be pruned.
 */
internal object SocialActivitySeen {

    private const val PREFS = "curio_social_activity"
    private const val KEY = "activity_seen_at"

    fun seenAt(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY, 0L)

    fun markSeen(context: Context, atMillis: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY, atMillis)
            .apply()
    }
}
