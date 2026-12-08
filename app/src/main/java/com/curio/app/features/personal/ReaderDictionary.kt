package com.curio.app.features.personal

import android.net.Uri
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * v431 — THE READER'S DICTIONARY: WIKTIONARY, IN THE APP.
 *
 * The member asked for a word's meaning without leaving the page ("In app
 * wikitionary"), and for a one-word selection to offer that and nothing else
 * ("when user hight one wor only show the dictionarcy icon"). Wiktionary's REST
 * definition endpoint is the right door for it: it is KEYLESS (so it works in
 * every build, with no key to configure and nothing to leak), it answers for the
 * word itself rather than for a list of pages that mention it, and it is the same
 * encyclopaedia family the app already reads through its own Wikipedia door.
 *
 * The rules are the project's own, and they are the reason this is a file rather
 * than a few lines in the reader:
 *
 *  - **One request, one word.** `GET /api/rest_v1/page/definition/<word>`.
 *  - **Nothing is asked twice** — answers AND misses are memoised, so looking the
 *    same word up again as the member scrolls is free.
 *  - **A failure is not an answer** — every call and every parse is wrapped, and
 *    `null` means "the dictionary could not be reached", which the sheet says
 *    differently from "there is no such word" (an empty list).
 *  - **Fail fast.** 4s to connect and 6s to read: a lookup that answers after the
 *    member has turned the page is not a lookup.
 *  - **Only the word-shaped is asked for.** Wiktionary would happily answer for
 *    punctuation and for a whole sentence; a term with anything but letters, a
 *    hyphen or an apostrophe in it is not a dictionary headword.
 */
internal data class ReaderDictionarySense(
    /** "Noun", "Verb", "Adjective" — Wiktionary's own label for the sense group. */
    val partOfSpeech: String,
    /** Up to a handful of senses, already stripped of Wiktionary's markup. */
    val definitions: List<String>
)

/**
 * v442 — A WORD A PASSAGE SUGGESTS, AND THE SENTENCE IT CAME FROM.
 *
 * A selection that is a whole passage has no single word to look up, so the sheet
 * OFFERS the words worth asking about instead of an empty field (the member:
 * *"improve the dictionary that it suggest word explanation from the selected
 * para"*). The sentence rides along because a meaning read beside the line it
 * appeared in is the difference between a dictionary and an answer (the member's
 * own pick: "chips + context line").
 */
internal data class ReaderDictionaryWord(
    /** The cleaned headword, with the passage's punctuation already off it. */
    val word: String,
    /** The one sentence the word stands in, for the sheet's context line. */
    val sentence: String
)

/**
 * v440 — WHICH DICTIONARY ANSWERS.
 *
 * Two online doors, chosen by the member in reading settings. It is a two-way
 * choice rather than a switch because both are real answers to the same question
 * — see [ReaderDictionary.define] for why a member would want either, and why a
 * failure in one is never quietly answered by the other.
 */
internal enum class ReaderDictionarySource(val key: String, val label: String) {
    WIKTIONARY("wiktionary", "Wiktionary"),
    FREE("free", "Free dictionary");

    companion object {
        /** The stored key back to the choice, with the default for anything unknown. */
        fun fromKey(key: String?): ReaderDictionarySource =
            entries.firstOrNull { it.key == key } ?: WIKTIONARY
    }
}

internal object ReaderDictionary {

    /**
     * WHAT ONE GET SAID (v443).
     *
     * [code] is the HTTP status, or 0 when the call never happened at all (no
     * network, a timeout, a refused agent). **The two are not the same answer**,
     * and confusing them is what broke the dictionary: the member's report was
     * *"the dictionary wasnt working"*, and the cause was exactly this — every
     * word Wiktionary does not have answers **404**, the old getters turned any
     * non-200 into `null`, and `null` is the sheet's own word for UNREACHABLE. So
     * a rare word, a misspelling or a name read as a dead network, and the
     * spelling suggestions beside it could never run at all: they are only asked
     * for after an EMPTY answer, which the 404 path never produced.
     */
    private data class Fetch(val code: Int, val body: String?)

