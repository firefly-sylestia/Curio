package com.curio.app.features.community

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.SocialPostArchive
import com.curio.app.data.CategoryId
import com.curio.app.data.CurioCategories
import com.curio.app.data.supabase.CommunityApi
import com.curio.app.data.supabase.CommunityReportReasons
import com.curio.app.data.supabase.CurioModerationStatus
import com.curio.app.data.supabase.CommunityCard
import com.curio.app.data.supabase.CommunityCardDraft
import com.curio.app.data.supabase.CurioPerson
import com.curio.app.data.supabase.KIND_CARD
import com.curio.app.data.supabase.KIND_NOTE
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.data.supabase.SocialApi
import com.curio.app.ui.components.CurioTranslatedText
import com.curio.app.features.settings.SettingsHeroHeader
import com.curio.app.features.settings.SettingsOptionCard
import com.curio.app.features.settings.SettingsOptionInfoRow
import com.curio.app.features.settings.SettingsOptionRow
import com.curio.app.features.settings.SettingsSectionHeading
import com.curio.app.features.settings.heroPageBackground
import com.curio.app.features.settings.settingsHeroPillFill
import com.curio.app.features.settings.settingsHeroTotalHeight
import com.curio.app.features.settings.settingsRoseAccent
import com.curio.app.ui.components.liquidglass.CurioGlassWindowBlur
import com.curio.app.ui.theme.isCurioDarkTheme
import com.curio.app.ui.components.curioDarkGlow
import com.curio.app.ui.components.curioPressClickable
import com.curio.app.ui.components.isLiquidGlassPillsActive
import com.curio.app.ui.components.liquidGlassCapsule
import com.curio.app.navigation.CurioRoutes
import com.curio.app.ui.adaptive.isWide
import com.curio.app.ui.adaptive.wideContentEdgePadding
import com.curio.app.ui.adaptive.windowWidthSizeClass
import com.curio.app.ui.components.CurioNavTint
import com.curio.app.ui.components.CurioWatermarkBackdrop
import com.curio.app.ui.components.ShareCardAspect
import com.curio.app.ui.components.ShareCardStyle
import com.curio.app.ui.components.TopicShareCard
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.curioDialogActionColor
import com.curio.app.data.supabase.RealtimeWatch
import com.curio.app.data.supabase.SupabaseRealtime
import com.curio.app.ui.theme.curioDialogContainerColor
import com.curio.app.ui.theme.curioFillInk
import com.curio.app.ui.theme.curioGlyphInk
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * COMMUNITY — the 24-hour wall of text share cards.
 *
 * A card here is TEXT + TOPIC + STYLE data only (see `CommunityCardDraft`):
 * it is rebuilt on every device with the app's own share-card renderer, and
 * the schema has no column that could carry an image, audio or screenshot.
 * Cards expire 24 hours after posting and the feed asks only for live ones.
 *
 * Entry is gated twice — the account must be signed in AND Online Mode must
 * be on — and the server enforces the same gate through RLS, so a client
 * that lied about either would still get nothing back.
 */
