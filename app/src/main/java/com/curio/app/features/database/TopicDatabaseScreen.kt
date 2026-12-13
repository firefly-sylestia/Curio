package com.curio.app.features.database

import com.curio.app.features.settings.settingsReadableInk
import com.curio.app.features.settings.settingsAccentInk
import com.curio.app.features.settings.settingsRoseAccent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.CategoryId
import com.curio.app.data.CurioCategories
import com.curio.app.data.CurioCategory
import com.curio.app.data.CurioTopic
import com.curio.app.data.ExploreSessionStore
import com.curio.app.data.publicationYear
import com.curio.app.data.TopicIndexEntry
import com.curio.app.data.TopicJsonLoader
import com.curio.app.features.settings.SettingsHeroActionPill
import com.curio.app.ui.components.CurioSearchField
import com.curio.app.ui.components.isLiquidGlassPillsActive
import com.curio.app.ui.components.LiquidGlassPageNav
import com.curio.app.ui.components.liquidGlassCapsule
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.curio.app.features.settings.SettingsHeroHeader
import com.curio.app.features.settings.SettingsHeroTotalHeight
import com.curio.app.features.settings.heroPageBackground
import com.curio.app.ui.pet.PetLandmark
import com.curio.app.ui.pet.PetLandmarks
import com.curio.app.ui.adaptive.isWide
import com.curio.app.ui.adaptive.wideContentEdgePadding
import com.curio.app.ui.adaptive.windowWidthSizeClass
import com.curio.app.navigation.CurioRoutes
import com.curio.app.ui.components.CurioVerticalScrollIndicator
import com.curio.app.ui.components.CurioWatermarkBackdrop
import com.curio.app.ui.components.ScreenEntrance
import com.curio.app.ui.theme.CurioColors
import com.curio.app.ui.theme.themedAccent
import com.curio.app.ui.theme.curioSageInk
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.categoryInk
import com.curio.app.ui.theme.categorySurface
import com.curio.app.ui.theme.pastelFillInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.layout.heightIn

/**
 * Browse Topics — the whole Curio database in one place.
 *
 * Opened from the Home drawer ("Browse Topics"). Renders every topic across
 * the ten real categories PLUS a dedicated Wildcard lane (wildcard.json's
 * hand-curated curiosities, browsable on their own) with a typo-tolerant
 * search bar, a category panel (collapsed by default; its own tiny search
 * box + checkbox multi-select), an active-filters chips row, a small
 * "explored" badge on topics already marked done, and pagination. Tapping
 * any topic opens its full Topic Reveal page, exactly like spinning it.
 *
 * Sorting reads each topic's year from its name ("Citizen Kane (1941)"),
 * its explore target ("Vespertine (2001) end-to-end"), its teaser, or a
 * decade tag ("1960s" → 1960) — whatever is available first. Topics with no
 * recoverable year sort last in year order.
 *
 * Sits in the settings family: torn rose hero on a muted watermark
 * backdrop, content scrolling under the ragged tear, ScreenEntrance
 * entrance animation.
 */

/**
 * v387 — the last BROWSE row set the browser built, plus the lane signature
 * and done-set size it was built for. The topic catalog is ~16k rows, and the
 * screen is opened and closed constantly (a reveal round-trip, a tab switch),
 * so rebuilding it from scratch every time was both the "loading" wait and the
 * GC pressure behind the stutter. A matching cache now paints instantly; the
 * background build still runs and refreshes it.
 *
 * File-private: [DatabaseRow] never leaves this screen.
 */
private object BrowseRowsCache {
    // @Volatile — written on a background dispatcher, read on the main thread
    // by the NEXT composition of this screen (no lock, no coroutine hand-off).
    @Volatile var lanes: String = ""
    @Volatile var done: Int = -1
    @Volatile var rows: List<DatabaseRow>? = null
}

/**
 * v199 — the Browse-Topics session: the selected category filter and the
 * category panel's open flag survive closing and REOPENING the screen
 * within the app session (a fresh backstack entry resets rememberSaveable,
 * so the v7.97 saveable state only survived in-place round-trips like the
 * Topic Reveal push). Process-scoped — an app restart clears it, matching
 * the user's "persistent until restart".
 */
object TopicBrowserSession {
    // v314 — multi-select categories round-trip as comma-joined CategoryId
    // names, so the selection survives closing and REOPENING the browser.
    var selectedSlugs: String by mutableStateOf("")
    var panelOpen by mutableStateOf(false)
    var savedPage by mutableIntStateOf(0)
    var savedScrollIndex by mutableIntStateOf(0)
    var savedScrollOffset by mutableIntStateOf(0)
    // v519/v537 — the browser's sort: false = ALPHABETICAL (the default),
    // true = newest publication first. Both survive a reopen.
    var sortLatest by mutableStateOf(false)
}

