package com.curio.app.features.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.data.supabase.SocialActivity
import com.curio.app.data.supabase.SocialActivityApi
import com.curio.app.data.supabase.SocialActivityKind
import com.curio.app.data.supabase.SocialActivitySeen
import com.curio.app.data.supabase.SocialApi
import com.curio.app.features.settings.SettingsHeroHeader
import com.curio.app.features.settings.SettingsHeroTotalHeight
import com.curio.app.features.settings.SettingsOptionCard
import com.curio.app.features.settings.SettingsOptionInfoRow
import com.curio.app.features.settings.SettingsOptionRow
import com.curio.app.features.settings.SettingsSectionHeading
import com.curio.app.features.settings.heroPageBackground
import com.curio.app.features.settings.settingsRoseAccent
import com.curio.app.navigation.CurioRoutes
import com.curio.app.ui.adaptive.isWide
import com.curio.app.ui.adaptive.wideContentEdgePadding
import com.curio.app.ui.adaptive.windowWidthSizeClass
import com.curio.app.ui.components.CurioWatermarkBackdrop
import androidx.compose.foundation.lazy.rememberLazyListState
import com.curio.app.ui.components.CurioFloatingHeader
import com.curio.app.ui.components.FullBleedHeroItem
import com.curio.app.ui.components.heroFloatProgress
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * v523 — THE ACTIVITY HUB ("a notification hub like instagram").
 *
 * One list of what happened TO the member rather than what the wall is saying: who
 * liked a post, who answered it, and who is waiting to be a friend. It is the
 * screen behind the bell in Social's header, and it is the only place a friend
 * request can be accepted without opening a conversation first.
 *
 * Its rules, which are the project's own:
 *
 *  · **A row is a PERSON and an ACT**, never a raw row: the face on the left is the
 *    member who did it (resolved once by the API), the sentence is what they did,
 *    and the line under it is the post it happened on.
 *  · **Opening the hub marks it read** ([SocialActivitySeen]), so the bell's dot is
 *    a promise the screen keeps.
 *  · **A tap goes where the news is** — the card for a like or a comment, the
 *    person for a friend request — because a notification that opens the front door
 *    is a notification the member has to hunt from.
 *  · **Nothing is announced here.** The shade's own notifications are the watcher's
 *    job (see [SocialNotificationWatcher]); this screen is the archive of the same
 *    events, and it must never post a second copy of one.
 */