@Composable
fun CommunityScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // v389d — THE SESSION IS RESTORED BEFORE THE FIRST READ of it, not in an
    // effect that runs after the first frame. With a stored session the page
    // painted the signed-OUT copy first ("Sign in to see the social wall") and
    // then swapped in "Last 24 hours" — the section the user reported arriving
    // late every time Social opened. [OnlineAccount.restore] is idempotent and
    // only touches storage when it has no session yet, so the effect that used
    // to sit further down is gone with it.
    //
    // v390 — AND A `remember` MAY NOT RETURN Unit (lint's RememberReturnType
    // check, which fails the release lint job outright: "remember calls must not
    // return Unit"). The call still has to happen exactly here — during the first
    // composition and BEFORE the account is read on the next line, which is what
    // puts the signed-in wall on the first frame — so it is wrapped so the
    // composition has a value to hold instead of a bare side effect.
    remember(context) {
        OnlineAccount.restore(context)
        true
    }
    val account = OnlineAccount.state
    val token = account.session?.accessToken
    val wide = windowWidthSizeClass().isWide
    val listState = rememberLazyListState()
    val glassBackdrop = rememberLayerBackdrop()

    // The observable mirror, not a local copy: the Online Mode switch on the
    // account page and the bottom-bar opt-in both feed this page, so it has to
    // follow whatever they last wrote.
    val onlineMode = AppPreferences.onlineModeEnabledState
    // True while the opt-in Community tab is on the bottom bar: then this page
    // IS a tab root, so it drops the settings rail and the back pill (tapping
    // a tab must not offer a "back" — the bar is the navigation) and clears
    // the floating bar at the bottom of the list.
    val asTab = AppPreferences.communityTabVisible
    // v389d — THE WALL IS THE DEVICE'S OWN PAGE ON THE FIRST FRAME. `cards`
    // started empty and was filled from the cache inside a LaunchedEffect (which
    // runs AFTER the first frame), so every open painted "Nothing here yet" for
    // a beat and then swapped in the wall the phone already had (user report:
    // "in community the last 24 hours nothing here yet appears late"). The read
    // is the one the effect already made — its own memory map answers every
    // repeat — it just happens before the frame instead of after it.
    var cards by remember { mutableStateOf(SocialFeedCache.read(context)) }
    var loading by remember { mutableStateOf(false) }
    // True once an answer has actually been seen: the cache's page, or the
    // server's. An empty wall and an unread wall are not the same thing, so the
    // "Nothing here yet" card waits for one.
    var answered by remember { mutableStateOf(false) }
    // The FOLLOWING filter (v389): off shows the whole wall; on shows only the
    // posts of members this account follows. The ids are read once when the
    // wall opens (and after each refresh), so the filter costs the feed
    // nothing extra.
    var followingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var followingOnly by remember { mutableStateOf(false) }
    // ONLY a pull-down sets this: the wall's own refresh indicator belongs to
    // the user's gesture, never to a background read (a like used to flash a
    // spinner because every action funnelled through `load()`).
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // True while the WALL on screen is the device's own copy (the first
    // request failed), so the page can say so instead of pretending.
    var offlineCopy by remember { mutableStateOf(false) }
    // v535 — the Post disc opens the composer page itself. `composeKind` is
    // only the flag that says "the composer is open"; the kind inside is
    // derived from what the sheet holds (see CommunityPostScreen).
    var composeKind by remember { mutableStateOf<String?>(null) }
    var composeLocked by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf<CommunityCard?>(null) }
    var deleteTarget by remember { mutableStateOf<CommunityCard?>(null) }
    var commentsFor by remember { mutableStateOf<CommunityCard?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    // A server push bumps this; the wall then refreshes QUIETLY (no spinner, no
    // scroll reset, no offline flag) so a post landing while you read is simply
    // there the next time you look up.
    var pushed by remember { mutableStateOf(0) }
    // v389d — seeded from the right the server LAST confirmed (see
    // AppPreferences.KEY_COMMUNITY_ADMIN), so the Moderation section is on the
    // page the moment it opens instead of a round trip later. This open's own
    // check below still corrects it; the database is the authority.
    var isCommunityAdmin by remember { mutableStateOf(AppPreferences.communityAdminState) }
    // May THIS account remove someone else's reply — the sheet's one moderator
    // move. The database asks again; this only decides what is offered.
    var canModerateReplies by remember { mutableStateOf(AppPreferences.communityAdminRepliesState) }
    // My OWN moderation state — only ever used to explain a hidden account to
    // the person it applies to.
    var moderation by remember { mutableStateOf<CurioModerationStatus?>(null) }

    // The post button slips away while the wall is being scrolled DOWN and
    // comes back the moment the finger goes up or the wall reaches the top —
    // the Home "+" behaviour, applied to the wall's own list. A wall is a long
    // read, and a button nobody asked for must not sit on top of it.
    var postVisible by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        var previous = listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset
        snapshotFlow {
            listState.firstVisibleItemIndex * 100_000 + listState.firstVisibleItemScrollOffset
        }.collect { now ->
            val delta = now - previous
            if (delta > 6) postVisible = false
            else if (delta < -6 || now <= 0) postVisible = true
            previous = now
        }
    }

    // The follow map the Following filter reads: one small request when the
    // wall opens, refreshed alongside the feed so a follow made on a profile
    // is honoured the next time the wall reloads.
    LaunchedEffect(token, account.session?.userId) {
        val active = token
        val me = account.session?.userId
        if (active != null && me != null) {
            CommunityApi.followingIds(active, me).onSuccess { followingIds = it }
        } else {
            followingIds = emptySet()
        }
    }
    LaunchedEffect(token, account.session?.userId) {
        val active = token
        val userId = account.session?.userId
        if (active != null && userId != null) {
            CommunityApi.myAdminRow(active, userId).onSuccess { row ->
                isCommunityAdmin = row != null
                canModerateReplies = row?.allows("replies") == true
                // Remembered, so the next open has the door already.
                AppPreferences.setCommunityAdmin(context, row != null, canModerateReplies)
            }
            SocialApi.moderationStatus(active, userId).onSuccess { moderation = it }
        } else {
            isCommunityAdmin = false
            canModerateReplies = false
            moderation = null
            AppPreferences.setCommunityAdmin(context, false, false)
        }
    }

    val eligible = account.signedIn && onlineMode && token != null
    // A ban with a wall tier takes the compose door away: the server refuses
    // the write anyway, and offering a button that can only fail is worse than
    // not offering it. Until my own status has been read, the door is open.
    val canWriteWall = moderation?.let { !it.readOnly && !it.locked } ?: true

    suspend fun load() {
        val active = token ?: return
        loading = true
        CommunityApi.feed(active, account.session?.userId).fold(
            onSuccess = {
                cards = it
                error = null
                offlineCopy = false
                // The page the device just saw is kept, so the next open (in a
                // lift, in a tunnel, in airplane mode) still shows a wall.
                SocialFeedCache.write(context, it)
                // Every author on the wall is remembered too, so a profile or
                // a conversation opened from a card names them at once.
                SocialPeopleCache.remember(
                    context,
                    it.map { card ->
                        CurioPerson(
                            userId = card.authorId,
                            displayName = card.authorName,
                            username = card.authorName.ifBlank { card.authorHandle },
                            avatarStyle = card.authorAvatar
                        )
                    }
                )
            },
            onFailure = { failure ->
                // The device's own copy is already on screen: say nothing at
                // all unless there was nothing to fall back on.
                if (cards.isEmpty()) error = failure.message else offlineCopy = true
            }
        )
        loading = false
        answered = true
    }

    /**
     * The background refresh a realtime push triggers: the same read as [load],
     * but it never touches the loading state, the error, or the offline flag —
     * a wall that is already on screen must not flash or move because somebody
     * posted.
     */
    suspend fun refreshQuietly() {
        val active = token ?: return
        CommunityApi.feed(active, account.session?.userId).onSuccess { fresh ->
            cards = fresh
            error = null
            offlineCopy = false
            SocialFeedCache.write(context, fresh)
        }
    }

    /**
     * Moves ONE card on screen without asking the server anything.
     *
     * This is what makes the wall feel instant: a like, a dislike or a count
     * change answers the tap immediately and the network catches up behind it.
     * A failed call resyncs through [refreshQuietly], so the screen is never
     * left disagreeing with the row.
     */
    fun patchCard(cardId: String, transform: (CommunityCard) -> CommunityCard) {
        cards = cards.map { if (it.id == cardId) transform(it) else it }
    }

    // v412b — the Social tab PUBLISHES ITS NAV ACCENT: it was the one bottom
    // tab that published none, so its active pill fell back to the theme's
    // secondaryContainer — in dark mode a butter wash with a pale-butter ink
    // on top, which read as a yellow tab whose label was invisible.
    // v413 — AND IT PUBLISHES THE APP'S OWN ACCENT, NOT THE DIALOG INK.
    // v412b filled the pill with `curioDialogActionColor()` — the accent at
    // its ACTION depth (saturation 0.35–0.60 at lightness 0.36), which is
    // right for a button's words and wrong for an indicator: the other three
    // tabs publish a page FILL (Home's hero rose, Spin's deck lane, the
    // Cabinet's filter lane), so their pills are soft pale accents with a deep
    // ink, while the Social pill came out a heavy deep-pink slab wearing white
    // text (member: "fix the social tab active indicator not following the app
    // active indicator and its text color"). The theme's own primary IS the
    // app's active accent — the same value every unpublished page and
    // [curioActivePillFill]'s fallback use — so the pill and its label ink
    // (pastelFillInk, the family's own pairing) now resolve like the other
    // three. Resolved IN COMPOSITION because the effect's body is not.
    val socialNavAccent = MaterialTheme.colorScheme.primary
    DisposableEffect(socialNavAccent) {
        CurioNavTint.publishSocialAccent(socialNavAccent)
        onDispose { CurioNavTint.publishSocialAccent(null) }
    }

    LaunchedEffect(eligible, token) {
        if (eligible) {
            // The device's copy is ALREADY on screen (seeded at composition),
            // so this read only runs when the page opened with nothing; either
            // way the server's answer replaces it in place.
            if (cards.isEmpty()) cards = SocialFeedCache.read(context)
            load()
        } else {
            cards = emptyList()
        }
    }

    // REALTIME — the wall is no longer a snapshot from the moment it composed.
    // The server announces a new (or deleted) card and the wall quietly pulls
    // the live page again, so a post appears while you are looking at it.
    DisposableEffect(eligible, token) {
        val active = token
        val owner = "wall"
        if (eligible && active != null) {
            SupabaseRealtime.watch(
                owner = owner,
                accessToken = active,
                watches = listOf(
                    RealtimeWatch(table = "community_cards", events = listOf("INSERT", "DELETE"))
                )
            ) {
                scope.launch { pushed++ }
            }
        }
        onDispose { SupabaseRealtime.unwatch(owner) }
    }

    LaunchedEffect(pushed, eligible, token) {
        if (!eligible || token == null || pushed == 0) return@LaunchedEffect
        // One refresh per burst: the push is a hint, and a lively wall would
        // otherwise rebuild all forty cards once per post.
        delay(400)
        refreshQuietly()
    }

    // v386 — the wall's doors (Chats / Friends / You), rendered INSIDE the
    // hero banner through SettingsHeroHeader's footer slot so they paint WITH
    // the header. They used to be a list item under “Last 24 hours”, which
    // meant they only showed up once the account check landed — the row was
    // missing every time the wall opened. Defined once here because both hero
    // placements (the pinned phone overlay, the wide in-list hero) wear it.
    val doorsFooter: @Composable (Color) -> Unit = { ink ->
        SocialDoorsRow(
            ink = ink,
            onChats = { navController.navigate(CurioRoutes.CHATS) },
            onFriends = { navController.navigate(CurioRoutes.FRIENDS) },
            onYou = {
                // Guarded: an unmatched person/ route would throw.
                val me = account.session?.userId
                if (!me.isNullOrBlank()) {
                    navController.navigate(CurioRoutes.socialProfile(me)) {
                        launchSingleTop = true
                    }
                }
            },
            onActivity = {
                navController.navigate(CurioRoutes.SOCIAL_ACTIVITY) {
                    launchSingleTop = true
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                heroPageBackground(
                    androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.background,
                        settingsRoseAccent(),
                        0.10f
                    )
                )
            )
    ) {
        if (!wide) {
            CurioWatermarkBackdrop(
                activeCat = CurioCategories.byId(CategoryId.WILDCARD),
                alphaScale = 0.45f
            )
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                scope.launch {
                    load()
                    refreshing = false
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .layerBackdrop(glassBackdrop)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = wideContentEdgePadding(),
                end = wideContentEdgePadding(),
                // v386 — the hero carries the doors row (see [SocialDoorsRow]),
                // so the wall starts below the EXTENDED banner on phones; wide
                // windows scroll the hero as the list's first item instead.
                top = if (wide) 0.dp else settingsHeroTotalHeight(
                    SocialDoorRowHeight,
                    banner = socialHeroBannerHeight(asTab)
                ),
                // As a tab root the last card has to clear the floating pill
                // bar (the NavHost drops the system nav inset on tab routes
                // because the bar carries it) — same 84dp the Cabinet uses.
                bottom = 28.dp + if (asTab) {
                    84.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                } else {
                    0.dp
                }
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (wide) {
                item(key = "hero", contentType = "hero") {
                    SettingsHeroHeader(
                        title = "",
                        subtitle = "",
                        onBack = if (asTab) null else ({ navController.popBackStack() }),
                        footer = doorsFooter,
                        footerHeight = SocialDoorRowHeight,
                        bannerHeightOverride = socialHeroBannerHeight(asTab),
                        // v546 — a whisper of the collage: the strip is a strip and
                        // the doors are the header now.
                        watermarkAlphaScale = SocialHeroWatermarkScale
                    )
                }
            }
            // v542 — the Moderation door left the wall's list: it floats beside
            // the + for admins (see the pinned pill near the post disc).
            // A hidden member is told WHY, in their own words: the ban lives on
            // their profile row, so the app can explain it instead of letting
            // posting fail with a raw server error.
            // A ban, explained in the TIER's own words. The member is told
            // exactly how far it reaches and — when it is on a clock — when it
            // lifts itself, instead of being left to guess at a raw refusal.
            moderation?.takeIf { it.banned }?.let { status ->
                item(key = "hidden-notice") {
                    SettingsOptionCard {
                        SettingsOptionInfoRow(
                            if (status.locked) CurioIcons.Lock else CurioIcons.VisibilityOff,
                            when {
                                status.locked -> "This account is banned"
                                status.readOnly -> "Your account is read-only"
                                status.socialOnly -> "Friends and messages are paused"
                                else -> "Your account is hidden"
                            },
                            buildString {
                                append(status.reason ?: "A moderator acted on this account.")
                                append(' ')
                                append(
                                    when {
                                        status.locked ->
                                            "No post, reply, reaction, message or edit is accepted " +
                                                "while it stands. Reach out if you think this is a mistake."
                                        status.readOnly ->
                                            "You can still read the wall, but posting, replying, " +
                                                "reacting, friends and messages are paused meanwhile."
                                        status.socialOnly ->
                                            "The wall works as usual; friends, requests and messages " +
                                                "are paused meanwhile."
                                        else ->
                                            "Your posts and replies are hidden and you cannot post " +
                                                "meanwhile. Reach out if you think this is a mistake."
                                    }
                                )
                                status.untilMillis?.let { until ->
                                    append(" It lifts by itself on ")
                                    append(
                                        java.time.Instant.ofEpochMilli(until)
                                            .atZone(java.time.ZoneId.systemDefault())
                                            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm"))
                                    )
                                    append('.')
                                }
                            }
                        )
                    }
                }
            }
            if (!eligible) {
                item { SettingsSectionHeading("Before you look") }
                item {
                    SettingsOptionCard {
                        when {
                            !OnlineAccount.configured ->                                 SettingsOptionInfoRow(
                                    // v538 — not another warning triangle: the
                                    // Moderation pill owns that glyph on this page.
                                    CurioIcons.Info,
                                    "Not set up in this build",
                                    "This build has no Curio online project, so there is no social wall to load."
                                )
                            !account.signedIn -> {
                                SettingsOptionInfoRow(
                                    CurioIcons.Info,
                                    "Sign in to see the social wall",
                                    "Cards are only shown to accounts with Online mode on."
                                )
                                SettingsOptionRow(
                                    // v538 — the Person glyph already belongs to
                                    // the "You" door on this banner; signing in is
                                    // the ONLINE door.
                                    icon = CurioIcons.Public,
                                    title = "Sign in or create an account",
                                    subtitle = "",
                                    onClick = { navController.navigate(CurioRoutes.SETTINGS_ONLINE) }
                                )
                            }
                            else -> {
                                SettingsOptionInfoRow(
                                    CurioIcons.Info,
                                    "Online mode is off",
                                    "Nothing here loads while Online mode is off, and nothing of yours is shared either."
                                )
                                SettingsOptionRow(
                                    icon = CurioIcons.Refresh,
                                    title = "Turn Online mode on",
                                    subtitle = "",
                                    onClick = { navController.navigate(CurioRoutes.SETTINGS_ONLINE) }
                                )
                            }
                        }
                    }
                }
            } else {
                // ── v539 — ONE ROW: THE HEADING AND THE FILTER ──────────────
                // The filter used to have a row of its own under the heading, which
                // spent a whole band on one control and left the wall's first card
                // a row further down than it needed to be. They share the row now:
                // the heading on the left, the two-segment pill on the right.
                item(key = "latest-head") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = wideContentEdgePadding()),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsSectionHeading(
                            "Latest",
                            modifier = Modifier.weight(1f)
                        )
                        // The wall's one filter: EVERYTHING, or only the members
                        // you follow — both choices visible, one tap to switch.
                        if (followingIds.isNotEmpty()) {
                            SocialWallFilterPill(
                                followingOnly = followingOnly,
                                onSelect = { onlyFollowed -> followingOnly = onlyFollowed }
                            )
                        }
                    }
                }
                if (offlineCopy) {
                    // Honest, quiet, and only when it is true: the wall below is
                    // the device's own copy because the request failed.
                    item(key = "offline-copy") {
                        SocialNote(
                            "Offline. Showing the wall as you last saw it.",
                            false
                        )
                    }
                }
                // v386 — the doors row (Chats / Friends / You) is gone from
                // here: it rides the hero itself now, so it is on screen the
                // moment the wall opens instead of after the account check.

                notice?.let { message ->
                    item {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                error?.let { message ->
                    item {
                        // Quiet on-surface ink — a red slab atop the wall read
                        // as a tester build's log, not a sentence.
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // The list actually shown: the whole live wall, or only the
                // followed members' slice of it. The filter is applied HERE
                // (not on the fetch) so a fresh post by a followed member
                // still lands through the same feed read.
                val visibleCards = if (followingOnly) {
                    cards.filter { it.authorId in followingIds }
                } else cards

                if (visibleCards.isEmpty() && !loading && error == null && answered) {
                    item {
                        SettingsOptionCard {
                            SettingsOptionInfoRow(
                                CurioIcons.Info,
                                if (followingOnly) "Nothing from who you follow" else "Nothing here yet",
                                if (followingOnly) {
                                    "Nobody you followed has posted yet."
                                } else {
                                    "Nothing posted yet. Be the first to pin one up."
                                }
                            )
                        }
                    }
                }

                items(visibleCards, key = { it.id }) { card ->
                    // Each row rises into place as the feed builds, so a
                    // refresh reads as cards arriving rather than a page
                    // blinking in.
                    Box(Modifier.animateItem()) {
                        CommunityCardItem(
                            card = card,
                            onOpen = { navController.navigate(CurioRoutes.communityCard(card.id)) },
                            onAuthor = {
                                if (card.authorId.isNotBlank()) {
                                    navController.navigate(CurioRoutes.socialProfile(card.authorId)) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onComments = { commentsFor = card },
                            // The pill answers the tap NOW and the server is told
                            // afterwards: a like used to wait for a round trip AND
                            // a full feed rebuild before the count moved, which is
                            // exactly the "slow" the wall was feeling. A rejected
                            // call resyncs the wall from the server instead of
                            // leaving the tap on screen as a lie.
                            onLike = {
                                val active = token ?: return@CommunityCardItem
                                val userId = account.session?.userId ?: return@CommunityCardItem
                                val liking = !card.likedByMe
                                patchCard(card.id) { it.toggleLike() }
                                scope.launch {
                                    val call = if (liking) {
                                        CommunityApi.like(active, card.id, userId)
                                    } else {
                                        CommunityApi.unlike(active, card.id, userId)
                                    }
                                    call.fold(
                                        onSuccess = { SocialFeedCache.write(context, cards) },
                                        onFailure = { failure ->
                                            error = failure.message
                                            refreshQuietly()
                                        }
                                    )
                                }
                            },
                            onDislike = {
                                val active = token ?: return@CommunityCardItem
                                val userId = account.session?.userId ?: return@CommunityCardItem
                                val disliking = !card.dislikedByMe
                                patchCard(card.id) { it.toggleDislike() }
                                scope.launch {
                                    val call = if (disliking) {
                                        CommunityApi.dislike(active, card.id, userId)
                                    } else {
                                        CommunityApi.undislike(active, card.id, userId)
                                    }
                                    call.fold(
                                        onSuccess = { SocialFeedCache.write(context, cards) },
                                        onFailure = { failure ->
                                            error = failure.message
                                            refreshQuietly()
                                        }
                                    )
                                }
                            },
                            onReport = { reporting = card },
                            onDelete = { deleteTarget = card }
                        )
                    }
                }
            }
        }
    }

        // The pinned hero — phone-only: wide windows scroll it as the wall's
        // first item instead, and the doors stay in the banner wherever it sits.
        if (!wide) {
            SettingsHeroHeader(
                title = "",
                subtitle = "",
                onBack = if (asTab) null else ({ navController.popBackStack() }),
                footer = doorsFooter,
                footerHeight = SocialDoorRowHeight,
                bannerHeightOverride = socialHeroBannerHeight(asTab),
                watermarkAlphaScale = SocialHeroWatermarkScale,
                glassBackdrop = glassBackdrop
            )
        }

        // ── v542 — THE MODERATION DOOR FLOATS BESIDE THE + ─────────────────
        //
        // The member: *"move the moderation into a pill floating beside + icon for
        // admins"*. It used to be a full-width row at the top of the wall — a
        // moderator saw a card before the first post. Now it is a compact glass
        // pill seated 56dp left of the disc (46dp disc + a 10dp gap), it carries
        // the wall's own clear-glass treatment, it wears a neutral glyph ink
        // instead of a warning colour, and it leaves with the disc when the wall
        // scrolls down. Shown only where the door was shown: an admin on the wall.
        if (eligible && isCommunityAdmin) {
            AnimatedVisibility(
                visible = postVisible,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = wideContentEdgePadding() + 56.dp,
                        bottom = 20.dp + if (asTab) {
                            84.dp + WindowInsets.navigationBars.asPaddingValues()
                                .calculateBottomPadding()
                        } else 0.dp
                    )
            ) {
                val doorGlassOn = isLiquidGlassPillsActive()
                val doorShape = RoundedCornerShape(50)
                val doorFill = MaterialTheme.colorScheme.surface
                val doorInk = curioGlyphInk()
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .then(
                            if (doorGlassOn) {
                                Modifier.liquidGlassCapsule(
                                    doorFill,
                                    backdrop = glassBackdrop,
                                    alwaysClear = true
                                )
                            } else {
                                Modifier
                                    .curioDarkGlow(4.dp, doorShape)
                                    .background(doorFill, doorShape)
                            }
                        )
                        .clip(doorShape)
                        .clickable(onClickLabel = "Moderation") {
                            navController.navigate(CurioRoutes.MODERATION)
                        }
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurioIcon(
                        name = CurioIcons.Flag,
                        contentDescription = null,
                        tint = doorInk,
                        size = 16.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Moderation",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = doorInk,
                        maxLines = 1
                    )
                }
            }
        }

        // The one way to post: a floating pill above the wall, labelled with
        // what it actually does (sharing a TOPIC as a card). It clears the
        // floating nav bar when this page is a tab root, and it leaves while
        // the wall is scrolling down.
        if (eligible && canWriteWall) {
            AnimatedVisibility(
                visible = postVisible,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = wideContentEdgePadding(),
                        bottom = 20.dp + if (asTab) {
                            84.dp + WindowInsets.navigationBars.asPaddingValues()
                                .calculateBottomPadding()
                        } else 0.dp
                    )
            ) {
            // v525 — A ROUND GLASS DISC, not a labelled pill (the member:
            // "redesign the post button" … a disc that matches the round Social
            // doors). One glyph, one touch, and the sheet explains the rest.
            val postGlassOn = isLiquidGlassPillsActive()
            val postFill = curioDialogActionColor()
            val postShape = RoundedCornerShape(50)
            // ── v530 — SMALLER, AND IT ANSWERS THE FINGER ───────────────────
            //
            // The member: *"redesign the post icon much smaller and liquid glass
            // touch effect"*. The disc drops 58 → 46dp with a 20dp glyph, and it
            // now takes the glass's own PRESS: the interaction source is handed to
            // `liquidGlassCapsule`, which springs the lens and widens the
            // refraction under the finger (the same feel the nav pills and the back
            // controls already have), while the disc itself dips to 0.90 and
            // releases on the calm spring. No ripple — the glass IS the feedback.
            val postInteraction = remember { MutableInteractionSource() }
            val postPressed by postInteraction.collectIsPressedAsState()
            val postScale by animateFloatAsState(
                targetValue = if (postPressed) 0.90f else 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 700f),
                label = "postDiscPress"
            )
            Surface(
                shape = postShape,
                color = if (postGlassOn) Color.Transparent else postFill,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = if (postGlassOn) 0.dp else 5.dp,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        scaleX = postScale
                        scaleY = postScale
                    }
                    .then(
                        if (postGlassOn) {
                            // v527 — the disc is a SIBLING of the wall's capture
                            // (the list records into `glassBackdrop`; this disc is
                            // drawn after it), so it can sample that layer and get
                            // the real frost instead of the simulated coat it was
                            // falling back to. Never `useGlobalCapture` here.
                            Modifier.liquidGlassCapsule(
                                postFill,
                                backdrop = glassBackdrop,
                                // v538 — CLEAR glass (the member: *"make the plus
                                // button in both home and social page clear liquid
                                // glass, i saw little color look to it"*): the accent
                                // stays the hue, the wash goes.
                                alwaysClear = true,
                                interactionSource = postInteraction
                            )
                        } else {
                            Modifier.curioDarkGlow(5.dp, postShape)
                        }
                    )
                    .clip(postShape)
                    .clickable(
                        interactionSource = postInteraction,
                        indication = null,
                        onClickLabel = "New post"
                    ) {
                        // v535 — STRAIGHT TO THE PAGE. The three-door sheet that
                        // asked "photo, note or topic?" before anything was
                        // written is gone: every one of those is an Add action
                        // ON the composer now, so the question was a gate in
                        // front of a page that already asks better.
                        composeKind = KIND_NOTE
                        composeLocked = false
                    },
                content = {
                    Box(contentAlignment = Alignment.Center) {
                        CurioIcon(
                            name = CurioIcons.Add,
                            contentDescription = "New post",
                            // v538 — the accent glyph on clear glass (white was
                            // invisible over a light wall); white on the solid disc.
                            // v540 — except in DARK, where the accent is the rose
                            // primary and a create disc is not a state: the glyph is
                            // the theme's own ink there (see [curioGlyphInk]).
                            tint = if (postGlassOn) curioGlyphInk() else MaterialTheme.colorScheme.onPrimary,
                            size = 20.dp
                        )
                    }
                }
            )
            }
        }

        // v524 — NO PINNED HERO: it is the list's first item now (see the
        // contentPadding note above).
    }

    composeKind?.let { openingKind ->
        if (token != null) CommunityPostScreen(
            initialKind = openingKind,
            kindLocked = composeLocked,
            onDismiss = { composeKind = null },
            onPost = { draft, repostOf, draftKey ->
                scope.launch {
                    CommunityApi.post(
                        token,
                        draft,
                        AppPreferences.getDisplayName(context),
                        account.session?.userId
                    ).fold(
                        onSuccess = { posted ->
                            composeKind = null
                            notice = if (repostOf != null) "Posted again." else "Posted."
                            // The composer's own memory follows the post: the
                            // draft is finished with, and a kept post that has
                            // gone back up leaves the local archive (it is on
                            // the wall again — keeping it would be a duplicate
                            // waiting to happen).
                            //
                            // v389e — CLEARED BY THE COMPOSER'S OWN KIND, which
                            // is the key those words were kept under. Clearing by
                            // the POSTED kind instead missed the entry whenever a
                            // topic was presented as a note (a note post written
                            // in the card composer), so the note and its topic
                            // were still there on the next open. A re-post passes
                            // no key: the member's own draft was not what went up.
                            withContext(Dispatchers.IO) {
                                if (draftKey.isNotBlank()) {
                                    SocialPostArchive.clearDraft(context, draftKey)
                                }
                                repostOf?.let { SocialPostArchive.forgetDeleted(context, it) }
                            }
                            // On the wall before the sheet is even gone, in
                            // this device's own name and portrait: the row the
                            // server stored IS the card. The rest of the feed
                            // is reconciled quietly behind it, so nobody waits
                            // on a full-page read to see their own post.
                            val shown = posted.copy(
                                authorDisplayName = AppPreferences.getDisplayName(context),
                                authorName = AppPreferences.getUsername(context),
                                authorAvatar = AppPreferences.getSocialAvatarStyle(context)
                            )
                            cards = listOf(shown) + cards.filterNot { it.id == shown.id }
                            SocialFeedCache.write(context, cards)
                            refreshQuietly()
                        },
                        onFailure = { error = it.message }
                    )
                }
            }
        )
    }

    commentsFor?.let { open ->
        token?.let { active ->
            CommunityCommentsSheet(
                card = open,
                accessToken = active,
                myUserId = account.session?.userId,
                canModerateReplies = canModerateReplies,
                onDismiss = { commentsFor = null },
                onChanged = { scope.launch { refreshQuietly() } },
                onOpenProfile = { id ->
                    navController.navigate(CurioRoutes.socialProfile(id)) { launchSingleTop = true }
                }
            )
        }
    }

    reporting?.let { card ->
        ReportTargetDialog(
            title = "Report this post",
            subtitle = "Reports go to the moderation team, with your reason.",
            reasons = CommunityReportReasons.CONTENT,
            onDismiss = { reporting = null },
            onReport = { reason, note ->
                val active = token ?: return@ReportTargetDialog
                scope.launch {
                    CommunityApi.report(active, "card", card.id, reason, note).fold(
                        onSuccess = {
                            reporting = null
                            notice = "Thanks. We'll take a look."
                        },
                        onFailure = { error = it.message }
                    )
                }
            }
        )
    }

    deleteTarget?.let { card ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete post?") },
            text = {
                Text(
                    "It leaves the community wall right away. A copy is kept on this phone, so " +
                        "you can post it again from the composer if you change your mind."
                )
            },
            confirmButton = {
                CurioGlassWindowBlur()
                TextButton(onClick = {
                    val active = token ?: return@TextButton
                    deleteTarget = null
                    scope.launch {
                        CommunityApi.delete(active, card.id).fold(
                            onSuccess = {
                                // Deleting a post used to be final the instant the
                                // server was told. The words are the member's
                                // own, so a copy stays on this phone — never
                                // re-uploaded unless they ask — and the composer
                                // offers it back at the foot of the page.
                                withContext(Dispatchers.IO) {
                                    SocialPostArchive.rememberDeleted(
                                        context,
                                        SocialPostArchive.DeletedPost(
                                            id = card.id,
                                            title = "",
                                            draft = SocialPostArchive.draftOf(card),
                                            postedAtMillis = card.createdAtMillis,
                                            deletedAtMillis = System.currentTimeMillis()
                                        )
                                    )
                                }
                                notice = "Taken down. It is kept on this phone if you change your mind."
                                load()
                            },
                            onFailure = { error = it.message }
                        )
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

/**
 * A community card drawn at whatever width it is given.
 *
 * The REAL share card is rendered (never a simplified lookalike), laid out
 * DIRECTLY at the width its row offers — the same way the card editor draws
 * its own preview (a 280dp base). The card's own layout and smart fit size the
 * title, the fact box and the text for the size they are handed, so a post
 * shows the WHOLE card, crisp: nothing is scaled as a layer, nothing is
 * cropped, and no row reserves height the art does not use.
 */
@Composable
internal fun CommunityCardCanvas(
    card: CommunityCard,
    modifier: Modifier = Modifier,
    /**
     * How much of the available width the card claims, centred.
     *
     * The wall claims less than the full width: a share card is a tall poster,
     * and one drawn edge to edge stops reading as a post among others. The
     * card's own view passes 1f and fills the page it owns.
     */
    widthFraction: Float = 1f
) {
    val style = runCatching { ShareCardStyle.valueOf(card.style) }
        .getOrDefault(ShareCardStyle.PAPER)
    val aspect = runCatching { ShareCardAspect.valueOf(card.aspect) }
        .getOrDefault(ShareCardAspect.CLASSIC)
    val accent = remember(card.accentHex) { parseAccent(card.accentHex) }

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(widthFraction.coerceIn(0.2f, 1f)),
            contentAlignment = Alignment.Center
        ) {
            // The card keeps its own aspect ratio and is capped at its design
            // width, so a wide window shows it at its natural size instead of
            // inflating the art.
            val targetWidth = minOf(maxWidth, aspect.widthDp.dp)
            TopicShareCard(
                topicName = card.topicName,
                categoryName = card.categoryName,
                categoryGlyph = card.categoryGlyph,
                accent = accent,
                factText = card.factText,
                // The card wears the author's CURRENT username, so renaming
                // yourself updates everything you ever posted.
                sharerName = card.authorLabel,
                aspect = aspect,
                style = style,
                byline = card.byline,
                bodyScale = card.bodyScale,
                modifier = Modifier
                    .width(targetWidth)
                    .aspectRatio(aspect.widthDp.toFloat() / aspect.heightDp.toFloat())
            )
        }
    }
}

/**
 * One card in the wall — a proper BOX card now: the author's portrait and live
 * username at the top (tap to open their profile), the caption, the card art
 * at a fraction of the width so more of the wall fits on screen, and the
 * actions as pills underneath.
 */
@Composable
private fun CommunityCardItem(
    card: CommunityCard,
    onOpen: () -> Unit,
    onAuthor: () -> Unit,
  onComments: () -> Unit,
  onLike: () -> Unit,
  onDislike: () -> Unit,
  onReport: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        // The ACCENT's own tint, never the plain cream container: the wall is
        // the community's surface, and it should wear the app's colour the way
        // every other surface does.
        color = communityCardFill(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // ── Who posted it ────────────────────────────────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAuthor)
                    .padding(vertical = 2.dp)
            ) {
                SocialAvatar(
                    seed = blobatarSeed(card.authorId, card.authorName),
                    avatarSize = 36.dp
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp)
                ) {
                    // The DISPLAY name leads and the @username rides the line
                    // beneath it, beside the card's age: a name and a handle
                    // are two different things, and a card wears both.
                    Text(
                        text = card.authorLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    // v528 — the handle and WHEN it was posted share the line,
                    // the way the comment above always said they should. See
                    // [postAgeLabel] for the scale (hours → days → date).
                    Text(
                        text = listOf(card.authorHandleLabel, postAgeLabel(card.createdAtMillis))
                            .filter { it.isNotBlank() }
                            .joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                CurioIcon(
                    name = CurioIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 18.dp
                )
            }

            if (card.caption.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                // v521 — a caption is part of the post, so it translates too.
                // v523 — and the door is behind a HOLD on the wall, like every
                // other post text (see [CurioTranslatedText]).
                CurioTranslatedText(
                    text = card.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 2.dp),
                    holdToReveal = true
                )
            }

            Spacer(Modifier.height(8.dp))
            if (card.kind == KIND_CARD) {
                CommunityCardCanvas(
                    card = card,
                    modifier = Modifier
                        .clipToBounds()
                        .clickable(onClick = onOpen),
                    widthFraction = FEED_CARD_WIDTH
                )
            } else {
                // A NOTE or a QUOTE has no topic and no card art: the words ARE
                // the post, so they get the room the art would have taken.
                SocialTextPost(card = card, onClick = onOpen)
            }

            // The art and its actions are ONE object: a tight seam keeps the
            // like/dislike row attached to the card instead of floating in an
            // empty band under it.
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CommunityAction(
                    glyph = CurioIcons.ThumbUp,
                    label = if (card.likeCount > 0) card.likeCount.toString() else "",
                    tinted = card.likedByMe,
                    animate = true,
                    onClick = onLike
                )
                CommunityAction(
                    glyph = CurioIcons.ThumbDown,
                    label = if (card.dislikeCount > 0) card.dislikeCount.toString() else "",
                    tinted = card.dislikedByMe,
                    animate = true,
                    onClick = onDislike
                )
                CommunityAction(
                    glyph = CurioIcons.FormatQuote,
                    label = if (card.commentCount > 0) card.commentCount.toString() else "",
                    tinted = false,
                    onClick = onComments
                )
                Spacer(Modifier.weight(1f))
                // The rare actions are ICONS, not words: a take-down or a
                // report is a decision, not a reading task, and two worded
                // pills crowded the row's tail. The icon keeps its label for
                // accessibility, so the tap target never loses its meaning.
                // v539 — the reaction cluster and this pair are each SPACED BY
                // 2dp, so a row reads as two groups (what anyone can do · what
                // this post's owner and the team can) instead of five equal chips.
                if (card.mine) {
                    CommunityAction(CurioIcons.Delete, "", false, onDelete)
                }
                CommunityAction(CurioIcons.Flag, "", false, onReport)
            }
        }
    }
}

/**
 * The fill one WALL card wears.
 *
 * The wall's rows used to sit on the plain `surfaceContainerLow` — the app's
 * warm cream — which made the community's own surface the only one in the app
 * that ignored the accent entirely. The accent now tints the container: a
 * whisper in light mode (the cream is still the base, so text contrast is
 * untouched), a little more in the dark, where the surface needs the lift to
 * read as a card at all.
 *
 * The SAME fill is used by every community surface that draws a panel, so the
 * wall, a post's page and a profile's cards stay one family.
 */
@Composable
internal fun communityCardFill(): Color {
    val accent = settingsRoseAccent()
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    return if (isCurioDarkTheme()) lerp(base, accent, 0.16f) else lerp(base, accent, 0.10f)
}

/**
 * How much of the wall's width one card claims.
 *
 * A card is drawn just under the editor's own 280dp base, so the wall and the
 * card editor agree on what a post looks like, and the row's box keeps a small
 * even gutter around the art instead of framing a full-bleed poster.
 */
private const val FEED_CARD_WIDTH = 0.78f

/**
 * One action on a card, as a PILL: an icon and its count on one rounded
 * surface, accent-filled while it is the state you are in (a like you left),
 * quiet when it is a door (reply, share, report). TextButton's bare label was
 * the "bad" action row — a pill reads as one touchable thing, and the press
 * squish is the feedback that says the tap landed.
 */
@Composable
internal fun CommunityAction(
    glyph: String,
    label: String,
    tinted: Boolean,
    onClick: () -> Unit,
    /** When true, a state change (a like landing) pops the icon. */
    animate: Boolean = false
) {
    // ── v539 — THE ACTION MORPHS BETWEEN ITS TWO STATES ──────────────────
    // A like landing used to swap colour and fill in one frame (the icon popped,
    // the pill did not), so the state change read as a blink. Fill and ink animate
    // on the same calm spring as the pop, which is what makes the tap feel like one
    // object changing rather than two things happening.
    val accentAction = curioDialogActionColor()
    val fill by animateColorAsState(
        targetValue = if (tinted) accentAction.copy(alpha = 0.16f)
        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
        label = "communityActionFill"
    )
    val ink by animateColorAsState(
        targetValue = if (tinted) accentAction else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 1f, stiffness = 420f),
        label = "communityActionInk"
    )
    // The POP: whenever `tinted` flips (a like or dislike landing), the icon
    // springs past its resting size and settles — the tactile answer to "did
    // that count?". Driven by one Animatable so repeats restart cleanly.
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(tinted) {
        if (animate) {
            pop.snapTo(1.35f)
            pop.animateTo(
                1f,
                androidx.compose.animation.core.spring(
                    dampingRatio = 0.45f,
                    stiffness = 700f
                )
            )
        }
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = fill,
        modifier = Modifier
            .graphicsLayer(scaleX = pop.value, scaleY = pop.value)
            .curioPressClickable(
                pressedScale = 0.94f,
                hapticOnPress = false,
                onClickLabel = label.ifBlank { glyph },
                onClick = onClick
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (label.isBlank()) 0.dp else 5.dp),
            // An icon-only action is a SQUARE tap target, not a squat pill:
            // equal padding all round keeps it thumb-sized and calm.
            modifier = Modifier.padding(
                horizontal = if (label.isBlank()) 8.dp else 10.dp,
                vertical = 7.dp
            )
        ) {
            CurioIcon(
                name = glyph,
                contentDescription = label.ifBlank { null }
                    ?: when (glyph) {
                        CurioIcons.Delete -> "Take down this card"
                        CurioIcons.Flag -> "Report this card"
                        else -> "Community action"
                    },
                tint = ink,
                size = 18.dp
            )
            if (label.isNotBlank()) Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (tinted) FontWeight.Bold else FontWeight.Medium
                ),
                color = ink                    )
        }
    }
}