@Composable
fun TopicDatabaseScreen(navController: NavController) {
    // v7.97 — SAVEABLE state: the selected category filter and the scroll
    // position survive leaving the screen (Topic Reveal round-trips, tab
    // switches, rotation, process death) instead of resetting to a fresh
    // blank list every time you come back. v26 — the search query moved into
    // [searchQuery] (the hero search field) but stays saveable here.
    // v199 — the category selection also seeds from + syncs to the
    // [TopicBrowserSession] so a fully closed-and-reopened browser restores
    // it (rememberSaveable dies with the backstack entry).
    // v314 — the filter is MULTI-SELECT now: a Set of CategoryIds, round-tripped
    // through a comma-joined saveable string (enum names) so it survives rotation,
    // screen teardown and (via [TopicBrowserSession]) reopen within the session.
    var selectedCatsKey by rememberSaveable {
        mutableStateOf(TopicBrowserSession.selectedSlugs)
    }
    val selectedCats: Set<CategoryId> = remember(selectedCatsKey) {
        selectedCatsKey.splitToSequence(',')
            .filter { it.isNotBlank() }
            .mapNotNull { runCatching { CategoryId.valueOf(it) }.getOrNull() }
            .toSet()
    }
    LaunchedEffect(selectedCats) {
        TopicBrowserSession.selectedSlugs = selectedCats.joinToString(",") { it.name }
    }
    // v314 — the one place that mutates the selection: recompute the persisted
    // string from the updated set, so [selectedCats] stays the single source.
    fun commitCats(update: (Set<CategoryId>) -> Set<CategoryId>) {
        selectedCatsKey = update(selectedCats).joinToString(",") { it.name }
    }
    // v537 — THE SORT IS ALPHABETICAL BY DEFAULT. Every lane lists its topics
    // A–Z by name (see the rows builder); tapping the sort pill switches to
    // v519's "Latest" (newest publication first), which flattens the lanes into
    // a single run (headers would break a global year order) and sorts an
    // unreadable year last, so the control can never bury the things that HAVE
    // a date. The pill NAMES the active sort, so tapping it visibly does
    // something instead of looking stuck on one word.
    var sortLatest by rememberSaveable { mutableStateOf(TopicBrowserSession.sortLatest) }
    LaunchedEffect(sortLatest) { TopicBrowserSession.sortLatest = sortLatest }
    // v26 — hero search: the search pill morphs the hero into a search field
    // (the Cabinet's search-morph contract) so search/sort/filters all live
    // in the header instead of scrolling inside the list.
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    // v292i — BackHandler: close search before exiting the page.
    BackHandler(enabled = searchActive) {
        searchActive = false
        searchQuery = ""
    }
    // v314 — the Category pill toggles the category PANEL, collapsed by
    // default (only visible when explicitly opened; the old sticky chip bar
    // that auto-opened during search is gone, so searching shows NO category
    // chips — category options live in the panel only).
    var categoryPanelOpen by rememberSaveable {
        mutableStateOf(TopicBrowserSession.panelOpen)
    }
    LaunchedEffect(categoryPanelOpen) {
        TopicBrowserSession.panelOpen = categoryPanelOpen
    }
    // Tiny search box INSIDE the panel, filtering the category list itself.
    var catPanelQuery by rememberSaveable { mutableStateOf("") }
    // v386 — LIVE apply (the user's call): a tap in the panel commits the
    // filter there and then, exactly like the Cabinet's panel, so the chip
    // row behind the panel always tells the truth and closing the box can
    // never lose a pick. The staged "pending set" this screen used (tap in,
    // commit on Done, discard on close) is gone: taps were landing as a
    // silent no-op for anyone who closed the panel with the pill instead of
    // Done. Done now simply collapses the panel.
    val onPanelToggle: (CategoryId) -> Unit = { id ->
        commitCats { current -> if (id in current) current - id else current + id }
    }
    val onPanelClearAll = {
        commitCats { emptySet() }
        catPanelQuery = ""
    }
    val onPanelDone = {
        categoryPanelOpen = false
    }
    // The category UI visible under the hero: the open panel, or the compact
    // active-filter chips row whenever at least one lane is selected.
    val filterUiVisible = categoryPanelOpen || selectedCats.isNotEmpty()
    // v-tablet — on WIDE windows (landscape tablet) the torn hero is NOT
    // sticky: it leads the list as its first item (with the filter UI below
    // it) and scrolls away with the rows; the pinned glass overlay + filter
    // bar stay phone-only.
    val wide = windowWidthSizeClass().isWide
    // v36 — the Sort/Search pills live back INSIDE the hero (their top
    // row). v42 — the Category pill moved INSIDE the hero too (beside the
    // title), so content reserves only the filter UI when it is visible.
    // v-tablet — wide: the hero + filter UI scroll as list items, so no
    // fixed top reservation (0); phones keep the pinned-hero reservation.
    val contentTop = if (wide) 0.dp else DatabaseHeroTotalHeight +
        (if (categoryPanelOpen) DatabaseFilterPanelHeight
         else if (selectedCats.isNotEmpty()) DatabaseChipRowHeight
         else 0.dp) + 12.dp
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(searchActive) {
        if (searchActive) {
            searchFocus.requestFocus()
        }
    }
    // v7.98 — the scroll position is saved EXPLICITLY (index + offset), not
    // via LazyListState.Saver: the catalog loads asynchronously, so on return
    // the list first composes with zero rows and a restored LazyListState gets
    // clamped to 0 before the topics arrive — scrolling back to the top.
    // Saving the raw numbers and scrolling again once rows exist restores the
    // exact spot reliably.
    var savedScrollIndex by rememberSaveable { mutableIntStateOf(TopicBrowserSession.savedScrollIndex) }
    var savedScrollOffset by rememberSaveable { mutableIntStateOf(TopicBrowserSession.savedScrollOffset) }
    val listState = rememberLazyListState()
    // v245 — LOCAL GLASS CAPTURE: the scrolling list records into its own
    // layer; the hero glass pills (a sibling overlay) sample it — the
    // crash-safe architecture.
    val chipGlassBackdrop = rememberLayerBackdrop()
    // Reactive done-set — reading the value registers the dependency so the
    // list refreshes when the user marks a topic done (e.g. after returning
    // from a Topic Reveal) or a session records an exploration.
    val doneTopics = ExploreSessionStore.doneTopicsState

    // Load + cache every category pool once; carry the topics alongside so
    // the filtered list stays a pure derivation. v7.94 — keyed on the
    // Manage Categories state so hidden/reordered lanes refresh on revisit.
    // Cache-first initialization matters here: returning to the browser should
    // render the already-parsed catalog immediately instead of flashing the
    // loading state for one composition frame.
    // The ten canonical lanes PLUS a dedicated Wildcard lane. wildcard.json
    // holds 500+ hand-curated curiosities (categoryId == WILDCARD) that live
    // in no other lane — the Spin deck's "wildcard" pool merges every lane,
    // so without its own lane here those topics would never be browsable.
    // Always present (the browser is an explicit browse-all surface) even if
    // Wildcard is hidden from the tab pickers in Manage Categories.
    // v27l — the filter pills + browse sections run alphabetically by
    // display name (Wildcard naturally sits near the end), so lanes are
    // easy to find instead of following the deck's default order.
    // v294 — "All" (WILDCARD) only shows when searching; default view is per-category.
    // v339 — STABLE IDENTITY: computed once per (search mode, hidden/order state)
    // instead of a fresh list on every recomposition. `catalog` is remembered
    // on this list, the `indexedTopics` produceState and the row-build
    // LaunchedEffect below are keyed on `catalog`, so a NEW list instance on
    // every recomposition restarted the whole pipeline — each restart rebuilt
    // ~16k IndexedTopic + row objects on the background thread, allocating
    // tens of MB and forcing a GC every second or two (the browser jank and
    // the constant "loading" feeling while scrolling).
    val visibleCategories = remember(
        searchActive,
        AppPreferences.hiddenCategoriesState,
        AppPreferences.categoryOrderState
    ) {
        val base = if (searchActive) {
            CurioCategories.visible + listOf(CurioCategories.byId(CategoryId.WILDCARD))
        } else {
            CurioCategories.visible
        }
        base.distinctBy { it.id }
            .sortedBy { it.displayName.lowercase() }
    }
    // The merged wildcard pool duplicates every canonical topic, so the
    // Wildcard lane shows ONLY the hand-curated wildcard.json originals —
    // the ten lanes keep their own topics and the sections never overlap.
    fun laneTopics(cat: CurioCategory, topics: List<CurioTopic>): List<CurioTopic> =
        if (cat.id == CategoryId.WILDCARD) topics.filter { it.categoryId == CategoryId.WILDCARD }
        else topics
    // v347 — ONE catalog derivation from the loader's memory cache, with the
    // fill off the composition path:
    //  - Before v347 the catalog was built from TWO sources (a per-category
    //    produceState, then a swap to a merged-index derivation the moment
    //    loadIndex() landed). On a cold open that churned TWO catalog
    //    identities and rebuilt IndexedTopic + rows from each source, so the
    //    browser sat on "Preparing topics…" longer than the older builds.
    //    Both sources are the SAME cached lane lists, so the catalog now
    //    derives from the loader cache directly.
    //  - The cached lane lists are stable objects: catalog recomputes only
    //    when the lane set changes (search toggle, hidden/order prefs) or
    //    right after a fill actually loaded something — one identity per
    //    open, so indexedTopics and the row build each run ONCE.
    var catalogGen by remember { mutableIntStateOf(0) }
    val catalog: List<Pair<CurioCategory, List<CurioTopic>>> = remember(
        visibleCategories, catalogGen
    ) {
        visibleCategories.mapNotNull { cat ->
            TopicJsonLoader.cached(cat.id)?.let { topics -> cat to laneTopics(cat, topics) }
        }
    }
    // [catalogFilled] flips true after the first fill attempt so a lane that
    // genuinely fails to parse (v49 — skipped, never fatal) can't hold the
    // screen on "Preparing topics…" forever: like the old fallback, the rest
    // of the catalog still renders without the broken lane.
    var catalogFilled by remember(visibleCategories) {
        mutableStateOf(visibleCategories.all { TopicJsonLoader.cached(it.id) != null })
    }
    // Fill any lane the loader hasn't parsed yet (cold open, or a lane the
    // app-start prewarm hasn't reached), then bump the generation so catalog
    // picks up the warm cache in ONE recompute. load() dedupes with the
    // prewarm (shared in-flight parse), so no lane is ever parsed twice. The
    // generation only bumps when a fill actually loaded something — a warm
    // lane-set change (search toggle) keeps one catalog identity.
    LaunchedEffect(visibleCategories) {
        val missing = visibleCategories.filter { TopicJsonLoader.cached(it.id) == null }
        if (missing.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                // v49 — a failed lane is SKIPPED, never fatal: an exception
                // here used to freeze the screen on "Loading topics…". One
                // bad file now drops just its lane; the rest still renders.
                missing.forEach { cat -> runCatching { TopicJsonLoader.load(cat.id) } }
            }
            catalogGen++
        }
        catalogFilled = true
    }
    val catalogLoading = !catalogFilled || catalog.size < visibleCategories.size
    val totalTopics = catalog.sumOf { it.second.size }

    // v348 — the merged index the app-start prewarm builds (v29/v174f) already
    // carries the lowercased search keys and the sort year for every topic, so
    // the browser reads THOSE instead of re-lowercasing the whole catalog and
    // re-deriving every year on each open. `cachedIndex()` is a synchronous
    // read: on a warm start the prewarm has already built it, so this state
    // begins filled and nothing below waits on a coroutine.
    val indexEntries by produceState<List<TopicIndexEntry>?>(
        initialValue = TopicJsonLoader.cachedIndex()
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching { TopicJsonLoader.loadIndex() }.getOrNull()
        }
    }
    // v387 — SEARCH-ONLY. Browse rows read the loader's warm lane lists
    // directly now, so a 16k-entry HashMap is built the moment the hero search
    // opens and dropped again when it closes, instead of on every open.
    val indexByTopicId: Map<String, TopicIndexEntry> = remember(indexEntries, searchActive) {
        // v389 — the entry IS the identity now: it carries the topic id (the
        // merged index no longer holds the topic objects, so a memory trim can
        // actually free the pools).
        if (!searchActive) emptyMap() else indexEntries?.associateBy { it.id }.orEmpty()
    }
    // Build the search/sort fields (lowercase keys + word lists + year) OFF
    // the composition thread, ONCE per catalog identity. v347 kept this build
    // single per open; v348 additionally seeds it SYNCHRONOUSLY from the warm
    // index, so the rows exist on the FIRST frame — the "Preparing topics…"
    // flash only survives on a genuinely cold start, before any prewarm.
    // A warm index seeds the rows synchronously (the whole point). A cold one
    // seeds NOTHING: building the fallback keys for 16k topics during
    // composition would stutter the open exactly like the old path did — the
    // background build below handles it instead, and this producer restarts
    // with the index keys the moment [indexEntries] lands.
    // v387 — the index objects are SEARCH-ONLY too, and never built on the
    // composition thread. Every open used to build the whole catalog's
    // IndexedTopic list SYNCHRONOUSLY (`initialValue` above) and then build it
    // AGAIN in this producer — two 16k passes, the first one on the main
    // thread while the screen was composing. That was the browser's
    // "Preparing topics…"/loading lag, and the retained 16k objects were the
    // memory pressure that made scrolling stutter. Browsing now touches none
    // of it; opening the search builds it once, in the background.
    val indexedTopics by produceState<List<IndexedTopic>>(
        initialValue = emptyList(),
        catalog,
        searchActive
    ) {
        value = if (!searchActive) emptyList()
        else withContext(Dispatchers.Default) {
            buildIndexedTopics(catalog, indexByTopicId)
        }
    }
    // v7.97 — a persisted filter can outlive its lane (a category hidden in
    // Manage Categories drops out of the catalog): drop those from the
    // effective set instead of leaving an invisible "no topics" state.
    // v301 — category filtering works during search too (results narrow to
    // the selected lanes).
    val effectiveCats: Set<CategoryId> = remember(catalog, selectedCats) {
        selectedCats.filter { id -> catalog.any { it.first.id == id } }.toSet()
    }
    // v387 — the lane signature of the last browse build (see
    // [BrowseRowsCache]): "ALL" or the selected lanes, sorted. Declared here
    // (before the row pass that writes the cache).
    val browseLanesKey: String = remember(effectiveCats, sortLatest) {
        (if (effectiveCats.isEmpty()) "ALL"
        else effectiveCats.sorted().joinToString(",") { it.name }) +
            // The ORDER is part of the cache's identity: without this the cached
            // A–Z page would be served after a tap on Latest (or the reverse).
            (if (sortLatest) "|LATEST" else "")
    }

    // Filtered rows — section headers while browsing All, topic rows always.
    // Keyed on the done-set snapshot (structural equality) so badges refresh.
    // v8.54 — with a non-default sort active the list flattens to one sorted
    // run (section headers would break a global A–Z / year order).
    // v328 — the search needle is DEBOUNCED: the old code re-ran the
    // full-catalog fuzzy scan (every topic × edit distance, on
    // Dispatchers.Default) on EVERY keystroke, which is exactly what made
    // results feel slow and "loading" as you typed. The heavy scans below
    // key on [needle], which only updates ~200ms after the user pauses —
    // and the results are capped at [SEARCH_RESULT_CAP] topics, so a
    // broad query returns instantly instead of sorting thousands of hits.
    val typedNeedle = searchQuery.trim().lowercase()
    var needle by remember { mutableStateOf("") }
    LaunchedEffect(typedNeedle) {
        if (typedNeedle.isEmpty()) needle = ""  // exiting search clears instantly
        else {
            kotlinx.coroutines.delay(SEARCH_DEBOUNCE_MS)
            // Ignore stale runs: only apply if the query hasn't changed
            // again while we waited (keeps results honest while typing).
            if (typedNeedle == searchQuery.trim().lowercase()) needle = typedNeedle
        }
    }
    // v314 — typo-tolerant matching: [matchLevel] returns 0 for a plain
    // substring (strong), 1 for a fuzzy (typo-tolerated) match and null for
    // no match. Search results also PRIORITIZE any lane whose name the query
    // mentions (e.g. "films", "science") — that lane's hits rank first.
    val priorityCats: Set<CategoryId> = remember(needle, visibleCategories) {
        if (needle.length < 3) emptySet()
        else visibleCategories.filter { cat ->
            val dn = cat.displayName.lowercase()
            dn.contains(needle) ||
                (needle.length >= 4 && needle.contains(dn)) ||
                fuzzyContainsOnWords(dn, needle)
        }.map { it.id }.toSet()
    }
    // v333 — ONE catalog scan per settled query produces BOTH the result
    // rows and the per-lane stats (panel counts + "Also in" pills). The old
    // code ran two independent full-catalog scans per query (one for counts,
    // one for rows) and re-split every topic's fields per scan — a big slice
    // of the "results feel slow" cost. Results are split into two labelled
    // groups: EXACT (substring) matches first, then SIMILAR (typo-tolerant)
    // matches — both searches shown, exact on top.
    // v387 — the per-lane grouping map is gone: the search branch walks
    // `catalog` and looks each topic up in the index by id, so a 16k groupBy
    // (allocated on every index build) had no reader left. `indexedTopics`
    // stays an effect key, which is what actually re-runs the pass.
    // v3xx — the merged rows are recomputed on every key change (category
    // filter, settled query, done-set) but the PREVIOUS rows stay on screen
    // while the new set builds on [Dispatchers.Default]. produceState used
    // to restart with an EMPTY list on each key change — flashing "No
    // topics match" (and resetting pagination feel) between every category
    // switch and query settle: the perceived loading lag while browsing.
    // [searchPassReady] gates only the very first build (nothing retained).
    // Seed the pass FROM THE CACHE when it still matches this lane set and
    // done-set: reopening the browser (or coming back to it) paints the
    // previous rows on the FIRST frame — no empty list, no "Preparing
    // topics…", no fresh 16k build before anything is on screen.
    val cachedBrowseRows: List<DatabaseRow>? = remember {
        BrowseRowsCache.rows?.takeIf {
            BrowseRowsCache.lanes == browseLanesKey &&
                BrowseRowsCache.done == doneTopics.size
        }
    }
    var searchPass by remember {
        mutableStateOf(
            if (cachedBrowseRows == null) SearchPass(rows = emptyList())
            else SearchPass(rows = cachedBrowseRows)
        )
    }
    // A cached pass is already RENDERABLE, so the loading slot must not appear
    // over it while the background rebuild runs behind.
    var searchPassReady by remember { mutableStateOf(cachedBrowseRows != null) }
    LaunchedEffect(catalog, indexedTopics, effectiveCats, needle, doneTopics, sortLatest) {
        val next = withContext(Dispatchers.Default) {
            if (needle.isEmpty()) {
                // BROWSE MODE: per-lane with section headers, read straight
                // from the loader's parsed lane lists — no index objects, no
                // grouping map, no 16k pass that has nothing to do with
                // browsing (v387). A lane switch only walks the SELECTED
                // lanes' lists.
                val rows = buildList {
                    // v519 — LATEST: one flat run, newest publication first.
                    // Section headers would break a global year order, so this
                    // is the same flattening a non-default sort always needed.
                    if (sortLatest) {
                        val flat = ArrayList<Pair<CurioCategory, CurioTopic>>()
                        catalog.forEach { (cat, laneTopics) ->
                            if (effectiveCats.isNotEmpty() && cat.id !in effectiveCats) return@forEach
                            laneTopics.forEach { flat += cat to it }
                        }
                        flat.sortWith(
                            compareByDescending<Pair<CurioCategory, CurioTopic>> {
                                topicYear(it.second) ?: Int.MIN_VALUE
                            }.thenBy { it.second.name.lowercase() }
                        )
                        val doneCount = doneTopics.size
                        flat.forEach { (cat, topic) ->
                            add(
                                DatabaseRow(
                                    key = topic.id,
                                    topic = topic,
                                    done = doneCount > 0 &&
                                        "${cat.id.name}::${topic.name}" in doneTopics
                                )
                            )
                        }
                    } else {
                    // v387 — the lane's OWN parsed list, read directly so a 16k
                    // IndexedTopic build stays out of every open. v537 — sorted
                    // A–Z by name: alphabetical IS the browser's default order.
                    catalog.forEach { (cat, laneTopics) ->
                        if (effectiveCats.isNotEmpty() && cat.id !in effectiveCats) return@forEach
                        val shown = laneTopics.sortedBy { it.name.lowercase() }
                        if (shown.isEmpty()) return@forEach
                        // v314 — headers whenever browsing All or several lanes
                        // are selected; a single selected lane stays flat under
                        // its own top bar.
                        if (effectiveCats.size != 1) {
                            add(DatabaseRow(key = "sec-${cat.id.name}", section = cat, sectionCount = shown.size))
                        }
                        val doneCount = doneTopics.size
                        shown.forEach { topic ->
                            add(
                                DatabaseRow(
                                    key = topic.id,
                                    topic = topic,
                                    // The done key is only built when there is
                                    // something to match it against — the
                                    // concat for all 16k topics was pure
                                    // garbage while nothing was explored.
                                    done = doneCount > 0 &&
                                        "${cat.id.name}::${topic.name}" in doneTopics
                                )
                            )
                        }
                    }
                    }
                }
                // v387 — remembered for the next open (see [BrowseRowsCache]).
                BrowseRowsCache.lanes = browseLanesKey
                BrowseRowsCache.done = doneTopics.size
                BrowseRowsCache.rows = rows
                SearchPass(rows = rows)
            } else {
                // SEARCH MODE — v313 filter: results come ONLY from the
                // selected lanes (or every lane when none are selected); the
                // per-lane stats still scan EVERY lane so the panel counts
                // and "Also in" pills stay accurate. (The id map is built
                // HERE, only when a query is actually settled — browse
                // switches never pay for it.)
                val indexById = indexedTopics.associateBy { it.topic.id }
                val exact = ArrayList<RankedHit>()
                val similar = ArrayList<RankedHit>()
                val laneTotals = HashMap<CategoryId, Int>()
                val laneExactTitles = HashMap<CategoryId, Int>()
                catalog.forEach { (cat, topics) ->
                    val included = effectiveCats.isEmpty() || cat.id in effectiveCats
                    topics.mapNotNull { indexById[it.id] }.forEach { indexed ->
                        val level = matchLevel(indexed, needle)
                        if (level != null) {
                            val rank = titleRank(indexed, needle)
                            laneTotals[cat.id] = (laneTotals[cat.id] ?: 0) + 1
                            if (rank <= 2) {
                                laneExactTitles[cat.id] = (laneExactTitles[cat.id] ?: 0) + 1
                            }
                            if (included) {
                                val hit = RankedHit(
                                    indexed = indexed,
                                    priority = indexed.category.id in priorityCats,
                                    titleRank = rank
                                )
                                if (level == 0) exact += hit else similar += hit
                            }
                        }
                    }
                }
                // v333 — title-first inside BOTH groups: exact title →
                // startsWith → title contains → typo-tolerant title → matched
                // only in other fields, so whoever has the matching title
                // shows first.
                val groupOrder = compareBy<RankedHit> { it.titleRank }
                    .thenBy { !it.priority }
                    .thenBy { it.indexed.topic.name.lowercase() }
                exact.sortWith(groupOrder)
                similar.sortWith(groupOrder)
                val exactShown = exact.take(SEARCH_RESULT_CAP)
                val similarShown = similar.take((SEARCH_RESULT_CAP - exactShown.size).coerceAtLeast(0))
                val rows = buildList {
                    fun rowOf(hit: RankedHit): DatabaseRow {
                        val indexed = hit.indexed
                        return DatabaseRow(
                            key = indexed.topic.id,
                            topic = indexed.topic,
                            done = "${indexed.category.id.name}::${indexed.topic.name}" in doneTopics
                        )
                    }
                    if (exactShown.isNotEmpty()) {
                        add(
                            DatabaseRow(
                                key = "grp-exact",
                                groupHeader = SearchGroupHeader("Exact matches", exactShown.size)
                            )
                        )
                        exactShown.forEach { add(rowOf(it)) }
                    }
                    if (similarShown.isNotEmpty()) {
                        add(
                            DatabaseRow(
                                key = "grp-similar",
                                groupHeader = SearchGroupHeader("Similar matches", similarShown.size)
                            )
                        )
                        similarShown.forEach { add(rowOf(it)) }
                    }
                }
                SearchPass(
                    rows = rows,
                    laneHits = laneTotals,
                    laneExactTitles = laneExactTitles
                )
            }
        }
        searchPass = next
        searchPassReady = true
    }
    // The unified row list the rest of the screen consumes (pagination,
    // scroll restore and the alphabet rail all read `rows` unchanged).
    val rows = searchPass.rows
    // The dynamic chip data (full per-lane totals while browsing; per-lane
    // hit counts while searching) — feeds the category panel's counts.
    val chips: List<Pair<CurioCategory, Int>> = remember(catalog, searchPass, needle) {
        if (needle.isEmpty()) catalog.map { it.first to it.second.size }
        else catalog.mapNotNull { (cat, _) -> searchPass.laneHits[cat.id]?.let { cat to it } }
    }
    // v333 — the "Also in" pill lanes, TITLE-aware: lanes that own a topic
    // whose TITLE matches the query rank first (then by hit count), so the
    // category the user is searching for is never buried under high-count
    // fuzzy lanes. Hoisted to the composable scope (like `chips`) because
    // remember() isn't legal inside the LazyColumn content DSL.
    val otherLanes: List<Pair<CurioCategory, Int>> = remember(searchPass, needle, effectiveCats) {
        if (needle.isEmpty()) emptyList()
        else searchPass.laneHits.entries
            .asSequence()
            .filter { (id, n) -> n > 0 && (effectiveCats.isEmpty() || id !in effectiveCats) }
            .sortedWith(
                compareByDescending<Map.Entry<CategoryId, Int>> { e ->
                    searchPass.laneExactTitles[e.key] ?: 0
                }
                    .thenByDescending { it.value }
                    .thenBy { CurioCategories.byId(it.key).displayName }
            )
            .take(8)
            .mapNotNull { (id, n) ->
                CurioCategories.all.firstOrNull { it.id == id }?.let { it to n }
            }
            .toList()
    }

    // ── v293 — PAGINATION (100 per page) ─────────────────────────────
    // The topic rows are paginated so only a manageable slice renders per
    // page. A floating nav bar at the bottom controls paging.
    // v301 — page lives in TopicBrowserSession (process-scoped singleton)
    // so it survives navigation reliably. LaunchedEffect syncs user changes.
    var currentPage by remember { mutableIntStateOf(TopicBrowserSession.savedPage) }
    LaunchedEffect(currentPage) { TopicBrowserSession.savedPage = currentPage }
    // Topic-only rows (skip section headers for counting purposes).
    val topicOnlyRows = remember(rows) { rows.filter { it.topic != null } }
    val totalPages = ((topicOnlyRows.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
    // v311 — only coerce AFTER rows load: on return the async produceState
    // starts with emptyList(), making totalPages=1 and clamping the saved
    // page to 0 before the catalog arrives. Guarding on rows.isNotEmpty()
    // preserves the saved page until the data is ready.
    // v292i — only coerce AFTER rows AND topicOnlyRows load: on return
    // the async produceState starts with emptyList(), making totalPages=1
    // and clamping the saved page to 0. Guarding on topicOnlyRows.isNotEmpty()
    // preserves the saved page until the data is ready.
    if (topicOnlyRows.isNotEmpty()) {
        currentPage = currentPage.coerceIn(0, totalPages - 1)
    }
    // Slice the full rows list to only show the current page's topics,
    // but keep section headers that belong to this page's range.
    // Guard: when topicOnlyRows is empty (async data hasn't loaded yet or
    // filter removed all topics), clamp start to 0 so subList never gets
    // fromIndex > toIndex — the persisted currentPage can exceed the new
    // row count after a category switch or data reload.
    val safeTopicCount = topicOnlyRows.size
    val topicStart = if (safeTopicCount == 0) 0 else (currentPage * PAGE_SIZE).coerceAtMost(safeTopicCount)
    val topicEnd = if (safeTopicCount == 0) 0 else (topicStart + PAGE_SIZE).coerceAtMost(safeTopicCount)
    val pageTopicKeys = remember(topicOnlyRows, topicStart, topicEnd) {
        if (topicStart < topicEnd) topicOnlyRows.subList(topicStart, topicEnd).map { it.key }.toSet()
        else emptySet()
    }
    val paginatedRows = remember(rows, pageTopicKeys) {
        // Keep all section headers + the topic rows for this page.
        rows.filter { it.section != null || it.groupHeader != null || it.key in pageTopicKeys }
    }
    // Preserve the session page on the first composition after navigation, then
    // reset only when the category filter actually changes.
    var categoryInitialized by remember { mutableStateOf(false) }
    LaunchedEffect(effectiveCats) {
        if (categoryInitialized) currentPage = 0
        else categoryInitialized = true
    }
    // Page nav visibility: hide when scrolling, show when stopped.
    var pageNavVisible by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling) pageNavVisible = false
                else kotlinx.coroutines.delay(400); pageNavVisible = true
            }
    }


    // ── Scroll restore + persist ─────────────────────────────────────
    // The catalog loads asynchronously (produceState), so the first frames
    // after returning compose an EMPTY list. Restoring a LazyListState there
    // clamps to 0 before the topics arrive. Instead: remember the exact
    // index+offset, scroll back once rows actually exist, and keep the
    // numbers fresh while the user scrolls (only when rows exist, so the
    // empty flash can't overwrite them).
    // v49 — persist only when the first visible ROW changes, never on every
    // scroll frame: the old snapshotFlow collected the pixel offset too, so
    // a fast wheel scroll wrote to the saveable registry ~60x/second
    // (per-frame churn on a 16k-row list). Restore now lands at the row
    // top instead of mid-row — a sub-row precision loss no one can feel.
    // ── v457 — THE RESTORE HAPPENS BEFORE ANYTHING CAN OVERWRITE IT ─────
    //
    // The member: *"in topic browser the scrolled position isn't remembered any
    // more, so when i open a topic and exit it the scroll goes back to the top"*.
    // The restore was right and the SAVER was racing it: `snapshotFlow` emits the
    // CURRENT value the instant it is collected, and this collector was launched
    // in the same frame as the restore — so on a return trip it wrote index 0
    // into [savedScrollIndex] and into [TopicBrowserSession] a beat before
    // `scrollToItem` ran, and the "restored" spot WAS 0 by then.
    //
    // [settled] is the order the two effects below obey: the restore lands first
    // and flips the flag, and the saver ignores every emission until it does.
    // The two RESET effects further down have the same hazard for the same reason
    // (an effect's first body run is not a user action) and carry their own guard.
    val settled = remember { booleanArrayOf(false) }
    val hasRows = rows.isNotEmpty()
    LaunchedEffect(hasRows) {
        if (!hasRows) {
            settled[0] = false
            return@LaunchedEffect
        }
        if (savedScrollIndex > 0 || savedScrollOffset > 0) {
            listState.scrollToItem(savedScrollIndex, savedScrollOffset)
        }
        settled[0] = true
    }
    LaunchedEffect(listState, hasRows) {
        if (!hasRows) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index ->
                if (!settled[0]) return@collect
                savedScrollIndex = index
                savedScrollOffset = 0
                TopicBrowserSession.savedScrollIndex = index
                TopicBrowserSession.savedScrollOffset = 0
            }
    }
    // ── v27r — AND THESE TWO GO BACK TO THE TOP ON A REAL CHANGE ────────
    //
    // Switching the CATEGORY filter (or All), and flipping to another PAGE via
    // the floating nav, each start a fresh row set from the top — never from a
    // stale position into it.
    //
    // v457 — WHAT THEY MAY NOT DO IS FIRE ON ARRIVAL. A `LaunchedEffect` runs its
    // body on the composition that starts it, so the entry frame is a "change" to
    // both of them — and a reset one frame after the restore undoes the restore,
    // which is the same top-of-the-list bug the saver had. Each one therefore
    // remembers the value it last acted on and does nothing the first time it sees
    // it, so only a REAL switch moves anything.
    var catsSeen by remember { mutableStateOf(effectiveCats) }
    LaunchedEffect(effectiveCats) {
        if (catsSeen == effectiveCats) return@LaunchedEffect
        catsSeen = effectiveCats
        savedScrollIndex = 0
        savedScrollOffset = 0
        if (hasRows) listState.scrollToItem(0)
    }
    var pageSeen by remember { mutableIntStateOf(currentPage) }
    LaunchedEffect(currentPage) {
        if (pageSeen == currentPage) return@LaunchedEffect
        pageSeen = currentPage
        savedScrollIndex = 0
        savedScrollOffset = 0
        if (hasRows) listState.scrollToItem(0)
    }

    // ── A–Z fast-scroller (v26) — the scroll knob's letter rail: the active
    //    letter is derived from the topic row at the top of the list, and
    //    tapping a letter jumps to the first topic starting with it.
    val alphabetLetters = remember { ('A'..'Z').map { it.toString() } }
    val activeAlphabetIndex: Int? by remember(rows) {
        derivedStateOf {
            val last = (rows.size - 1).coerceAtLeast(0)
            val start = listState.firstVisibleItemIndex.coerceIn(0, last)
            for (i in start until rows.size) {
                val name = rows[i].topic?.name
                if (!name.isNullOrEmpty()) {
                    val idx = alphabetLetters.indexOf(name.first().uppercaseChar().toString())
                    if (idx >= 0) return@derivedStateOf idx
                }
            }
            null
        }
    }
    val alphabetScope = rememberCoroutineScope()
    val onAlphabetSelect: (String) -> Unit = { letter ->
        val target = rows.indexOfFirst {
            it.topic?.name?.startsWith(letter, ignoreCase = true) == true
        }
        if (target >= 0) {
            alphabetScope.launch { listState.scrollToItem(target.coerceIn(0, rows.lastIndex)) }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // v30 — "Hero follows Spin lane": the page wears the lane wash.
            .background(heroPageBackground())
    ) {
        // ── Watermark backdrop — muted category glyphs (settings family).
        // Wide windows: the NavHost's full-bleed collage replaces the page's
        // own backdrop so there is ONE continuous collage, not a double.
        if (!windowWidthSizeClass().isWide) {
            CurioWatermarkBackdrop(
                activeCat = CurioCategories.byId(CategoryId.WILDCARD),
                alphaScale = 0.45f
            )
        }
        // v-tablet — hero liquid glass only exists while the hero is PINNED
        // over the rows (phones): as a wide scrolling list item there are no
        // fixed rows behind its pills to refract, and sampling the list layer
        // that now CONTAINS the hero would self-capture. The backdrop is
        // passed per placement (null on wide → opaque back pill).
        val heroGlassOn = !wide && isLiquidGlassPillsActive() && chipGlassBackdrop != null
        val heroFor: @Composable (LayerBackdrop?) -> Unit = { backdrop ->
            SettingsHeroHeader(
                title = "Topic Database",
                subtitle = if (totalTopics > 0) "$totalTopics topics across ${catalog.size} lanes" else "Every topic, one place",
                onBack = { navController.popBackStack() },
                searchActive = searchActive,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onCloseSearch = { searchActive = false; searchQuery = "" },
                searchFocus = searchFocus,
                searchPlaceholder = if (totalTopics > 0) "Search $totalTopics topics…" else "Search topics…",
                titleAtTop = true,
                glassBackdrop = backdrop,
                // v42 — the Category pill lives INSIDE the hero beside the
                // title, directly under the Sort/Search pills.
                titleTrailing = { ink ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsHeroActionPill(
                            onClick = {
                                if (categoryPanelOpen) catPanelQuery = ""
                                categoryPanelOpen = !categoryPanelOpen
                            },
                            glyph = CurioIcons.Tune,
                            label = if (selectedCats.isEmpty()) "Category · All"
                                    else "Categories · ${selectedCats.size}",
                            ink = ink,
                            // v292h — liquid glass category pill
                            modifier = if (heroGlassOn)
                                Modifier.liquidGlassCapsule(
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                    backdrop = chipGlassBackdrop
                                )
                            else Modifier,
                            // v314 — chevron flips with the panel: ▾ closed, ▴ open.
                            trailingGlyph = if (categoryPanelOpen)
                                CurioIcons.KeyboardArrowUp
                            else CurioIcons.KeyboardArrowDown,
                            trailingContentDescription = if (categoryPanelOpen) "Hide category options"
                                else "Show category options",
                            emphasized = categoryPanelOpen || selectedCats.isNotEmpty()
                        )
                        // v519/v537 — THE SORT PILL. It names the sort that is
                        // ACTIVE and switches on tap: A–Z (the default, every
                        // lane alphabetical) ↔ Latest (newest first). Emphasized
                        // only for Latest, the same language the Category pill
                        // uses for "this filter is doing something".
                        SettingsHeroActionPill(
                            onClick = { sortLatest = !sortLatest },
                            glyph = CurioIcons.Schedule,
                            label = if (sortLatest) "Latest" else "A–Z",
                            ink = ink,
                            modifier = if (heroGlassOn)
                                Modifier.liquidGlassCapsule(
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                    backdrop = chipGlassBackdrop
                                )
                            else Modifier,
                            contentDescription = if (sortLatest)
                                "Sorted newest first, tap for A–Z"
                            else "Sorted A–Z, tap for newest first",
                            emphasized = sortLatest
                        )
                    }
                },
                // Passed as a NAMED argument (not trailing-lambda syntax): the
                // @Composable slot isn't the last parameter, and the trailing
                // form fails to bind under K2.
                trailing = { ink ->
                    // v105 — the sort dropdown is gone; the hero row keeps the
                    // Search pill only. The pet landmark rides the header with
                    // the search box: the pet still walks over and pokes it, and
                    // the tour's Browse-Topics stop points at it.
                    PetLandmark(
                        id = "search",
                        kind = PetLandmarks.Kind.FUN,
                        screen = "database"
                    ) { lm ->
                        SettingsHeroActionPill(
                            onClick = { searchActive = true },
                            glyph = CurioIcons.Search,
                            contentDescription = "Search topics",
                            ink = ink,
                            modifier = lm.then(
                                // v292h — liquid glass search pill matching the
                                // back button and page nav pills.
                                if (heroGlassOn)
                                    Modifier.liquidGlassCapsule(
                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                                        backdrop = chipGlassBackdrop
                                    )
                                else Modifier
                            ),
                            // v85 — emphasized hero fill (the hero action-pill
                            // language).
                            emphasized = true
                        )
                    }
                }
            )
        }
        // ── Scroll content — fills the screen, runs under the ragged tear.
        ScreenEntrance {
            LazyColumn(
                state = listState,
                // v245 — the glass hero pills sample this local capture to
                // refract the scrolling rows, so record whenever liquid glass
                // is on (not gated on the filter UI being visible).
                modifier = Modifier.fillMaxSize()
                    // v-tablet — on wide the hero lives INSIDE this list, so
                    // it must NOT record into the capture its own pills would
                    // sample (self-sample cycle): the layer is phone-only.
                    .then(if (isLiquidGlassPillsActive() && !wide)
                        Modifier.layerBackdrop(chipGlassBackdrop)
                    else Modifier),
                contentPadding = PaddingValues(
                    start = wideContentEdgePadding(),
                    end = wideContentEdgePadding(),
                    top = contentTop,
                    bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // v-tablet — WIDE windows: the torn hero (and the open
                // category filter UI) lead the list and scroll away with the
                // rows; phones keep the pinned overlay + fixed reservation.
                if (wide) {
                    item(key = "hero", contentType = "hero") {
                        heroFor(null)
                    }
                    if (filterUiVisible) {
                        item(key = "filter-ui", contentType = "filter-ui") {
                            if (categoryPanelOpen) {
                                Box(Modifier.fillMaxWidth()) {
                                    DatabaseCategoryPanel(
                                        categories = visibleCategories,
                                        counts = chips.associate { it.first.id to it.second },
                                        query = catPanelQuery,
                                        onQueryChange = { catPanelQuery = it },
                                        selected = effectiveCats,
                                        onToggle = onPanelToggle,
                                        onClearAll = onPanelClearAll,
                                        onDone = onPanelDone,
                                        restTop = 0.dp
                                    )
                                }
                            } else if (selectedCats.isNotEmpty()) {
                                Box(Modifier.fillMaxWidth()) {
                                    ActiveFilterChips(
                                        categories = visibleCategories.filter { it.id in effectiveCats },
                                        onRemove = { id -> commitCats { current -> current - id } },
                                        onClearAll = { commitCats { emptySet() } },
                                        restTop = 0.dp
                                    )
                                }
                            }
                        }
                    }
                }
                // ── Loading / empty / list states ──────────────────────────
                // Catalog parsing and indexing are separate background steps.
                // Keep the loading state through both so the intermediate
                // empty `rows` value never flashes "No topics match".
                // v387 — the index wait is SEARCH-ONLY: browse rows no longer
                // come from the index, so holding the loading state until
                // `indexedTopics` filled would have hidden the whole catalog
                // on every browse (the index is deliberately not built then).
                val browserLoading = catalogLoading ||
                    (searchActive && catalog.isNotEmpty() && indexedTopics.isEmpty() && totalTopics > 0) ||
                    // v3xx — until the FIRST row build lands there is nothing
                    // to retain, so show the preparing note instead of a
                    // one-frame "No topics match" flash.
                    (catalog.isNotEmpty() && !searchPassReady)
                if (browserLoading) {
                    item("loading") {
                        Text(
                            if (catalog.isEmpty()) "Loading topics…" else "Preparing topics…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    // v313 — BROWSE a selected lane: the list shows ONE
                    // category only (no in-list category names), topped by an
                    // arrow bar that returns to All.
                    if (needle.isEmpty() && effectiveCats.size == 1) {
                        item(key = "category-top-bar") {
                            val curCatId = effectiveCats.first()
                            val curCat = CurioCategories.byId(curCatId)
                            val curCount = catalog
                                .firstOrNull { it.first.id == curCatId }?.second?.size ?: 0
                            DatabaseCategoryTopBar(
                                cat = curCat,
                                count = curCount,
                                onBackToAll = { commitCats { emptySet() } }
                            )
                        }
                    }
                    // v313/v314 — SEARCH suggestions: pills for the lanes that
                    // also match the query. With lanes selected they list the
                    // OTHER lanes whose results hide behind the filter; from
                    // ALL (v316b) they show the lanes the flat results came
                    // from — so results never hide and you can always see /
                    // jump to which categories matched. Tap = toggle that lane
                    // into the active set.
                    // v333 — ordering is now TITLE-aware: lanes that own a
                    // topic whose TITLE matches the query rank first (then by
                    // hit count), so the category the user is searching for is
                    // never buried under high-count fuzzy lanes.
                    if (needle.isNotEmpty() && otherLanes.isNotEmpty()) {
                        item(key = "search-suggestions") {
                            // v318b — tapping an "Also in" pill SWITCHES the
                            // filter to that single lane (replacing the
                            // selection); no more silent add-to-set surprise.
                            SearchSuggestionRow(
                                hits = otherLanes,
                                onSelect = { id ->
                                    commitCats { setOf(id) }
                                }
                            )
                        }
                    }
                    if (rows.isEmpty()) {
                        item("empty") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 56.dp)
                            ) {
                                CurioIcon(
                                    CurioIcons.SearchOff, null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    size = 44.dp
                                )
                                Text(
                                    "No topics match",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Try a different search or pick another category.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(
                        paginatedRows,
                        key = { it.key },
                        // v49 — section headers and topic rows reuse their own
                        // LazyColumn slots instead of being treated as one
                        // interchangeable item type, so fast wheel scrolling
                        // over a 16k-row catalog doesn't churn slot types.
                        contentType = { row ->
                            if (row.section != null || row.groupHeader != null) "section" else "topic"
                        }
                    ) { row ->
                        when {
                            // v333 — the search group dividers (Exact matches /
                            // Similar matches) render like the section headers.
                            row.groupHeader != null -> SearchGroupHeaderRow(
                                label = row.groupHeader.label,
                                count = row.groupHeader.count
                            )
                            row.section != null -> DatabaseSectionHeader(
                                cat = row.section,
                                count = row.sectionCount
                            )
                            row.topic != null -> DatabaseTopicRow(
                                cat = CurioCategories.byId(row.topic.categoryId),
                                topic = row.topic,
                                done = row.done,
                                onClick = {
                                    // Browse-Topics mode: the reveal opens
                                    // read-only (no explore, no recents
                                    // recording) and Back always returns here
                                    // with the scroll position restored.
                                    navController.navigate(
                                        CurioRoutes.revealForBrowse(
                                            row.topic.categoryId.routeSlug,
                                            row.topic.name
                                        )
                                    ) { launchSingleTop = true }
                                }
                            )
                        }
                    }
                }
                }
            }
        }
        // Side scroll indicator — speed-scrolling knob (v26) with the A–Z
        // fast-scroller rail (tap the knob to open it, tap a letter to jump).
        ScrollScopedRead({ activeAlphabetIndex }) { letterIndex ->
            CurioVerticalScrollIndicator(
                state = listState.scrollIndicatorState,
                onScrollBy = { listState.dispatchRawDelta(it) },
                alphabet = alphabetLetters,
                activeAlphabetIndex = letterIndex,
                onAlphabetSelect = onAlphabetSelect,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = contentTop, bottom = 16.dp)
            )
        }

        // ── Floating back-to-top arrow (v26) — once the list is scrolled
        // down a ways (≈ a full screen of rows), a small arrow floats at the
        // top of the viewport (just below the pinned chip bar) and jumps
        // straight back to the top of the list instead of scrolling all the
        // way up again. Row-based estimate (~70dp each) so it only appears
        // when genuinely "too much down".
        val backToTopVisible by remember {
            derivedStateOf { listState.firstVisibleItemIndex >= BackToTopRowThreshold }
        }
        ScrollScopedRead({ backToTopVisible }) { showArrow ->
        AnimatedVisibility(
            visible = showArrow,
            enter = fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.85f),
            exit = scaleOut(tween(180), targetScale = 0.85f) + fadeOut(tween(180)),
            modifier = Modifier
                // Floating just below the pinned chip bar, centered over the
                // list — clear of the scroll-indicator strip on the right.
                // v-tablet — on wide the hero scrolled away by the time this
                // appears, so it floats just under the status-bar inset.
                .align(Alignment.TopCenter)
                .padding(top = if (wide) 90.dp else DatabaseHeroTotalHeight + 74.dp)
        ) {
            Surface(
                onClick = {
                    savedScrollIndex = 0
                    savedScrollOffset = 0
                    // v318b — smooth auto-scroll to the top (was an instant
                    // jump, which felt abrupt on a long list).
                    alphabetScope.launch { listState.animateScrollToItem(0) }
                },
                shape = CircleShape,
                color = settingsRoseAccent(),
                // v27r — a compact arrow: 16dp glyph + slim padding (was
                // 20dp + 11dp, which read as a big button), flat 2dp shadow.
                shadowElevation = 2.dp
            ) {
                // v26c — Surface's content box has no contentAlignment, so the
                // glyph used to sit top-start inside the circle; center it.
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(7.dp)
                ) {
                    CurioIcon(
                        CurioIcons.ArrowUpward,
                        "Back to top",
                        tint = settingsReadableInk(settingsRoseAccent()),
                        size = 16.dp
                    )
                }
            }
        }
        }

        // ── Category filter UI (v314) — the Category pill inside the hero
        // toggles the category PANEL (slide + fade under the torn hero), or
        // the compact active-filter chips row whenever lanes are selected.
        // Only the active lanes ever render chips now — searching shows no
        // auto-opened every-lane bar, matching the user's request.
        // v-tablet — the PINNED filter UI is phone-only: wide windows
        // compose it as a scrolling list item right under the hero instead.
        if (!wide) {
        AnimatedVisibility(
            visible = filterUiVisible,
            enter = slideInVertically(
                initialOffsetY = { -it },
                animationSpec = tween(380, easing = LinearOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(320)),
            exit = slideOutVertically(
                targetOffsetY = { -it },
                animationSpec = tween(300, easing = LinearOutSlowInEasing)
            ) + fadeOut(animationSpec = tween(220))
        ) {
            if (categoryPanelOpen) {
                // v314 — the collapsed-by-default category PANEL: its own tiny
                // search box (filters the category list) + checkbox multi-select.
                DatabaseCategoryPanel(
                    categories = visibleCategories,
                    counts = chips.associate { it.first.id to it.second },
                    query = catPanelQuery,
                    onQueryChange = { catPanelQuery = it },
                    selected = effectiveCats,
                    onToggle = onPanelToggle,
                    onClearAll = onPanelClearAll,
                    onDone = onPanelDone
                )
            } else if (selectedCats.isNotEmpty()) {
                // v314 — the active-filter chips row: exactly the selected
                // lanes, each removable with one tap.
                ActiveFilterChips(
                    categories = visibleCategories.filter { it.id in effectiveCats },
                    onRemove = { id -> commitCats { current -> current - id } },
                    onClearAll = { commitCats { emptySet() } }
                )
            }
        }
        }

        // ── v294 — FLOATING PAGE NAV: reusable liquid glass component ──
        if (totalPages > 1) {
            LiquidGlassPageNav(
                currentPage = currentPage,
                totalPages = totalPages,
                onPageChange = { currentPage = it },
                visible = pageNavVisible,
                glassBackdrop = if (isLiquidGlassPillsActive() && !wide) chipGlassBackdrop else null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp)
            )
        }
        // Hold-to-jump state
        var showPagePicker by remember { mutableStateOf(false) }

// ── Torn rose hero — phone-only pinned overlay: rows disappear under the
        // tear. v36 — the Sort/Search pills ride the hero's top row, the
        // title stays at the TOP (titleAtTop), and the search pill still
        // morphs the hero into a search field while active.
        // v-tablet — WIDE windows scroll the hero as the list's first item
        // instead (heroFor above), so this pinned overlay only composes on
        // phones where the list reserves its footprint.
        if (!wide) {
            heroFor(if (isLiquidGlassPillsActive()) chipGlassBackdrop else null)
        }
    }
}

