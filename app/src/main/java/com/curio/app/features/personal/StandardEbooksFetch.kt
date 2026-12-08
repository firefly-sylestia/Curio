package com.curio.app.features.personal

import java.net.URLEncoder

/**
 * v426 — STANDARD EBOOKS, THE PUBLIC-DOMAIN DOOR (keyless).
 *
 * A classic is the one kind of book whose cover, blurb and author are all
 * published for free by somebody who wants them read: Standard Ebooks rebuilds
 * public-domain literature as properly typeset ebooks and publishes a cover for
 * every one of them, plus a one-line summary and a real blurb.
 *
 * ── WHY IT IS WORTH A DOOR OF ITS OWN ───────────────────────────────────
 *
 * The books sources Curio already had answer for a MODERN book well and for a
 * classic badly. Open Library's title-cover endpoint serves a 1×1 GIF for a
 * great many of them (which is the placeholder the cover cache has to test
 * against), and iTunes' ebook search is a shop: a nineteenth-century novel is
 * very often not in it at all. So *Middlemarch*, *The Odyssey* or *Moby-Dick*
 * could sit on a shelf with a blank plate while a finished cover existed — with
 * a summary and a blurb beside it.
 *
 * ── v523 — THE FEED IS NOT PUBLIC ANY MORE, THE CATALOGUE IS ────────────
 *
 * This door used to read `/feeds/opds/all`, an Atom OPDS feed. That feed now
 * **answers 401**: Standard Ebooks made its OPDS feeds a Patrons Circle benefit
 * (HTTP Basic, a member's own email as the username, an empty password), so the
 * door had quietly stopped answering for every member of the app — nothing was
 * wrong with the code, the catalogue had moved behind a login.
 *
 * Their **website** is open to everybody, and it is what this reads now:
 *
 *  - `/ebooks?query=<words>&per-page=<n>` lists the matching books as
 *    `<li typeof="schema:Book" about="/ebooks/<author>/<slug>">`, each carrying
 *    the title and the author as `<span property="schema:name">` and the cover as
 *    a real `<img src="/images/covers/<file>/<hash>/cover@2x.jpg">`.
 *  - `/ebooks/<author>/<slug>` carries the blurb in its own `<meta
 *    name="description">`, prefixed with the download line
 *    ("Free epub ebook download of the Standard Ebooks edition of <Title>: …"),
 *    which is stripped so the sheet reads the book's words rather than the shop's.
 *
 * Verified against the live site while this was written: the search page returned
 * a Dickens list with covers, and the book page's meta description held the blurb.
 * The matching rule below is unchanged and stays strict for the same reason: a
 * full-text search will happily answer a query about one book with four others.
 *
 * The EPUB the site offers is a genuine next step for this shelf (a classic that
 * arrives with its own file), and it is deliberately NOT taken here: adopting a
 * file onto a row changes what the row IS, and that is a decision for the member
 * rather than a side effect of a cover lookup.
 */
internal object StandardEbooksFetch {

    /** What the door found for a title: exactly the fields a shelf row wears. */
    internal data class Entry(
        val title: String,
        val author: String,
        /** A real cover URL (Standard Ebooks' own artwork), or "" if the page had none. */
        val coverUrl: String,
        /** The book's own blurb, already plain text (or "" when the page has none). */
        val description: String
    )

    private const val SITE = "https://standardebooks.org"

    /** The catalogue's own search page. `query` and `per-page` are both honoured. */
    private const val SEARCH = "$SITE/ebooks"

    /** One request per lookup, so the page is asked for as many rows as it offers. */
    private const val ROWS = 24

    /** The download line the book page's description meta starts with. */
    private const val DESCRIPTION_PREFIX =
        "Free epub ebook download of the Standard Ebooks edition of "

    /**
     * The classic matching [title] (with [author] as a tie breaker when the
     * caller has one), or null when the catalogue has nothing that really is this
     * book — an unreachable site, a blank answer, or a title no row matches.
     *
     * Null (rather than an empty Entry) is the honest answer for every one of
     * those: a caller cascading through providers must be able to keep going.
     */
    internal fun find(title: String, author: String?): Entry? {
        val wanted = title.trim()
        if (wanted.length < 2) return null
        val page = httpGet("$SEARCH?query=${encode(wanted)}&per-page=$ROWS") ?: return null
        val wantedKey = key(wanted)
        val wantedAuthor = author?.trim().orEmpty()
        var fallback: Pair<String, Entry>? = null
        for (block in rows(page)) {
            val path = PATH.find(block)?.groupValues?.get(1) ?: continue
            val foundTitle = unescape(titleOf(block)).trim()
            if (foundTitle.isBlank()) continue
            val entry = Entry(
                title = foundTitle,
                author = unescape(authorOf(block)).trim(),
                coverUrl = coverOf(block, path),
                description = ""
            )
            val foundKey = key(entry.title)
            val titleFits = foundKey == wantedKey || acceptable(wantedKey, foundKey)
            if (!titleFits) continue
            // An exact title with nobody to compare against is a match; when the
            // caller HAS an author, a title-only match is kept as the fallback
            // rather than returned, so a same-title-different-author row does not
            // win by being first in the list.
            val authorFits = wantedAuthor.isEmpty() || entry.author.isBlank() ||
                entry.author.contains(wantedAuthor, ignoreCase = true) ||
                wantedAuthor.contains(entry.author, ignoreCase = true)
            if (foundKey == wantedKey && authorFits) return withBlurb(entry, path)
            if (fallback == null) fallback = path to entry
        }
        // A fallback costs one more request (its own page, for the blurb), so it is
        // read only after the whole list has been walked.
        return fallback?.let { (path, entry) -> withBlurb(entry, path) }
    }