/**
 * v386 — the height the Social hero's doors row ADDS to the banner: the row's
 * own height plus the gap the header leaves above it. Passed to
 * [SettingsHeroHeader] as `footerHeight` and to [settingsHeroTotalHeight] as
 * the reservation, so the wall always starts below the extended banner. Keep
 * it in step with [SocialDoorsRow]'s natural height (a 31dp icon well plus 7dp
 * of padding either side = 45dp, plus the 12dp gap, plus a little slack).
 */
private val SocialDoorRowHeight = 48.dp

/**
 * v541 — THE WALL'S HEADER IS A STRIP, NOT A HERO.
 *
 * The member: *"the social page tear header make it more compact like more its a huge
 * space covering the header so minimise it fully. no need to say social at the header"*.
 * v547 — the strip is 56dp plus its 48dp door row (the family's compact form is 140
 * and the full hero 204), and the page no longer prints its own name on it — the
 * doors row IS the header.
 * The reservation below passes the same number, so the wall still starts exactly at
 * the tear.
 */
private val SocialHeroBannerHeight = 56.dp

/**
 * v547 — the same strip when the page is NOT a tab root, so it must also carry
 * the back pill: status bar + padding + a 48dp back row + the gap + the 34dp door
 * row + padding. A tab root has no back row, which is why it can be 56dp.
 *
 * NOTE: this is the banner MINUS the door row — `footerHeight` (48dp) is added to
 * it in both the header and the reservation, so the strip on screen is this
 * number + 48 + the 24dp under-sheet: 128dp as a tab root, 168dp with a back row.
 */