/** Precomputed search/sort data for one topic. */
private data class IndexedTopic(
    val category: CurioCategory,
    val topic: CurioTopic,
    val nameKey: String,
    val subtypeKey: String,
    val bylineKey: String,
    val teaserKey: String,
    val tagKeys: List<String>,
    val year: Int?,
    // v333 — pre-split word lists for the fuzzy (typo-tolerant) pass. The
    // old code re-split name/byline/subtype with a Regex on EVERY search
    // settle (thousands of topics × 3 fields × per keystroke), which was a
    // big slice of the "results feel slow" cost. Words are split ONCE per
    // topic at index build; the per-query fuzzy check is then pure word
    // comparisons over these retained lists.
    val nameWords: List<String> = splitSearchWords(nameKey),
    val bylineWords: List<String> = splitSearchWords(bylineKey),
    val subtypeWords: List<String> = splitSearchWords(subtypeKey)
)

/** v333 — a labelled search-result group header row ("Exact matches" /
 *  "Similar matches") inserted between result groups while searching. */
private data class SearchGroupHeader(
    val label: String,
    val count: Int
)

/** One row in the database list — a category section header or a topic. */
private data class DatabaseRow(
    val key: String,
    val section: CurioCategory? = null,
    val sectionCount: Int = 0,
    val topic: CurioTopic? = null,
    val done: Boolean = false,
    // v333 — search group header rows (exact / similar). Non-null means the
    // row is a labelled divider between the two result groups.
    val groupHeader: SearchGroupHeader? = null
)

