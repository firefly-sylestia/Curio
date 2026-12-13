package com.curio.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.curio.app.data.AppPreferences
import com.curio.app.navigation.CurioRoutes
import com.curio.app.navigation.navigateToTab
import com.curio.app.ui.CurioLayout
import com.curio.app.ui.components.liquidGlassCapsule
import com.curio.app.ui.components.CurioGlassPills
import com.curio.app.ui.components.curioFauxGlassSheen
import com.curio.app.ui.components.isLiquidGlassPillsActive
import com.curio.app.ui.components.isLiquidGlassRequested
import com.curio.app.ui.components.liquidglass.CurioLiquidGlassTabBar
import com.curio.app.ui.components.liquidglass.CurioLiquidGlassTabBarItem
import com.curio.app.ui.theme.ChangaOneFontFamily
import com.curio.app.ui.theme.CurioColors
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.fromHsl
import com.curio.app.ui.theme.isCurioDarkTheme
import com.curio.app.ui.theme.materialThemeOn
import com.curio.app.ui.theme.pastelFillInk
import com.curio.app.ui.theme.toHsl
import com.curio.app.features.settings.materialHeroTearsOn

/**
 * Out-of-band handoff for the Spin page's category tint wash — published by
 * [com.curio.app.features.spin.SpinScreen] and consumed by
 * [CurioNavigationRail] so the rail can blend with the tinted Spin page
 * (the rail lives outside the NavHost content and can't read SpinScreen's
 * state directly). Mirrors the [com.curio.app.navigation.LightboxTarget] pattern.
 *
 * Spin publishes its deck wash; Cabinet publishes its active-filter wash
 * (null when showing "All" — a plain page). Home publishes its category
 * tint wash only when the "Home tint" experiment is on; the bar falls back
 * to the theme surface whenever the active route publishes no wash.
 */
object CurioNavTint {
    var spinWash by mutableStateOf<Color?>(null)
        private set
    // Cabinet's active-filter category wash — published by CabinetScreen so
    // the nav bar blends with the tinted Cabinet page while a category filter
    // is active. Null when the Cabinet shows "All" (plain page) or isn't
    // composed.
    var cabinetWash by mutableStateOf<Color?>(null)
        private set
    // Home's page background — published by HomeScreen (the lane wash when
    // "Hero follows Spin lane" is active, otherwise the rose-tinted default)
    // so the nav bar blends with the Home page in every mode. Never null
    // while Home is composed.
    var homeWash by mutableStateOf<Color?>(null)
        private set
    // v149 — per-tab ACCENTS: the floating pill bar's ACTIVE pill wears the
    // current page's category color (the Spin lane's accent, the Cabinet's
    // active-filter accent, Home's rose) instead of the static secondary.
    // Null = the page publishes none → the pill falls back to secondary.
    var spinAccent by mutableStateOf<Color?>(null)
        private set
    var cabinetAccent by mutableStateOf<Color?>(null)
        private set
    var homeAccent by mutableStateOf<Color?>(null)
        private set
    // v412b — the SOCIAL tab's accent, published by CommunityScreen. Social
    // was the one tab with no slot, so its active pill always fell through to
    // the secondaryContainer fallback — in dark mode the butter-on-butter
    // pair that read as a yellow tab with an invisible label.
    var socialAccent by mutableStateOf<Color?>(null)
        private set

    fun publishSpinWash(color: Color?) {
        spinWash = color
    }

    fun publishCabinetWash(color: Color?) {
        cabinetWash = color
    }

    fun publishHomeWash(color: Color?) {
        homeWash = color
    }

    fun publishSpinAccent(color: Color?) {
        spinAccent = color
    }

    fun publishCabinetAccent(color: Color?) {
        cabinetAccent = color
    }

    fun publishHomeAccent(color: Color?) {
        homeAccent = color
    }

    /** v412b — the Social tab's own accent slot (see [socialAccent]). */
    fun publishSocialAccent(color: Color?) {
        socialAccent = color
    }
}

/**
 * v135 — Home drawer visibility, published by HomeScreen so the NavHost can
 * hide the floating pill bar while the drawer is open: the drawer must sit
 * ABOVE the nav bar (it covers the whole screen), so the bar yields while
 * the drawer is up and returns when it closes.
 * v147 — the drawer now lives AT THE NAVHOST ROOT, drawn ABOVE the floating
 * pill bar while the bar stays composed underneath (no more hide-and-
 * reappear): Home's hamburger calls [requestOpen], the NavHost owns the
 * actual DrawerState and observes the request, and [isOpen] tracks the real
 * open state (published by the NavHost).
 */
object CurioDrawerState {
    var isOpen by mutableStateOf(false)
        private set

    // Bumped on every open request so the NavHost's LaunchedEffect re-fires
    // even when a second request arrives while the drawer is already open.
    private var openTick by mutableStateOf(0)

    /** Read by the NavHost: changes whenever Home requests the drawer open. */
    val openRequest: Int
        get() = openTick

    fun publishOpen(open: Boolean) {
        isOpen = open
        // Reset the request counter when the drawer closes so a stale
        // openTick (> 0) doesn't re-fire the LaunchedEffect on process
        // recreation or recomposition — the root cause of the phantom
        // drawer openings across restarts.
        if (!open) openTick = 0
    }

    fun requestOpen() {
        openTick++
    }
}

/**
 * v142 — one-shot "open the Spin category picker" request. Home's first-run
 * "Pick a lane" sets [pending] before navigating to the Spin tab, and
 * SpinScreen consumes it (opens its CategoryPickerSheet — the same lane
 * chips + Mix presets the deck uses) when it observes it. Lives here with
 * the other cross-screen UI state (see [CurioDrawerState]).
 */
object SpinPickerRequest {
    var pending by mutableStateOf(false)
}

/**
 * ── v530 — THE BAR FOLLOWS THE SCROLL ────────────────────────────────────
 *
 * The member: *"its always resting and not smooth resting, when scrolling from top to
 * buttom it should minimise and when scrolling from buttom to top it should expand,
 * and also when i touch it it should expand, and only scrolling down minimises it."*
 *
 * So the bar's RESTING state is the full size — it is not permanently small. It
 * minimises only while the page is being scrolled DOWN, and it comes back the moment
 * the page is scrolled UP (or the member touches it). [minimised] is the whole state:
 * the three animated sizes in [CurioFloatingNavBar] read it, plus the press source.
 *
 * The signal comes from [CurioNavScrollConnection], installed ONCE at the NavHost
 * root, so no screen has to plumb its own nested-scroll wiring. It OBSERVES only
 * (`Offset.Zero`) — the bar must never eat a pixel of the page's scroll.
 */
