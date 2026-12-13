package com.curio.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.data.supabase.OwnerPrompt
import com.curio.app.data.supabase.SupabaseClient
import com.curio.app.features.settings.SettingsOptionCard
import com.curio.app.features.settings.SettingsOptionDivider
import com.curio.app.features.settings.SettingsOptionRow
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import kotlinx.coroutines.launch

/**
 * THE OWNER GATE (v521).
 *
 * Rendered once at the app root, above every screen, because the owner's
 * sign-in can start from two different doors (the sign-in dialog and the
 * account page) and the question must be the same at both. It draws nothing
 * until [OnlineAccount.state] holds an unanswered owner prompt.
 */
@Composable
fun CurioOwnerGate() {
    val state = OnlineAccount.state
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    when (val prompt = state.ownerPrompt) {
        is OwnerPrompt.Takeover -> AlertDialog(
            onDismissRequest = { if (!state.busy) scope.launch { OnlineAccount.cancelOwnerPrompt() } },
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            title = { Text("Owner is signed in elsewhere") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "The owner account can be active on one device at a time. " +
                            "Continuing here signs the other device out the next time it opens Curio.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    state.error?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !state.busy,
                    colors = curioDialogActionButtonColors(),
                    onClick = { scope.launch { OnlineAccount.acceptOwnerTakeover(context) } }
                ) { Text(if (state.busy) "Working…" else "Continue here") }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.busy,
                    colors = curioDialogActionButtonColors(),
                    onClick = { scope.launch { OnlineAccount.cancelOwnerPrompt() } }
                ) { Text("Cancel") }
            }
        )

        is OwnerPrompt.Mfa -> {
            var code by remember(prompt.factorId) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { if (!state.busy) scope.launch { OnlineAccount.cancelOwnerPrompt() } },
                containerColor = curioDialogContainerColor(),
                shape = CurioDialogShape,
                title = { Text("Two-step verification") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Enter the 6-digit code from your authenticator app. " +
                                "The owner account asks for it on a new sign-in.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = code,
                            onValueChange = { typed ->
                                code = typed.filter(Char::isDigit).take(6)
                            },
                            singleLine = true,
                            enabled = !state.busy,
                            label = { Text("Code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )
                        state.error?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = !state.busy && code.length == 6,
                        colors = curioDialogActionButtonColors(),
                        onClick = {
                            scope.launch { OnlineAccount.verifyOwnerCode(context, code) }
                        }
                    ) { Text(if (state.busy) "Verifying…" else "Verify") }
                },
                dismissButton = {
                    TextButton(
                        enabled = !state.busy,
                        colors = curioDialogActionButtonColors(),
                        onClick = { scope.launch { OnlineAccount.cancelOwnerPrompt() } }
                    ) { Text("Cancel") }
                }
            )
        }

        null -> Unit
    }
}

/**
 * TWO-STEP VERIFICATION, on the owner's account page.
 *
 * Off by default: the owner asks for it, and a factor only becomes active after
 * an authenticator app proves it can answer a code. Once it is on, every new
 * password sign-in goes through [CurioOwnerGate] before a session is saved.
 */
@Composable
fun CurioOwnerTwoStepCard(token: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var factors by remember(token) { mutableStateOf<List<SupabaseClient.MfaFactor>>(emptyList()) }
    var enrollOpen by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        scope.launch {
            factors = SupabaseClient.userFactors(token).getOrDefault(emptyList())
        }
    }

    LaunchedEffect(token) { refresh() }
    val factor = factors.firstOrNull { it.verifiedTotp }

    SettingsOptionCard {
        SettingsOptionRow(
            icon = CurioIcons.Lock,
            title = "Two-step verification",
            subtitle = if (factor != null) {
                "On. A code is asked when you sign in on a new device."
            } else {
                "Off. Protect the owner account with an authenticator app."
            },
            onClick = { if (factor == null) enrollOpen = true }
        )
        if (factor != null) {
            SettingsOptionDivider()
            SettingsOptionRow(
                icon = CurioIcons.Close,
                title = "Turn off two-step verification",
                subtitle = "The owner account will need only its password.",
                onClick = { confirmOff = true }
            )
        }
        error?.let { message ->
            SettingsOptionDivider()
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }

    if (enrollOpen) {
        CurioOwnerEnrollDialog(
            token = token,
            onEnrolled = {
                enrollOpen = false
                refresh()
            },
            onDismiss = { enrollOpen = false }
        )
    }

    if (confirmOff && factor != null) {
        AlertDialog(
            onDismissRequest = { if (!busy) confirmOff = false },
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            title = { Text("Turn off two-step verification?") },
            text = {
                Text(
                    text = "The owner account will need only its password to sign in on a new device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    colors = curioDialogActionButtonColors(),
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            SupabaseClient.unenrollFactor(token, factor.id).fold(
                                onSuccess = {
                                    confirmOff = false
                                    refresh()
                                },
                                onFailure = {
                                    error = "Two-step verification could not be turned off."
                                }
                            )
                            busy = false
                        }
                    }
                ) { Text(if (busy) "Working…" else "Turn off") }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    colors = curioDialogActionButtonColors(),
                    onClick = { confirmOff = false }
                ) { Text("Keep it on") }
            }
        )
    }
}