/** One search hit with its ranking inputs — title relevance + lane mention. */
private data class RankedHit(
    val indexed: IndexedTopic,
    val priority: Boolean,
    val titleRank: Int
)

/** v333 — one search pass result: the labelled row groups (already sorted &
 *  capped) plus per-lane stats that feed the filter-panel counts and the
 *  "Also in" pills — computed in the SAME catalog scan so the search runs
 *  once per settled query instead of twice. */
private data class SearchPass(
    val rows: List<DatabaseRow>,
    val laneHits: Map<CategoryId, Int> = emptyMap(),
    val laneExactTitles: Map<CategoryId, Int> = emptyMap()
)

/**
 * v314 — match quality for search: 0 = strong (plain substring on any
 * search field), 1 = fuzzy (typo-tolerated), null = no match. The strong
 * pass is the cheap `contains` check; fuzzy runs only when strong fails,
 * over name/byline/subtype with token-level edit distance.
 */
private fun matchLevel(t: IndexedTopic, needle: String): Int? {
    if (needle.isEmpty()) return 0
    if (t.nameKey.contains(needle) || t.subtypeKey.contains(needle) ||
        t.bylineKey.contains(needle) || t.teaserKey.contains(needle) ||
        t.tagKeys.any { it.contains(needle) }) return 0
    if (fuzzyTopicMatch(t, needle)) return 1
    return null
}

