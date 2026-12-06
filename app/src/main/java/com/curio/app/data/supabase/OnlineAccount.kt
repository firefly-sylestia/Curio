package com.curio.app.data.supabase

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.curio.app.BuildConfig
import com.curio.app.data.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * THE OWNER'S BLOCKING PROMPT (v521).
 *
 * [Takeover] is the single-device question: the account is already active on
 * another device. [Mfa] is the two-step question: the password was right, but
 * the authenticator code has not been given yet.
 *
 * Neither one is a session: the password token is held HERE until the answer
 * is given, so nothing online is published before the gate opens.
 */
sealed class OwnerPrompt {
    abstract val session: SupabaseClient.Session

    data class Takeover(override val session: SupabaseClient.Session) : OwnerPrompt()

    data class Mfa(
        override val session: SupabaseClient.Session,
        val factorId: String
    ) : OwnerPrompt()
}

/**
 * The app's ONLINE ACCOUNT state — the single observable source for the
 * account UI (Online Mode / sign-in page), built on [SupabaseClient] +
 * [SupabaseSessionStore].
 *
 * Compose reads [state], so every screen that shows account UI repaints on
 * its own after a sign-in, sign-out or failure. The layer is deliberately
 * thin: Room stays the source of truth for local Curio data, and nothing
 * here uploads media — the sync slice only ever ships text metadata.
 *
 * Offline-first: with no stored session the account is simply signed out,
 * and Online Mode stays off until the user turns it on.
 */
object OnlineAccount {
    private val recoveryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The running token-refresh loop; replaced whenever a session starts. */
    private var refreshJob: Job? = null

    /** Supabase refresh tokens rotate; only one request may consume a token at a time. */
    private val sessionRefreshLock = Any()

    /**
     * The application context, captured on the first session-aware entry.
     *
     * [refreshForRetry] runs INSIDE the REST layer's own call, so it cannot be
     * handed a context by a screen: the vault read and the refreshed session's
     * save both happen here. Only the application context is kept, so no
     * activity is ever held.
     */
    private var appContext: Context? = null

    init {
        // The REST layer asks THIS for a fresh token whenever the server
        // refuses one (a 401 mid-request). Registering the hook here means
        // every social surface gets the retry without a line of its own.
        SupabaseClient.sessionRefresher = ::refreshForRetry
    }

    /** What the account UI renders. */
    data class State(
        val session: SupabaseClient.Session? = null,
        val busy: Boolean = false,
        /** Actionable failure text, already safe to show (never a raw body). */
        val error: String? = null,
        /** Non-error outcome worth telling the user (e.g. confirm your email). */
        val notice: String? = null,
        /** A blocking owner question, shown above every screen while it is set. */
        val ownerPrompt: OwnerPrompt? = null
    ) {
        /** True when a session is held, so Online Mode can be offered. */
        val signedIn: Boolean get() = session != null

        /** The signed-in email, when the account reported one. */
        val email: String? get() = session?.email
    }

    var state: State by mutableStateOf(State())
        private set

    /** True when a session is held, so Online Mode can be offered. */
    val signedIn: Boolean get() = state.session != null

    /** True once the signed-in account has been confirmed as the seeded owner. */
    var isOwner: Boolean by mutableStateOf(false)
        private set

    /** The signed-in email, when the account reported one. */
    val email: String? get() = state.session?.email

    /** True when this build carries a Supabase URL + publishable key. */
    val configured: Boolean get() = SupabaseClient.isConfigured

    /**
     * Loads the stored session so a returning user is already signed in.
     * Safe to call from every entry point — an existing in-memory session
     * is never overwritten, so a screen entering twice costs nothing.
     */
    fun restore(context: Context) {
        appContext = context.applicationContext
        if (state.session != null) return
        val stored = SupabaseSessionStore.get(context) ?: return
        state = state.copy(session = stored, error = null)
        recoveryScope.launch {
            refreshSessionCoordinated(stored).fold(
                onSuccess = { refreshed ->
                    SupabaseSessionStore.save(context, refreshed)
                    enableOnlineMode(context)
                    SupabaseClient.updateOnlineMode(refreshed.accessToken, true)
                    state = state.copy(session = refreshed, busy = false, error = null)
                    keepSessionFresh(context, refreshed)
                    recoveryScope.launch { reconcileIdentity(context, refreshed) }
                    // The owner's single-device lock: a device that is no longer
                    // the active one signs itself out here, quietly.
                    recoveryScope.launch { guardOwnerDevice(context, refreshed) }
                },
                onFailure = {
                    // Keep the cached session for offline use, but avoid trapping
                    // the user in a dead token: the next protected call can sign in again.
                    state = state.copy(busy = false, error = null)
                }
            )
        }
    }