    /**
     * Whether this GET was an ANSWER — a 200, or the 404 that means "no such
     * word". Every other status (and code 0, a call that never happened) is a
     * route that failed, which is the one thing worth asking again.
     */
    private val Fetch.answered: Boolean get() = code == 200 || code == 404

    /**
     * v523 — THE AGENT WIKIMEDIA ASKS FOR.
     *
     * The member's report was *"wiktionary wasnt loading"*, and this is the first
     * thing it can be. Wikimedia's User-Agent policy requires a client to name
     * itself **and to give a way to contact it**; a request that carries nothing
     * identifiable is refused with a 403 (verified against the live endpoint: 200
     * for this string, 403 for an empty one), and since March 2026 an agent with
     * no identifying contact is also held to a much smaller per-minute quota. The
     * old string, "Curio/1.1 (Android reader dictionary)", named the app but gave
     * nobody to write to — the shape the policy calls non-compliant — so a member
     * could meet a refused read on a lookup that had nothing wrong with it. Every
     * Wikimedia call in this file sends this, in the documented
     * `<client>/<version> (<contact>)` form.
     */
    private const val AGENT = "Curio/1.6 (https://github.com/firefly-sylestia/Curio) Android"

    /** At most this many senses per part of speech, and this many groups. */
    private const val MAX_SENSES = 4
    private const val MAX_GROUPS = 4

    /** At most this many offered words from one passage, and this many spellings. */
    private const val MAX_SUGGESTIONS = 8
    private const val MAX_GUESSES = 4

    private val cache = ConcurrentHashMap<String, List<ReaderDictionarySense>>()

    /** Spelling suggestions, memoised like the senses are (see [suggest]). */
    private val guesses = ConcurrentHashMap<String, List<String>>()

    /**
     * v442 — THE HEADWORD OUT OF WHAT WAS ACTUALLY SELECTED.
     *
     * A sweep over a page does not stop politely at the end of a word: it carries
     * the comma, the full stop, the quote, the bracket that happens to sit beside
     * it, and sometimes the possessive ("Einstein's"). None of those are part of
     * the word, and asking Wiktionary for "Einstein," is asking for a headword
     * that does not exist — which is exactly the member's report (*"make the word
     * detection better it detects the word even theres a comma or something"*).
     *
     * So the edges are stripped — any run of punctuation at either end, the
     * typographic quotes and dashes included — while everything INSIDE the word is
     * left alone, because a hyphen and an apostrophe are real parts of real words
     * (`well-known`, `don't`). The possessive tail goes too: "Einstein's" is looked
     * up as "Einstein", which is the headword that has the answer.
     */
    internal fun headword(raw: String): String {
        var term = raw.trim()
        while (term.isNotEmpty() && term.first() in EDGE_PUNCTUATION) term = term.drop(1)
        while (term.isNotEmpty() && term.last() in EDGE_PUNCTUATION) term = term.dropLast(1)
        term = term.trim()
        // A possessive or a plural possessive: the apostrophe and what follows it
        // are the selection's grammar, not the word's spelling.
        val tail = term.indexOfLast { it == '\'' || it == '\u2019' }
        // A three-letter stem minimum: "Einstein's" is a headword's possessive,
        // while "it's" and "he's" are contractions whose own page has the answer.
        if (tail > 2 && term.substring(tail + 1).lowercase() in POSSESSIVE_TAILS) {
            term = term.substring(0, tail)
        }
        return term.trim()
    }