object CurioNavScroll {
    /** True while the page is being scrolled toward its bottom. */
    var minimised by mutableStateOf(false)
        private set

    /**
     * v537 — the page's live scroll TRAVEL, in pixels (negative = the page is
     * moving down). Nothing in the chrome reads it as a position; it is the
     * signal the watermark collage leans with, so the ambience answers the
     * finger instead of breathing on its own clock alone.
     */
    var scrollOffset by mutableFloatStateOf(0f)
        private set

    /**
     * v538 — HOW FAR THE SCROLL-AWAY HEADER HAS TRAVELLED, in pixels.
     *
     * The "Scroll-away header" style slides the torn banner up with the page and
     * hands the top of the screen to a floating glass control row. Like
     * [scrollOffset] this is only a consequence of the scroll — the header
     * CLAMPS it to its own height when it reads it, so a page that overscrolls
     * past the top cannot pull the banner down below its resting place.
     */
    var headerTravel by mutableFloatStateOf(0f)
        private set

    /** The page moved by [dy] pixels (see [CurioNavScrollConnection]). */
    fun noteScroll(dy: Float) {
        scrollOffset += dy
        headerTravel += dy
    }

    /** The page moved DOWN (content travels up): rest small. */
    fun noteDown() {
        if (!minimised) minimised = true
    }

    /** The page moved UP (content travels down): come back. */
    fun noteUp() {
        if (minimised) minimised = false
    }

    /** A navigate/tap settles the bar open — the next page starts at rest. */
    fun settleExpanded() {
        if (minimised) minimised = false
        // v538 — a new page has not been scrolled, so its scroll-away header
        // starts home. Without this the next page inherited the last one's
        // travel and opened with its banner already gone.
        headerTravel = 0f
    }
}

/**
 * The one observer the NavHost installs (see [CurioNavScroll]).
 *
 * A drag DOWN the page moves its content up, so the pre-scroll delta is NEGATIVE;
 * a drag UP is positive. Only the sign is used, and nothing is consumed — the bar
 * is a consequence of the scroll, never a participant in it. Fling deltas arrive
 * through the same callback, so flinging down settles the bar small and flinging
 * back up opens it, which is exactly the gesture the member described.
 */
val CurioNavScrollConnection = object : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        // v537 — the artwork's own copy of the travel (see [CurioNavScroll]).
        if (available.y > 0.5f || available.y < -0.5f) CurioNavScroll.noteScroll(available.y)
        when {
            available.y < -0.5f -> CurioNavScroll.noteDown()
            available.y > 0.5f -> CurioNavScroll.noteUp()
        }
        return Offset.Zero
    }
}

/**
 * Curio's persistent bottom navigation — see Curio navigation contract.
 *
 * Three destinations:
 *   [ Home ]   [ Shuffle ]   [ Cabinet ]
 *
 * Tapping a tab uses the standard Compose pattern: navigate with
 * popUpTo(startDestination) + saveState=true + restoreState=true +
 * launchSingleTop=true. This preserves each tab's back stack across
 * switches and avoids re-creating the screen UI from scratch.
 *
 * The bar is hidden outside of [CurioRoutes.bottomNavRoutes] by the
 * parent scaffold (see CurioNavHost). This composable assumes it IS visible.
 */
data class CurioBottomDestination(
    val route: String,
    val label: String,
    val icon: String,
    val selectedIcon: String = icon
)

object CurioBottomNavItems {
    val Home = CurioBottomDestination(
        route = CurioRoutes.HOME,
        label = "Home",
        icon = CurioIcons.Home
    )
    val Shuffle = CurioBottomDestination(
        route = CurioRoutes.SPIN,
        label = "Shuffle",
        icon = CurioIcons.AutoAwesome,
        selectedIcon = CurioIcons.AutoAwesome
    )
    val Cabinet = CurioBottomDestination(
        route = CurioRoutes.CABINET,
        label = "Cabinet",
        icon = CurioIcons.Inventory2,
        selectedIcon = CurioIcons.Inventory2
    )
    // The SOCIAL wall — the ONLY optional tab. It appears on the bar only when
    // the user opted in (Settings → Online mode → "Social tab") AND Online mode
    // itself is on, because the wall is useless without an account and the user
    // asked for it to be strictly opt-in.
    //
    // v3xx53 — the tab is called SOCIAL now, not Community: it carries the wall,
    // the friends list and the messages, which is more than "a community", and
    // the label finally matches the app's own copy elsewhere. Its glyph is the
    // globe (`CurioIcons.Public`) instead of `hub`'s connected dots. The route
    // stays CurioRoutes.COMMUNITY — renaming a route is saveable churn for no
    // user-visible gain.
    val Social = CurioBottomDestination(
        route = CurioRoutes.COMMUNITY,
        label = "Social",
        icon = CurioIcons.Public
    )

    /** Every destination, whether or not it is currently shown. */
    val all: List<CurioBottomDestination> = listOf(Home, Shuffle, Cabinet, Social)

    /**
     * The destinations the bar actually renders right now.
     *
     * Reads [AppPreferences.communityTabVisible] — Compose state — so every
     * nav surface (phone pill bar, liquid-glass tab bar, wide-window rail)
     * picks the tab up and drops it again the moment either switch moves,
     * without restarting the app.
     */
    fun visibleItems(): List<CurioBottomDestination> =
        if (AppPreferences.communityTabVisible) all else all.filter { it.route != CurioRoutes.COMMUNITY }
}

// v124 — the phone bottom nav is a FLOATING PILL BAR: every tab renders
// icon-only, and the active tab smoothly expands to reveal its label
// (spring width morph + label slide-out) while the previously active pill
// collapses back to an icon. The active indicator fills the WHOLE pill
// (icon + label), not just the icon. Colors are pure colorScheme tokens
// (surfaceContainerHigh pill + v131 SOLID secondary indicator +
// onSecondary ink), so the bar follows the Curio / AMOLED / Material
// (dynamic) themes and dark mode out of the box.
// v131 — the pills grew a touch (52dp tall/icons, 112dp expanded).
// v151 — the user asked for a LARGER bottom pill: 60dp icon/height and
// 128dp expanded so the bar reads proper and the label has real room.
// v159 — the pill got SLIMMER: same 60/128dp widths (the length is what
// the user wanted kept) but the height dropped 60 → 48dp so the bar reads
// shorter; the 26dp icon still breathes inside.
// v184 — the user asked for the pill "a little wide" and "a little
// higher": icon pills 60 → 64dp, expanded 128 → 136dp, height 48 → 52dp.
/**
 * v292 — the liquid-glass nav's ACTIVE INDICATOR COLORS, per the
 * Appearance option:
 *  - Auto: Material theme → scheme primary; azure hero → azure;
 *    otherwise the brand rose.
 *  - White / Black: the fixed options (white + black ink, black + white).
 * Returns (fill, ink) — the ink always pairs readably with the fill.
 */