private val SocialHeroBannerHeightWithBack = 96.dp

private fun socialHeroBannerHeight(asTab: Boolean): Dp =
    if (asTab) SocialHeroBannerHeight else SocialHeroBannerHeightWithBack

/** v546 — how loud the wall's watermark collage is (1f is the family default). */
private const val SocialHeroWatermarkScale = 0.30f

/**
 * The wall's three doors (Chats / Friends / You) as ONE row for the hero
 * banner: an icon in a rounded well beside the label, no narration under it.
 *
 * On the banner by design — as a list item under “Last 24 hours” the row only
 * appeared once the account check landed, so it was missing every time the
 * wall opened. Here it paints with the header itself.
 */
@Composable
private fun SocialDoorsRow(
    ink: Color,
    onChats: () -> Unit,
    onFriends: () -> Unit,
    onYou: () -> Unit,
    /** v523 — the bell: likes, replies and friend requests in one list. */
    onActivity: () -> Unit
) {
    // v524 — the four doors spread EVENLY across the banner instead of being
    // stretched into equal-width slabs: a circle keeps its size, so the row's
    // balance comes from the space between them.
    // ── v539 — FOUR EQUAL SLOTS, ONE RHYTHM ─────────────────────────────
    // `SpaceEvenly` put the doors at whatever spacing the leftover width gave
    // them, so the gap either side of the row never matched the gap between the
    // middle two, and the group drifted off the banner's own gutter. Each door
    // owns a quarter of the row and centres inside it, which puts the four marks
    // at 1/8 · 3/8 · 5/8 · 7/8 — the rhythm the title above them already has.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CommunityDoorTile(
                icon = CurioIcons.Chats,
                label = "Chats",
                ink = ink,
                onClick = onChats
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CommunityDoorTile(
                // Groups: two people side by side — the mark a friends list
                // deserves; the chats tile takes the speech bubble so the two
                // never blur.
                icon = CurioIcons.Friends,
                label = "Friends",
                ink = ink,
                onClick = onFriends
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CommunityDoorTile(
                // v538 — Friends is the `person` glyph ("groups" is not in the
                // bundled font and remaps to `person`), so "You" cannot be a second
                // person: it wears the face. Two doors with the same mark read as
                // one broken icon.
                icon = CurioIcons.Face,
                label = "You",
                ink = ink,
                onClick = onYou
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            CommunityDoorTile(
                // The hub, on the header rather than in the bar: it is news about
                // the member's own posts, not a room of the app.
                icon = CurioIcons.Notifications,
                label = "Activity",
                ink = ink,
                onClick = onActivity
            )
        }
    }
}

