package com.curio.app.features.community

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.CategoryId
import com.curio.app.data.CurioCategories
import com.curio.app.data.supabase.CurioFriendRequest
import com.curio.app.data.supabase.CurioPerson
import com.curio.app.data.supabase.OnlineAccount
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
import com.curio.app.ui.theme.CurioIcons
import kotlinx.coroutines.launch

/**
 * v523 — EXPLORE PEOPLE, ON ITS OWN PAGE.
 *
 * The member: *"redesigned friends tab with exploring new people as separate
 * page"*. Friends had grown into two screens fighting for one scroll: an inbox of
 * requests, a search directory and the A–Z list all stacked, so the thing a member
 * opens Friends to do (find THEIR people) started below a directory of everybody.
 *
 * So the directory moved here, and it is better for it: a page with room to search,
 * a result per person, and a place to say what each relationship already is. The
 * Friends tab keeps what belongs to a contact list — who is waiting on you, your
 * friends by letter, and the strip to start a chat.
 *
 * Everything is the same API the tab used (`searchPeople` answers the first fifty
 * people for an EMPTY query, so this page OPENS on everyone rather than a blank
 * field), and the same person card, so a member never meets two different-looking
 * ways to add someone.
 */
@Composable
fun SocialExploreScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = OnlineAccount.state
    val wide = windowWidthSizeClass().isWide
    val onlineMode = AppPreferences.onlineModeEnabledState

    var people by remember { mutableStateOf<List<CurioPerson>>(emptyList()) }
    var requests by remember { mutableStateOf<List<CurioFriendRequest>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val token = account.session?.accessToken
    val myUserId = account.session?.userId
    val eligible = account.signedIn && onlineMode && token != null && myUserId != null

    LaunchedEffect(eligible, token, myUserId) {
        if (!eligible || token == null || myUserId == null) return@LaunchedEffect
        // The relationship each result stands in needs the member's own requests;
        // friends are not needed here (a friend is not offered an Add pill).
        SocialApi.requests(token, myUserId).onSuccess { requests = it }
    }

    LaunchedEffect(query, eligible, token, myUserId) {
        if (!eligible || token == null || myUserId == null) {
            people = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        SocialApi.searchPeople(token, query, myUserId).fold(
            onSuccess = {
                people = it
                error = null
                SocialPeopleCache.remember(context, it)
            },
            onFailure = { error = it.message }
        )
        searching = false
    }

    val incomingIds = remember(requests) {
        requests.filter { it.incoming }.map { it.person.userId }.toSet()
    }
    val outgoingIds = remember(requests) {
        requests.filterNot { it.incoming }.map { it.person.userId }.toSet()
    }
    val requestIdOf = remember(requests) { requests.associate { it.person.userId to it.id } }

    fun relationOf(userId: String): SocialRelation = when {
        myUserId != null && userId == myUserId -> SocialRelation.SELF
        userId in incomingIds -> SocialRelation.INCOMING
        userId in outgoingIds -> SocialRelation.OUTGOING
        // A friend is not in the directory's own answer (searchPeople excludes
        // existing friends), so a person who is neither is simply "not yet".
        else -> SocialRelation.NONE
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
                activeCat = CurioCategories.byId(CategoryId.WILDCARD),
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
                        title = "Explore",
                        subtitle = "Find new people",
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
                            "Explore needs Online mode",
                            "Only accounts with Online mode on can be found."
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

            item(key = "search") {
                SocialSearchField(
                    value = query,
                    placeholder = "Search a name or @username",
                    busy = searching,
                    onValueChange = { query = it }
                )
            }

            if (people.isEmpty() && !searching && query.trim().isNotEmpty()) {
                item(key = "no-hits") {
                    SocialEmptyCard(
                        icon = CurioIcons.SearchOff,
                        title = "Nobody matched",
                        body = "Only accounts with Online mode on can be found. Try their @username."
                    )
                }
            }

            items(people, key = { "hit-${it.userId}" }) { person ->
                SocialPersonCard(
                    person = person,
                    relation = relationOf(person.userId),
                    onOpenProfile = {
                        navController.navigate(CurioRoutes.socialProfile(person.userId)) {
                            launchSingleTop = true
                        }
                    },
                    onAdd = {
                        scope.launch {
                            SocialApi.ask(activeToken, person.userId, activeUserId).fold(
                                onSuccess = {
                                    notice = "Request sent to ${person.label}."
                                    SocialApi.requests(activeToken, activeUserId).onSuccess {
                                        requests = it
                                    }
                                },
                                onFailure = { error = it.message }
                            )
                        }
                    },
                    onMessage = {
                        navController.navigate(
                            CurioRoutes.directMessage(person.userId, person.label)
                        )
                    },
                    onRemove = {
                        requestIdOf[person.userId]?.let { id ->
                            scope.launch {
                                SocialApi.remove(activeToken, id).fold(
                                    onSuccess = {
                                        SocialApi.requests(activeToken, activeUserId).onSuccess {
                                            requests = it
                                        }
                                    },
                                    onFailure = { error = it.message }
                                )
                            }
                        }
                    }
                )
            }
        }

        CurioFloatingHeader(
            progress = heroFloatProgress(listState),
            restingFill = settingsRoseAccent(),
            title = "Explore",
            onBack = { navController.popBackStack() },
            glassBackdrop = glassBackdrop
        )
    }
}