@Composable
internal fun curioGlassIndicatorColors(): Pair<Color, Color> {
    val dark = isCurioDarkTheme()
    return when (AppPreferences.navIndicatorColorState) {
        AppPreferences.NAV_INDICATOR_WHITE -> Color.White to Color.Black
        AppPreferences.NAV_INDICATOR_BLACK -> Color.Black to Color.White
        else -> when {
            materialThemeOn -> {
                val fill = MaterialTheme.colorScheme.primary
                fill to (if (dark) Color.White else pastelFillInk(fill))
            }
            AppPreferences.heroBlueState -> {
                val fill = if (dark) CurioColors.HomeAzureDark else CurioColors.HomeAzure
                fill to (if (dark) Color.White else pastelFillInk(fill))
            }
            else -> {
                val fill = if (dark) CurioColors.HomeRosewoodDark else CurioColors.HomeRosewood
                fill to (if (dark) Color.White else pastelFillInk(fill))
            }
        }
    }
}

// ── v524 — THE BAR IS SMALLER, AND THE ACTIVE TAB IS A CIRCLE ────────────
//
// The member: *"the nav bar design fix, it looks too big, and also the active
// tab that is too big with the text, i wanna chnage it redesign it, along with
// the actie blob redesign too"*. The old bar was 64dp icon pills that sprang to
// 136dp to slide a 15sp Changa label out beside the icon — four wide slabs and a
// word ballooning in every time a tab was chosen. Now **every tab is a CIRCLE
// holding only its icon**, and the active one paints a soft round BLOB behind
// that icon. Nothing widens, no label appears, and the bar's height drops with
// it: the same four doors, a band thinner.
// v526 — AND IT GREW BACK A STEP. 46dp circles with a 10dp gap read as four
// icons crowded into one slab (member: *"the nav bar is too compact the icins too
// close"*), so each tab is 54dp and the row's gap is 14dp: the same four doors,
// with air between them and a finger-sized target.
// v537 — SLIMMER: the bar reads as a pill, not four islands in a capsule,
// so the full tab comes down a step (50dp, 46 in a short window).
// v540 — a little larger (see `barHeight`): 54/50 open, 46/42 resting.
private val FloatingPillSize = 58.dp
// v509 — the SHORT-WINDOW size, stepped down with the rest so a landscape
// phone's bar does not take a band off the body or read oversized.
private val CompactPillSize = 54.dp

/**
 * v509 — THE SHORT WINDOW'S OWN "+", DETACHED FROM THE BAR.
 *
 * A landscape window draws no writing disc on Home and the bar had no create
 * door at all (the member: *"theres no + button in landscape why not in
 * landscape make it appear on the nav and keep it unattached"*). It is a small
 * disc standing beside the pill bar's baseline, outside the capsule: the bar
 * stays exactly the bar, and the door is still one thumb away. Tapping it asks
 * Home for its writing sheet through [com.curio.app.navigation.PendingCreateOpen]
 * and lands on Home if the member was elsewhere.
 */
@Composable
fun CurioCompactCreateButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fill = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onPrimary
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(50),
        color = fill,
        contentColor = ink,
        shadowElevation = 6.dp,
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            CurioIcon(
                name = CurioIcons.Add,
                contentDescription = "Write",
                tint = ink,
                size = 22.dp
            )
        }
    }
}
// v201 — the leave-hold collapse pulls the pill TIGHTER than its resting
// icon width (64 → 44dp): just the icon + a sliver of breathing room, so
// the pill visibly cinches in before the bar unmounts instead of stopping
// at its idle size ("collapse even more").
private val FloatingPillCollapsedWidth = 42.dp

// v162 — ONE spring family drives EVERY animated property of the pill
// (width, active fill, icon tint, label expand/shrink). Before, the width
// ran Medium while the FILL still ran the old MediumLow and the label /
// icon tint ran their own 240/160ms tweens — the fill lagged the width
// and the label finished ~3x early, which is what still read as janky
// after v161. Identical spring params = identical trajectories from the
// same start frame = perfect lockstep. v165 — the specs are typed per
// animated value: the generic must match the target type (spring<Color>
// for color animations, spring<IntSize> for the label's expand/shrink,
// spring<Float> for fades); the physics are the same so the lockstep
// holds across all four.
// v166 — the pill family runs SLOWER and CRITICALLY damped. Stiffness
// Medium (1500) snapped the collapse shut in a beat — the violence the
// user flagged. The family now runs 400 (v173 — even slower than the v166
// 750, which the user still called "too rapid") at damping 1.0, so the
// width/fill/label glide to rest with ZERO overshoot or bounce: smooth,
// never violent. Same physics across all four specs keeps the v162/v165
// lockstep (every element finishes with the pill).
// v184 — "even smoother and calmer": stiffness 400 → 240 (~40% slower
// settle). Still critically damped (damping 1.0 = zero overshoot, zero
// bounce) — the calmest glide a spring can give; identical physics across
// all four specs keeps the lockstep.
// v201 — "make the home nav pill collapse even smoother… collape even
// more": stiffness 240 → 150 (~40% slower settle again, the longest calm
// glide a critically-damped spring can give), and the leave-hold collapse
// now targets a width TIGHTER than the resting icon pill (see
// [FloatingNavPill]) so the pill visibly pulls in before the bar
// unmounts. The NavHost hold is sized to this family's settle time.
// v206 — "the collapse of home nav pil can be more smoother": 150 → 120
// (~20% slower still), the calmest glide yet; the NavHost hold extends to
// ~460ms to match (see CurioNavHost).
private val PillWidthSpring = spring<Dp>(dampingRatio = 1f, stiffness = 120f)
private val PillColorSpring = spring<Color>(dampingRatio = 1f, stiffness = 120f)
// v530 — the mark fades on a FLOAT spring; passing the Color spec to
// `animateFloatAsState` is a type error (CI caught it).
private val PillMarkSpring = spring<Float>(dampingRatio = 1f, stiffness = 120f)
private val PillExpandSpring = spring<IntSize>(dampingRatio = 1f, stiffness = 120f)

