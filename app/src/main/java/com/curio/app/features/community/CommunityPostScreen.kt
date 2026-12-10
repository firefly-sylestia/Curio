package com.curio.app.features.community

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.curio.app.data.AppPreferences
import com.curio.app.data.CategoryId
import com.curio.app.data.CurioCategories
import com.curio.app.data.CurioPixelQuality
import com.curio.app.data.CurioPictureStyle
import com.curio.app.data.CurioTopic
import com.curio.app.data.SocialPostArchive
import com.curio.app.data.SvgPicture
import com.curio.app.data.TopicIndexEntry
import com.curio.app.data.TopicJsonLoader
import com.curio.app.data.searchTopicIndex
import com.curio.app.data.supabase.CommunityCard
import com.curio.app.data.supabase.CommunityCardDraft
import com.curio.app.data.supabase.KIND_CARD
import com.curio.app.data.supabase.KIND_NOTE
import com.curio.app.data.supabase.KIND_QUOTE
import com.curio.app.features.settings.settingsAccentInk
import com.curio.app.features.settings.settingsRoseAccent
import com.curio.app.ui.components.CurioPictureDoor
import com.curio.app.ui.components.ShareCardAspect
import com.curio.app.ui.components.ShareCardStyle
import com.curio.app.ui.components.TopicShareSheet
import com.curio.app.ui.components.curioDarkGlow
import com.curio.app.ui.components.liquidglass.CurioGlassWindowBlur
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import com.curio.app.ui.theme.curioSheetContainerColor
import com.curio.app.ui.theme.curioSheetMaxWidth
import com.curio.app.ui.theme.themedAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * THE COMPOSER, REBUILT AS A PAGE YOU WRITE ON (v531).
 *
 * ## Why the old screen was replaced
 *
 * The v385–v528 flow was a FORM: a kind rail, then a topic picker card, then a
 * PREVIEW panel, then a picture door, then a labelled writing box, then a
 * caption box, then a style card, then a size row. Nine stacked blocks, most of
 * them describing the post instead of being it. The writer met a scrolling
 * settings page before they met their own sentence, and the same post
 * information was drawn twice (once in the field, once in the preview).
 *
 * The composer research this rebuild is based on says the opposite:
 *  - NN/g's progressive disclosure: show the few options people always need,
 *    and hold the specialised ones until asked for.
 *  - The full-screen "pull up a sheet of paper" create-post pattern: focused,
 *    explicit dismissal, nothing competing with the words.
 *  - The composer checklist that keeps showing up in product write-ups — the
 *    keyboard opens straight away, the Post action is ALWAYS on screen, extras
 *    are reachable but quiet, and the character count appears only as the
 *    limit approaches.
 *  - ACM's accessibility guidance for posting flows: avoid two similar
 *    actions whose outcomes are not visibly distinct (that is Note vs Quote
 *    here, so the two are always named, never implied).
 *
 * ## What it is now
 *
 * ONE page — `PostPage` — and everything else is folded away:
 *  - The words are typed directly in the page, at the size they will be read
 *    at. There is no separate preview for a note or a quote: the writing IS
 *    the post.
 *  - A topic post shows the REAL share card ([CommunityCardCanvas] on the same
 *    `CommunityCard` the wall builds) with the writing directly beneath it, so
 *    typing changes the card as it is typed — no preview toggle to find.
 *  - The optional things live in a floating dock: **Subject** (a search sheet,
 *    not an inline catalogue), **Picture**, and **Look** (presentation, card
 *    style, shape, text size, and the way into the full card editor). The dock
 *    sits above the keyboard and never scrolls away.
 *  - Kind (Note / Quote) is a two-word switch with an accent underline, and it
 *    only exists when the door the member chose leaves the choice open.
 *
 * ## What is deliberately unchanged
 *
 * The contract, not the look: the same [CommunityCardDraft] is published, the
 * same [SocialPostGuard] refuses an instant duplicate, the same
 * [SocialPostArchive] keeps an unfinished draft and the posts the member took
 * down, and the same `onPost(draft, repostOf, draftKey)` tells the caller which
 * local draft is finished with.
 */

/** Results offered once a query is typed — enough to choose from, short
 *  enough that the writer is still on screen below. */
private const val TOPIC_RESULT_COUNT = 8

/** What the subject sheet offers with no query: a short invitation to type,
 *  not the whole 16k-entry catalogue dumped at the writer. */
private const val TOPIC_SUGGESTION_COUNT = 5

