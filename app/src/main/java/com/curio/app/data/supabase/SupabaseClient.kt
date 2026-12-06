package com.curio.app.data.supabase

import android.util.Base64
import com.curio.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * What the app managed to do about an access token the server refused.
 *
 * The distinction is the honest answer to "why did that fail": a device with
 * no usable network gets a connection sentence, while a REFUSED refresh means
 * the session itself is over and the member has to sign in again. Reporting a
 * stale token as "JWT expired" told the member nothing either way.
 */
internal sealed class TokenRefresh {
    /** A working token, minted (or already held) by the session layer. */
    class Fresh(val accessToken: String) : TokenRefresh()
    /** The device could not reach the server at all. */
    object Unreachable : TokenRefresh()
    /** The server refused the refresh: the session has ended. */
    object Refused : TokenRefresh()
}

/** The raw outcome of a blocking session refresh. */
internal sealed class RefreshAttempt {
    class Ok(val session: SupabaseClient.Session) : RefreshAttempt()
    object Unreachable : RefreshAttempt()
    object Refused : RefreshAttempt()
}

/**
 * Small Android-only Supabase REST/Auth client.
 *
 * Curio uses the public publishable key plus the user's access token. A
 * service-role key is intentionally not supported by this class.
 *
 * **A stale access token is fixed here, not reported.** Every authorised call
 * goes through [executeBody], and a 401 refreshes the session and re-sends the
 * SAME request once before the failure ever reaches a screen. Without that, a
 * token that quietly expired (or a clock that drifted, or a device that was
 * offline when its refresh came due) turned every tap into "JWT expired"
 * until something else happened to refresh the session.
 */
object SupabaseClient {
    private val http = OkHttpClient.Builder()
        // Slow mobile networks, not dead ones. OkHttp's 10s defaults fire while
        // a send is still on the wire, which reads to the member as "the
        // message never sent" even though it did — they then leave the chat
        // and reopen it to find it there. 30s of silence is a real failure; a
        // few seconds of slowness is not.
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * The app's session authority, registered by `OnlineAccount`.
     *
     * Given the token the server just refused, it refreshes the session and
     * answers the token to retry with. BLOCKING on purpose: it runs on the
     * REST layer's own IO thread, in the middle of a request that is already
     * on the wire, and the caller cannot continue without an answer.
     */
    internal var sessionRefresher: ((String) -> TokenRefresh)? = null

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank()

    data class Session(
        val accessToken: String,
        val refreshToken: String,
        val userId: String,
        val email: String?,
        /** The account's enrolled MFA factors, when the answer carried them. */
        val factors: List<MfaFactor> = emptyList(),
        /** `aal1` or `aal2`, read from the token's own claim. */
        val aal: String = SupabaseClient.accessTokenAal(accessToken)
    )

    /**
     * ONE TWO-STEP FACTOR on the account.
     *
     * Only the identity, its kind and whether it has been verified are ever
     * needed; the secret lives in the member's authenticator app.
     */
    data class MfaFactor(
        val id: String,
        val type: String,
        val status: String,
        val friendlyName: String = ""
    ) {
        val verifiedTotp: Boolean
            get() = status.equals("verified", true) && type.equals("totp", true)
    }

    /** What an enrollment answers: the factor id, its secret and its QR code. */
    data class MfaEnrollment(
        val factorId: String,
        val secret: String,
        val qrCode: String,
        val uri: String
    )

    /**
     * Creates the account.
     *
     * [confirmationRedirect] is where the confirmation email should land. It
     * travels as GoTrue's own `redirect_to` QUERY parameter, and it is the one
     * thing that decides whether a member ends up on the Curio account site or
     * on the project's Site URL (whose default, `http://localhost:3000`, is the
     * "the link opens localhost" report). Null sends no redirect at all.
     */
    suspend fun signUp(
        email: String,
        password: String,
        confirmationRedirect: String? = null
    ): Result<Session?> = authRequest(
        "/auth/v1/signup" + redirectQuery(confirmationRedirect),
        email,
        password
    )

    /** `?redirect_to=…` for an email request, or nothing when there is no site. */
    private fun redirectQuery(target: String?): String {
        val clean = target?.trim().orEmpty()
        if (clean.isEmpty()) return ""
        return "?redirect_to=" + URLEncoder.encode(clean, "UTF-8")
    }