    /**
     * Sends the reset email. The answer never says whether the address exists —
     * a member typing a stranger's email must not learn that it has an account,
     * so a request that reached the server counts as done.
     */
    suspend fun requestPasswordReset(context: Context, email: String): Boolean {
        appContext = context.applicationContext
        val address = email.trim()
        if (address.isEmpty()) {
            state = state.copy(error = "Enter your email first.")
            return false
        }
        state = state.copy(busy = true, error = null, notice = null)
        return SupabaseClient.requestPasswordReset(address).fold(
            onSuccess = {
                state = state.copy(
                    busy = false,
                    notice = "If that email has a Curio account, a reset link is on its way."
                )
                true
            },
            onFailure = { failure ->
                state = state.copy(busy = false, error = onlineAuthMessage(failure))
                false
            }
        )
    }

    /**
     * Changes the password of the signed-in account, proving the CURRENT one
     * first: Supabase only issues a fresh session when the old password is
     * right, and that fresh token is what authorises the new one. A wrong old
     * password therefore fails here, before anything is written.
     */
    suspend fun changePassword(
        context: Context,
        currentPassword: String,
        newPassword: String
    ): Boolean {
        appContext = context.applicationContext
        val address = state.session?.email
        if (address.isNullOrBlank()) {
            state = state.copy(error = "Sign in first.")
            return false
        }
        if (currentPassword.isEmpty()) {
            state = state.copy(error = "Enter your current password.")
            return false
        }
        if (newPassword.length < 6) {
            state = state.copy(error = "Use at least 6 characters for the new password.")
            return false
        }
        state = state.copy(busy = true, error = null, notice = null)
        val verified = SupabaseClient.signIn(address, currentPassword).getOrElse {
            state = state.copy(busy = false, error = "That is not your current password.")
            return false
        }
        return SupabaseClient.updatePassword(verified.accessToken, newPassword).fold(
            onSuccess = {
                SupabaseSessionStore.save(context, verified)
                state = State(session = verified, notice = "Your password is changed.")
                keepSessionFresh(context, verified)
                true
            },
            onFailure = { failure ->
                state = state.copy(busy = false, error = onlineAuthMessage(failure))
                false
            }
        )
    }

    /** Signs in and, on success, turns Online Mode on (the user asked for it). */
    suspend fun signIn(context: Context, email: String, password: String): Boolean {
        appContext = context.applicationContext
        val address = email.trim()
        if (address.isEmpty() || password.isEmpty()) {
            state = state.copy(error = "Enter your email and password.")
            return false
        }
        state = state.copy(busy = true, error = null, notice = null)
        return SupabaseClient.signIn(address, password).fold(
            onSuccess = { session ->
                // Persist and publish authentication before any best-effort profile calls.
                // A slow follow-up must never make a successful login look timed out.
                // The owner path may hold the session for a device/MFA question;
                // it still answers true, so the sign-in form closes and the gate
                // (CurioOwnerGate) asks the question.
                beginOwnerSignIn(context, session)
            },
            onFailure = { failure ->
                // A transport timeout has an unknown outcome. Do not erase an
                // existing valid session because a new attempt lost its response.
                state = state.copy(busy = false, error = onlineAuthMessage(failure))
                false
            }
        )
    }