// v208e — how long the collapsed pill bar stays composed after the route
// leaves the tab set, then unmounts. Tuned to the Topic Reveal's
// Like/Dislike entrance: the pill slides in over 220ms at its NATURAL
// time, and the bar vanishes right as it lands (240 = 220 + a hair), so
// the nav pill syncs TO the pill — the collapse motion is still visible
// beneath it (overlap), then the bar is gone the moment the pill arrives.
// The reveal's pill renders ABOVE the bar via the [SentimentPillHost]
// overlay, so the overlap reads clean.
// (Long — it feeds kotlinx.coroutines.delay(), which takes Long millis; a
// literal 460 compiled because literals widen, a typed Int const does not.)
const val FloatingNavCollapseHoldMillis = 240L

/**
 * Curio's persistent bottom navigation — a floating pill bar (v124).
 *
 * Three destinations:
 *   [ Home ]   [ Shuffle ]   [ Cabinet ]
 *
 * Tapping a tab uses the standard Compose pattern: navigate with
 * popUpTo(startDestination) + saveState=true + restoreState=true +
 * launchSingleTop=true. This preserves each tab's back stack across
 * switches and avoids re-creating the screen UI from scratch.
 *
 * The bar is hidden outside of [CurioRoutes.bottomNavRoutes] by the
 * parent NavHost (see CurioNavHost). This composable assumes it IS visible.
 * v129 — no Scaffold slot and no painted band: the bar is a floating
 * overlay drawn ON TOP of the page's own full-bleed background (the page
 * clears it with bottom padding). It sizes to the pill row, floats above
 * the gesture bar via [androidx.compose.foundation.layout.navigationBarsPadding]
 * with a 12dp air gap, and the page shows through around it — no strip.
 * Wide windows use [CurioNavigationRail] instead.
 */