/** v333 — splits a lowercase search key into words ONCE at index build (see
 *  [IndexedTopic]); the fuzzy pass compares tokens against these retained
 *  lists instead of re-splitting every field with a Regex on every settled
 *  query — re-splitting thousands of topics × 3 fields per keystroke was a
 *  big slice of the "results feel slow" cost. */
private val SearchWordSplit = Regex("[^a-z0-9]+")

/** Splits a lowercase key into words (called once per topic at index build). */
private fun splitSearchWords(key: String): List<String> =
    if (key.isBlank()) emptyList() else key.split(SearchWordSplit).filter { it.isNotBlank() }

/** Typo-tolerant fallback — bounded to sane query lengths so the fuzzy pass
 *  over the catalog stays cheap (it runs off the UI thread in produceState). */
private fun fuzzyTopicMatch(t: IndexedTopic, needle: String): Boolean {
    if (needle.length < 3 || needle.length > 48) return false
    return fuzzyContainsWords(t.nameWords, needle) ||
        fuzzyContainsWords(t.bylineWords, needle) ||
        fuzzyContainsWords(t.subtypeWords, needle)
}

/** All query tokens must fuzzy-match some word in the word list ("hary
 *  ptter" → harry + potter: transposed/skipped letters still hit). */
private fun fuzzyContainsWords(words: List<String>, needle: String): Boolean {
    if (words.isEmpty()) return false
    val tokens = needle.split(' ').filter { it.isNotBlank() }
    if (tokens.size > 1) return tokens.all { tok -> words.any { fuzzyWord(it, tok) } }
    return words.any { fuzzyWord(it, needle) }
}