/**
 * The enrollment sheet: the authenticator QR, the typeable secret, and the
 * code that proves the app works before the factor becomes active.
 */
@Composable
private fun CurioOwnerEnrollDialog(
    token: String,
    onEnrolled: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var enrollment by remember { mutableStateOf<SupabaseClient.MfaEnrollment?>(null) }
    var code by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(token) {
        SupabaseClient.enrollTotp(token).fold(
            onSuccess = { enrollment = it },
            onFailure = { error = "Two-step verification could not be started. Try again." }
        )
        loading = false
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = { Text("Set up two-step verification") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Scan this with an authenticator app, then enter the 6-digit code it shows. " +
                        "Curio never sees the secret after it is stored in your app.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                    enrollment != null -> {
                        val setup = enrollment!!
                        // v543 — THE QR WAS THERE, WE JUST REFUSED TO DRAW IT.
                        //
                        // The member: *"the two step verification doe not generate any
                        // code. or qr"*, then, asked what the sheet does show: *"it
                        // shows a code but no qr box or qr"*. Supabase answers
                        // `qr_code` as a DATA URI (`data:image/svg+xml;utf-8,<svg…`),
                        // and this only drew markup that STARTED with `<svg`, so a real
                        // enrollment fell straight through to the secret with no frame
                        // at all. [qrSvgMarkup] unwraps the URI.
                        val qrSvg = remember(setup.qrCode) { qrSvgMarkup(setup.qrCode) }
                        if (qrSvg != null) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.align(Alignment.CenterHorizontally).size(188.dp)
                            ) {
                                CurioSvgPicture(
                                    svg = qrSvg,
                                    contentDescription = "Authenticator QR code",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(8.dp)
                                )
                            }
                        }
                        if (setup.secret.isNotBlank()) {
                            Text(
                                text = "Or enter this key",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SelectionContainer {
                                Text(
                                    text = setup.secret,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { typed -> code = typed.filter(Char::isDigit).take(6) },
                    singleLine = true,
                    enabled = !busy,
                    label = { Text("6-digit code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && enrollment != null && code.length == 6,
                colors = curioDialogActionButtonColors(),
                onClick = {
                    val setup = enrollment ?: return@TextButton
                    busy = true
                    error = null
                    scope.launch {
                        SupabaseClient.challengeTotp(token, setup.factorId).fold(
                            onSuccess = { challenge ->
                                SupabaseClient.verifyTotp(
                                    accessToken = token,
                                    factorId = setup.factorId,
                                    challengeId = challenge,
                                    code = code
                                ).fold(
                                    onSuccess = { session ->
                                        OnlineAccount.adoptVerifiedSession(context, session)
                                        busy = false
                                        onEnrolled()
                                    },
                                    onFailure = {
                                        busy = false
                                        error = "That code was not accepted. Try the current one."
                                    }
                                )
                            },
                            onFailure = {
                                busy = false
                                error = "The code could not be checked. Try again."
                            }
                        )
                    }
                }
            ) { Text(if (busy) "Verifying…" else "Verify") }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                colors = curioDialogActionButtonColors(),
                onClick = onDismiss
            ) { Text("Not now") }
        }
    )
}

/**
 * v543 — THE ENROLLMENT QR, WHATEVER SHAPE IT ARRIVES IN.
 *
 * Supabase documents `totp.qr_code` as an SVG *data URI*
 * (`data:image/svg+xml;utf-8,%3Csvg…`), and older/newer responses may hand back the
 * bare markup. This returns drawable markup for either, or null when the answer
 * carries no QR at all — the secret below the frame is then the only way in, which
 * is why the frame is additive and never blocks enrollment.
 */
private fun qrSvgMarkup(raw: String): String? {
    if (raw.isBlank()) return null
    val body = if (raw.startsWith("data:", ignoreCase = true)) {
        raw.substringAfter(',', "")
    } else {
        raw
    }
    if (body.isBlank()) return null
    // Percent-encoding only: `+` inside an SVG attribute is a plus, not a space,
    // so the decoder is repaired before use.
    val decoded = runCatching {
        java.net.URLDecoder.decode(body.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(body)
    return if (decoded.trimStart().startsWith("<svg", ignoreCase = true)) decoded else null
}