@Composable
internal fun CommunityPostScreen(
    onDismiss: () -> Unit,
    /**
     * Posts the draft. [repostOf] is the id of a locally-kept deleted post when
     * the writer is putting one back on the wall — the caller drops it from the
     * archive once the server has accepted it.
     *
     * [draftKey] is the kind the COMPOSER was writing as, which is the key its
     * unfinished words are kept under (see [SocialPostArchive]) — and the key the
     * caller must forget once the post is on the wall. It is NOT `draft.kind`: a
     * topic presented as a NOTE posts as a note while the composer is still a
     * card, so the entry the writer's words actually live in was never the one
     * being cleared. Empty for a re-post, which puts back a post the member
     * deleted rather than the words they are writing.
     */
    onPost: (CommunityCardDraft, repostOf: String?, draftKey: String) -> Unit,
    /** The kind the member already chose in [PostStartSheet]. */
    initialKind: String = KIND_NOTE,
    /**
     * Whether that choice is FINAL for this open. True for the Photo and Topic
     * doors (there is nothing else those could be); false for Note, which keeps
     * its switch because a QUOTE is a note with an author on it.
     */
    kindLocked: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val writeFocus = remember { FocusRequester() }

    // v533 — THERE IS NO KIND MODE ANY MORE.
    //
    // A quote is a note with a SOURCE, a topic post is a note with a SUBJECT, a
    // photo or a link is a note carrying one. The old composer asked "note or
    // quote?" as a rail before anything was written; now the kind is DERIVED from
    // what the sheet actually holds, which is one decision fewer and one mode that
    // can never disagree with the content.
    var wantsTopic by remember { mutableStateOf(initialKind == KIND_CARD) }
    var sourceAdded by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var linkOpen by remember { mutableStateOf(false) }
    var linkDraft by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    /**
     * THE QUICK FACT THAT WAS PUT IN THE FIELD.
     *
     * Picking a topic offers its own line as the first words (a topic post is a
     * thought ABOUT something, and the topic's line is what it is about), but
     * only into an empty field — so a member who has written their own words
     * never has them overwritten. Once a topic HAD filled the field, the field
     * was no longer empty, so choosing a different topic left the PREVIOUS
     * topic's line sitting under the new topic's name (user report: "changing
     * topic doesnt changes the quick fact note"). This remembers what was
     * offered, so a new pick replaces its own line and nothing else.
     */
    var offeredFact by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var credit by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf<CurioTopic?>(null) }
    // Seeded from the warm index: the app-start prewarm has usually built it
    // already, so the subject sheet answers on the first keystroke instead of
    // waiting behind a cold 16k-entry build.
    var index by remember { mutableStateOf(TopicJsonLoader.cachedIndex().orEmpty()) }
    var topicPresentation by remember { mutableStateOf(TopicPresentation.CARD) }
    var style by remember { mutableStateOf(ShareCardStyle.PAPER) }
    var aspect by remember { mutableStateOf(ShareCardAspect.CLASSIC) }
    var bodyScale by remember { mutableStateOf(1f) }
    var posting by remember { mutableStateOf(false) }
    // A duplicate is answered with a sentence, not a second post.
    var duplicateNotice by remember { mutableStateOf<String?>(null) }
    // The card editor, on the post: the post's card is edited by the SAME sheet
    // the topic reveal opens (see `TopicShareSheet`), off the Look sheet.
    var shareSheetOpen by remember { mutableStateOf(false) }
    var subjectOpen by remember { mutableStateOf(false) }
    var lookOpen by remember { mutableStateOf(false) }
    // The picture that rides with the post, as SVG TEXT. It is encoded off the
    // UI thread the moment a picture is picked, so the POST carries a finished
    // string and the wall can store and re-show it without ever handling image
    // bytes.
    var picture by remember { mutableStateOf("") }
    // The picked file is remembered so switching between the clean photo and the
    // Curio-pixel look can re-encode the SAME picture; the two looks are a
    // choice, not two different uploads.
    var pictureUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pictureStyle by remember { mutableStateOf(CurioPictureStyle.PHOTO) }
    var pictureQuality by remember { mutableStateOf(CurioPixelQuality.DEFAULT) }
    var pictureEdge by remember { mutableStateOf(1440) }

    /** The post's kind, read off the sheet: subject → card, source → quote, else note. */
    val kind = when {
        wantsTopic || topic != null -> KIND_CARD
        sourceAdded || credit.isNotBlank() -> KIND_QUOTE
        else -> KIND_NOTE
    }
    /** The first URL in the words, if any — a link needs no mode, it needs a paste. */
    val linkUrl = remember(text) { Regex("https?://\\S+").find(text)?.value }

    fun encodePicture(
        uri: android.net.Uri,
        style: CurioPictureStyle,
        quality: CurioPixelQuality,
        edge: Int
    ) {
        scope.launch {
            picture = withContext(Dispatchers.IO) {
                SvgPicture.fromUri(context, uri, style, quality, edge).orEmpty()
            }
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }
    }

    val picturePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        pictureUri = uri
        encodePicture(uri, pictureStyle, pictureQuality, pictureEdge)
    }

    // ── THE COMPOSER'S OWN MEMORY ──────────────────────────────────────────
    // What you have typed but not posted, and what you deleted, both kept on the
    // device (see [SocialPostArchive]). Writing on a phone happens in
    // interruptions: leaving the composer mid-sentence used to destroy the
    // sentence, and deleting a post used to be final the instant it left the
    // server. Neither is true now.
    var keptPosts by remember { mutableStateOf<List<SocialPostArchive.DeletedPost>>(emptyList()) }
    var keptOpen by remember { mutableStateOf(false) }
    // Set while a kept post is going back up, so the caller can clear it from
    // the archive once the server has taken it.
    var repostOf by remember { mutableStateOf<String?>(null) }
    // The draft is offered once per open (there is one key now — see `kind`).
    var draftOffered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (index.isEmpty()) index = TopicJsonLoader.loadIndex() ?: emptyList()
        keptPosts = withContext(Dispatchers.IO) { SocialPostArchive.deleted(context) }
    }

    // THE KEYBOARD OPENS WITH THE PAGE (research: the fastest path to a post is
    // one where the writer can type immediately). A topic post is the exception
    // — its first decision is what it is about, so the sheet is one tap away and
    // the keyboard does not cover the card.
    LaunchedEffect(Unit) {
        if (kind != KIND_CARD) {
            delay(180)
            runCatching { writeFocus.requestFocus() }
        }
    }

    // The draft for the kind being written is offered ONCE, the moment that kind
    // is opened: a note you left half-written comes back when you return to a
    // note, and never on top of words you have typed since.
    LaunchedEffect(Unit) {
        if (draftOffered) return@LaunchedEffect
        val saved = withContext(Dispatchers.IO) { SocialPostArchive.draft(context, KIND_NOTE) }
        if (saved != null && text.isBlank() && caption.isBlank()) {
            text = saved.text
            caption = saved.caption
            credit = saved.credit
            // The card's topic comes back too, when the index still knows it —
            // a draft that lost its topic would be a post that cannot be made.
            if (saved.topicId.isNotBlank() && topic == null) {
                topic = TopicJsonLoader.topicById(saved.topicId)
            }
        }
        draftOffered = true
    }

    // Kept as you type — 800ms after the last keystroke, never per character.
    // And never while the post is in flight: the post's own success clears the
    // draft, and a save that landed a moment late put the finished words back
    // into the file the post had just emptied.
    LaunchedEffect(kind, text, caption, credit, topic, posting) {
        if (posting) return@LaunchedEffect
        val pending = SocialPostArchive.Draft(
            kind = KIND_NOTE,
            text = text,
            caption = caption,
            credit = credit,
            topicId = topic?.id.orEmpty()
        )
        if (pending.isBlank) return@LaunchedEffect
        delay(800)
        withContext(Dispatchers.IO) { SocialPostArchive.saveDraft(context, pending) }
    }
    BackHandler(onBack = onDismiss)

    val category = topic?.categoryId?.let(CurioCategories::byId)
    val accent = category?.themedAccent() ?: settingsRoseAccent()
    val accentInk = settingsAccentInk()

    val topicResults = remember(index, query) {
        // The ONE index search (data/TopicSearch.kt), shared with the Share
        // Hub's picker and the note-on-a-topic page, so the same words rank the
        // same everywhere.
        searchTopicIndex(
            index = index,
            query = query,
            limit = if (query.isBlank()) TOPIC_SUGGESTION_COUNT else TOPIC_RESULT_COUNT
        )
    }

    // A topic presented as a NOTE ships as a plain text post: the topic name
    // rides above the words and the draft carries no card art at all.
    val effectiveKind = if (kind == KIND_CARD && topicPresentation == TopicPresentation.NOTE) KIND_NOTE else kind
    val accentHex = category?.let { "%08X".format(it.themedAccent().toArgb()) }.orEmpty()
    val noteBody = if (kind == KIND_CARD && topicPresentation == TopicPresentation.NOTE) {
        buildTopicNoteBody(topic, text)
    } else {
        text
    }
    val draft = CommunityCardDraft(
        topicName = if (kind == KIND_CARD) topic?.name.orEmpty() else "",
        categoryName = if (kind == KIND_CARD) category?.displayName.orEmpty() else "",
        categorySlug = if (kind == KIND_CARD) topic?.categoryId?.name.orEmpty().lowercase() else "",
        categoryGlyph = if (kind == KIND_CARD) category?.iconGlyph.orEmpty() else "",
        accentHex = if (kind == KIND_CARD) accentHex else "",
        factText = noteBody,
        // The caption is offered to EVERY kind and the wall prints it above the
        // post body — dropping it here would silently lose what the member typed
        // on a note or a quote.
        caption = caption,
        kind = effectiveKind,
        style = style.name,
        aspect = aspect.name,
        bodyScale = bodyScale,
        byline = if (kind == KIND_QUOTE) credit else "",
        svg = picture
    )

    val canPost = when {
        kind == KIND_CARD && topicPresentation == TopicPresentation.CARD ->
            topic != null && (text.isNotBlank() || caption.isNotBlank())
        kind == KIND_CARD && topicPresentation == TopicPresentation.NOTE ->
            topic != null && text.isNotBlank()
        kind == KIND_QUOTE -> text.isNotBlank() && credit.isNotBlank()
        else -> text.isNotBlank()
    }

    /** Note's limit is generous; a topic card is a poster, so its words are
     *  shorter; a quote stays short because it is someone else's sentence. */
    val limit = when {
        kind == KIND_CARD -> 700
        kind == KIND_QUOTE -> 400
        else -> 1200
    }
    val remaining = limit - text.length

    fun publish() {
        if (!canPost || posting) return
        // The button already refuses a second TAP while the first is in flight;
        // this refuses the same CONTENT within a few minutes, which is how a
        // duplicate actually happens (see [SocialPostGuard]).
        if (!SocialPostGuard.claim(
                kind = kind,
                topic = topic?.name.orEmpty(),
                text = text,
                caption = caption,
                svg = picture
            )
        ) {
            duplicateNotice = "You just posted this. Give it a minute."
            return
        }
        duplicateNotice = null
        posting = true
        focusManager.clearFocus(force = true)
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        scope.launch {
            onPost(draft, repostOf, KIND_NOTE)
            posting = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    PostTopBar(
                        posting = posting,
                        canPost = canPost,
                        accent = accent,
                        accentInk = accentInk,
                        onDismiss = onDismiss,
                        onPost = { publish() }
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        PostPageSurface {
                            linkUrl?.let { url ->
                                PostLinkChip(
                                    url = url,
                                    accent = accent,
                                    onRemove = { text = text.replace(url, "").trim() }
                                )
                            }
                            if (picture.isNotBlank()) {
                                CurioPictureDoor(
                                    svg = picture,
                                    style = pictureStyle,
                                    onStyle = { chosen ->
                                        pictureStyle = chosen
                                        pictureUri?.let { encodePicture(it, chosen, pictureQuality, pictureEdge) }
                                    },
                                    quality = pictureQuality,
                                    onQuality = { chosen ->
                                        pictureQuality = chosen
                                        pictureUri?.let { encodePicture(it, pictureStyle, chosen, pictureEdge) }
                                    },
                                    photoEdge = pictureEdge,
                                    onPhotoEdge = { chosen ->
                                        pictureEdge = chosen
                                        pictureUri?.let { encodePicture(it, pictureStyle, pictureQuality, chosen) }
                                    },
                                    onPick = { picturePicker.launch("image/*") },
                                    onClear = {
                                        picture = ""
                                        pictureUri = null
                                    }
                                )
                            }

                            if (kind == KIND_CARD) {
                                PostSubjectLine(
                                    topic = topic,
                                    category = category?.displayName.orEmpty(),
                                    accent = accent,
                                    onOpen = { subjectOpen = true },
                                    onClear = {
                                        topic = null
                                        wantsTopic = false
                                        if (text == offeredFact) text = ""
                                        offeredFact = ""
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                )
                                if (topicPresentation == TopicPresentation.CARD) {
                                    if (topic != null) {
                                        CommunityCardCanvas(
                                            card = draftPreviewCard(draft),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(20.dp)),
                                            widthFraction = 1f
                                        )
                                    }
                                } else if (topic != null) {
                                    // A topic shipped as words: its name is the
                                    // heading, and the writing below is the post.
                                    Text(
                                        text = topic?.name.orEmpty(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            PostWriteField(
                                value = text,
                                accent = accent,
                                placeholder = when (kind) {
                                    KIND_CARD -> if (topic == null) {
                                        "Choose a subject, then say your piece."
                                    } else {
                                        "Your words, in your own way."
                                    }
                                    KIND_QUOTE -> "The line worth keeping."
                                    else -> "What is on your mind?"
                                },
                                textStyle = when {
                                    kind == KIND_CARD -> MaterialTheme.typography.bodyLarge.copy(
                                        lineHeight = 26.sp
                                    )
                                    kind == KIND_QUOTE -> MaterialTheme.typography.titleLarge.copy(
                                        lineHeight = 32.sp,
                                        fontStyle = FontStyle.Italic,
                                        fontWeight = FontWeight.Medium
                                    )
                                    else -> MaterialTheme.typography.titleLarge.copy(
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
                                focusRequester = writeFocus,
                                onValueChange = { text = it.take(limit) }
                            )

                            if (kind == KIND_QUOTE) {
                                PostCreditLine(
                                    value = credit,
                                    accent = accent,
                                    onValueChange = { credit = it.take(120) }
                                )
                            }

                            // The caption is a line UNDER the page, not a second
                            // box beside it: the wall prints it above the body,
                            // and it is always optional.
                            PostCaptionLine(
                                value = caption,
                                onValueChange = { caption = it.take(180) }
                            )
                        }

                        duplicateNotice?.let { message ->
                            SocialNote(message, false)
                        }

                        // ── Kept on this device ─────────────────────────────
                        // The posts you took down, one tap from going back up. A
                        // small door at the FOOT of the page: it is a way out of
                        // a mistake, not a feature begging for attention, and it
                        // only exists once there is something behind it.
                        if (keptPosts.isNotEmpty()) {
                            TextButton(
                                onClick = { keptOpen = true },
                                colors = curioDialogActionButtonColors()
                            ) {
                                CurioIcon(
                                    name = CurioIcons.Restore,
                                    contentDescription = null,
                                    tint = accent,
                                    size = 16.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Deleted posts · ${keptPosts.size}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                        }
                    }
                }

                PostAddBar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 18.dp),
                    accent = accent,
                    open = addOpen,
                    remaining = remaining,
                    hasTopic = topic != null,
                    hasPicture = picture.isNotBlank(),
                    hasLink = linkUrl != null,
                    hasSource = sourceAdded || credit.isNotBlank(),
                    onToggle = { addOpen = !addOpen },
                    onPhoto = { addOpen = false; picturePicker.launch("image/*") },
                    onLink = { addOpen = false; linkDraft = ""; linkOpen = true },
                    onTopic = { addOpen = false; subjectOpen = true },
                    onSource = {
                        addOpen = false
                        if (sourceAdded || credit.isNotBlank()) { sourceAdded = false; credit = "" } else sourceAdded = true
                    },
                    onLook = { addOpen = false; lookOpen = true }
                )
            }

            if (subjectOpen) {
                SubjectSheet(
                    query = query,
                    results = topicResults,
                    accent = accent,
                    selected = topic,
                    onQuery = { query = it },
                    onPick = { picked ->
                        // The picker hands back an index entry (identity + display
                        // text), not the topic: the topic itself comes out of its
                        // own lane pool. A resident lane answers immediately; a
                        // cold one parses once, off the UI thread.
                        //
                        // The offered line FOLLOWS the topic: an empty field takes
                        // it, and so does a field still holding the line the LAST
                        // pick offered.
                        if (text.isBlank() || text == offeredFact) {
                            text = picked.teaser
                            offeredFact = picked.teaser
                        }
                        query = ""
                        subjectOpen = false
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch {
                            TopicJsonLoader.topicForEntry(picked)?.let { chosen ->
                                topic = chosen
                            }
                        }
                    },
                    onClear = {
                        topic = null
                        // v535 — clearing the subject makes the post a NOTE
                        // again, including the offered line, so nothing of the
                        // removed topic is left behind in the words.
                        wantsTopic = false
                        if (text == offeredFact) text = ""
                        offeredFact = ""
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        scope.launch { subjectOpen = false }
                    },
                    onDismiss = { subjectOpen = false }
                )
            }

            if (lookOpen) {
                LookSheet(
                    presentation = topicPresentation,
                    style = style,
                    aspect = aspect,
                    bodyScale = bodyScale,
                    accent = accent,
                    canEditCard = topic != null && category != null,
                    onPresentation = { topicPresentation = it },
                    onStyle = { style = it },
                    onAspect = { aspect = it },
                    onScale = { bodyScale = it },
                    onEditCard = {
                        lookOpen = false
                        shareSheetOpen = true
                    },
                    onDismiss = { lookOpen = false }
                )
            }

            if (linkOpen) {
                LinkPrompt(
                    value = linkDraft,
                    onValueChange = { linkDraft = it.take(400) },
                    onAdd = {
                        val typed = linkDraft.trim()
                        if (typed.isNotBlank()) {
                            val url = if (typed.startsWith("http://") || typed.startsWith("https://")) {
                                typed
                            } else {
                                "https://$typed"
                            }
                            text = if (text.isBlank()) url else text.trimEnd() + "\n\n" + url
                        }
                        linkOpen = false
                    },
                    onDismiss = { linkOpen = false }
                )
            }

            // The card editor rides at the root rather than inside the scrolling
            // column: a bottom sheet opened from a scrolling item is dismissed
            // the moment that item leaves view.
            val sheetTopic = topic
            val sheetCat = category
            if (shareSheetOpen && sheetTopic != null && sheetCat != null) {
                TopicShareSheet(
                    topicName = sheetTopic.name,
                    categoryName = sheetCat.displayName,
                    categoryGlyph = sheetCat.iconGlyph,
                    accent = sheetCat.themedAccent(),
                    quickFact = if (sheetCat.id == CategoryId.QUOTES) sheetTopic.name
                                else sheetTopic.teaser,
                    authority = "${context.packageName}.fileprovider",
                    context = context,
                    onDismiss = { shareSheetOpen = false },
                    categoryFamily = sheetCat.family,
                    topicByline = sheetTopic.byline,
                    // The sheet's style index is per-FAMILY (see
                    // [availableStylesForFamily]), not an index into the style
                    // enum — mapping it any other way opens the sheet on a
                    // different design than the post is wearing.
                    initialStyle = com.curio.app.ui.components
                        .availableStylesForFamily(sheetCat.family, sheetTopic.name)
                        .indexOf(style)
                        .coerceAtLeast(0),
                    initialAspect = aspect,
                    onAspectChanged = { aspect = it }
                )
            }
        }
    }

    if (keptOpen) {
        DeletedPostsDialog(
            posts = keptPosts,
            accent = accent,
            posting = posting,
            onDismiss = { keptOpen = false },
            onRepost = { kept ->
                keptOpen = false
                repostOf = kept.id
                posting = true
                focusManager.clearFocus(force = true)
                scope.launch {
                    // Nothing of the member's OWN words is going up here, so no
                    // draft is finished with (see the `draftKey` contract).
                    onPost(kept.draft, kept.id, "")
                    posting = false
                }
            },
            onForget = { kept ->
                keptPosts = keptPosts.filterNot { it.id == kept.id }
                scope.launch {
                    withContext(Dispatchers.IO) { SocialPostArchive.forgetDeleted(context, kept.id) }
                }
            }
        )
    }
}


/** The page: one surface, generous type, nothing inside it that is a setting. */
@Composable
private fun PostPageSurface(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

/**
 * The subject of a topic post, as one line that opens the search sheet.
 *
 * It replaced an inline picker card that unrolled a catalogue inside the
 * composer. What the writer needs here is one fact — what this post is about —
 * and the whole of the catalogue belongs behind a sheet, not in the page.
 */
@Composable
private fun PostSubjectLine(
    topic: CurioTopic?,
    category: String,
    accent: Color,
    onOpen: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Choose a subject", onClick = onOpen)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(34.dp)
                .background(accent, CircleShape)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (category.isBlank()) "SUBJECT" else "SUBJECT · ${category.uppercase()}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                ),
                color = accent.copy(alpha = 0.9f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = topic?.name ?: "Choose something curious",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (topic == null) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        if (topic == null) {
            Text(
                text = "Pick",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent
            )
        } else {
            // v535 — the × is the way OUT. The row still opens the picker
            // ("change"); this is the only control that unsets a subject, and
            // it sits inside the row, so it eats its own tap.
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Remove subject", onClick = onClear),
                contentAlignment = Alignment.Center
            ) {
                CurioIcon(
                    name = CurioIcons.Close,
                    contentDescription = "Remove subject",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 16.dp
                )
            }
        }
    }
}

/**
 * The writing itself. It is a TEXT FIELD, not a field-shaped box: no label, no
 * border, no counter under it — the type size is the post's type size, so what
 * the writer sees is what the wall prints.
 */
@Composable
private fun PostWriteField(
    value: String,
    accent: Color,
    placeholder: String,
    textStyle: TextStyle,
    focusRequester: FocusRequester,
    onValueChange: (String) -> Unit
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .focusRequester(focusRequester),
        textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Default
        ),
        decorationBox = { inner ->
            Box {
                if (value.isBlank()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                    )
                }
                inner()
            }
        }
    )
}