/** v333 — title relevance: how directly the TOPIC NAME answers the query
 *  (0 exact → 3 typo-tolerant title → 4 matched only in other fields). The
 *  search sorts by this FIRST inside both result groups, so whoever has the
 *  matching title shows first. */
private fun titleRank(t: IndexedTopic, needle: String): Int = when {
    t.nameKey == needle -> 0
    t.nameKey.startsWith(needle) -> 1
    t.nameKey.contains(needle) -> 2
    fuzzyContainsWords(t.nameWords, needle) -> 3
    else -> 4
}

/** String convenience for callers without a prebuilt word list (lane-name
 *  priority matching) — splits on the fly; only called for ~36 lane names. */
private fun fuzzyContainsOnWords(hay: String, needle: String): Boolean =
    fuzzyContainsWords(splitSearchWords(hay), needle)

private fun fuzzyWord(word: String, token: String): Boolean {
    if (word == token) return true
    if (word.startsWith(token) || token.startsWith(word)) return true
    // One typo for short tokens, two once the token has a few letters.
    val tol = when {
        token.length <= 2 -> 0
        token.length <= 5 -> 1
        else -> 2
    }
    return editDistance(word, token) <= tol
}

/** Levenshtein distance with an early bail at 3 (beyond our max tolerance). */
private fun editDistance(a: String, b: String): Int {
    if (kotlin.math.abs(a.length - b.length) > 2) return 3
    val dp = IntArray(b.length + 1) { it }
    for (i in a.indices) {
        var prev = dp[0]
        dp[0] = i + 1
        for (j in b.indices) {
            val tmp = dp[j + 1]
            dp[j + 1] = minOf(
                dp[j + 1] + 1,
                dp[j] + 1,
                prev + if (a[i] == b[j]) 0 else 1
            )
            prev = tmp
        }
    }
    return dp[b.length]
}