    /**
     * v442 — WHAT ELSE IT MIGHT HAVE BEEN.
     *
     * A lookup that finds nothing is usually a spelling, and a reader who mistyped
     * a word while sweeping a page should not have to guess which letter was wrong
     * (the member: *"or a mis type"*). Wiktionary's own search is the honest door
     * for that — it is the same keyless family the definitions come from, and it
     * answers with the page names nearest what was asked, which is a spell-check
     * built from the dictionary itself rather than a second service to trust.
     *
     * Only word-shaped answers are offered, the word asked for is never echoed
     * back as a "suggestion", and misses are memoised like the senses.
     */
    internal suspend fun suggest(term: String): List<String> =
        withContext(Dispatchers.IO) {
            val asked = headword(term).lowercase()
            if (asked.isEmpty() || asked.length > 48) return@withContext emptyList()
            guesses[asked]?.let { return@withContext it }
            val body = runCatching {
                val url = "https://en.wiktionary.org/w/api.php?action=opensearch&format=json" +
                    "&namespace=0&limit=" + MAX_GUESSES + "&search=" + Uri.encode(asked)
                val conn = URL(url).openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "GET"
                    conn.connectTimeout = 4_000
                    conn.readTimeout = 6_000
                    conn.setRequestProperty("Accept", "application/json")
                    conn.setRequestProperty("User-Agent", AGENT)
                    if (conn.responseCode == 200) {
                        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    } else {
                        null
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
            val parsed = if (body == null) {
                emptyList()
            } else {
                val out = ArrayList<String>()
                val names = runCatching { JSONArray(body).optJSONArray(1) }.getOrNull()
                var i = 0
                while (names != null && i < names.length() && out.size < MAX_GUESSES) {
                    val name = headword(names.optString(i))
                    i += 1
                    if (name.length < 2) continue
                    if (!name.all { it.isLetter() || it == '-' || it == '\'' }) continue
                    if (name.lowercase() == asked) continue
                    if (out.any { it.equals(name, ignoreCase = true) }) continue
                    out.add(name)
                }
                out
            }
            guesses[asked] = parsed
            parsed
        }

    /**
     * v442 — THE WORDS A PASSAGE IS WORTH ASKING ABOUT.
     *
     * A selected passage offers its NOTABLE words: long enough to be worth a
     * definition (five letters up), not one of the words that carry a sentence
     * rather than mean anything in it, and never the same word twice — so a
     * paragraph about one idea suggests the few words around it rather than eight
     * copies of the same one. The sheet draws them as chips (see
     * [ReaderDictionarySheet]) and each one carries the sentence it stood in.
     */
    internal fun wordsIn(passage: String): List<ReaderDictionaryWord> {
        if (passage.isBlank()) return emptyList()
        val out = LinkedHashMap<String, ReaderDictionaryWord>()
        for (match in SENTENCE.findAll(passage)) {
            val sentence = match.value.replace(WHITESPACE, " ").trim()
            if (sentence.isEmpty()) continue
            for (found in WORD.findAll(sentence)) {
                val word = headword(found.value)
                val key = word.lowercase()
                if (word.length < 5) continue
                if (key in STOP_WORDS) continue
                if (out.containsKey(key)) continue
                if (out.size >= MAX_SUGGESTIONS) break
                out[key] = ReaderDictionaryWord(word, sentence)
            }
            if (out.size >= MAX_SUGGESTIONS) break
        }
        return out.values.toList()
    }

    /**
     * What [word] means, from the source the member chose (see
     * [ReaderDictionarySource]), or null when that source could not be reached.
     *
     * An EMPTY list is a real answer — the word is not in that dictionary (or is
     * not a word at all) — and a null is not; the sheet draws them differently.
     */
    internal suspend fun define(word: String): List<ReaderDictionarySense>? =
        define(word, ReaderLook.dictionary)

    /**
     * v440 — THE SAME LOOKUP, AGAINST A NAMED SOURCE.
     *
     * The member, asked what "bundled vs online" should mean once they heard there
     * is no bundled dictionary to switch to: **two online sources to choose
     * between**. Two keyless doors rather than one, because a reader looking up a
     * word is already on a page they did not want to leave: Wiktionary answers for
     * the word itself and carries the best senses for older and literary words,
     * while the free dictionary API answers faster and covers modern usage better.
     * Neither needs a key, so neither can leak one or expire.
     *
     * **A failure is never quietly answered by the OTHER source.** The member chose
     * one; if it cannot be reached the sheet says so (see [ReaderDictionarySheet]),
     * which is the difference between a source that is down and a word that does not
     * exist.
     */
    internal suspend fun define(
        word: String,
        source: ReaderDictionarySource
    ): List<ReaderDictionarySense>? =
        withContext(Dispatchers.IO) {
            // v442 — the word as it WAS WRITTEN is not always the word to ask
            // for: the selection carries its punctuation (see [headword]).
            val term = headword(word).lowercase()
            // ── v443 — A NON-WORD IS AN EMPTY ANSWER, NOT A FAILURE ─────────
            //
            // These two guards answered `null`, and `null` is the sheet's word for
            // "the dictionary could not be reached" — so a member who typed
            // `1234` or a phrase was told the dictionary was DOWN. Nothing was
            // asked and there is nothing to find, which is exactly what an empty
            // list means (the contract above already said so: "or is not a word at
            // all").
            if (term.isEmpty() || term.length > 48) return@withContext emptyList()
            if (!term.all { it.isLetter() || it == '-' || it == '\'' }) {
                return@withContext emptyList()
            }
            // The cache is keyed by SOURCE and term: the same word has a different
            // answer in each dictionary, and a shared key would hand one source's
            // senses to the other.
            val key = source.key + ":" + term
            cache[key]?.let { return@withContext it }
            // Written as a branch rather than an early `return null` out of the
            // inline lambda: a non-local return makes the compiler emit its
            // `$$$$$NON_LOCAL_RETURN$$$$$` helper class, and R8 refuses to dex
            // that name (see the note in the app's other fetch doors).
            // ── v523 — A ROUTE THAT FAILED IS ASKED AGAIN, THE LONG WAY ─────
            //
            // The member: *"wiktionary wasnt loading"*. The REST definition route
            // this file was built on is the EXPERIMENTAL one — Wikimedia serves it
            // under `profile="…/definition/0.8.1"`, it answers 403 to an agent it
            // cannot identify and 429 to a client over its quota, and every one of
            // those arrived here as `null`, which is the sheet's own word for
            // "the dictionary could not be reached". So a read of the preferred
            // route that did not ANSWER is asked again through the STABLE MediaWiki
            // Action API (`action=parse`): the same encyclopaedia, the same keyless
            // door, a route Wikimedia documents as permanent, and it is where
            // `suggest` already goes.
            //
            // **Only a failed route is retried** — a 200 and a 404 are answers, and
            // asking twice for them would double every miss. And this is NOT the
            // other SOURCE: the member's own choice is still the only source asked
            // (see the contract above); this is that source reached another way.
            //
            // ── v443 — A 404 IS AN ANSWER ───────────────────────────────────
            //
            // "The source has no entry for this word" (an EMPTY list, which the
            // sheet says as "Nothing for …" and which is what puts the spelling
            // suggestions on screen) is a different thing from "the source could
            // not be reached" (null). 404 is the only status that means "no such
            // headword"; anything else that is not a 200 is still a failure. The
            // type is written out because a branch is `emptyList()`: left to infer
            // it would be `List<Nothing>`, and the contract here is a list of
            // SENSES (or null for a failure).
            val senses: List<ReaderDictionarySense>? = when (source) {
                ReaderDictionarySource.WIKTIONARY -> wiktionarySenses(term)
                ReaderDictionarySource.FREE -> freeSenses(term)
            }
            if (senses != null) cache[key] = senses
            senses
        }

    /**
     * One source, two routes: Wiktionary's REST definition endpoint, then the
     * Action API when the first did not answer (see [define]).
     *
     * The second route answers in WIKITEXT rather than in the profile's own JSON,
     * so it is parsed by [parseWikitext] rather than by [parse]; a page that does
     * not exist comes back as an `error` object with a 200, which is the same
     * answer a 404 is.
     */
    private fun wiktionarySenses(term: String): List<ReaderDictionarySense>? {
        val rest = getJson(term)
        if (rest.answered) {
            return if (rest.code == 404) emptyList() else rest.body?.let { parse(it) }
        }
        val backup = getWikitext(term)
        if (!backup.answered || backup.code == 404) {
            return if (backup.answered) emptyList() else null
        }
        return backup.body?.let { parseWikitext(it) }
    }

    /**
     * The free door, with the same second-route rule.
     *
     * dictionaryapi.dev sits behind Cloudflare, and a client it does not like is
     * answered with a **403 challenge page** rather than an entry (verified from a
     * host its bot rules dislike, for a word that certainly exists). A member met
     * that as "the free dictionary could not be reached". The backup is
     * freedictionaryapi.com: keyless, the SAME Wiktionary text under CC BY-SA, and
     * an unknown word is an answer (a 200 with an empty `entries` list), so the
     * miss path and the spelling suggestions keep working.
     */
    private fun freeSenses(term: String): List<ReaderDictionarySense>? {
        val primary = getFreeJson(term)
        if (primary.answered) {
            return if (primary.code == 404) emptyList() else primary.body?.let { parseFree(it) }
        }
        val backup = getFreeBackupJson(term)
        if (!backup.answered || backup.code == 404) {
            return if (backup.answered) emptyList() else null
        }
        return backup.body?.let { parseFreeBackup(it) }
    }

    /**
     * The second door: dictionaryapi.dev, the free no-key English dictionary.
     *
     * Same budget and the same best-effort contract as [getJson] — a lookup that
     * answers after the member has turned the page is not a lookup.
     */
    private fun getFreeJson(term: String): Fetch =
        fetch("https://api.dictionaryapi.dev/api/v2/entries/en/" + Uri.encode(term))

    /** The free door's backup route, when dictionaryapi.dev does not answer. */
    private fun getFreeBackupJson(term: String): Fetch =
        fetch("https://freedictionaryapi.com/api/v1/entries/en/" + Uri.encode(term))

    /**
     * freedictionaryapi.com's answer, as the sheet draws it.
     *
     * `{ word, entries: [ { partOfSpeech, senses: [ { definition } ] } ] }` — the
     * part of speech is lowercase here (`noun`), so it is capitalised to read like
     * Wiktionary's own label, and an unknown word is an EMPTY `entries` list rather
     * than an error.
     */
    private fun parseFreeBackup(body: String): List<ReaderDictionarySense> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val entries = root.optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<ReaderDictionarySense>()
        var i = 0
        while (i < entries.length() && out.size < MAX_GROUPS) {
            val entry = entries.optJSONObject(i)
            i += 1
            if (entry == null) continue
            val part = entry.optString("partOfSpeech").trim()
                .replaceFirstChar { it.uppercaseChar() }
            val senses = entry.optJSONArray("senses") ?: continue
            val lines = ArrayList<String>()
            var j = 0
            while (j < senses.length() && lines.size < MAX_SENSES) {
                val sense = senses.optJSONObject(j)
                j += 1
                val text = sense?.optString("definition").orEmpty().trim()
                if (text.isNotBlank()) lines.add(text)
            }
            if (lines.isNotEmpty()) out.add(ReaderDictionarySense(part, lines))
        }
        return out
    }

    /**
     * dictionaryapi.dev's answer, as the sheet draws it.
     *
     * The payload is an ARRAY of entries for the one word, each with `meanings`
     * (one per part of speech) holding `definitions`. Definitions arrive as PLAIN
     * text here rather than as HTML, so they are trimmed and left alone.
     */
    private fun parseFree(body: String): List<ReaderDictionarySense> {
        val root = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        val out = ArrayList<ReaderDictionarySense>()
        var i = 0
        while (i < root.length() && out.size < MAX_GROUPS) {
            val entry = root.optJSONObject(i)
            i += 1
            val meanings = entry?.optJSONArray("meanings") ?: continue
            var m = 0
            while (m < meanings.length() && out.size < MAX_GROUPS) {
                val meaning = meanings.optJSONObject(m)
                m += 1
                if (meaning == null) continue
                val part = meaning.optString("partOfSpeech")
                val definitions = meaning.optJSONArray("definitions") ?: continue
                val lines = ArrayList<String>()
                var j = 0
                while (j < definitions.length() && lines.size < MAX_SENSES) {
                    val definition = definitions.optJSONObject(j)
                    j += 1
                    val text = definition?.optString("definition").orEmpty().trim()
                    if (text.isNotBlank()) lines.add(text)
                }
                if (lines.isNotEmpty()) out.add(ReaderDictionarySense(part, lines))
            }
        }
        return out
    }

    /** The first door: Wiktionary's own REST definition endpoint. */
    private fun getJson(term: String): Fetch =
        fetch("https://en.wiktionary.org/api/rest_v1/page/definition/" + Uri.encode(term))

    /**
     * The same door, the stable way (v523): the Action API's own wikitext.
     *
     * `action=parse` is the route Wikimedia documents as permanent, and it is the
     * one `suggest` already uses for spellings — so a member whose network (or
     * quota, or agent) is refused by the experimental REST route still gets the
     * word's meanings. A missing page is an `error` in a 200 body, which
     * [parseWikitext] reads as "no such headword".
     */
    private fun getWikitext(term: String): Fetch = fetch(
        "https://en.wiktionary.org/w/api.php?action=parse&format=json&formatversion=2" +
            "&redirects=1&prop=wikitext&page=" + Uri.encode(term)
    )

    /**
     * WIKTEXT, as the sheet draws it.
     *
     * Only the English section is read (`==English==`, `en` only — the same rule
     * the REST payload gets). Inside it, a deeper heading that NAMES a part of
     * speech (`===Noun===`, or `====Verb====` on a page split by etymology) opens
     * a group and the senses are the `#` lines under it: `##` sub-senses, `#:`
     * examples and `#*` quotations are not definitions and are skipped, and the
     * wiki markup a sense carries — `[[links]]`, `{{l|en|gloss}}` templates,
     * `''italics''` — is stripped by [wikiPlain], so a sense reads as the sentence
     * it is.
     */
    private fun parseWikitext(body: String): List<ReaderDictionarySense> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        // A page that does not exist is an ANSWER here, not a failure.
        if (root.has("error")) return emptyList()
        val text = root.optJSONObject("parse")?.optString("wikitext") ?: return emptyList()
        if (text.isBlank()) return emptyList()
        val groups = LinkedHashMap<String, MutableList<String>>()
        var inEnglish = false
        var group: String? = null
        for (raw in text.lines()) {
            val line = raw.trim()
            val heading = WIKI_HEADING.find(line)
            if (heading != null) {
                val level = heading.groupValues[1].length
                val title = heading.groupValues[2].trim()
                when {
                    level == 2 -> {
                        inEnglish = title.equals("English", true)
                        group = null
                    }
                    // Any deeper heading that NAMES a part of speech opens a group;
                    // every other one (Etymology, Pronunciation, Translations)
                    // closes it. A page split by etymology puts its senses under
                    // `====Noun====` rather than `===Noun===`, so the rule cannot be
                    // "level three" — that read `water` as being defined by
                    // "Etymology 1" and "Etymology 2".
                    else -> group = if (inEnglish && isPartOfSpeech(title)) title else null
                }
                continue
            }
            if (!inEnglish) continue
            val part = group ?: continue
            if (!line.startsWith("#")) continue
            if (line.startsWith("##") || line.startsWith("#:") || line.startsWith("#*")) continue
            val senses = groups.getOrPut(part.replaceFirstChar { it.uppercaseChar() }) {
                ArrayList()
            }
            if (senses.size >= MAX_SENSES) continue
            val definition = wikiPlain(line.substring(1).trim())
            if (definition.length > 1) senses.add(definition)
        }
        return groups.entries
            .filter { it.value.isNotEmpty() }
            .take(MAX_GROUPS)
            .map { ReaderDictionarySense(it.key, it.value) }
    }