@Composable
fun CurioFloatingNavBar(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    // v194 — while the bar is in its leave-hold phase (the route left the
    // tab set but the bar stays composed so the selected pill can COLLAPSE
    // with its spring), NO pill stays selected — they all glide closed. The
    // old code forced SPIN selected on the reveal route, so leaving Home for
    // a topic reveal made the SPIN pill POP OPEN during the hold and the bar
    // then vanished with a pill stuck expanded ("neither it collapse").
    collapsing: Boolean = false
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val routePrefix = currentRoute?.substringBefore("/")
    // Reveal is entered from the Shuffle deck, so keep Shuffle selected while
    // the reveal page is open instead of leaving every tab unselected — but
    // only while the bar is actually ON a page (see [collapsing]).
    val selectedRoute = if (collapsing) {
        null
    } else if (routePrefix == CurioRoutes.REVEAL.substringBefore("/")) {
        CurioRoutes.SPIN
    } else {
        routePrefix
    }
    // v188 — a light tick when switching tabs.
    val haptics = LocalHapticFeedback.current
    // v509 — A SHORT WINDOW GETS A SMALLER BAR. The pills were sized for a
    // phone held upright (64dp icon / 136dp expanded / 52dp tall); in landscape
    // they take a band off an already short body and read oversized (the
    // member: *"dont make the button nav buttons big too"*). Every size below
    // steps down together, so the bar keeps its proportions.
    val compactWindow = CurioLayout.isCompact()
    // ── v530 — THE BAR RESTS FULL, SHRINKS ON THE WAY DOWN ────────────
    //
    // v528 made the bar rest small and open only under a finger. The member: it
    // "is always resting" and should not be. So the resting state IS the full
    // size now, and the small state is the SCROLLING-DOWN state — touching it (or
    // scrolling back up) opens it again. See [CurioNavScroll].
    // ── v528 — AND THE SIZE IS A REAL LAYOUT, NOT A SCALE ────────────
    //
    // The member: *"the resting position of the nav bar should be minimise and
    // expands when touching"*, and, of the shrunk bar, *"the minimise nav bar
    // refraction of liquid glass is inaccurate"*. Both are one change.
    //
    // The old bar scaled itself with `graphicsLayer` while a page scrolled. A
    // scale is a DRAW, not a layout: the glass capsule had already sampled and
    // refracted its backdrop at FULL size, then the whole rendered result was
    // squashed — which is exactly why the refraction read wrong when small. So
    // the bar now RESIZES instead: the circle, the icon and the glass capsule's
    // own height all animate as real layout, the backdrop is sampled at the size
    // the capsule actually has, and the tiny bar bends light correctly.
    //
    // Touch drives it (one interaction source shared by every tab), so the bar
    // opens for as long as a finger is on it and settles back to its resting
    // size on release.
    val barInteraction = remember { MutableInteractionSource() }
    val barPressed by barInteraction.collectIsPressedAsState()
    // v530 — the bar opens for as long as a finger is on it, and the small size
    // belongs to the SCROLLING-DOWN state only (see `CurioNavScroll`). Declared
    // here because it reads `barPressed`, which exists only once the bar's own
    // interaction source does.
    val barExpanded = barPressed || !CurioNavScroll.minimised
    // v537 — a step smaller at rest too, so the slimmer container keeps its air.
    val restPill = if (compactWindow) 42.dp else 46.dp
    val fullPill = if (compactWindow) CompactPillSize else FloatingPillSize
    val pillSize by animateDpAsState(
        targetValue = if (barExpanded) fullPill else restPill,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "curioNavBarPillSize"
    )
    // v530 — the glyph never shrinks below 20dp: a smaller bar should read SHORTER,
    // not make the icons unreadable (the member: "make sure the icons are visible
    // when i hold it").
    val pillIconSize by animateDpAsState(
        targetValue = when {
            barExpanded && compactWindow -> 21.dp
            barExpanded -> 24.dp
            compactWindow -> 21.dp
            else -> 22.dp
        },
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "curioNavBarIconSize"
    )
    // v540 — a little larger all round (the member: *"a little bigger buttom nav
    // bar like make it a little large"*): 56dp open, 50dp while scrolling, up from
    // 52/46. The slim pill shape from v537 is kept — this is size, not shape.
    val barHeight by animateDpAsState(
        targetValue = if (barExpanded) 60.dp else 54.dp,
        animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
        label = "curioNavBarHeight"
    )

    // v149 — the ACTIVE pill wears the current page's category color
    // (published via [CurioNavTint]); null on plain pages → secondary.
    val pageAccent = if (materialHeroTearsOn()) MaterialTheme.colorScheme.primary else curioNavActiveAccent(selectedRoute)
    // v292 — the liquid-glass bar's resting indicator fill + its paired
    // ink, resolved once here so both the tab bar call and the tab content
    // lambda can read them.
    val (glassIndicatorFill, glassIndicatorInk) = curioGlassIndicatorColors()

    Box(
        modifier = modifier
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
    ) {
        // v227b — FULL liquid-glass mode: the vFlow-style bar replaces
        // the whole pill row — equal-width tabs inside one refracting
        // capsule, with a DRAGGABLE active pill (damped-drag physics,
        // velocity squash/stretch, touch-following specular highlight).
        val glassOn = isLiquidGlassPillsActive()
        // v524 — NO SIMULATED FALLBACK any more. A device that cannot refract
        // (below Android 12, no backdrop layer, Lite mode) gets the DEFAULT solid
        // bar rather than a faux sheen pretending to be glass — the member:
        // *"instead of the stimulated for fallback just use the default one
        // without the liquid glass no need of simulated"*.
        val glassBackdrop = if (glassOn) CurioGlassPills.backdrop else null
        if (glassOn && glassBackdrop != null) {
            val items = CurioBottomNavItems.visibleItems()
            // v243 — remember the LAST real tab: on pushed routes (entry
            // detail, settings sub-pages…) neither selectedRoute nor
            // routePrefix matches a tab, and the old coerceAtLeast(0)
            // fallback snapped the blob back to HOME (it visibly flew home
            // then collapsed while the new page opened). Hold the origin.
            val lastTabIndex = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
            val matchedIndex = items.indexOfFirst { it.route == selectedRoute }
                .takeIf { it >= 0 }
                ?: items.indexOfFirst { it.route == routePrefix }
            if (matchedIndex >= 0) lastTabIndex.intValue = matchedIndex
            val glassIndex = if (matchedIndex >= 0) matchedIndex else lastTabIndex.intValue
            CurioLiquidGlassTabBar(
                backdrop = glassBackdrop,
                tabsCount = items.size,
                selectedIndex = glassIndex,
                // v528 — the capsule is measured at the size it is drawn at, so a
                // small bar refracts correctly (see the resting-size note above).
                barHeight = barHeight,
                accentColor = pageAccent ?: MaterialTheme.colorScheme.primary,
                indicatorFill = glassIndicatorFill,
                // v530 — THE MARK HUGS THE ICON on the glass bar too: the
                // refracting pill used to fill each tab edge to edge ("the whole
                // blob"); it is inset to sit behind the glyph alone, with its
                // soft shadow edge reading as the lift.
                // v537 — a little bigger than the old disc, and a WIDE PILL: the
                // horizontal inset is thin, the vertical one deeper, so the blob
                // is wider than tall instead of a circle.
                indicatorInset = if (compactWindow) 1.dp else 2.dp,
                indicatorVerticalInset = if (compactWindow) 5.dp else 6.dp,
                // ── v538 — THE BLOB SAMPLES THE PAGE, NOT ITS OWN TAB ROW ──
                //
                // The member: *"when i hold the blob it creates double icon and
                // text glitch"*. The combined sample (page + an invisible copy of
                // the tab row) bends the active tab's glyph INSIDE the glass while
                // the same glyph is also drawn by the real row and the crisp
                // overlay above it — three copies at rest, and on press, when the
                // tint fades out to let the glass show, all of them become visible
                // at once. The page-only sample leaves ONE: the overlay's crisp
                // ink, over a softly blurred page. This is the recipe the frost
                // already used; it is the rule for every look now. `ghostFreeTabs`
                // keeps its name (Pet Designer passes it too), but the home nav is
                // the reason the flag exists.
                ghostFreeTabs = true,
                // v537 — the bar keeps a pill shape, not a full capsule.
                barShape = RoundedCornerShape(24.dp),
                onSelected = { index ->
                    val destination = items.getOrNull(index) ?: return@CurioLiquidGlassTabBar
                    if (selectedRoute != destination.route) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navController.navigateToTab(destination.route)
                    }
                },
                modifier = Modifier
            ) {
                // v232 — the glass tabs now follow the CLASSIC pill language:
                // inactive tabs are icon-only, the active one springs wider and
                // slides its label out BESIDE the icon (not stacked under it),
                // with the same accent fill-ink crossfade as FloatingNavPill.
                // The draggable indicator tracks the real per-tab widths.
                // v292 — the ink pairs with the Appearance-selected
                // indicator color (auto theme / white / black).
                val activeInk = glassIndicatorInk
                items.forEachIndexed { index, destination ->
                    val selected = destination.route == selectedRoute ||
                        destination.route == routePrefix
                    CurioLiquidGlassTabBarItem(
                        index = index,
                        onClick = {
                            if (!selected && selectedRoute != destination.route) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                navController.navigateToTab(destination.route)
                            }
                        },
                        // v524 — every tab is the same circle: the glass bar's own
                        // indicator (a CircleShape over the selected tab's real
                        // width) IS the blob, and nothing widens to reveal a label.
                        // v526 — a touch wider than the classic circle: the glass
                        // bar lays its tabs edge to edge (no gap to add without
                        // breaking its indicator maths), so the air between two
                        // icons comes from the tab being wider than the glyph.
                        // v528 — the tab is a CIRCLE inside the capsule, sized
                        // from the bar's own (animated) height, so the glass bar
                        // shrinks to a real smaller layout rather than a scaled
                        // picture of a big one.
                        modifier = Modifier.size(barHeight - 8.dp),
                        interactionSource = barInteraction
                    ) {
                        CurioIcon(
                            name = if (selected) destination.selectedIcon else destination.icon,
                            contentDescription = destination.label,
                            // v540 — the unselected mark is NEUTRAL ink, not the
                            // theme's variant: in dark that variant is a warm rose,
                            // which is the "redish instead of black" the member named.
                            tint = if (selected) activeInk
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                            size = pillIconSize,
                            // v530 — the selection IS the filled glyph (no blob).
                            filled = selected
                        )
                    }
                }
            }
        } else {
        val classicContainer = curioFloatingNavContainer(routePrefix)
        Surface(
            // v537 — 24dp, not a full capsule: the member asked for a slimmer
            // pill, so the bar keeps its rounded body without reading circular.
            shape = RoundedCornerShape(24.dp),
            // v149 — the container follows the page tint dynamically
            // (animated, theme-aware) while staying elevated.
            // v157 — the dark-mode hairline rim is GONE (the user asked):
            // the capsule stays defined by its elevated fill alone.
            color = if (glassOn) Color.Transparent else classicContainer,
            // v544 — NO ELEVATION IN THE FALLBACK EITHER (the member: *"also dont add
            // shadow elevation in fallback too"*). The bar is defined by its own tint
            // and its slim 24dp body in both paths now.
            shadowElevation = 0.dp,
            modifier = when {
                glassOn -> Modifier.liquidGlassCapsule(
                    classicContainer,
                    // v537 — the same slimmer pill body as the bar's Surface.
                    shape = RoundedCornerShape(24.dp),
                    // v260 — the nav bar is a SIBLING OVERLAY of the NavHost
                    // capture (outside it), so it's the ONLY caller allowed
                    // to fall back to the global layer.
                    useGlobalCapture = true
                )
                // v524 — no simulated coat: a device that cannot refract gets
                // exactly this default bar.
                else -> Modifier
            }
        ) {
            Row(
                // v184 — more breathing room: bar padding 7 → 8dp and pill
                // gap 6 → 10dp so the inactive pills sit with a little more
                // space between them.
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CurioBottomNavItems.visibleItems().forEach { destination ->
                    // The hierarchy walk handles nested-graph destinations;
                    // today all routes are flat so the hierarchy contains
                    // exactly the current route + start destination.
                    val selected = selectedRoute == destination.route ||
                        navBackStackEntry?.destination?.hierarchy?.any { routeEntry ->
                            routeEntry.route?.substringBefore("/") == destination.route
                        } == true
                    FloatingNavPill(
                        destination = destination,
                        selected = selected,
                        // v201 — during the leave-hold the pill cinches below
                        // its idle icon width (see [FloatingPillCollapsedWidth]).
                        collapsing = collapsing,
                        activeAccent = pageAccent,
                        // v528 — one source for the whole bar: touching any tab
                        // opens the bar (see the resting-size note above).
                        interactionSource = barInteraction,
                        restingSize = pillSize,
                        iconSize = pillIconSize,
                        onClick = {
                            // Compare the route PREFIX: the Shuffle tab is also
                            // the current screen when the deck was opened via a
                            // category launch ("spin/artists"), and re-tapping an
                            // already-selected tab must be a no-op instead of
                            // re-opening it.
                            if (selectedRoute != destination.route) {
                                // v188 — light tick on tab switch.
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                // Anchor to HOME (the persistent root), not the
                                // graph start destination: SPLASH is popped on
                                // launch, so popUpTo(startDestination) would be
                                // a no-op and tab switches would pile up dupes.
                                navController.navigateToTab(destination.route)
                            }
                        }
                    )
                }
            }
        }
        }  // else — classic pill row (liquid glass off)
    }
}