    /**
     * Where a confirmation email should land, or null when no account site is
     * configured for this build.
     *
     * The account site owns that page, because an email link has to open
     * somewhere a browser can show: the app's own sign-up form is not a URL, and
     * without this Supabase falls back to the project's Site URL, whose default
     * is `http://localhost:3000`. An empty [BuildConfig.CURIO_AUTH_SITE_URL]
     * sends no redirect at all, which is exactly the old behaviour, so a build
     * from before the site exists is unchanged.
     */
    private fun confirmationRedirect(): String? =
        BuildConfig.CURIO_AUTH_SITE_URL
            .trim()
            .trimEnd('/')
            .takeIf { it.isNotEmpty() }
            ?.let { "$it/confirm" }

    /**
     * Creates the account. Supabase only answers with a session when email
     * confirmation is disabled for the project; otherwise the user has to
     * confirm first, so that case reports a notice instead of signing in.
     */
    suspend fun signUp(context: Context, email: String, password: String): Boolean {
        appContext = context.applicationContext
        val address = email.trim()
        if (address.isEmpty() || password.isEmpty()) {
            state = state.copy(error = "Enter your email and password.")
            return false
        }
        state = state.copy(busy = true, error = null, notice = null)
        return SupabaseClient.signUp(address, password, confirmationRedirect()).fold(
            onSuccess = { session ->
                if (session == null) {
                    // Email confirmation is ON for this project, so the
                    // account exists and the next step belongs to the inbox.
                    // The email stays in the form and this reads as the
                    // SUCCESS it is, not as a failure the user has to retry.
                    state = State(
                        notice = "Account created. Confirm the link we emailed to " +
                            "$address, then sign in with the same email."
                    )
                    false
                } else {
                    beginOwnerSignIn(context, session)
                }
            },
            onFailure = { failure ->
                state = State(error = onlineAuthMessage(failure))
                false
            }
        )
    }