/**
 * One of the wall's three doors as a compact TILE: an icon in a rounded well
 * beside the label, wearing the hero's readable [ink] on the hero's own pill
 * glass so it reads as part of the torn paper. The press squish every other
 * surface on this screen wears; equal weights keep the row balanced on any
 * width.
 */
@Composable
internal fun CommunityDoorTile(
    icon: String,
    label: String,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // ── v524 — A CIRCLE, NOT A PILL ───────────────────────────────────────
    //
    // The member: *"instead of 3 pills in social page, it becomes circular icons.
    // icons with same smooth animation as in home page with color fade and also
    // liquid glass effect"*. The old tile was a wide rounded slab with an icon
    // well beside a word; four of them across the banner read as a settings row.
    // Now each door is a ROUND GLASS button: icon only, the word kept as its
    // description, and the fill eases toward the hero ink while the finger is on
    // it — the same colour-fade press the Home quick actions wear, at the same
    // calm spring, instead of a hard ripple.
    // v544 — the member: *"the pills of chat friends etc the text and icon color is
    // bad. dont make it transparent, make it look exactly similar as the pills in
    // topic browser"*. The door IS the Topic Browser's pill now: the OPAQUE tinted
    // `settingsHeroPillFill()` body and the theme's onSurface ink. No glass layer —
    // a clear capsule over an opaque body was what fought the banner behind it.
    val glassOn = false
    val doorPillInk = MaterialTheme.colorScheme.onSurface
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // ── v547 — THE DOOR ON THE GLASS BAR ──────────────────────────────────
    // With the Glass toolbar header the doors ride INSIDE the bar (the member's
    // request: *"in social page the pills put them inside the glass header …
    // and make the pill look better with glass header too"*). The banner pill is
    // rose-tinted `settingsHeroPillFill()`; on a rose-tinted frost that reads as
    // one slab. So on glass the same opaque pill is lifted toward white (dark: a
    // touch only), keeping the marquee rule v544 set — an opaque body with the
    // theme's onSurface ink, never a clear capsule — and it gains a 2dp lift so
    // it sits ON the glass instead of in it.
    val onGlassBar = AppPreferences.headerStyleState == AppPreferences.HeaderStyle.GLASS
    val baseFill = if (onGlassBar) {
        androidx.compose.ui.graphics.lerp(
            settingsHeroPillFill(),
            Color.White,
            if (isCurioDarkTheme()) 0.05f else 0.45f
        )
    } else {
        settingsHeroPillFill()
    }
    val circleFill by animateColorAsState(
        targetValue = if (pressed) androidx.compose.ui.graphics.lerp(baseFill, ink, 0.18f) else baseFill,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "communityDoorFill"
    )
    // ── v539 — THE DOOR DIPS, AND ITS GLASS ANSWERS ──────────────────────
    // The fill cross-faded but the circle never MOVED, and the glass was built
    // without this tile's interaction source, so the lens stayed flat under a
    // finger — the one thing every other floating pill in the app does. The disc
    // now dips on the press spring and hands the source to the capsule.
    val dip by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "communityDoorDip"
    )
    Surface(
        shape = RoundedCornerShape(50),
        // The glass paints its own body, so the Surface is clear underneath it —
        // otherwise the opaque fill sits over the refraction and the circle reads
        // as a flat disc. Without a device that can refract, the solid fill IS
        // the button (no simulated coat).
        color = circleFill,
        contentColor = doorPillInk,
        // v544 — no elevation either: the Topic Browser pills are FLAT on the banner.
        // v547 — except on the glass bar, where a 2dp lift separates the pill from
        // the frost it now sits on (the fill there is opaque, so the shadow reads).
        shadowElevation = if (onGlassBar) 2.dp else 0.dp,
        modifier = modifier
            .height(34.dp)
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = dip
                scaleY = dip
            }
            .then(
                if (glassOn) {
                    // ⚠️ NO `useGlobalCapture` HERE. These doors live INSIDE the
                    // page's captured subtree, and sampling the NavHost's global
                    // capture from inside it is the v228/v260 cyclic render node —
                    // it crashed the Social page on open. Without the opt-in the
                    // capsule takes the safe in-screen path (see liquidGlassCapsule's
                    // v260 note), which is what every other in-page pill does.
                    Modifier.liquidGlassCapsule(circleFill, interactionSource = interaction)
                } else {
                    Modifier
                        .curioDarkGlow(3.dp, RoundedCornerShape(50))
                        .background(circleFill, RoundedCornerShape(50))
                }
            )
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClickLabel = label,
                onClick = onClick
            ),
        content = {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CurioIcon(
                    name = icon,
                    contentDescription = null,
                    tint = doorPillInk,
                    size = 17.dp
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = doorPillInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    )
}

