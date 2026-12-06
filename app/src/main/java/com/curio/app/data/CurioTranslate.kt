package com.curio.app.data

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * ONE TRANSLATED PIECE OF TEXT, and the languages it came from.
 *
 * [sourceLanguage] and [targetLanguage] are ML Kit's own BCP-47 codes, so the
 * caller can never print "Translated from null": [sourceLabel] and
 * [targetLabel] are already the human words.
 */
data class CurioTranslation(
    val text: String,
    val sourceLanguage: String,
    val sourceLabel: String,
    val targetLanguage: String,
    val targetLabel: String
)

/**
 * What [CurioTranslate.prepare] found before it translates anything.
 *
 * The split exists so the UI can ASK before it spends data: a language pack is
 * a one-time download, and a translate button must never start one silently.
 */
sealed class TranslateCheck {
    /** Both language packs are on the phone; translation can run now. */
    data class Ready(val source: String, val target: String) : TranslateCheck()

    /** A language pack is missing — the download dialog explains and offers it. */
    data class Download(
        val source: String,
        val target: String,
        val sourceLabel: String,
        val targetLabel: String
    ) : TranslateCheck()

    /** The text already is in the language it would be translated to. */
    data class SameLanguage(val language: String, val label: String) : TranslateCheck()

    /** ML Kit's on-device models do not cover this language (yet). */
    data class Unsupported(val language: String) : TranslateCheck()
}

/**
 * ON-DEVICE TRANSLATION — free, private, and offline after the first download.
 *
 * Curio's online layer is text only, and the member asked for a Translate
 * control on posts, replies and DMs ("into regional or english"). ML Kit's
 * translation models are the right fit for this app because they run on the
 * phone: no API key ships in the build, no word is sent to a translation
 * service, and after a language pack is downloaded the feature keeps working
 * with no connection at all.
 *
 * The target is chosen the way a reader expects. A post that is not English is
 * offered in English; an English post is offered in the phone's own language
 * (so a Hindi phone gets Hindi, a Spanish phone Spanish). If the phone's
 * language is English too there is nothing to do, and the UI says so instead
 * of pretending to translate.
 *
 * Every call is suspend and touches the network only while a model downloads;
 * translation itself runs on ML Kit's local runtime.
 */
object CurioTranslate {

    /**
     * ML Kit's language identifier answers with tags such as `fil`, `iw` or
     * `in`, while the translator names those languages `tl`, `he` and `id`.
     * This is the one place the two spellings are reconciled.
     */
    private val ALIASES = mapOf(
        "fil" to "tl",
        "iw" to "he",
        "in" to "id",
        "ji" to "yi",
        "nb" to "no",
        "nn" to "no",
        "cmn" to "zh",
        "zh-hans" to "zh",
        "zh-hant" to "zh",
        "pt-br" to "pt",
        "pt-pt" to "pt",
        "en-us" to "en",
        "en-gb" to "en"
    )

    /** The translated answer, keyed by target + words. A repeated tap is free. */
    private val cache = ConcurrentHashMap<String, CurioTranslation>()

    /**
     * ML Kit translators are not documented as thread-safe and creating one
     * per tap would reload the model each time, so translation is serialized
     * here. The work is local and short; a queue of two taps is not a cost.
     */
    private val translatorLock = Mutex()

    /** The language packs this build can actually use. */
    private fun supported(tag: String): String? {
        val normalized = normalize(tag) ?: return null
        val code = ALIASES[normalized] ?: normalized.substringBefore('-')
        return TranslateLanguage.fromLanguageTag(code)
    }

    private fun normalize(tag: String): String? =
        tag.trim().lowercase(Locale.ROOT).replace('_', '-').takeIf { it.isNotEmpty() }

    /** A language's name in the reader's own language, never a bare code. */
    fun label(code: String): String {
        val clean = normalize(code) ?: return ""
        val named = runCatching {
            Locale.forLanguageTag(clean).getDisplayLanguage(Locale.getDefault())
        }.getOrDefault("")
        return named.takeIf { it.isNotBlank() && !it.equals("und", true) }
            ?: clean.uppercase(Locale.getDefault())
    }

    /** Every language this build can translate into, named in the reader's language. */
    fun languages(): List<Pair<String, String>> =
        TranslateLanguage.getAllLanguages()
            .map { code -> code to label(code) }
            .filter { (_, name) -> name.isNotBlank() }
            .sortedBy { (_, name) -> name.lowercase(Locale.getDefault()) }