    /** True when a heading names a part of speech, which is the sheet's own label. */
    private fun isPartOfSpeech(title: String): Boolean =
        title.lowercase() in PARTS_OF_SPEECH

    /** The headings that open a group of senses (Wiktionary's own level-3/4 names). */
    private val PARTS_OF_SPEECH = setOf(
        "noun", "proper noun", "verb", "adjective", "adverb", "pronoun",
        "preposition", "postposition", "conjunction", "determiner", "article",
        "interjection", "numeral", "particle", "contraction", "phrase", "proverb",
        "prefix", "suffix", "infix", "interfix", "circumfix", "letter", "symbol",
        "abbreviation", "initialism", "acronym", "classifier", "counter",
        "romanization", "punctuation mark", "diacritical mark"
    )

    /** A sense with its wiki markup taken off, in the same shape [plain] returns. */
    private fun wikiPlain(value: String): String {
        var text = value
        // Nested links (`[[word|the [[other]] word]]`) are rare but real, so the
        // link rule is applied until it stops changing the line.
        repeat(3) {
            text = text.replace(WIKI_LINK) { match ->
                match.groupValues[2].ifBlank { match.groupValues[1] }
            }
        }
        text = text.replace(WIKI_WORD_TEMPLATE, "$1")
        text = text.replace(WIKI_TEMPLATE, " ")
        text = text.replace("'''", "").replace("''", "")
        return plain(text)
    }

