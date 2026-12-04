package com.curio.app.features.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.curio.app.data.AppPreferences
import com.curio.app.data.supabase.OnlineAccount
import com.curio.app.navigation.CurioRoutes
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogContainerColor
import com.curio.app.ui.theme.curioRoseInk

/**
 * THE WALL, AS ONE QUIET ROW ON HOME (v518).
 *
 * The member: *"turn on social page, like show it on home and add like a dialog
 * to login to see"*. So the social page has a door on Home whether or not the
 * Community tab is in the nav — and the door TELLS the truth about why it will
 * not open:
 *
 *  - signed in + Online Mode on -> it opens the wall;
 *  - Online Mode off, or no account -> tapping it opens a dialog that says what
 *    the wall is and offers the one door that fixes it (the Online page).
 *
 * Deliberately NOT a second feed: this row carries no cards, no names and no
 * network read. Home already has enough to load, and a preview here would cost
 * every visit a request for a page nobody asked for yet.
 */
@Composable
internal fun HomeSocialCard(
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val signedIn = OnlineAccount.signedIn
    val onlineMode = AppPreferences.onlineModeEnabledState
    val ready = signedIn && onlineMode
    val accent = curioRoseInk()
    var prompt by remember { mutableStateOf(false) }

    Surface(
        onClick = {
            if (ready) {
                navController.navigate(CurioRoutes.COMMUNITY) { launchSingleTop = true }
            } else {
                prompt = true
            }
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = lerp(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        accent,
                        0.18f
                    ),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CurioIcon(CurioIcons.Chats, null, tint = accent, size = 16.dp)
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "The wall",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    when {
                        ready -> "What everyone is reading, watching and keeping"
                        !onlineMode -> "Turn Online mode on to see it"
                        else -> "Sign in to see it"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (ready) accent else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (ready) MaterialTheme.colorScheme.surface
                else MaterialTheme.colorScheme.onSurfaceVariant
            ) {
                Text(
                    if (ready) "Open" else "Sign in",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }
    }

    if (prompt) {
        AlertDialog(
            onDismissRequest = { prompt = false },
            containerColor = curioDialogContainerColor(),
            shape = CurioDialogShape,
            title = {
                Text(
                    "The wall is behind an account",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            },
            text = {
                Text(
                    if (!onlineMode) {
                        "Curio members post what they are reading, watching and keeping, " +
                            "and talk about it there. Turn Online mode on, sign in, and " +
                            "the wall opens here and in the nav."
                    } else {
                        "Curio members post what they are reading, watching and keeping, " +
                            "and talk about it there. Sign in with your email and the " +
                            "wall opens here and in the nav."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        prompt = false
                        navController.navigate(CurioRoutes.SETTINGS_ONLINE) {
                            launchSingleTop = true
                        }
                    },
                    colors = curioDialogActionButtonColors()
                ) {
                    Text(
                        "Sign in",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { prompt = false },
                    colors = curioDialogActionButtonColors()
                ) {
                    Text("Not now", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }
}