// ── Category filter UI ────────────────────────────────────────────────
// v314 — the old sticky every-lane chip bar is gone. The Category pill in
// the hero opens a collapsed-by-default PANEL (own tiny search box + checkbox
// multi-select); once lanes are selected, a compact ACTIVE-FILTER chips row
// sits under the hero with one-tap removal.
private val DatabaseHeroTotalHeight = SettingsHeroTotalHeight
/** Where the category UI (panel or active-filter chips) rests under the hero. */
private val DatabaseChipBarRestTop = DatabaseHeroTotalHeight + 4.dp
/** The active-filter chips row's layout height — content starts below it. */
private val DatabaseChipRowHeight = 52.dp
/** The category PANEL's layout height — search header + scrollable checkbox
 *  list (~7-8 lanes visible, then it scrolls). */
private val DatabaseFilterPanelHeight = 352.dp
/** Rows scrolled before the floating back-to-top arrow appears (≈ one
 *  full screen — each row is roughly 70dp tall). */
/** v292g — page size for Topic Database pagination. */
/**
 * v387 — read a HOT scroll value inside its own composition scope.
 *
 * A `derivedStateOf` read registers a dependency WHERE IT IS READ, so reading
 * `activeAlphabetIndex` / `backToTopVisible` straight in the screen body put
 * that dependency — and the recomposition it triggers — on the WHOLE page:
 * every row crossing while scrolling re-ran TopicDatabaseScreen (its ~30
 * remembered derivations, the lane lists, and a fresh emit of the whole
 * LazyColumn). Confining the read to a tiny composable means only the control
 * that actually shows the value recomposes per scroll step.
 *
 * Box-scoped so the overlays keep their `Modifier.align` placements.
 */
@Composable
private fun <T> BoxScope.ScrollScopedRead(
    value: () -> T,
    content: @Composable BoxScope.(T) -> Unit
) {
    content(value())
}

private const val PAGE_SIZE = 100

/** v328 — search results are capped at the best 50 (a broad query returns
 *  instantly; typing further narrows them). Browse mode still pages all
 *  topics at [PAGE_SIZE] per page. */
private const val SEARCH_RESULT_CAP = 50
/** v328 — pause before the full-catalog search scan fires (typing feeds the
 *  field live; the expensive scan waits for the query to settle). */
private const val SEARCH_DEBOUNCE_MS = 200L

/** Rows scrolled before the floating back-to-top arrow appears (≈ one
 *  full screen — each row is roughly 70dp tall). */
private const val BackToTopRowThreshold = 10

/**
 * v314 — the ACTIVE-FILTER chips row: exactly the selected lanes (no "All"
 * pill, no every-lane bar while searching), each chip removable with one
 * tap (the trailing ✕), plus a Clear-all action when any lane is active.
 */