/** “— who said it”, set as part of the quote rather than as a labelled field. */
@Composable
private fun PostCreditLine(
    value: String,
    accent: Color,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "—",
            style = MaterialTheme.typography.titleMedium,
            color = accent.copy(alpha = 0.8f)
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            decorationBox = { inner ->
                Box {
                    if (value.isBlank()) {
                        Text(
                            text = "Who said it?",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                    inner()
                }
            }
        )
    }
}



/**
 * THE ADD BAR — one action that opens the rest (v533).
 *
 * The v531 composer kept three glyph buttons in a permanent dock, which meant
 * three controls were always on screen for things most posts never use. Now there
 * is a single `Add`: tapped, it opens the four things a post can gain — a photo, a
 * link, a subject, a source — and the topic card's Look door appears only once
 * there is a card to look at. Closed, the bar is one pill again.
 *
 * The count rides beside it and only inside the last 80 characters (research: a
 * permanent count is noise, a late one is a warning).
 */
@Composable
private fun PostAddBar(
    modifier: Modifier = Modifier,
    accent: Color,
    open: Boolean,
    remaining: Int,
    hasTopic: Boolean,
    hasPicture: Boolean,
    hasLink: Boolean,
    hasSource: Boolean,
    onToggle: () -> Unit,
    onPhoto: () -> Unit,
    onLink: () -> Unit,
    onTopic: () -> Unit,
    onSource: () -> Unit,
    onLook: () -> Unit
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (open) {
            Row(
                modifier = Modifier
                    .curioDarkGlow(10.dp, CircleShape)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PostAddAction("photo_library", "Photo", accent, hasPicture, onPhoto)
                PostAddAction("link", "Link", accent, hasLink, onLink)
                PostAddAction("auto_awesome", "Subject", accent, hasTopic, onTopic)
                PostAddAction("format_quote", "Source", accent, hasSource, onSource)
                if (hasTopic) PostAddAction("palette", "Look", accent, false, onLook)
            }
            Spacer(Modifier.height(10.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (remaining in 1..80) {
                Text(
                    text = "$remaining",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (remaining <= 20) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                onClick = onToggle,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurioIcon(
                        name = if (open) CurioIcons.Close else CurioIcons.Add,
                        contentDescription = if (open) "Close the add menu" else "Add to the post",
                        tint = accent,
                        size = 19.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (open) "Done" else "Add",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PostAddAction(
    icon: String,
    label: String,
    accent: Color,
    on: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (on) accent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        CurioIcon(
            name = icon,
            contentDescription = label,
            tint = if (on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            size = 21.dp
        )
    }
}

/**
 * THE LINK, AS A CHIP (v533).
 *
 * A link is not a post type — it is a URL in the words. The chip appears the moment
 * one is typed or added, names only the host, and its × removes it from the text.
 * Nothing is fetched: the sheet never asks the network what a URL is, so adding a
 * link cannot stall the composer or leak where the writer is pasting from.
 */
@Composable
private fun PostLinkChip(
    url: String,
    accent: Color,
    onRemove: () -> Unit
) {
    val host = remember(url) {
        runCatching { android.net.Uri.parse(url).host }.getOrNull()
            .orEmpty()
            .removePrefix("www.")
            .ifBlank { url }
    }
    Surface(
        shape = CircleShape,
        color = accent.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CurioIcon(
                name = "link",
                contentDescription = null,
                tint = accent,
                size = 16.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = host,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClickLabel = "Remove the link", onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                CurioIcon(
                    name = CurioIcons.Close,
                    contentDescription = "Remove the link",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 15.dp
                )
            }
        }
    }
}

/** Paste a link. It is added to the words, which is where a link lives. */
@Composable
private fun LinkPrompt(
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = {
            Text(
                text = "Add a link",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                decorationBox = { inner ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            if (value.isBlank()) {
                                Text(
                                    text = "Paste a link",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        }
                    }
                }
            )
        },
        confirmButton = {
            TextButton(onClick = onAdd, colors = curioDialogActionButtonColors()) {
                Text("Add", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = curioDialogActionButtonColors()) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

/**
 * SUBJECT — the catalogue, behind glass, one query away.
 *
 * It replaced an inline picker that unrolled the search field and eight results
 * INSIDE the composer, pushing the writer's own words below the fold. Here the
 * page keeps its height, the sheet is dismissed by the same gesture that opened
 * it, and the pick lands straight back on the page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectSheet(
    query: String,
    results: List<TopicIndexEntry>,
    accent: Color,
    selected: CurioTopic?,
    onQuery: (String) -> Unit,
    onPick: (TopicIndexEntry) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // v535 — THE PICKER IS READY TO BE TYPED IN. It used to open with the
    // keyboard down on a suggestion list, so choosing a subject was: open,
    // tap the field, then type. The field takes focus on open now, which is
    // the whole point of asking "what is it about?".
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { searchFocus.requestFocus() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = curioSheetMaxWidth(),
        containerColor = curioSheetContainerColor(MaterialTheme.colorScheme.surface),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        CurioGlassWindowBlur()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "What is it about?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Search
                ),
                decorationBox = { inner ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
                            if (query.isBlank()) {
                                Text(
                                    text = "Search the catalogue",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            inner()
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            // v535 — WHAT IS ALREADY CHOSEN, AND THE WAY OUT OF IT. The sheet
            // never said what the subject currently was, and there was no way
            // to un-choose one at all: the report was "it stays selected".
            if (selected != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent.copy(alpha = 0.10f))
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurioIcon(
                        name = CurioIcons.Check,
                        contentDescription = null,
                        tint = accent,
                        size = 16.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = selected.name,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClear) {
                        Text(
                            text = "Remove",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = accent
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Column(
                modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())
            ) {
                if (results.isEmpty() && query.isNotBlank()) {
                    Text(
                        text = "No topic matches \u201c" + query.trim() + "\u201d.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
                results.forEach { result ->
                    // Tight rows: one line of name (with its lane, so two topics
                    // with the same name are told apart at a glance) and one line
                    // of teaser.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClickLabel = result.name) { onPick(result) }
                            .padding(horizontal = 10.dp, vertical = 11.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = result.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (result.name == selected?.name) {
                                Spacer(Modifier.width(6.dp))
                                CurioIcon(
                                    name = CurioIcons.Check,
                                    contentDescription = "Chosen",
                                    tint = accent,
                                    size = 15.dp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = CurioCategories.byId(result.categoryId).displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = result.teaser,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * LOOK — everything about a topic card that is not its words, in one place.
 *
 * Presentation (card or plain note), the paper, the shape, the type size, and
 * the door into the full card editor. All of it used to be spread over three
 * blocks inside the composer; none of it is needed to write a post, which is why
 * it is here and not on the page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LookSheet(
    presentation: TopicPresentation,
    style: ShareCardStyle,
    aspect: ShareCardAspect,
    bodyScale: Float,
    accent: Color,
    canEditCard: Boolean,
    onPresentation: (TopicPresentation) -> Unit,
    onStyle: (ShareCardStyle) -> Unit,
    onAspect: (ShareCardAspect) -> Unit,
    onScale: (Float) -> Unit,
    onEditCard: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = curioSheetMaxWidth(),
        containerColor = curioSheetContainerColor(MaterialTheme.colorScheme.surface),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        CurioGlassWindowBlur()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "How it looks",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            PostChipRow(label = "Presentation") {
                PostChip("Card", presentation == TopicPresentation.CARD, accent) {
                    onPresentation(TopicPresentation.CARD)
                }
                PostChip("Note", presentation == TopicPresentation.NOTE, accent) {
                    onPresentation(TopicPresentation.NOTE)
                }
            }
            if (presentation == TopicPresentation.CARD) {
                PostChipRow(label = "Paper") {
                    PostChip(ShareCardStyle.PAPER.label, style == ShareCardStyle.PAPER, accent) {
                        onStyle(ShareCardStyle.PAPER)
                    }
                    PostChip(ShareCardStyle.VINYL.label, style == ShareCardStyle.VINYL, accent) {
                        onStyle(ShareCardStyle.VINYL)
                    }
                    PostChip(ShareCardStyle.COLLAGE.label, style == ShareCardStyle.COLLAGE, accent) {
                        onStyle(ShareCardStyle.COLLAGE)
                    }
                    PostChip(ShareCardStyle.MINIMAL.label, style == ShareCardStyle.MINIMAL, accent) {
                        onStyle(ShareCardStyle.MINIMAL)
                    }
                }
                PostChipRow(label = "Shape") {
                    PostChip(ShareCardAspect.CLASSIC.label, aspect == ShareCardAspect.CLASSIC, accent) {
                        onAspect(ShareCardAspect.CLASSIC)
                    }
                    PostChip(ShareCardAspect.PORTRAIT.label, aspect == ShareCardAspect.PORTRAIT, accent) {
                        onAspect(ShareCardAspect.PORTRAIT)
                    }
                }
                PostChipRow(label = "Type size") {
                    PostChip("Small", bodyScale < 0.95f, accent) { onScale(0.85f) }
                    PostChip("Normal", bodyScale in 0.95f..1.05f, accent) { onScale(1f) }
                    PostChip("Large", bodyScale > 1.05f, accent) { onScale(1.15f) }
                }
            }
            if (canEditCard) {
                Surface(
                    onClick = onEditCard,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CurioIcon(
                            name = CurioIcons.Edit,
                            contentDescription = null,
                            tint = accent,
                            size = 18.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Edit the card",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PostChipRow(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.1.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun PostChip(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val ink = if (accent.luminance() > 0.55f) Color.Black else Color.White
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (active) ink else MaterialTheme.colorScheme.onSurface
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
            ),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

/**
 * THE POSTS KEPT ON THIS DEVICE — what you deleted, with the two things you can
 * do about it: put it back on the wall, or forget it here for good.
 *
 * Deliberately a plain list with no counts, no times-ago and no card art: these
 * are your own words that you took down, and the only question worth answering
 * is which one you meant.
 */
@Composable
private fun DeletedPostsDialog(
    posts: List<SocialPostArchive.DeletedPost>,
    accent: Color,
    posting: Boolean,
    onDismiss: () -> Unit,
    onRepost: (SocialPostArchive.DeletedPost) -> Unit,
    onForget: (SocialPostArchive.DeletedPost) -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!posting) onDismiss() },
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = {
            Text(
                "Your deleted posts",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "They were removed from Curio's servers when you deleted them. " +
                        "These copies are on this phone, and nothing is shared unless you post one again.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                posts.forEach { kept ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = kept.title.ifBlank { "A deleted post" },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            kept.draft.factText.takeIf { it.isNotBlank() }?.let { words ->
                                Text(
                                    text = words,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TextButton(
                                    onClick = { onRepost(kept) },
                                    enabled = !posting,
                                    colors = curioDialogActionButtonColors()
                                ) {
                                    Text(
                                        text = "Post again",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = accent
                                    )
                                }
                                TextButton(
                                    onClick = { onForget(kept) },
                                    enabled = !posting,
                                    colors = curioDialogActionButtonColors()
                                ) {
                                    Text(
                                        text = "Forget it",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            CurioGlassWindowBlur()
            TextButton(onClick = onDismiss, colors = curioDialogActionButtonColors()) {
                Text("Done", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    )
}

private enum class TopicPresentation {
    CARD,
    NOTE
}

private fun buildTopicNoteBody(topic: CurioTopic?, text: String): String {
    val title = topic?.name.orEmpty().trim()
    return when {
        title.isBlank() -> text.trim()
        text.isBlank() -> title
        else -> "$title\n\n${text.trim()}"
    }
}

/**
 * The page draws the SAME [CommunityCard] the wall will build from the posted
 * row — the canonical share-card pipeline, never a lookalike. The author fields
 * come from this device's own identity; the server stamps the real ones on the
 * posted row.
 */
@Composable
private fun draftPreviewCard(draft: CommunityCardDraft): CommunityCard {
    val context = LocalContext.current
    return CommunityCard(
        id = "preview",
        topicName = draft.topicName,
        categoryName = draft.categoryName,
        categoryGlyph = draft.categoryGlyph,
        accentHex = draft.accentHex,
        factText = draft.factText,
        caption = draft.caption,
        kind = draft.kind,
        style = draft.style,
        aspect = draft.aspect,
        bodyScale = draft.bodyScale,
        byline = draft.byline,
        authorId = "",
        authorHandle = "",
        authorDisplayName = AppPreferences.getDisplayName(context),
        authorName = AppPreferences.getUsername(context),
        authorAvatar = AppPreferences.getSocialAvatarStyle(context),
        createdAtMillis = System.currentTimeMillis(),
        expiresAtMillis = System.currentTimeMillis() + 86_400_000L,
        likeCount = 0,
        likedByMe = false,
        dislikeCount = 0,
        dislikedByMe = false,
        commentCount = 0,
        mine = true
    )
}

/**
 * THE TOP BAR — a close disc, and the one action that matters.
 *
 * No title, no subtitle, no kind name repeated: the page below already says what
 * this is, and the composer research is unambiguous that the Post action must be
 * on screen at all times (the old one scrolled with the form). It is drawn
 * against the page rather than in an app bar, so the page is the tallest thing
 * the writer sees.
 */
@Composable
private fun PostTopBar(
    posting: Boolean,
    canPost: Boolean,
    accent: Color,
    accentInk: Color,
    onDismiss: () -> Unit,
    onPost: () -> Unit
) {
    val ready = canPost && !posting
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = "Close", onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            CurioIcon(
                name = CurioIcons.Close,
                contentDescription = "Close",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 21.dp
            )
        }
        Spacer(Modifier.weight(1f))
        Surface(
            onClick = onPost,
            enabled = ready,
            shape = CircleShape,
            color = if (ready) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (ready) accentInk else MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Text(
                text = if (posting) "Posting…" else "Post",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 11.dp)
            )
        }
    }
}

/** The caption: a line under the page, under a hairline, always optional. */
@Composable
private fun PostCaptionLine(
    value: String,
    onValueChange: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        )
        Spacer(Modifier.height(10.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurfaceVariant),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Default
            ),
            decorationBox = { inner ->
                Box {
                    if (value.isBlank()) {
                        Text(
                            text = "Add a caption",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                    inner()
                }
            }
        )
    }
}