@Composable
fun ActivityScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = OnlineAccount.state
    val wide = windowWidthSizeClass().isWide
    val onlineMode = AppPreferences.onlineModeEnabledState

    var items by remember { mutableStateOf<List<SocialActivity>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pushed by remember { mutableStateOf(0) }

    val token = account.session?.accessToken
    val myUserId = account.session?.userId
    val eligible = account.signedIn && onlineMode && token != null && myUserId != null

    suspend fun load(active: String, me: String) {
        loading = true
        SocialActivityApi.feed(active, me).fold(
            onSuccess = {
                items = it
                error = null
                // Opening the hub answers the bell: the newest thing on screen is
                // as far as the member has read.
                it.firstOrNull()?.let { first -> SocialActivitySeen.markSeen(context, first.atMillis) }
            },
            onFailure = { error = it.message }
        )
        loading = false
    }

    LaunchedEffect(eligible, token, myUserId) {
        if (eligible && token != null && myUserId != null) load(token, myUserId)
        else items = emptyList()
    }

    // A slow tick while the screen is open, so a request arriving during a visit
    // appears without a pull. Realtime is not used here on purpose: this is a
    // reading surface, and the wall/friends screens already own the push channels.
    LaunchedEffect(eligible, token, myUserId) {
        if (!eligible || token == null || myUserId == null) return@LaunchedEffect
        while (true) {
            delay(ACTIVITY_TICK_MS)
            SocialActivityApi.feed(token, myUserId).onSuccess {
                if (it != items) items = it
            }
            if (pushed > 0) pushed = 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                heroPageBackground(
                    lerp(MaterialTheme.colorScheme.background, settingsRoseAccent(), 0.10f)
                )
            )
    ) {
        if (!wide) {
            CurioWatermarkBackdrop(
                activeCat = com.curio.app.data.CurioCategories.byId(com.curio.app.data.CategoryId.WILDCARD),
                alphaScale = 0.45f
            )
        }

        val listState = rememberLazyListState()
        val glassBackdrop = rememberLayerBackdrop()
        LazyColumn(
            state = listState,
            modifier = Modifier.layerBackdrop(glassBackdrop).fillMaxSize(),
            contentPadding = PaddingValues(
                start = wideContentEdgePadding(),
                end = wideContentEdgePadding(),
                top = 0.dp,
                bottom = 24.dp +
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "hero", contentType = "hero") {
                FullBleedHeroItem {
                    SettingsHeroHeader(
                        title = "Activity",
                        subtitle = "Your social news",
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            if (!eligible || token == null || myUserId == null) {
                item { SettingsSectionHeading("Before you start") }
                item {
                    SettingsOptionCard {
                        SettingsOptionInfoRow(
                            CurioIcons.Info,
                            "Activity needs Online mode",
                            "Likes, replies and friend requests arrive while Online mode is on."
                        )
                        SettingsOptionRow(
                            icon = CurioIcons.Person,
                            title = "Open Online mode",
                            subtitle = "",
                            onClick = { navController.navigate(CurioRoutes.SETTINGS_ONLINE) }
                        )
                    }
                }
                return@LazyColumn
            }

            val activeToken = token
            val activeUserId = myUserId

            notice?.let { message -> item(key = "notice") { SocialNote(message, false) } }
            error?.let { message -> item(key = "error") { SocialNote(message, true) } }

            if (items.isEmpty() && !loading && error == null) {
                item(key = "empty") {
                    SocialEmptyCard(
                        icon = CurioIcons.Notifications,
                        title = "Nothing yet",
                        body = "When someone likes or answers a post, or asks to be your friend, " +
                            "it lands here."
                    )
                }
            }

            items(items, key = { it.id }) { item ->
                ActivityRow(
                    item = item,
                    onOpen = {
                        when {
                            item.kind == SocialActivityKind.FRIEND_REQUEST ->
                                item.actor?.userId?.let { id ->
                                    navController.navigate(CurioRoutes.socialProfile(id)) {
                                        launchSingleTop = true
                                    }
                                }
                            item.cardId.isNotBlank() ->
                                navController.navigate(CurioRoutes.communityCard(item.cardId)) {
                                    launchSingleTop = true
                                }
                        }
                    },
                    onAccept = {
                        scope.launch {
                            SocialApi.respond(activeToken, item.requestId, true).fold(
                                onSuccess = {
                                    notice = "${item.actorLabel} is now a friend."
                                    load(activeToken, activeUserId)
                                },
                                onFailure = { error = it.message }
                            )
                        }
                    },
                    onDecline = {
                        scope.launch {
                            SocialApi.respond(activeToken, item.requestId, false).fold(
                                onSuccess = { load(activeToken, activeUserId) },
                                onFailure = { error = it.message }
                            )
                        }
                    }
                )
            }
        }

        CurioFloatingHeader(
            progress = heroFloatProgress(listState),
            restingFill = settingsRoseAccent(),
            title = "Activity",
            onBack = { navController.popBackStack() },
            glassBackdrop = glassBackdrop
        )
    }
}

/**
 * One event. The sentence is deliberately short — "**Maya** liked your post" — and
 * the post it happened on rides beneath it, because "liked your post" on its own
 * does not say WHICH post once a member has more than one.
 */
@Composable
private fun ActivityRow(
    item: SocialActivity,
    onOpen: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 2.dp)
            .clickable(onClick = onOpen)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            val seed = item.actor?.let { blobatarSeed(it.userId, it.username) }
            if (seed != null) {
                SocialAvatar(seed = seed, avatarSize = 40.dp)
            } else {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        CurioIcon(
                            item.kind.glyph(),
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 18.dp
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.actorLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = agoLabel(item.atMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (item.kind == SocialActivityKind.COMMENT) 3 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subject.isNotBlank()) {
                    Text(
                        text = item.subject,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (item.kind == SocialActivityKind.FRIEND_REQUEST) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        SocialPill(
                            label = "Accept",
                            icon = CurioIcons.Check,
                            tone = SocialPillTone.ACCENT,
                            onClick = onAccept
                        )
                        SocialPill(
                            label = "Decline",
                            icon = CurioIcons.Close,
                            tone = SocialPillTone.NEUTRAL,
                            onClick = onDecline
                        )
                    }
                }
            }
        }
    }
}

/** The glyph a faceless row wears (a member who can no longer be read). */
private fun SocialActivityKind.glyph(): String = when (this) {
    SocialActivityKind.LIKE -> CurioIcons.ThumbUp
    SocialActivityKind.COMMENT -> CurioIcons.FormatQuote
    SocialActivityKind.FRIEND_REQUEST -> CurioIcons.Friends
}

// v524 — the hub's own "3h ago" helper was DELETED: `agoLabel` already exists
// in this package (CommunityCommentsSheet) with the same reading, and two
// top-level functions of the same name in one package are a CONFLICTING
// OVERLOADS error — it took the CI build down. The call site uses that one.

/** How often an open Activity screen re-reads while the member is looking at it. */
private const val ACTIVITY_TICK_MS = 30_000L