@Composable
private fun BoxScope.ActiveFilterChips(
    categories: List<CurioCategory>,
    onRemove: (CategoryId) -> Unit,
    onClearAll: () -> Unit,
    // v-tablet — how far below the Box top the chips sit: under the pinned
    // hero on phones, or flush at 0 when composed as an in-list item on
    // wide windows (the hero above it is part of the same scroll).
    restTop: Dp = DatabaseChipBarRestTop
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .offset(y = restTop)
            .horizontalScroll(rememberScrollState())
    ) {
        categories.forEach { cat ->
            Surface(
                onClick = { onRemove(cat.id) },
                shape = RoundedCornerShape(50),
                color = cat.categorySurface(MaterialTheme.colorScheme.surfaceContainerHigh),
                shadowElevation = 1.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    CurioIcon(cat.iconGlyph, null, tint = cat.categoryInk(), size = 14.dp)
                    Text(
                        cat.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = cat.categoryInk()
                    )
                    CurioIcon(
                        CurioIcons.Close,
                        "Remove ${cat.displayName} filter",
                        tint = cat.categoryInk().copy(alpha = 0.7f),
                        size = 14.dp
                    )
                }
            }
        }
        if (categories.isNotEmpty()) {
            TextButton(onClick = onClearAll) {
                Text(
                    "Clear all",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * v314 — the category PANEL: opens from the hero Category pill (collapsed
 * by default), with its own tiny search box that filters the category list
 * itself, checkbox multi-select backed by a Set<CategoryId>, and Clear all /
 * Done (Done collapses back to the active-chips row).
 */
@Composable
private fun BoxScope.DatabaseCategoryPanel(
    categories: List<CurioCategory>,
    counts: Map<CategoryId, Int>,
    query: String,
    onQueryChange: (String) -> Unit,
    selected: Set<CategoryId>,
    onToggle: (CategoryId) -> Unit,
    onClearAll: () -> Unit,
    onDone: () -> Unit,
    // v-tablet — how far below the Box top the panel rests: under the
    // pinned hero on phones, or flush at 0 when composed as an in-list item
    // on wide windows (the hero above it is part of the same scroll).
    restTop: Dp = DatabaseChipBarRestTop
) {
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) categories
                else categories.filter { it.displayName.lowercase().contains(q) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        // v328 — the panel surface now follows the theme (it used the bare
        // surfaceContainerHigh, which in the Curio LIGHT scheme is a warm tan
        // that read as a cream block even in dark-adjacent styles): the dialog
        // container is a dark lifted surface at night and a proper elevated
        // surface in light.
        color = com.curio.app.ui.theme.curioDialogContainerColor(),
        tonalElevation = 3.dp,
        shadowElevation = 4.dp,
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp)
            .offset(y = restTop)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CurioSearchField(
                    query = query,
                    onQueryChange = onQueryChange,
                    placeholder = "Filter categories…",
                    modifier = Modifier.weight(1f)
                )
                if (selected.isNotEmpty()) {
                    TextButton(onClick = onClearAll) {
                        Text(
                            "Clear all",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onDone) {
                    Text("Done", style = MaterialTheme.typography.labelLarge)
                }
            }
            Spacer(Modifier.height(6.dp))
            if (shown.isEmpty()) {
                Text(
                    "No categories match",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                // v3xx14 — TWO-column checkbox grid (was one long list); the
                // fixed 276dp max-height keeps the panel the same footprint,
                // now roughly half the scroll depth.
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 276.dp)
                ) {
                    gridItems(shown) { cat ->
                        CategoryCheckboxRow(
                            cat = cat,
                            count = counts[cat.id] ?: 0,
                            checked = cat.id in selected,
                            onToggle = { onToggle(cat.id) }
                        )
                    }
                }
            }
        }
    }
}

/** One category row inside the panel — accent checkbox + name + count. */
@Composable
private fun CategoryCheckboxRow(
    cat: CurioCategory,
    count: Int,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val accent = cat.themedAccent()
    // v328 — CHECKED rows get a visible category-tinted FILL (the row used
    // to stay transparent, so only the tiny checkbox showed selection). The
    // wash is theme-aware: a soft accent tint over the panel surface in
    // light, a deeper accent lift over the dark panel in dark mode, so the
    // row reads as selected in BOTH themes.
    val panelBase = com.curio.app.ui.theme.curioDialogContainerColor()
    val rowFill = if (checked) lerp(panelBase, accent, 0.22f) else panelBase
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(rowFill)
            .clickable(onClick = onToggle)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = accent,
                uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                checkmarkColor = pastelFillInk(accent)
            ),
            modifier = Modifier.size(38.dp)
        )
        CurioIcon(cat.iconGlyph, null, tint = cat.categoryInk(), size = 16.dp)
        Text(
            cat.displayName,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.Normal
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (count > 0) {
            Text(
                "$count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Best-effort publication/birth year for sorting — v135: shared
 * [CurioTopic.publicationYear] (the reveal's decade tag chip uses the same
 * extraction, so the two surfaces can never drift). Unknowns sort last,
 * alphabetically within that bucket.
 */
private fun topicYear(topic: CurioTopic): Int? = topic.publicationYear()

/**
 * v348 — the browser's row list, built from whatever lanes are cached right
 * now (see the catalog derivation above).
 *
 * The search keys and the sort year come from the merged index
 * ([TopicJsonLoader.loadIndex]) whenever it already holds the topic: the index
 * precomputes them once at app start, so opening the browser costs no
 * lowercasing and no year parsing at all — this is what made the browser open
 * instantly before the v347 refactor dropped the warm seed. A topic the index
 * has not reached yet (a cold start, while the prewarm is still walking lanes)
 * falls back to deriving them from the topic itself, which yields the same
 * values, so rows render correctly at any point during the warm-up.
 */
private fun buildIndexedTopics(
    catalog: List<Pair<CurioCategory, List<CurioTopic>>>,
    indexByTopicId: Map<String, TopicIndexEntry>
): List<IndexedTopic> {
    val seen = HashSet<String>()
    val out = ArrayList<IndexedTopic>()
    for ((category, topics) in catalog) {
        for (topic in topics) {
            // The merged wildcard pool duplicates every canonical topic; one
            // row per topic id, exactly like the previous distinctBy.
            if (!seen.add(topic.id)) continue
            val entry = indexByTopicId[topic.id]
            out += IndexedTopic(
                category = category,
                topic = topic,
                nameKey = entry?.nameKey ?: topic.name.lowercase(),
                subtypeKey = entry?.subtypeKey ?: topic.subtype.lowercase(),
                bylineKey = entry?.bylineKey ?: topic.byline.lowercase(),
                teaserKey = entry?.teaserKey ?: topic.teaser.lowercase(),
                tagKeys = entry?.tagKeys ?: topic.tags.map(String::lowercase),
                year = entry?.year ?: topicYear(topic)
            )
        }
    }
    return out
}

/**
 * v313 — the single-category BROWSE bar, shown at the very top of the list
 * when a lane is selected (not searching): "← Films · 342 topics". The list
 * renders ONLY this lane's topics — no in-list category names — and tapping
 * the bar (arrow left) returns to All.
 */
@Composable
private fun DatabaseCategoryTopBar(
    cat: CurioCategory,
    count: Int,
    onBackToAll: () -> Unit
) {
    Surface(
        onClick = onBackToAll,
        shape = RoundedCornerShape(50),
        color = cat.categorySurface(MaterialTheme.colorScheme.surfaceContainerLow),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            CurioIcon(
                CurioIcons.ChevronLeft, "View all categories",
                tint = cat.categoryInk(), size = 18.dp
            )
            CurioIcon(
                cat.iconGlyph, null,
                tint = cat.categoryInk(), size = 16.dp
            )
            Text(
                text = cat.displayName.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count topics",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            CurioIcon(
                CurioIcons.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                size = 16.dp
            )
        }
    }
}

/**
 * v313 — "Also in: Films · 4" suggestion pills, shown ABOVE the search
 * results when lanes are selected (or searching from All) and other lanes
 * also match the query.
 * v318b — tapping a pill SWITCHES the filter to that single lane (replacing
 * the selection entirely), so one tap jumps to the other category instead of
 * silently stacking another filter.
 */
@Composable
private fun SearchSuggestionRow(
    hits: List<Pair<CurioCategory, Int>>,
    onSelect: (CategoryId) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        Text(
            text = "Also in",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        hits.forEach { (cat, count) ->
            Surface(
                onClick = { onSelect(cat.id) },
                shape = RoundedCornerShape(50),
                color = cat.categorySurface(MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    CurioIcon(cat.iconGlyph, null, tint = cat.categoryInk(), size = 13.dp)
                    Text(
                        text = "${cat.displayName} · $count",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * v333 — one search-result group divider ("EXACT MATCHES · 12" / "SIMILAR
 * MATCHES · 3") above the relevant rows: shares the section-header cadence
 * but carries a neutral primary label instead of a category dot, so the
 * two-tier search reads as Exact matches first, typo-tolerant Similar
 * matches below.
 */
@Composable
private fun SearchGroupHeaderRow(label: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            // v27r — the section header sits higher (was 14dp top padding),
            // tucking the label against the previous row.
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = settingsAccentInk()
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

/** Category section header shown while browsing All. */
@Composable
private fun DatabaseSectionHeader(cat: CurioCategory, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            // v27r — the section header sits higher (was 14dp top padding),
            // tucking the category name against the previous row.
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                // v135 — themed accent so the marker stays visible in dark
                // mode (raw deep accent disappears on the black page).
                .background(cat.themedAccent(), CircleShape)
        )
        Text(
            text = cat.displayName.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    }
}

/** One tappable topic row — category glyph chip, name, meta, teaser, badge. */
@Composable
private fun DatabaseTopicRow(
    cat: CurioCategory,
    topic: CurioTopic,
    done: Boolean,                                onClick: () -> Unit

) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp)
        ) {
            // v135 — the icon tile wears the MODERN theme-aware category
            // recipe (tinted card surface + readable category ink) instead
            // of the old raw-accent fill, which went dark-on-dark in dark
            // mode (deep accent on a 14% deep-accent tile on a black page).
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cat.categorySurface(MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CurioIcon(
                        cat.iconGlyph, null,
                        tint = cat.categoryInk(),
                        size = 22.dp
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = topic.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (done) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = curioSageInk().copy(alpha = 0.16f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                CurioIcon(
                                    CurioIcons.Check, null,
                                    tint = curioSageInk(),
                                    size = 12.dp
                                )
                                Text(
                                    "explored",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = curioSageInk()
                                )
                            }
                        }
                    }
                }
                val meta = listOfNotNull(
                    topic.byline.takeIf { it.isNotBlank() },
                    topic.subtype.takeIf { it.isNotBlank() }
                )
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = topic.teaser,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            CurioIcon(
                CurioIcons.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                size = 20.dp
            )
        }
    }
}