    /**
     * ONE GET, BEST-EFFORT, AND IT KEEPS THE STATUS CODE.
     *
     * A lookup on a page can afford 4s to connect and 6s to read — one that
     * answers after the member has turned the page is not a lookup — and the
     * STATUS is the whole point of this being one function: 404 means "the source
     * answered, and it has no such word" (see [define]), while code 0 means the
     * call never happened. A thrown `responseCode` (a dead network) leaves through
     * the same door as a refused connection.
     */
    private fun fetch(url: String): Fetch = runCatching {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 4_000
            conn.readTimeout = 6_000
            conn.setRequestProperty("Accept", "application/json")
            // Wiktionary asks for a real agent, and refusing one is its right —
            // see [AGENT] for what the policy requires of the string.
            conn.setRequestProperty("User-Agent", AGENT)
            val code = conn.responseCode
            val body = if (code == 200) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
            Fetch(code, body)
        } finally {
            conn.disconnect()
        }
    }.getOrElse { Fetch(0, null) }

    /**
     * Wiktionary's answer, as the sheet draws it.
     *
     * The payload is keyed by LANGUAGE first (`en` for the English section of the
     * page), then a list of parts of speech, then the senses. Only `en` is read:
     * a member reading an English book does not want the Finnish declension of the
     * same spelling.
     */
    private fun parse(body: String): List<ReaderDictionarySense> {
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val english = root.optJSONArray("en") ?: return emptyList()
        val out = ArrayList<ReaderDictionarySense>()
        var i = 0
        while (i < english.length() && out.size < MAX_GROUPS) {
            val group = english.optJSONObject(i)
            i += 1
            if (group == null) continue
            val part = group.optString("partOfSpeech")
            val senses = group.optJSONArray("definitions") ?: continue
            val lines = ArrayList<String>()
            var j = 0
            while (j < senses.length() && lines.size < MAX_SENSES) {
                val entry = senses.optJSONObject(j)
                j += 1
                if (entry == null) continue
                val text = plain(entry.optString("definition"))
                if (text.isNotBlank()) lines.add(text)
            }
            if (lines.isNotEmpty()) out.add(ReaderDictionarySense(part, lines))
        }
        return out
    }

    /**
     * A sense, without the markup it arrives in.
     *
     * Wiktionary hands back HTML — links to the words inside the definition, an
     * italic gloss, a `&nbsp;` here and there — so the tags go, the common
     * entities are decoded, and the runs of whitespace a removed tag leaves behind
     * are collapsed to one space.
     */
    private fun plain(html: String): String = html
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()

    /**
     * Everything that is not part of a word when it sits at one of its EDGES:
     * the sentence's punctuation, both quote families, both dash families and the
     * brackets. Deliberately not the hyphen or the apostrophe — those are letters'
     * business inside a word (see [headword]).
     */
    private const val EDGE_PUNCTUATION =
        "\"'\u2018\u2019\u201C\u201D.,;:!?()[]{}\u00AB\u00BB/\\*_~`|<>–—… "

    /** The tails that are a word's grammar rather than its spelling. */
    private val POSSESSIVE_TAILS = setOf("s", "es")

    /**
     * A word as the sweep may find it — `[A-Za-z]`, and an apostrophe or hyphen
     * INSIDE it. Four characters minimum, so the short words a sentence is made of
     * are not offered as lookups.
     */
    private val WORD = Regex("[A-Za-z][A-Za-z'\\-]{3,}")

    /** One sentence at a time, for the context line beside a meaning. */
    private val SENTENCE = Regex("[^.!?]+[.!?]*")

    /** A wikitext heading (`==English==`, `===Noun===`) and its own level. */
    private val WIKI_HEADING = Regex("^(={2,6})\\s*(.+?)\\s*\\1\\s*$")

    /** A wiki link — `[[word]]` or `[[page|the words shown]]`. */
    private val WIKI_LINK = Regex("\\[\\[([^\\[\\]|]+)(?:\\|([^\\[\\]]*))?\\]\\]")

    /** The templates that name a WORD (`{{l|en|curio}}`), whose last field is the word. */
    private val WIKI_WORD_TEMPLATE =
        Regex("\\{\\{\\s*(?:l|m|link|mention|lite)\\s*\\|[^|{}]*\\|([^{}|]+)\\}\\}")

    /** Every other template, which contributes markup rather than words. */
    private val WIKI_TEMPLATE = Regex("\\{\\{[^{}]*\\}\\}")

    private val WHITESPACE = Regex("\\s+")

    /**
     * The words that carry a sentence rather than mean anything in it: offering
     * "there" or "would" as a lookup would spend the chips on the page's grammar.
     * Kept to the commonest function words and the reading-verbs a passage of prose
     * is built from, so the list stays short enough to read and long enough to hide
     * the noise.
     */
    private val STOP_WORDS = setOf(
        "about", "after", "again", "against", "almost", "along", "already",
        "although", "always", "among", "another", "anything", "around",
        "because", "became", "become", "before", "behind", "being", "below",
        "beside", "better", "between", "beyond", "bring", "came", "cannot",
        "could", "course", "doing", "down", "during", "each", "either",
        "enough", "even", "ever", "every", "everything", "except", "father",
        "felt", "first", "found", "from", "going", "gone", "great", "having",
        "here", "herself", "himself", "house", "however", "inside", "instead",
        "into", "itself", "just", "knew", "know", "later", "least", "leave",
        "less", "life", "like", "little", "long", "looked", "made", "make",
        "many", "maybe", "might", "more", "most", "mother", "much", "must",
        "myself", "near", "never", "next", "nothing", "often", "once",
        "only", "other", "others", "ought", "over", "place", "please",
        "quite", "rather", "really", "right", "said", "same", "seem",
        "seemed", "shall", "should", "since", "some", "something",
        "sometimes", "soon", "still", "such", "sure", "take", "taken",
        "than", "that", "their", "them", "themselves", "then", "there",
        "these", "they", "thing", "things", "think", "this", "those",
        "though", "thought", "three", "through", "time", "together",
        "toward", "under", "until", "upon", "very", "want", "well", "went",
        "were", "what", "when", "where", "whether", "which", "while",
        "whole", "whose", "will", "with", "within", "without", "would",
        "your", "yourself"
    )
}