    /** Signs out locally no matter what the server says, and drops Online Mode. */
    suspend fun signOut(context: Context) {
        val token = state.session?.accessToken
        // The freshness loop must stop BEFORE the session is dropped, or a
        // refresh already in flight could write the signed-out session back.
        refreshJob?.cancel()
        refreshJob = null
        // Drop in-memory authority before network work so a waiting refresh cannot resurrect it.
        state = State(busy = true)
        isOwner = false
        if (token != null) SupabaseClient.signOut(token)
        SupabaseSessionStore.clear(context)
        AppPreferences.setOnlineModeEnabled(context, false)
        // The handle belongs to the ACCOUNT, not to this device, so it goes
        // with it. Leaving it behind is how the next account signed in here
        // inherited the previous member's username (and with it their place
        // in friends' searches) until somebody noticed. The display name and
        // the portrait stay: they are this person's own and are re-pulled from
        // whichever account signs in next.
        AppPreferences.setUsername(context, "")
        // Whose notifications were silenced is a property of the ACCOUNT too:
        // a mute is a user id, and the next member to sign in here is not that
        // person (and must not inherit a silenced friend).
        AppPreferences.clearMutedConversations(context)
        // The device's social copy goes too: every cached conversation, wall
        // page, inbox, reply set and remembered person lives in
        // [SocialCache] (see the caches in features/community). Signing out
        // must not leave the previous account's threads, names or cards
        // readable by whoever opens the app next, so the whole directory is
        // deleted — not just the newest account's entries.
        SocialCache.clear(context)
        // The composer's own memory goes with it: an unfinished draft and the
        // posts this account deleted are that member's words, and the next
        // person to open the app must not be able to read — or post — them.
        com.curio.app.data.SocialPostArchive.clear(context)
        // Realtime channels are authorised by the token that just went away:
        // they are dropped here rather than left open against a dead session.
        SupabaseRealtime.reset()
        // The prefs blobs the older build wrote are dropped as well, so an
        // upgrade cannot leave the previous shape behind either.
        runCatching {
            context.applicationContext
                .getSharedPreferences(SOCIAL_CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
        }
        state = State()
    }

    /**
     * THE OWNER GATE (v521).
     *
     * A password sign-in that belongs to the seeded owner is not finished
     * here. The account is claimed for THIS device; if another device held it,-
     * the takeover question is raised. Then, when a verified authenticator
     * factor exists, the code question is raised before any session is saved.
     *
     * It answers true for the form's benefit — the password was accepted, so
     * the dialog may close — while [State.ownerPrompt] keeps the actual
     * session unpublished until the question is answered.
     */
    private suspend fun beginOwnerSignIn(
        context: Context,
        session: SupabaseClient.Session
    ): Boolean {
        val admin = CommunityApi.myAdminRow(session.accessToken, session.userId).getOrNull()
        isOwner = admin?.owner == true
        if (!isOwner) {
            finishSignIn(context, session)
            return true
        }

        val mine = ownerDeviceId(context)
        val active = OwnerSecurityApi.activeDevice(session.accessToken).getOrDefault("")
        if (active.isNotBlank() && active != mine) {
            // Do NOT claim yet: a member who cancels this question must not
            // evict the device that is legitimately holding the account.
            state = State(ownerPrompt = OwnerPrompt.Takeover(session))
            return true
        }
        OwnerSecurityApi.claimDevice(session.accessToken, mine)
        return continueOwnerSignIn(context, session)
    }

    /** The second half: ask for a code when a verified factor exists. */
    private suspend fun continueOwnerSignIn(
        context: Context,
        session: SupabaseClient.Session
    ): Boolean {
        val factor = SupabaseClient.userFactors(session.accessToken).getOrNull()
            ?.firstOrNull { it.verifiedTotp }
        if (factor != null && session.aal != "aal2") {
            state = State(ownerPrompt = OwnerPrompt.Mfa(session, factor.id))
            return true
        }
        finishSignIn(context, session)
        return true
    }

    /** Publishes a session only after every owner question has been answered. */
    private fun finishSignIn(context: Context, session: SupabaseClient.Session) {
        SupabaseSessionStore.save(context, session)
        state = State(session = session)
        enableOnlineMode(context)
        keepSessionFresh(context, session)
        recoveryScope.launch {
            SupabaseClient.updateOnlineMode(session.accessToken, true)
            reconcileIdentity(context, session)
        }
    }

    /** "Continue on this device" — the other device will sign itself out. */
    suspend fun acceptOwnerTakeover(context: Context): Boolean {
        val pending = state.ownerPrompt as? OwnerPrompt.Takeover ?: return false
        state = State(busy = true)
        // NOW the other device is displaced; confirming is what claims it.
        OwnerSecurityApi.claimDevice(
            pending.session.accessToken,
            ownerDeviceId(context)
        )
        return continueOwnerSignIn(context, pending.session)
    }

    /** The authenticator code that finishes an owner sign-in. */
    suspend fun verifyOwnerCode(context: Context, code: String): Boolean {
        val pending = state.ownerPrompt as? OwnerPrompt.Mfa ?: return false
        if (code.trim().length < 6) {
            state = state.copy(error = "Enter the 6-digit code from your authenticator app.")
            return false
        }
        state = state.copy(busy = true, error = null)
        val challenge = SupabaseClient
            .challengeTotp(pending.session.accessToken, pending.factorId)
            .getOrElse { failure ->
                state = state.copy(busy = false, error = onlineAuthMessage(failure))
                return false
            }
        val verified = SupabaseClient
            .verifyTotp(
                accessToken = pending.session.accessToken,
                factorId = pending.factorId,
                challengeId = challenge,
                code = code
            )
            .getOrElse { failure ->
                state = state.copy(
                    busy = false,
                    error = "That code was not accepted. Try the current one."
                )
                return false
            }
        finishSignIn(context, verified)
        return true
    }

    /** Declines an owner question; the password token is thrown away. */
    suspend fun cancelOwnerPrompt() {
        val pending = state.ownerPrompt
        state = State()
        isOwner = false
        pending?.session?.accessToken?.let { token -> SupabaseClient.signOut(token) }
    }

    /** Adopts the `aal2` session an enrollment verification just minted. */
    fun adoptVerifiedSession(context: Context, session: SupabaseClient.Session) {
        SupabaseSessionStore.save(context, session)
        state = state.copy(session = session, busy = false, error = null, ownerPrompt = null)
        keepSessionFresh(context, session)
    }

    /**
     * Re-checks the device lock on a warm start. A phone that was open when
     * the owner signed in elsewhere signs itself out the moment it comes back
     * to the foreground, not only on its next cold launch.
     */
    fun checkOwnerDevice(context: Context) {
        val session = state.session ?: return
        if (!isOwner) return
        recoveryScope.launch { guardOwnerDevice(context, session) }
    }

    /**
     * The other half of the device lock: a session that is no longer active
     * signs itself out instead of staying usable on a second phone.
     */
    private suspend fun guardOwnerDevice(context: Context, session: SupabaseClient.Session) {
        val admin = CommunityApi.myAdminRow(session.accessToken, session.userId).getOrNull()
            ?: return
        isOwner = admin.owner
        if (!admin.owner) return
        val active = OwnerSecurityApi.activeDevice(session.accessToken).getOrDefault("")
        if (active.isBlank() || active == ownerDeviceId(context)) return
        signOut(context)
        state = State(
            notice = "The owner signed in on another device, so this one was signed out."
        )
    }

    /**
     * This install's stable id for the owner lock. A random UUID kept in the
     * app's prefs is enough: it only has to tell two phones apart, and it is
     * never a hardware identifier.
     */
    private fun ownerDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("curio_prefs", Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_OWNER_DEVICE, null)
        if (!existing.isNullOrBlank()) return existing
        val fresh = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_OWNER_DEVICE, fresh).apply()
        return fresh
    }

    /**
     * Flips Online Mode. The local preference is authoritative (so the app
     * keeps working offline); the server row is mirrored best-effort and a
     * failure is surfaced instead of silently dropping the change.
     */
    suspend fun setOnlineMode(context: Context, enabled: Boolean) {
        if (enabled) enableOnlineMode(context)
        else AppPreferences.setOnlineModeEnabled(context, false)
        val token = state.session?.accessToken ?: return
        SupabaseClient.updateOnlineMode(token, enabled).onFailure { failure ->
            state = state.copy(error = onlineAuthMessage(failure))
        }
    }

    /**
     * Turns Online mode on, and brings the Social tab with it.
     *
     * The Social wall is what most members are actually turning this switch on
     * for, and reaching it meant knowing that a SECOND, separate switch existed
     * in the same page. The tab is only ever turned ON here, and only on a real
     * off-to-on change: a member who switched the tab off on purpose keeps it
     * off until they turn Online mode off and on again, and turning Online mode
     * off hides the tab anyway (see `AppPreferences.communityTabVisible`).
     */
    private fun enableOnlineMode(context: Context) {
        val wasOn = AppPreferences.isOnlineModeEnabled(context)
        AppPreferences.setOnlineModeEnabled(context, true)
        if (!wasOn) AppPreferences.setCommunityTabEnabled(context, true)
    }

    /** Clears a shown error/notice (the UI calls this when it moves on). */
    fun clearMessage() {
        state = state.copy(error = null, notice = null)
    }

    /**
     * Keeps the access token fresh for as long as the app runs.
     *
     * A Supabase access token lives about an hour, and EVERYTHING online is
     * authorised by it: the REST reads, and the realtime channel, which is
     * joined with that exact token and stops delivering when the server no
     * longer accepts it. Refreshing a few minutes before the JWT's own `exp`
     * means the screens re-run their `watch()` with a new token and the
     * channel is rebuilt as the new RLS context, instead of realtime going
     * quiet an hour into a session while the app still looks connected.
     *
     * A failed refresh is retried, never treated as a sign-out: the token in
     * hand is usually still usable, and a phone that lost signal must not lose
     * the session over it.
     */
    private fun keepSessionFresh(context: Context, session: SupabaseClient.Session) {
        refreshJob?.cancel()
        refreshJob = recoveryScope.launch {
            var current = session
            while (isActive) {
                val live = state.session ?: return@launch
                // A different session (sign-out, or another account) owns the
                // token now: this loop is the old one and retires itself.
                if (live.accessToken != current.accessToken) return@launch
                val expiresAt = SupabaseClient.accessTokenExpiresAtMillis(current.accessToken)
                delay(
                    if (expiresAt > 0L) {
                        (expiresAt - System.currentTimeMillis() - REFRESH_LEAD_MS)
                            .coerceAtLeast(MIN_REFRESH_WAIT_MS)
                    } else {
                        DEFAULT_REFRESH_INTERVAL_MS
                    }
                )
                refreshSessionCoordinated(current).fold(
                    onSuccess = { refreshed ->
                        current = refreshed
                    },
                    onFailure = { delay(REFRESH_RETRY_MS) }
                )
            }
        }
    }

    /**
     * The retry behind [SupabaseClient.sessionRefresher]: a request came back
     * 401, so refresh the session and hand back a usable token.
     *
     * Blocking by contract (the REST layer is mid-request on its own IO
     * thread). Three things can be true, and each one gets its own answer
     * rather than the server's "JWT expired":
     *
     *  - another call already refreshed while this request was in flight, so
     *    the newer token is reused and no second session is minted;
     *  - the refresh cannot reach the server (no signal, slow network), which
     *    is a CONNECTION problem, not a session problem;
     *  - the refresh token was refused, which really does end the session.
     *
     * A successful refresh also seals the session into the vault, publishes it
     * to [state] (screens holding the old token recompose with the new one and
     * the realtime channel re-joins as the new RLS context) and restarts the
     * freshness loop.
     */
    private fun refreshForRetry(refused: String): TokenRefresh {
        state.session?.let { live ->
            if (live.accessToken != refused) return TokenRefresh.Fresh(live.accessToken)
        }
        val context = appContext ?: return TokenRefresh.Refused
        val expected = state.session ?: SupabaseSessionStore.get(context)
            ?: return TokenRefresh.Refused
        val refreshed = refreshSessionCoordinated(expected).getOrElse { failure ->
            return if (failure is java.io.IOException) TokenRefresh.Unreachable else TokenRefresh.Refused
        }
        keepSessionFresh(context, refreshed)
        return TokenRefresh.Fresh(refreshed.accessToken)
    }

    /**
     * Supabase refresh tokens rotate and are single-use. Restore, the proactive
     * timer and a 401 retry can otherwise consume the same token concurrently:
     * one succeeds while the other is rejected, falsely appearing as logout.
     * Serialize refreshes and reuse the newly rotated session for this user.
     */
    private fun refreshSessionCoordinated(expected: SupabaseClient.Session): Result<SupabaseClient.Session> =
        synchronized(sessionRefreshLock) {
            val live = state.session
            if (live == null || live.userId != expected.userId) {
                return@synchronized Result.failure(IllegalStateException("Session changed during refresh"))
            }
            if (live.refreshToken != expected.refreshToken) {
                return@synchronized Result.success(live)
            }
            when (val attempt = SupabaseClient.refreshSessionBlocking(expected.refreshToken)) {
                is RefreshAttempt.Ok -> {
                    val current = state.session
                    if (current == null || current.userId != expected.userId) {
                        Result.failure(IllegalStateException("Session changed during refresh"))
                    } else if (current.refreshToken != expected.refreshToken) {
                        // A sign-in or another refresh replaced this token while
                        // the request was in flight. Never overwrite the newer one.
                        Result.success(current)
                    } else {
                        val context = appContext
                            ?: return@synchronized Result.failure(IllegalStateException("Session storage unavailable"))
                        SupabaseSessionStore.save(context, attempt.session)
                        state = state.copy(session = attempt.session, busy = false, error = null)
                        Result.success(attempt.session)
                    }
                }
                RefreshAttempt.Unreachable -> Result.failure(java.io.IOException("No connection."))
                RefreshAttempt.Refused -> Result.failure(IllegalStateException("Refresh token refused"))
            }
        }

    /**
     * Makes the ACCOUNT and this device agree on who the member is.
     *
     * The account owns the handle: it is how a member is found, added and
     * mentioned, so an account with none is given a generated one here rather
     * than being unable to use the social half at all. The device's own name
     * and bio are pushed ONLY into an account that has none of its own, so a
     * sign-in can never rewrite the name an existing account already owns. A
     * brand-new account therefore still reaches the wall with a real name, and
     * an existing one keeps the name its owner chose.
     *
     * Best-effort throughout: a failed push is a blank second line or an
     * absent bio, never a blocked sign-in.
     */
    private suspend fun reconcileIdentity(context: Context, session: SupabaseClient.Session) {
        val profile = SocialApi.profile(session.accessToken, session.userId).getOrNull() ?: return
        if (profile.username.isBlank()) {
            claimGeneratedUsername(context, session.accessToken)
        } else {
            AppPreferences.setUsername(context, profile.username)
        }
        if (profile.displayName.isNotBlank()) {
            AppPreferences.setDisplayName(context, profile.displayName)
        } else {
            val name = AppPreferences.getDisplayName(context)
            if (name.isNotBlank()) SocialApi.updateDisplayName(session.accessToken, name)
        }
        if (profile.bio.isBlank()) {
            val bio = AppPreferences.getCustomStreakTagline(context)
            if (bio.isNotBlank()) SocialApi.updateBio(session.accessToken, bio)
        }
        AppPreferences.setSocialAvatarStyle(context, profile.avatarStyle)
    }

    /**
     * Gives an account that has no handle one of its own.
     *
     * Without a username a member cannot be found, added or mentioned, which is
     * every social action there is, so a brand-new account used to be stuck
     * until somebody thought to claim one. The generated name is a normal
     * username and can be replaced in Edit profile at any time.
     *
     * ONE attempt on purpose: a name already being taken is the only expected
     * failure and the collision space is wide, while the client's rename
     * cooldown means a second try would be refused anyway. A genuine failure
     * (offline) simply leaves the account unnamed until the next sign-in, and
     * nothing about the sign-in itself is blocked either way.
     *
     * A short, ordinary name is used rather than a wall of digits: it is what
     * friends read on a card, and the member can replace it in one step.
     */
    private suspend fun claimGeneratedUsername(context: Context, accessToken: String) {
        val candidate = SocialApi.suggestUsername()
        SocialApi.updateUsername(accessToken, candidate).onSuccess {
            AppPreferences.setUsername(context, candidate)
        }
    }
}