/**
 * One pill in the floating bar: icon-only while inactive; the selected
 * pill springs wider and slides its label out (the indicator covers the
 * whole pill, icon + label). v129 — BOTH pills animate with the SAME
 * spring: the deselected pill shrinks at exactly the rate the newly
 * selected one grows, so the bar's total width never dips and it never
 * re-centers (the "squeeze" the old snap-close + springy-open caused).
 * v184 — the collapse mirrors the expand: the outgoing pill's width
 * shrinks and its label slides back into the icon on the SAME springs as
 * the incoming pill's growth (the "instant label exit" of v125 is long
 * gone — v162 routed the label through the shared spring family, so the
 * closing pill glides closed exactly as the opening one glides open).
 */
@Composable
private fun FloatingNavPill(
    destination: CurioBottomDestination,
    selected: Boolean,
    // v201 — true only during the bar's leave-hold: the pill cinches to
    // [FloatingPillCollapsedWidth] (tighter than the idle icon pill) so
    // the collapse visibly finishes before the bar unmounts.
    collapsing: Boolean,
    // v149 — the current page's category accent (see [curioNavActiveAccent]);
    // null → the theme's PRIMARY (coral) with onPrimary ink (v161: the old
    // secondary/butter fallback read as a stray yellow on Cabinet "All").
    activeAccent: Color?,
    // v528 — the bar's one press source, so touching a tab opens the bar.
    interactionSource: MutableInteractionSource,
    // v528 — the bar's animated circle (it rests small and opens under the
    // finger; see CurioFloatingNavBar's note) and the icon that scales with it.
    restingSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit
) {
    // v524 — no width morph and no label: the tab is a CIRCLE. What is left is the
    // bar's own resting size and the leave-hold cinch, so it can still visibly
    // collapse.
    val pillWidth by animateDpAsState(
        targetValue = if (collapsing) FloatingPillCollapsedWidth else restingSize,
        animationSpec = PillWidthSpring,
        label = "floatingNavPillWidth"
    )
    // v166 — the active indicator follows the PAGE: when the page publishes
    // a category accent (Spin lane / Cabinet filter / Home rose) the active
    // pill wears it CALMED (saturation pulled in light mode — the muted
    // look the user asked for); plain pages (Cabinet "All") fall back to
    // the theme's MUTED secondaryContainer, NOT the coral primary — the
    // v161→v166 history: solid butter read as a stray yellow, coral read as
    // a stray pink (same pink family as the spin shuffle brand) — the soft
    // warm container reads right in both themes. See [curioActivePillFill].
    val activeFill = curioActivePillFill(activeAccent)
    val activeInk = curioActivePillInk(activeAccent)
    // v162 — the fill fades with the SAME spring as the width (before v162
    // it still ran the old MediumLow spring and lagged the pill), and the
    // icon tint crossfades on the same spring too (it used to finish in
    // 200ms while the pill kept moving) — no hard pops, no out-of-step
    // elements.
    // v530 — the mark's own fade (see the mark below): the small disc and its
    // shadow blur in and out together, so nothing pops and nothing lingers on a
    // tab that is no longer selected.
    val markOn by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = PillMarkSpring,
        label = "floatingNavPillMark"
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) activeInk
        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
        animationSpec = PillColorSpring,
        label = "floatingNavPillIconTint"
    )
    // v167 — NO tap ripple: the pill's click uses a null indication, so
    // tapping a tab never flashes the grey ripple circle (the user called
    // it "the touch shadow in nav bar").
    // v528 — the source is the BAR's now (see the parameter note).
    Box(
        modifier = Modifier
            .size(pillWidth)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // ── v530 — THE MARK HUGS THE ICON, WITH A SHADOW EDGE ────────
        //
        // v528 painted a circle across the whole tab. The member: *"not the whole
        // blob but just the icon"* — and the blob should carry *"a shadow edge
        // style blur too"*. So the mark is now a small disc that sits behind the
        // GLYPH alone (icon + a 6dp ring), and it lifts off the bar's paper with a
        // soft blurred shadow instead of a hard filled circle. Combined with the
        // filled glyph the selected tab reads as a filled icon, which is what was
        // asked for; the shadow is what makes it read as raised rather than paint.
        //
        // Shadow BEFORE the fill, and the fill is OPAQUE (v27n's rule) — a
        // translucent fill lets the shadow bleed through as a smudge.
        Box(
            modifier = Modifier
                // v537 — the mark is a PILL, a touch wider than tall, with a
                // deeper blurred shadow edge (the lift is what says selected).
                .width(iconSize + 20.dp)
                .height(iconSize + 14.dp)
                .graphicsLayer { alpha = markOn }
                // v544 — the drop shadow is gone from the mark as well (the member:
                // *"dont add shadow elevation in fallback too, just a soft edge higher
                // blur to the blob in liquid glass"*). The lift now reads from the
                // opaque fill and its soft edge, not from a painted blur.
                .clip(RoundedCornerShape(50))
                .background(activeFill)
        )
        // v267 — glyph crossfade REVERTED (user request): the instant swap
        // is back, exactly as before v266.
        CurioIcon(
            name = if (selected) destination.selectedIcon else destination.icon,
            contentDescription = destination.label,
            tint = iconTint,
            size = iconSize,
            // v530 — the filled glyph is the indicator (see CurioIcon's note).
            filled = selected
        )
    }
}