/**
 * THE WALL'S FILTER — BOTH ANSWERS ON SCREEN (v538).
 *
 * The old filter was ONE chip whose label was the state ("Everyone" / "Following"),
 * so the only way to learn what the other choice was, or that there even was one,
 * was to tap it and watch it change. The member asked for the pill itself to be
 * redesigned; a two-segment switch answers the question the chip raised: both
 * choices are visible, the active one wears the accent, and a tap moves the fill
 * instead of replacing the word.
 */
@Composable
private fun SocialWallFilterPill(
    followingOnly: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.9f))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        SocialWallFilterSegment(
            label = "Everyone",
            icon = CurioIcons.Public,
            active = !followingOnly,
            onClick = { onSelect(false) }
        )
        SocialWallFilterSegment(
            label = "Following",
            icon = CurioIcons.Person,
            active = followingOnly,
            onClick = { onSelect(true) }
        )
    }
}

/** One half of [SocialWallFilterPill]: glyph + word, the fill sliding under the
 *  active one. The ink asks the fill ([curioFillInk]) so the active segment stays
 *  readable on the accent in both themes. */
@Composable
private fun SocialWallFilterSegment(
    label: String,
    icon: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val accent = settingsRoseAccent()
    val shape = RoundedCornerShape(50)
    val fill by animateColorAsState(
        targetValue = if (active) accent else Color.Transparent,
        animationSpec = spring(dampingRatio = 1f, stiffness = 360f),
        label = "socialFilterFill"
    )
    val ink by animateColorAsState(
        targetValue = if (active) curioFillInk(accent) else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(dampingRatio = 1f, stiffness = 360f),
        label = "socialFilterInk"
    )
    Row(
        modifier = Modifier
            .clip(shape)
            .background(fill)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CurioIcon(name = icon, contentDescription = null, tint = ink, size = 15.dp)
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = ink
        )
    }
}

