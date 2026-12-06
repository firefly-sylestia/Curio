package com.curio.app.data.supabase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.json.JSONTokener

/**
 * THE OWNER'S DEVICE LOCK (v521).
 *
 * The database holds one device id for the seeded owner. Claiming it on a new
 * sign-in returns the device that held it before, and the other device signs
 * itself out the next time it checks. This is the client boundary for the two
 * `security definer` functions — a client can never write the table directly.
 */
object OwnerSecurityApi {

    private const val CLAIM = "/rest/v1/rpc/curio_claim_owner_device"
    private const val ACTIVE = "/rest/v1/rpc/curio_owner_device"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /** Claims [deviceId]; answers the PREVIOUS device id (blank when free). */
    suspend fun claimDevice(accessToken: String, deviceId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = JSONObject().put("p_device", deviceId)
                val request = SupabaseClient.requestBuilder(CLAIM, accessToken)
                    .post(body.toString().toRequestBody(jsonMediaType))
                    .build()
                scalar(SupabaseClient.executeBody(request))
            }
        }

    /** The device that currently holds the owner session (blank when none). */
    suspend fun activeDevice(accessToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = SupabaseClient.requestBuilder(ACTIVE, accessToken)
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                scalar(SupabaseClient.executeBody(request))
            }
        }

    /**
     * A PostgREST scalar comes back as a JSON string (`"abc"`), as `null`, or
     * (on some proxies) as a bare string. All three are answered as text.
     */
    private fun scalar(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed == "null") return ""
        return runCatching {
            when (val value = JSONTokener(trimmed).nextValue()) {
                is String -> value
                null -> ""
                else -> value.toString()
            }
        }.getOrDefault(trimmed.trim('"'))
    }
}