    /**
     * The language a reader wants: English when the words are not English,
     * otherwise the phone's own language. Null when there is no honest answer
     * (an English post on an English phone).
     */
    private fun targetFor(source: String): String? {
        if (!source.startsWith("en")) return "en"
        val device = supported(Locale.getDefault().language) ?: return null
        return device.takeUnless { it.startsWith("en") }
    }

    /**
     * Identifies the text and decides what a Translate tap should do next.
     *
     * [targetOverride] exists for a future target picker; the current UI passes
     * null and lets the reader's language decide.
     */
    suspend fun prepare(text: String, targetOverride: String? = null): TranslateCheck =
        withContext(Dispatchers.Default) {
            val clean = text.trim()
            if (clean.length < 2) return@withContext TranslateCheck.Unsupported("")

            val identifier = LanguageIdentification.getClient(
                LanguageIdentificationOptions.Builder()
                    // A post is short; 0.4 accepts a clear answer without
                    // guessing English at every greeting.
                    .setConfidenceThreshold(0.4f)
                    .build()
            )
            val (detected, possible) = try {
                val top = identifier.identifyLanguage(clean).awaitTask()
                val alternatives = runCatching {
                    identifier.identifyPossibleLanguages(clean).awaitTask()
                        .map { it.languageTag }
                }.getOrDefault(emptyList())
                top to alternatives
            } catch (failure: Throwable) {
                "und" to emptyList()
            } finally {
                identifier.close()
            }

            val source = (listOf(detected) + possible)
                .asSequence()
                .mapNotNull { supported(it) }
                .firstOrNull()
                ?: return@withContext TranslateCheck.Unsupported(normalize(detected).orEmpty())

            val target = targetOverride?.let { supported(it) } ?: targetFor(source)
                ?: return@withContext TranslateCheck.SameLanguage(source, label(source))

            if (target == source) {
                return@withContext TranslateCheck.SameLanguage(source, label(source))
            }

            val manager = RemoteModelManager.getInstance()
            val sourceReady = manager.isModelDownloaded(
                TranslateRemoteModel.Builder(source).build()
            ).awaitTask()
            val targetReady = manager.isModelDownloaded(
                TranslateRemoteModel.Builder(target).build()
            ).awaitTask()
            if (sourceReady && targetReady) {
                TranslateCheck.Ready(source, target)
            } else {
                TranslateCheck.Download(source, target, label(source), label(target))
            }
        }

    /**
     * Downloads whichever of the two language packs is missing.
     *
     * Both sides are needed: ML Kit translates a non-English pair through
     * English, so a Spanish-to-Hindi post still asks for the English model.
     */
    suspend fun download(source: String, target: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                translatorLock.withLock {
                    val manager = RemoteModelManager.getInstance()
                    val conditions = DownloadConditions.Builder().build()
                    for (language in linkedSetOf(source, target)) {
                        val model = TranslateRemoteModel.Builder(language).build()
                        if (!manager.isModelDownloaded(model).awaitTask()) {
                            manager.download(model, conditions).awaitTask()
                        }
                    }
                }
                Unit
            }
        }

    /** Translates [text], reusing an earlier answer for the same target. */
    suspend fun translate(
        text: String,
        source: String,
        target: String
    ): Result<CurioTranslation> = withContext(Dispatchers.Default) {
        runCatching {
            val key = "$target|$text"
            cache[key]?.let { return@runCatching it }

            translatorLock.withLock {
                cache[key]?.let { return@withLock it }
                val translator = Translation.getClient(
                    TranslatorOptions.Builder()
                        .setSourceLanguage(source)
                        .setTargetLanguage(target)
                        .build()
                )
                try {
                    val words = translator.translate(text).awaitTask()
                    CurioTranslation(
                        text = words,
                        sourceLanguage = source,
                        sourceLabel = label(source),
                        targetLanguage = target,
                        targetLabel = label(target)
                    ).also { cache[key] = it }
                } finally {
                    translator.close()
                }
            }
        }
    }

    /**
     * Bridges a Play Services `Task` into a coroutine without adding
     * `kotlinx-coroutines-play-services` to the build. The listeners are only
     * resumed while the coroutine is still active, so a cancelled screen does
     * not throw into a dead continuation.
     */
    private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { value ->
            if (continuation.isActive) continuation.resume(value)
        }
        addOnFailureListener { failure ->
            if (continuation.isActive) continuation.resumeWithException(failure)
        }
        addOnCanceledListener {
            if (continuation.isActive) continuation.cancel()
        }
    }
}
