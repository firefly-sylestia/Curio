package com.curio.app.features.community

/**
 * v523 — A POST THAT WAS ALREADY POSTED IS NOT POSTED AGAIN.
 *
 * The member: *"add double post detetction so user dont post it 2 times by
 * mistake"*. The composer already disables its button while a post is in flight
 * (`posting`), which stops a double TAP. It does not stop the two ways a
 * duplicate actually happens on a phone:
 *
 *  1. the first post lands, the screen closes, and the member — unsure whether it
 *     worked, because the wall is a scroll away — writes and sends the same thing
 *     again;
 *  2. a flaky connection answers slowly, the button comes back, and the second
 *     press sends a second copy.
 *
 * So the guard is CONTENT-based, not tap-based: the same words, the same kind, the
 * same topic and the same picture may not go up twice inside [WINDOW_MS]. Anything
 * that differs at all — a word, the topic, the picture — is a different post and is
 * allowed, because posting a similar line twice is a choice a member may make.
 *
 * The record is for THIS PROCESS only, on purpose: it is a mistake guard, not a
 * moderation rule, and it must never survive a restart to refuse a post the member
 * really wants to make.
 */
internal object SocialPostGuard {

    /** How long one identical post is remembered. Long enough to catch a retry. */
    private const val WINDOW_MS = 3 * 60 * 1000L

    /** At most this many recent posts are remembered (a busy session is bounded). */
    private const val CAP = 12

    private val recent = ArrayDeque<Pair<String, Long>>()

    /**
     * Whether this post may go up. A `false` answer means the SAME post was sent
     * within [WINDOW_MS], and the composer says so instead of posting it twice.
     */
    @Synchronized
    fun claim(kind: String, topic: String, text: String, caption: String, svg: String): Boolean {
        val now = System.currentTimeMillis()
        while (recent.isNotEmpty() && now - recent.first().second > WINDOW_MS) recent.removeFirst()
        val key = key(kind, topic, text, caption, svg)
        if (recent.any { it.first == key }) return false
        recent.addLast(key to now)
        while (recent.size > CAP) recent.removeFirst()
        return true
    }

    /**
     * The identity of a post: its kind, its topic, its words and its picture. The
     * picture is compared by LENGTH and head rather than whole, because a traced
     * document is up to three million characters and this runs on the click.
     */
    private fun key(kind: String, topic: String, text: String, caption: String, svg: String): String =
        listOf(
            kind.trim(),
            topic.trim().lowercase(),
            text.trim(),
            caption.trim(),
            svg.length.toString(),
            svg.take(64)
        ).joinToString("|")
}