/**
 * Curio's wide-window navigation — a slim NavigationRail on the left edge,
 * shown instead of the floating pill bar on medium/expanded windows
 * (tablets and landscape). Shares [CurioBottomNavItems] and the page-wash
 * tint, so the rail wears the same category-tinted container color as the
 * page it sits beside. The parent NavHost decides which nav chrome to
 * render (see CurioNavHost) and passes a full-height modifier.
 */
@Composable
fun CurioNavigationRail(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val routePrefix = currentRoute?.substringBefore("/")
    val selectedRoute = if (routePrefix == CurioRoutes.REVEAL.substringBefore("/")) {
        CurioRoutes.SPIN
    } else {
        routePrefix
    }
    // v188 — light tick on tab switch (wide-window rail).
    val haptics = LocalHapticFeedback.current
    // v161/v166 — the rail's active indicator mirrors the phone pill bar:
    // the current page's accent CALMED (v166 muted the bright accents), else
    // the theme's muted secondaryContainer (the old hard-coded secondary /
    // primary fallbacks read as stray yellow / pink on Cabinet "All").
    val pageAccent = if (materialHeroTearsOn()) MaterialTheme.colorScheme.primary else curioNavActiveAccent(selectedRoute)
    val railActiveFill = curioActivePillFill(pageAccent)
    val railActiveInk = curioActivePillInk(pageAccent)

    NavigationRail(
        modifier = modifier,
        containerColor = curioNavContainerColor(routePrefix),
        // The rail's default insets (systemBarsForVisualComponents, Vertical +
        // Start) keep its items clear of the status bar and gesture bar while
        // the rail surface itself spans the full window height.
        content = {
            Spacer(Modifier.height(10.dp))
            CurioBottomNavItems.visibleItems().forEach { destination ->
                val selected = selectedRoute == destination.route ||
                    navBackStackEntry?.destination?.hierarchy?.any { routeEntry ->
                        routeEntry.route?.substringBefore("/") == destination.route
                    } == true

                NavigationRailItem(
                    selected = selected,
                onClick = {
                    // Same prefix-based no-op guard as the bottom bar: a
                    // category-launched deck ("spin/artists") is still the
                    // Shuffle tab, so re-tapping must not re-navigate.
                    if (selectedRoute != destination.route) {
                        // v188 — light tick on tab switch.
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navController.navigateToTab(destination.route)
                    }
                },
                    icon = {
                        CurioIcon(
                            name = if (selected) destination.selectedIcon else destination.icon,
                            contentDescription = destination.label,
                            // v161 — active ink follows the page accent /
                            // primary fallback, matching the phone pill bar.
                            tint = if (selected) railActiveInk
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                            size = 24.dp,
                            // v530 — the same filled-glyph mark the phone bar uses.
                            filled = selected
                        )
                    },
                    label = {
                        Text(
                            text = destination.label,
                            // v184 — matches the pill bar's Changa One tab
                            // labels (Normal — the single-weight display face
                            // needs no fake bold).
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = ChangaOneFontFamily,
                                fontWeight = FontWeight.Normal
                            )
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = railActiveInk,
                        selectedTextColor = railActiveInk,
                        indicatorColor = railActiveFill,
                        // v540 — neutral, not the rose-tinted variant (see the glass
                        // tab's own ink note): dark-mode icons read white, not red.
                        unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f),
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.66f)
                    )
                )
            }
        }
    )
}

/**
 * Shared nav-chrome container color: each tab's category-tinted page wash
 * (Spin's deck wash, the Cabinet's active-filter wash, Home's experiment
 * tint) matching the page background the user is looking at. Home stays on
 * the plain theme surface unless the "Home tint" experiment is on, and any
 * route that publishes no wash falls back to the surface too.
 */
@Composable
private fun curioNavContainerColor(routePrefix: String?): Color {
    // v190 — Material theme: the M3 nav container role (neutral surface) —
    // the page wash collapses (M3: navigation lives on surfaceContainer,
    // not per-page tints).
    if (materialThemeOn) return MaterialTheme.colorScheme.surfaceContainer
    val target = when (routePrefix) {
        // Fall back to the theme BACKGROUND (not surface): when a page
        // publishes no wash its own background IS `colorScheme.background`
        // (dark mode pitch black / light cream) — the nav slot must match
        // it exactly or the pill floats on a visible strip. v125.
        CurioRoutes.SPIN -> CurioNavTint.spinWash ?: MaterialTheme.colorScheme.background
        CurioRoutes.CABINET -> CurioNavTint.cabinetWash ?: MaterialTheme.colorScheme.background
        CurioRoutes.HOME -> CurioNavTint.homeWash ?: MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.background
    }
    return animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 420),
        label = "curioNavContainerColor"
    ).value
}

