package com.curio.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.features.community.SocialConfirmDialog
import com.curio.app.ui.adaptive.isWide
import com.curio.app.ui.adaptive.wideContentEdgePadding
import com.curio.app.ui.adaptive.windowWidthSizeClass
import com.curio.app.ui.components.CurioWatermarkBackdrop
import com.curio.app.ui.components.CurioChangePasswordDialog
import com.curio.app.ui.components.CurioOwnerTwoStepCard
import com.curio.app.ui.components.CurioFloatingHeader
import com.curio.app.ui.components.FullBleedHeroItem
import com.curio.app.ui.components.heroFloatProgress
import com.curio.app.ui.theme.CurioIcons
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.launch

/**
 * ONLINE MODE — the account page for Curio's online layer.
 *
 * Signed out it is the email/password form (sign in + create account);
 * signed in it shows the account, the Social tab switch, the member's own
 * privacy rules ([SocialPrivacyOptions]) and the Online Mode switch. The
 * switch is the contract the rest of the online work hangs off: with it off,
 * Curio behaves exactly like the local-only app, and Room stays the source of
 * truth for everything.
 *
 * Text only by design — captures' media never leaves the device, which is
 * what the switch's own copy states.
 */
@Composable
fun OnlineModeScreen(navController: NavController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = OnlineAccount.state
    val wide = windowWidthSizeClass().isWide
    val listState = rememberLazyListState()
    val glassBackdrop = rememberLayerBackdrop()
    // Signing out drops the session and takes Online mode with it, so it asks
    // first instead of firing on the tap.
    var confirmingSignOut by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    // The switch reads the OBSERVABLE mirror (seeded in AppPreferences
    // .initThemeMode), so signing in / out — which flips the same pref through
    // OnlineAccount — moves it here too. Before it was a local copy synced off
    // the session, which could drift from what the nav chrome was reading.
    val onlineMode = AppPreferences.onlineModeEnabledState

    // A returning user is already signed in; a stored session is the only
    // thing that makes Online Mode available.
    LaunchedEffect(Unit) { OnlineAccount.restore(context) }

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

        LazyColumn(
            state = listState,
            modifier = Modifier
                .layerBackdrop(glassBackdrop)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = wideContentEdgePadding(),
                end = wideContentEdgePadding(),
                top = 0.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "hero", contentType = "hero") {
                FullBleedHeroItem {
                    SettingsHeroHeader(
                        title = "Online mode",
                        subtitle = "Account and sync",
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            item(key = "settings-nav", contentType = "settings-nav") {
                SettingsNavRail(
                    active = "online",
                    onSelect = { navigateToSettingsSection(navController, it) },
                    navController = navController
                )
            }

            item { SettingsSectionHeading("Account") }
            item {
                SettingsOptionCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (account.signedIn) {
                            // v516 — changing a password you still remember: the
                            // dialog asks for the current one first, and a wrong
                            // answer changes nothing. A forgotten one goes through
                            // the reset link on the sign-in dialog.
                            var changePasswordOpen by remember { mutableStateOf(false) }
                            if (changePasswordOpen) {
                                CurioChangePasswordDialog(onDismiss = { changePasswordOpen = false })
                            }
                            Column(modifier = Modifier.padding(14.dp)) {
                                CurioAccountIdentityCard(email = account.email)
                            }
                            SettingsOptionDivider()
                            SettingsOptionRow(
                                icon = CurioIcons.Lock,
                                title = "Change password",
                                subtitle = "You'll enter your current password",
                                onClick = { changePasswordOpen = true }
                            )
                            SettingsOptionDivider()
                            SettingsOptionRow(
                                icon = CurioIcons.Close,
                                title = "Sign out",
                                subtitle = "Your captures stay on this device",
                                onClick = { confirmingSignOut = true }
                            )
                        } else {
                            Column(modifier = Modifier.padding(14.dp)) {
                                CurioAuthCard()
                            }
                        }
                    }
                }
            }

            // ── v521 — THE OWNER'S OWN SECURITY ────────────────────────────
            // Only the seeded owner sees this. Two-step verification is what
            // the owner turns on so a new sign-in needs the authenticator
            // code; the single-device lock lives in OnlineAccount.
            if (account.signedIn && OnlineAccount.isOwner) {
                account.session?.accessToken?.let { ownerToken ->
                    item { SettingsSectionHeading("Owner") }
                    item { CurioOwnerTwoStepCard(token = ownerToken) }
                }
            }

            item { SettingsSectionHeading("Social") }
            item {
                SettingsOptionCard {
                    // v520 — THIS SWITCH IS THE WHOLE GATE. It used to be
                    // ANDed with Online Mode, so turning Online Mode off hid
                    // the tab the member had opted into (and left this switch
                    // disabled-but-checked, which reads as broken). Social is
                    // now in the nav whenever this is on; the wall itself says
                    // what it needs when nobody is signed in.
                    SettingsOptionSwitchRow(
                        icon = CurioIcons.Public,
                        title = "Social tab",
                        subtitle = "Show Social in the app navigation.",
                        checked = AppPreferences.communityTabEnabledState,
                        enabled = true,
                        onCheckedChange = { wanted ->
                            AppPreferences.setCommunityTabEnabled(context, wanted)
                        }
                    )
                }
            }

            // The privacy controls used to live behind their own card in the
            // Settings hub, one page away from the account they actually
            // belong to. They are the account's own rules, so they are stated
            // here, on the page where the account is.
            item { SettingsSectionHeading("Privacy") }
            item { SocialPrivacyOptions() }

            item { SettingsSectionHeading("Sync") }
            item {
                SettingsOptionCard {
                    // v408 — the row does not repeat the page's own name. This
                    // page IS "Online mode", so a switch also called "Online
                    // mode" read as the page saying it twice; the row says what
                    // the switch DOES instead (the heading above it already
                    // says which part of the account it belongs to).
                    SettingsOptionSwitchRow(
                        icon = CurioIcons.Refresh,
                        title = "Keep my areas in sync",
                        subtitle = if (account.signedIn) {
                            "Keeps your account and liked topics in sync. Text only. Photos, audio and screenshots never leave this device."
                        } else {
                            "Sign in to turn sync on. Text only. Photos, audio and screenshots never leave this device."
                        },
                        checked = onlineMode && account.signedIn,
                        enabled = account.signedIn && !account.busy,
                        onCheckedChange = { wanted ->
                            // No local copy to move: setOnlineMode writes the
                            // pref, which updates the observable state this
                            // switch reads (so the row, the tab and the wall
                            // can never disagree).
                            scope.launch { OnlineAccount.setOnlineMode(context, wanted) }
                        }
                    )
                    if (!OnlineAccount.configured) {
                        SettingsOptionDivider()
                        SettingsOptionInfoRow(
                            CurioIcons.Warning,
                            "Not set up in this build",
                            "No Curio online project is configured here, so sync stays off."
                        )
                    }
                }
            }
        }

        // v527 — the hero scrolls away; its pills keep floating as real glass.
        CurioFloatingHeader(
            progress = heroFloatProgress(listState),
            restingFill = settingsRoseAccent(),
            title = "Online mode",
            onBack = { navController.popBackStack() },
            glassBackdrop = glassBackdrop
        )
    }

    if (confirmingSignOut) {
        SocialConfirmDialog(
            title = "Sign out of Curio?",
            body = "Online mode turns off and nothing online loads until you sign in again. " +
                "Your captures, recordings and conversations stay on this device.",
            confirmLabel = "Sign out",
            busy = signingOut,
            onDismiss = { if (!signingOut) confirmingSignOut = false },
            onConfirm = {
                signingOut = true
                scope.launch {
                    OnlineAccount.signOut(context)
                    signingOut = false
                    confirmingSignOut = false
                }
            }
        )
    }
}