/**
 * The prefs file the PREVIOUS build's social caches shared (messages +
 * remembered people). The caches live in [SocialCache] on disk now, but
 * signing out still clears this file so an upgraded device cannot keep
 * answering from the old shape.
 */
internal const val SOCIAL_CACHE_PREFS = "curio_social_cache"

/** The owner lock's per-install id, kept in the app's ordinary prefs. */
private const val KEY_OWNER_DEVICE = "curio_owner_device_id"

/** How long before a token's own `exp` the session is refreshed. */
private const val REFRESH_LEAD_MS = 5L * 60 * 1000

/** The floor for a token that is already near (or past) its expiry. */
private const val MIN_REFRESH_WAIT_MS = 30L * 1000

/** Used when the token carries no readable `exp` claim. */
private const val DEFAULT_REFRESH_INTERVAL_MS = 50L * 60 * 1000

/** Backoff after a failed refresh, before asking again. */
private const val REFRESH_RETRY_MS = 2L * 60 * 1000

/**
 * Maps a transport failure to copy that is safe to render: rate limits and
 * unconfirmed emails stay actionable, invalid credentials get a plain
 * phrasing, and anything unrecognised collapses to one generic line so a
 * raw response body can never leak into the UI.
 */
internal fun onlineAuthMessage(failure: Throwable): String {
    val raw = failure.message.orEmpty()
    return when {
        raw.contains("rate limit", true) || raw.contains("too many", true) ->
            "Too many attempts. Wait a minute and try again."
        raw.contains("not confirmed", true) ->
            "That email isn't confirmed yet. Check your inbox for the link."
        raw.contains("already registered", true) || raw.contains("already been registered", true) ->
            "That email already has an account. Sign in instead."
        raw.contains("invalid login credentials", true) || raw.contains("invalid_grant", true) ->
            "That email and password don't match."
        raw.contains("at least 6 characters", true) || raw.contains("Password should be", true) ->
            "Passwords need at least 6 characters."
        raw.contains("email", true) && raw.contains("invalid", true) ->
            "That doesn't look like a valid email address."
        raw.contains("not configured", true) ->
            "Online features aren't set up in this build."
        raw.contains("unable to resolve host", true) ||
            raw.contains("failed to connect", true) ||
            raw.contains("timeout", true) ->
            "No connection. Check your network and try again."
        else -> "Something went wrong. Try again in a moment."
    }
}