/**
 * THE MODERATION DOOR (v538) — the team's own instrument on the wall.
 *
 * A full-width pill: the scale of justice in an accent well, the page's name and
 * what it holds beside it, and a chevron where it opens. The rose tint is pushed
 * into the card's own surface rather than painted on top, so it reads as part of
 * the wall's paper and not as a banner inside it.
 */
// v542 — kept, not called: the door itself now floats beside the + (the member:
// *"move the moderation into a pill floating beside + icon for admins"*), but this
// is the pill an ADMIN lands on when the wall is read-only, and the moderation page
// reuses the shape. Suppressed so the unused-function warning doesn't ride into CI.
@Suppress("unused")
@Composable
private fun CommunityModerationDoorPill(onClick: () -> Unit) {
    val accent = settingsRoseAccent()
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = wideContentEdgePadding())
            .curioDarkGlow(4.dp, shape)
            .clip(shape)
            .background(
                lerp(MaterialTheme.colorScheme.surfaceContainerHigh, accent, 0.16f)
            )
            .clickable(onClickLabel = "Open moderation", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center
        ) {
            CurioIcon(
                name = CurioIcons.Scale,
                contentDescription = null,
                tint = curioFillInk(accent),
                size = 20.dp
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "Moderation",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Reports, bans and the team",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        CurioIcon(
            name = CurioIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            size = 18.dp
        )
    }
}

internal fun parseAccent(hex: String): Color =
    runCatching { Color(0xFF000000 or hex.removePrefix("#").toLong(16)) }
        .getOrDefault(Color(0xFF8E8E93))