    suspend fun signIn(email: String, password: String): Result<Session> =
        authRequest("/auth/v1/token?grant_type=password", email, password)
            .mapCatching { it ?: error("Supabase did not return a session") }

    /**
     * Sends the password-reset email.
     *
     * v516 — the reset link is deliberately left to the project's own Site URL.
     * Pointing it at the app's `/confirm` page would land a recovery token on a
     * page that confirms sign-ups, not passwords, so no redirect is sent at all.
     */
    suspend fun requestPasswordReset(email: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfigured()
            val body = JSONObject().put("email", email.trim())
            val request = requestBuilder("/auth/v1/recover")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
            execute(request)
        }
    }

    /**
     * Writes a new password for a session whose owner has JUST proved they know
     * the old one — [signIn] with the current password is what earns the token
     * this call needs, so this is only ever reached after that check.
     */
    suspend fun updatePassword(accessToken: String, newPassword: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val body = JSONObject().put("password", newPassword)
                val request = requestBuilder("/auth/v1/user", accessToken)
                    .put(body.toString().toRequestBody(jsonMediaType))
                    .build()
                execute(request)
            }
        }

    suspend fun refreshSession(refreshToken: String): Result<Session> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfigured()
            when (val attempt = refreshSessionBlocking(refreshToken)) {
                is RefreshAttempt.Ok -> attempt.session
                RefreshAttempt.Unreachable -> throw java.io.IOException(OFFLINE_MESSAGE)
                RefreshAttempt.Refused -> error("Could not refresh the Curio session")
            }
        }
    }

    /**
     * The refresh itself, blocking and WITHOUT the 401 retry wrapper.
     *
     * Called from [executeBody]'s own 401 path, where going through
     * [executeBody] again would recurse. It also has to say WHY it failed: a
     * refresh that could not reach the network is a connection problem, while
     * a refresh the server refused means the session is genuinely over.
     */
    internal fun refreshSessionBlocking(refreshToken: String): RefreshAttempt {
        if (refreshToken.isBlank() || !isConfigured) return RefreshAttempt.Refused
        return try {
            val body = JSONObject().put("refresh_token", refreshToken)
            val request = requestBuilder("/auth/v1/token?grant_type=refresh_token")
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
            val answer = ask(request)
            if (answer.success) RefreshAttempt.Ok(parseSession(answer.body))
            else RefreshAttempt.Refused
        } catch (offline: java.io.IOException) {
            RefreshAttempt.Unreachable
        } catch (failure: Throwable) {
            RefreshAttempt.Refused
        }
    }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfigured()
            val request = requestBuilder("/auth/v1/logout", accessToken)
                .post("".toRequestBody(jsonMediaType))
                .build()
            execute(request)
        }
    }

    /**
     * Mirrors the account's Online Mode switch into its `profiles` row.
     *
     * An UPSERT (not a PATCH): a brand-new account has no row yet, and the
     * community RLS policies read `profiles.online_mode_enabled` — a PATCH
     * that matched zero rows would leave the switch looking on in the app
     * while the server still refused every community call.
     */
    suspend fun updateOnlineMode(accessToken: String, enabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val userId = userIdFromAccessToken(accessToken)
                val body = JSONObject()
                    .put("id", userId)
                    .put("online_mode_enabled", enabled)
                val request = requestBuilder("/rest/v1/profiles?on_conflict=id", accessToken)
                    .header("Prefer", "resolution=merge-duplicates,return=minimal")
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()
                execute(request)
            }
        }

    private suspend fun authRequest(path: String, email: String, password: String): Result<Session?> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val body = JSONObject().put("email", email).put("password", password)
                val request = requestBuilder(path)
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()
                val response = executeBody(request)
                if (response.isBlank()) return@runCatching null
                // A signup against a project with email confirmation ON comes
                // back as the new USER with NO session. That is a success with
                // a step left, not a failure: parsing it as a session threw on
                // the missing access_token, which is what surfaced "Something
                // went wrong" for a perfectly normal signup and made the user
                // sign in again to be told to confirm their email.
                val json = runCatching { JSONObject(response) }.getOrNull()
                    ?: return@runCatching null
                val access = json.optString("access_token")
                if (json.isNull("access_token") || access.isBlank()) null
                else parseSession(response)
            }
        }

    internal fun requestBuilder(path: String, accessToken: String? = null): Request.Builder {
        val builder = Request.Builder()
            .url(BuildConfig.SUPABASE_URL.trimEnd('/') + path)
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Content-Type", "application/json")
        accessToken?.let { builder.header("Authorization", "Bearer $it") }
        return builder
    }

    private fun execute(request: Request) {
        executeBody(request)
    }

    /** One HTTP round trip, kept as data so a 401 can be re-sent. */
    private class Answer(val code: Int, val body: String) {
        val success: Boolean get() = code in 200..299

        /**
         * The server's own words about the failure, or a plain status line
         * when it sent none (a signed-out request, an empty body).
         */
        fun serverMessage(): String {
            val json = runCatching { JSONObject(body) }.getOrNull()
            return json?.optString("msg").orEmpty()
                .ifBlank { json?.optString("message").orEmpty() }
                .ifBlank { json?.optString("error_description").orEmpty() }
                .ifBlank { "Supabase request failed ($code)" }
        }
    }

    private fun ask(request: Request): Answer = http.newCall(request).execute().use { response ->
        Answer(response.code, response.body?.string().orEmpty())
    }

    /**
     * Runs [request], and on a 401 refreshes the session and re-sends it ONCE.
     *
     * This is the difference between "your session expired, sign in again"
     * and an app that simply keeps working: the access token is only stale, and
     * the refresh token can mint a new one. The retry is bounded (one attempt),
     * skipped for requests that carried no token (a 401 on sign-in is about the
     * credentials), and every failure is re-worded so a screen never renders
     * "JWT expired" at the member.
     */
    internal fun executeBody(request: Request): String {
        val first = ask(request)
        if (first.success) return first.body
        if (first.code == HTTP_UNAUTHORIZED) {
            val refused = request.header("Authorization")?.removePrefix(BEARER_PREFIX).orEmpty()
            if (refused.isNotBlank()) {
                when (val fresh = runCatching { sessionRefresher?.invoke(refused) }.getOrNull()) {
                    is TokenRefresh.Fresh -> {
                        val retry = ask(
                            request.newBuilder()
                                .header("Authorization", "$BEARER_PREFIX${fresh.accessToken}")
                                .build()
                        )
                        if (retry.success) return retry.body
                        // The fresh token was refused too: the request itself is
                        // the problem, so report what the server said about IT.
                        error(retry.serverMessage())
                    }
                    TokenRefresh.Unreachable -> error(OFFLINE_MESSAGE)
                    TokenRefresh.Refused -> error(SESSION_ENDED_MESSAGE)
                    else -> error(STALE_SESSION_MESSAGE)
                }
            }
        }
        error(first.serverMessage())
    }

    private fun parseSession(body: String): Session {
        val json = JSONObject(body)
        val user = json.optJSONObject("user")
        val access = json.getString("access_token")
        return Session(
            accessToken = access,
            refreshToken = json.getString("refresh_token"),
            userId = user?.getString("id") ?: userIdFromAccessToken(access),
            email = user?.optString("email")?.takeIf { it.isNotBlank() },
            factors = parseFactors(user?.optJSONArray("factors")),
            aal = accessTokenAal(access)
        )
    }

    /** The `factors` array GoTrue returns with a user, in the app's own shape. */
    private fun parseFactors(rows: org.json.JSONArray?): List<MfaFactor> {
        if (rows == null) return emptyList()
        return buildList(rows.length()) {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val id = row.optString("id")
                if (id.isBlank()) continue
                add(
                    MfaFactor(
                        id = id,
                        type = row.optString("factor_type").ifBlank { row.optString("type") },
                        status = row.optString("status"),
                        friendlyName = row.optString("friendly_name")
                    )
                )
            }
        }
    }

    /**
     * THE ACCOUNT'S TWO-STEP FACTORS.
     *
     * Asked directly rather than trusted from the token answer: a refresh may
     * not repeat the list, and the owner gate must know whether a verified
     * factor exists before it lets a sign-in finish.
     */
    suspend fun userFactors(accessToken: String): Result<List<MfaFactor>> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val request = requestBuilder("/auth/v1/user", accessToken).get().build()
                parseFactors(JSONObject(executeBody(request)).optJSONArray("factors"))
            }
        }

    /**
     * STARTS A TOTP ENROLLMENT.
     *
     * Supabase answers with an unverified factor, the shared secret and a QR
     * code SVG. Nothing is active until [verifyTotp] accepts a code from the
     * authenticator app.
     */
    suspend fun enrollTotp(accessToken: String): Result<MfaEnrollment> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val body = JSONObject()
                    .put("factor_type", "totp")
                    .put("friendly_name", "Curio owner")
                val request = requestBuilder("/auth/v1/factors", accessToken)
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()
                val json = JSONObject(executeBody(request))
                val factorId = json.optString("id")
                if (factorId.isBlank()) error("The authenticator factor was not created.")
                val totp = json.optJSONObject("totp") ?: JSONObject()
                MfaEnrollment(
                    factorId = factorId,
                    secret = totp.optString("secret"),
                    qrCode = totp.optString("qr_code"),
                    uri = totp.optString("uri")
                )
            }
        }

    /** Prepares a challenge id that [verifyTotp] answers with a code. */
    suspend fun challengeTotp(accessToken: String, factorId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val request = requestBuilder(
                    "/auth/v1/factors/$factorId/challenge",
                    accessToken
                )
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                val challenge = JSONObject(executeBody(request)).optString("id")
                if (challenge.isBlank()) error("The two-step challenge was not created.")
                challenge
            }
        }

    /**
     * Verifies a code and answers the PROMOTED session (`aal2`).
     *
     * This is the session the app actually keeps; the password-only token is
     * held just long enough to prove the code.
     */
    suspend fun verifyTotp(
        accessToken: String,
        factorId: String,
        challengeId: String,
        code: String
    ): Result<Session> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfigured()
            val body = JSONObject()
                .put("challenge_id", challengeId)
                .put("code", code.trim())
            val request = requestBuilder(
                "/auth/v1/factors/$factorId/verify",
                accessToken
            )
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
            parseSession(executeBody(request))
        }
    }

    /** Removes a factor — the owner turning two-step verification off. */
    suspend fun unenrollFactor(accessToken: String, factorId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfigured()
                val request = requestBuilder("/auth/v1/factors/$factorId", accessToken)
                    .delete()
                    .build()
                executeBody(request)
                Unit
            }
        }

    internal fun userIdFromAccessToken(token: String): String {
        val payload = token.split('.').getOrNull(1) ?: error("Invalid Supabase access token")
        val decoded = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return JSONObject(String(decoded, Charsets.UTF_8)).getString("sub")
    }

    /**
     * When the access token stops being accepted, or 0 when its `exp` claim
     * cannot be read. Read without verifying the signature: this is only used
     * to decide WHEN to refresh, never to decide whether a token is valid.
     */
    internal fun accessTokenExpiresAtMillis(token: String): Long = runCatching {
        val payload = token.split('.').getOrNull(1) ?: return@runCatching 0L
        val decoded = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val seconds = JSONObject(String(decoded, Charsets.UTF_8)).optLong("exp")
        if (seconds > 0L) seconds * 1_000L else 0L
    }.getOrDefault(0L)

    /**
     * The token's assurance level (`aal1` / `aal2`), read from its claim.
     *
     * Unverified tokens are never trusted for anything on their own; this only
     * lets the owner gate say whether the code has already been answered.
     */
    internal fun accessTokenAal(token: String): String = runCatching {
        val payload = token.split('.').getOrNull(1) ?: return@runCatching ""
        val decoded = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        JSONObject(String(decoded, Charsets.UTF_8)).optString("aal")
    }.getOrDefault("")

    private fun requireConfigured() {
        check(isConfigured) {
            "Supabase is not configured. Set SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY for the Android build."
        }
    }

    private const val HTTP_UNAUTHORIZED = 401
    private const val BEARER_PREFIX = "Bearer "

    /**
     * The three sentences a refused token can honestly produce. None of them
     * is the server's own jargon ("JWT expired", "invalid claim"): those name
     * the mechanism, not what the member should do about it.
     */
    private const val OFFLINE_MESSAGE = "No connection. Check your network and try again."
    private const val SESSION_ENDED_MESSAGE =
        "Your Curio session ended. Sign in again in Settings → Online mode."
    private const val STALE_SESSION_MESSAGE =
        "That session has expired. Reopen Curio, or sign in again in Settings → Online mode."
}