/**
 * v149 — the FLOATING pill container (bottom nav bar, tour dock, pet
 * studio bar): the current page's wash LIFTED toward the elevated surface
 * so the pill follows the page tint dynamically while staying readable.
 * The rail uses the RAW wash because it's edge-anchored and blends into
 * the page; a floating pill that matched the page exactly would vanish
 * into it. Dark mode keeps the elevated surface unchanged — the pages are
 * near-black, so the wash adds nothing and the scheme's lightness steps
 * already read as lift. Animated with the same 420ms tween as the rail.
 * v155 — light mode was lifting 55% toward the elevated surface, which
 * washed the tint out to a plain parchment capsule (the active pill got
 * the dynamic color, the bar's background didn't). Now 30%, so the page
 * tint shows through the capsule while it still reads lifted above the
 * page.
 */
@Composable
internal fun curioFloatingNavContainer(routePrefix: String?): Color =
    curioFloatingNavContainerFor(curioNavContainerColor(routePrefix))

/**
 * v167 — the floating capsule color for an EXPLICIT page wash (the reveal
 * Like/Dislike pill passes the reveal page's own category wash, which the
 * route-keyed [curioFloatingNavContainer] can't reach — the reveal isn't a
 * tab route). Same lift rule as the nav bar: light mode lifts the wash 30%
 * toward the elevated surface so the pill follows the page tint while
 * staying readable; dark keeps the elevated surface (near-black pages).
 */
@Composable
internal fun curioFloatingNavContainerFor(wash: Color): Color {
    // v190 — Material theme: the M3 nav container role instead of the
    // page-tinted lift.
    if (materialThemeOn) return MaterialTheme.colorScheme.surfaceContainer
    if (isCurioDarkTheme()) return MaterialTheme.colorScheme.surfaceContainerHigh
    return lerp(wash, MaterialTheme.colorScheme.surfaceContainerHigh, 0.30f)
}

/**
 * v149 — the floating bar's ACTIVE pill color: the current page's category
 * accent (published by the tab screens via [CurioNavTint] — the Spin
 * lane's accent, the Cabinet's active-filter accent, Home's rose). Null on
 * plain pages (and non-tab routes) so the pill falls back to the theme
 * PRIMARY (v161 — was secondary/butter, which read as a stray yellow on
 * Cabinet "All").
 */
@Composable
private fun curioNavActiveAccent(routePrefix: String?): Color? = when (routePrefix) {
    CurioRoutes.SPIN -> CurioNavTint.spinAccent
    // v173 — Cabinet "All" (no active filter) inherits the SPIN screen's
    // accent ("blue or red or whatever the spin screen color have set"),
    // not the muted butter fallback that read as a stray yellow. If Spin
    // hasn't published yet, falls back to the theme primary — the coral
    // brand, which IS the default wildcard deck's own accent.
    CurioRoutes.CABINET -> CurioNavTint.cabinetAccent
        ?: (CurioNavTint.spinAccent ?: MaterialTheme.colorScheme.primary)
    CurioRoutes.HOME -> CurioNavTint.homeAccent
    // v412b — Social's own accent; without it this route hit the butter
    // secondaryContainer fallback (the "yellow tab, invisible label" in dark).
    CurioRoutes.COMMUNITY -> CurioNavTint.socialAccent
    else -> null
}

/**
 * v166 — the ACTIVE indicator's fill. The page accent is CALMED before it
 * paints: light mode pulls saturation ~45% (hue + lightness preserved) so
 * the loud lane colors read muted, not neon — the bright saturated accents
 * were exactly the "bright colors" the user wanted toned down. Dark mode
 * keeps the theme's deep jewel tone (already muted by design) and pastel
 * mode keeps the airy pastel twin (already calm). Null (Home without a
 * published hero tint, non-tab routes) falls back to the theme's MUTED
 * default container: secondaryContainer (soft warm butter at low alpha,
 * light + dark aware) with its proper [curioActivePillInk]. v173 —
 * Cabinet "All" no longer reaches this fallback: it inherits the SPIN
 * deck's accent (see [curioNavActiveAccent]), so the stray-yellow path is
 * Home-only now.
 */
@Composable
// v208 — internal (not private): the Spin experiment reuses the nav pill's
// CALMED accent fill + ink for the nav-style Categories/Filter buttons.
internal fun curioActivePillFill(accent: Color?): Color {
    // v190 — Material theme: the M3 navigation indicator — the scheme's
    // muted secondaryContainer (no per-lane colors in the bar; user:
    // "fix the nav bar material color as they are bad").
    if (materialThemeOn) return MaterialTheme.colorScheme.secondaryContainer
    if (accent != null) {
        if (!isCurioDarkTheme() && !AppPreferences.pastelColorsState) {
            val a = toHsl(accent)
            return fromHsl(a.h, (a.s * 0.55f).coerceAtMost(0.55f), a.l)
        }
        return accent
    }
    // v412b — the no-accent fallback is the scheme primary, not
    // secondaryContainer: in dark mode that container is a BUTTER wash and
    // its paired ink is pale butter too (yellow-on-yellow — the reported
    // "yellow tab, invisible text"). The primary's own fill/ink pair is a
    // guaranteed contrast in both modes, which is what a fallback is for.
    return MaterialTheme.colorScheme.primary
}

/** Ink that pairs with [curioActivePillFill] — the accent's pastel-aware
 *  deep/light twin on a category fill, the theme's onSecondaryContainer on
 *  the plain-page fallback (proper M3 pair, guaranteed contrast). */
@Composable
// v208 — internal (see [curioActivePillFill]).
internal fun curioActivePillInk(accent: Color?): Color {
    // v190 — Material theme: onSecondaryContainer on the M3 indicator.
    if (materialThemeOn) return MaterialTheme.colorScheme.onSecondaryContainer
    if (accent != null) return pastelFillInk(accent)
    // v412b — pairs with the primary fallback fill (see curioActivePillFill);
    // the old onSecondaryContainer ink was pale butter ON a butter wash in
    // dark mode, which is exactly the invisible label.
    return MaterialTheme.colorScheme.onPrimary
}