    // ── The catalogue page, read for the three things a row wears ───────────

    /** Every book row of the search page, in the order it was served. */
    private fun rows(page: String): List<String> =
        Regex("<li\\s[^>]*typeof=\"schema:Book\"[^>]*>(.*?)</li>", RegexOption.DOT_MATCHES_ALL)
            .findAll(page)
            .map { it.value }
            .toList()

    /** The book's own path (`/ebooks/<author>/<slug>`), which is also its page. */
    private val PATH = Regex("about=\"(/ebooks/[^\"]+)\"")

    /** A `schema:name` span — the title when read off the row, the author inside it. */
    private val SCHEMA_NAME =
        Regex("<span\\s[^>]*property=\"schema:name\"[^>]*>(.*?)</span>", RegexOption.DOT_MATCHES_ALL)

    /** The row's title: the FIRST `schema:name` in it (the author's is inside `<p class="author">`). */
    private fun titleOf(block: String): String =
        SCHEMA_NAME.find(block)?.groupValues?.get(1).orEmpty()

    /** The row's author: the `schema:name` inside its `<p class="author">`. */
    private fun authorOf(block: String): String {
        val authorBlock = Regex("<p\\s[^>]*class=\"author\"[^>]*>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
            .find(block)
            ?.groupValues?.get(1)
            ?: return ""
        return SCHEMA_NAME.find(authorBlock)?.groupValues?.get(1).orEmpty()
    }

    /**
     * The cover URL. The row's own `<img>` is the 2x artwork (`cover@2x.jpg`,
     * around 450px wide) — big enough for a card and a sheet — and the book's
     * `/downloads/cover.jpg` is the fallback when a row has no picture of its own.
     */
    private fun coverOf(block: String, path: String): String {
        val src = Regex("<img\\s[^>]*src=\"([^\"]+)\"").find(block)?.groupValues?.get(1).orEmpty()
        if (src.isNotBlank()) return absolute(src)
        return "$SITE$path/downloads/cover.jpg"
    }

    /** A link out of the page, as a URL. */
    private fun absolute(href: String): String = when {
        href.startsWith("http") -> href
        href.startsWith("/") -> SITE + href
        else -> "$SITE/$href"
    }

    /**
     * The book's blurb, read off its own page.
     *
     * The description meta is the download line followed by the book's own
     * sentence — `… edition of Mansfield Park: A young girl is sent to live …` — so
     * the prefix goes, then the title and the colon that ends it. A page whose meta
     * is only the download line has no blurb, and answers "" rather than repeating
     * the title back as an about-text.
     */
    private fun withBlurb(entry: Entry, path: String): Entry {
        val page = httpGet("$SITE$path") ?: return entry
        val meta = Regex("<meta\\s[^>]*name=\"description\"[^>]*>").find(page)?.value ?: return entry
        val raw = Regex("content=\"([^\"]*)\"").find(meta)?.groupValues?.get(1) ?: return entry
        var text = plainText(unescape(raw))
        if (text.startsWith(DESCRIPTION_PREFIX)) text = text.removePrefix(DESCRIPTION_PREFIX)
        val colon = text.indexOf(": ")
        // The title is what the meta names before its colon; anything past it is the
        // book's own words. With no colon there is nothing but the title.
        if (colon in 1..160) text = text.substring(colon + 2).trim() else return entry
        return if (text.isBlank()) entry else entry.copy(description = text)
    }

    // ── Matching, and the plumbing ─────────────────────────────────────────

    /**
     * A title with its case, punctuation and spacing taken off, so
     * "Moby-Dick; or, The Whale" and "moby dick or the whale" are one book.
     */
    private fun key(value: String): String =
        value.lowercase()
            .replace(Regex("[^a-z0-9 ]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * True when [found] is the same book as [wanted] without being written the
     * same way: one contains the other AND they are close in length, so
     * "the odyssey" matches "the odyssey of homer" while refusing to hand a
     * query for "the sea" an entry called "the sea, the sea, the sea, the sea".
     * The ratio is what does the refusing — a full-text search is a generous
     * thing, and a provider that answers with the WRONG book is worse than one
     * that answers with nothing.
     */
    private fun acceptable(wanted: String, found: String): Boolean {
        if (wanted.length < 4 || found.isBlank()) return false
        val longer = maxOf(wanted.length, found.length)
        val shorter = minOf(wanted.length, found.length)
        if (shorter * 10 < longer * 7) return false
        return found.contains(wanted) || wanted.contains(found)
    }

    /** Markup, entities and length — a sheet's few lines, not a page. */
    private fun plainText(value: String): String = unescape(value)
        .replace(Regex("<[^>]*>"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(420)

    private fun unescape(value: String): String = value
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

    private fun encode(value: String): String = URLEncoder.encode(value.trim(), "UTF-8")

    /** Minimal keyless GET — 8s timeout, best-effort, exactly like the other doors. */
    private fun httpGet(urlString: String): String? = runCatching {
        val conn = java.net.URL(urlString).openConnection() as java.net.HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            // v523 — a real agent for the catalogue's own pages: a bare version
            // string is the shape sites refuse, and this door has already been
            // burned once by a feed it could no longer read.
            conn.setRequestProperty(
                "User-Agent",
                "Curio/1.6 (https://github.com/firefly-sylestia/Curio)"
            )
            conn.setRequestProperty("Accept", "text/html")
            if (conn.responseCode != 200) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
