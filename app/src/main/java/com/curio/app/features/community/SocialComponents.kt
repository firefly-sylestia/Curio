package com.curio.app.features.community

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.curio.app.ui.components.CurioPicture
import com.curio.app.ui.components.CurioTranslatedText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.curio.app.data.supabase.CommunityCard
import com.curio.app.data.supabase.CommunityComment
import com.curio.app.data.supabase.CurioDirectMessage
import com.curio.app.data.supabase.KIND_QUOTE
import com.curio.app.data.supabase.SOCIAL_AVATAR_STYLE_COUNT
import com.curio.app.data.supabase.CurioDmThread
import com.curio.app.data.supabase.CurioFriend
import com.curio.app.data.supabase.CurioFriendRequest
import com.curio.app.data.supabase.CurioPerson
import com.curio.app.data.supabase.KIND_CARD
import com.curio.app.data.supabase.SOCIAL_CACHE_PREFS
import com.curio.app.data.supabase.SocialCache
import com.curio.app.features.personal.personalQuoteDeepColor
import com.curio.app.ui.components.liquidglass.CurioGlassWindowBlur
import com.curio.app.ui.theme.CurioDialogShape
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.FrauncesFontFamily
import com.curio.app.ui.theme.curioAccentInk
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.components.curioPressClickable
import com.curio.app.ui.components.rememberCurioPressSource
import com.curio.app.ui.theme.CurioMotion
import com.curio.app.ui.theme.curioDialogActionButtonColors
import com.curio.app.ui.theme.curioDialogActionColor
import com.curio.app.ui.theme.curioDialogContainerColor
import com.curio.app.ui.theme.curioFillInk
import com.curio.app.ui.theme.isCurioDarkTheme
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * CURIO'S SOCIAL LANGUAGE — the shared kit the wall, Friends, a profile and a
 * conversation are all built from.
 *
 * The rules it encodes, so every social surface agrees without repeating
 * itself:
 *
 *  - **Box cards, not bare rows.** A person, a conversation or an empty state
 *    is a rounded 22dp card with a title line and its own actions, the way the
 *    rest of Curio groups things. Nothing floats untethered on the backdrop.
 *  - **Pills, not text buttons.** An action is a pill with a glyph and a
 *    label (`SocialPill`), so what a tap will do is legible before it is
 *    tapped and the hit target is a real one.
 *  - **Accent means "this is the one".** Exactly one accent-filled pill per
 *    card — the primary move. Everything else is calm surface, and anything
 *    destructive wears the error container rather than the accent.
 */

/** How a [SocialPill] is painted — the only three tones a social action has. */
enum class SocialPillTone { ACCENT, NEUTRAL, DESTRUCTIVE }

/**
 * One pill action: optional glyph + label, filled by [tone].
 *
 * A disabled pill stays in place and dims rather than vanishing, so a row's
 * shape never jumps between states (the old `TextButton`s appeared and
 * disappeared, which is what made "Add" feel like it did nothing).
 */
@Composable
internal fun SocialPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: String? = null,
    tone: SocialPillTone = SocialPillTone.NEUTRAL,
    enabled: Boolean = true
) {
    val dark = isCurioDarkTheme()
    val base = when (tone) {
        SocialPillTone.ACCENT -> curioDialogActionColor()
        SocialPillTone.DESTRUCTIVE -> MaterialTheme.colorScheme.errorContainer
        SocialPillTone.NEUTRAL -> if (dark) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            Color.White.copy(alpha = 0.86f)
        }
    }
    val ink = when (tone) {
        // v412 — the ink ASKS the fill (see [curioFillInk]): dark mode's
        // accent is the bright pale primary, and a hard-coded white vanished
        // on it. Light mode still resolves white, pixel-identical.
        SocialPillTone.ACCENT -> curioFillInk(curioDialogActionColor())
        SocialPillTone.DESTRUCTIVE -> MaterialTheme.colorScheme.error
        SocialPillTone.NEUTRAL -> MaterialTheme.colorScheme.onSurface
    }
    val fill by animateColorAsState(
        targetValue = if (enabled) base else base.copy(alpha = 0.45f),
        animationSpec = tween(CurioMotion.Durations.Quick),
        label = "socialPillFill"
    )
    Surface(
        onClick = { if (enabled) onClick() },
        shape = RoundedCornerShape(50),
        color = fill,
        contentColor = ink,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        ) {
            if (icon != null) {
                CurioIcon(
                    name = icon,
                    contentDescription = null,
                    tint = ink,
                    size = 15.dp
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = ink,
                maxLines = 1
            )
        }
    }
}

/**
 * The social card frame — Curio's raised box: 22dp corners, a frosted fill, a
 * hairline edge and a soft lift in dark mode so the box reads as a surface on
 * the pitch-black theme. Every social surface is one of these.
 */
@Composable
internal fun SocialCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = isCurioDarkTheme()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                if (dark) MaterialTheme.colorScheme.surfaceContainerHigh
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f),
                shape = RoundedCornerShape(22.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

/** A card's own heading: glyph plate + title + one honest line under it. */
@Composable
internal fun SocialCardHeading(
    icon: String,
    title: String,
    subtitle: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            CurioIcon(
                name = icon,
                contentDescription = null,
                tint = curioAccentInk(),
                size = 17.dp
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * What one account is to the reader right now.
 *
 * This is the fix for "adding someone I am already friends with": the pill a
 * row offers is decided by the RELATIONSHIP, not by which list happened to
 * render it, so "Add friend" can never be offered for someone who is already
 * a friend, already asked, or is you.
 */
internal enum class SocialRelation { NONE, OUTGOING, INCOMING, FRIEND, SELF }

/** A round, icon-only action — for the one secondary move in a compact row. */
@Composable
internal fun SocialIconPill(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
    tone: SocialPillTone = SocialPillTone.NEUTRAL
) {
    val dark = isCurioDarkTheme()
    val fill = when (tone) {
        SocialPillTone.ACCENT -> curioDialogActionColor()
        SocialPillTone.DESTRUCTIVE -> MaterialTheme.colorScheme.errorContainer
        SocialPillTone.NEUTRAL -> if (dark) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            Color.White.copy(alpha = 0.86f)
        }
    }
    val ink = when (tone) {
        // v412 — the ink ASKS the fill (see [curioFillInk]).
        SocialPillTone.ACCENT -> curioFillInk(curioDialogActionColor())
        SocialPillTone.DESTRUCTIVE -> MaterialTheme.colorScheme.error
        SocialPillTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(onClick = onClick, shape = CircleShape, color = fill, contentColor = ink) {
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            CurioIcon(
                name = icon,
                contentDescription = contentDescription,
                tint = ink,
                size = 17.dp
            )
        }
    }
}

/**
 * ONE PERSON, as a box card: portrait, name, live @username and the pills that
 * make sense for where the relationship actually stands.
 *
 * Every list that asks something of a person renders them through this — a
 * waiting request, an ask you sent, a search hit — which is why a name, a
 * portrait and a set of actions look and behave the same wherever they
 * appear. The calm, dense lists ([SocialSidebarRow]) deliberately do not use
 * it: a sidebar row is a door, not a set of decisions.
 */
@Composable
internal fun SocialPersonCard(
    person: CurioPerson,
    relation: SocialRelation,
    onOpenProfile: () -> Unit,
    onAdd: () -> Unit,
    onMessage: () -> Unit,
    onRemove: () -> Unit,
    onAccept: () -> Unit = {},
    onDecline: () -> Unit = {}
) {
    SocialCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenProfile)
        ) {
            SocialAvatar(
                seed = blobatarSeed(person.userId, person.username),
                avatarSize = 46.dp,
                online = person.isActiveNow
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = person.label,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "@${person.handle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            CurioIcon(
                name = CurioIcons.ChevronRight,
                contentDescription = "Open ${person.label}'s profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                size = 18.dp
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            when (relation) {
                SocialRelation.FRIEND -> {
                    SocialPill(
                        label = "Message",
                        // v538 — the notes glyph on a Message pill sat beside the
                        // same glyph on the wall's own doors; a message wears the
                        // chat mark.
                        icon = CurioIcons.Chats,
                        tone = SocialPillTone.ACCENT,
                        onClick = onMessage
                    )
                    Spacer(Modifier.weight(1f))
                    SocialIconPill(
                        icon = CurioIcons.Delete,
                        contentDescription = "Remove ${person.label}",
                        tone = SocialPillTone.DESTRUCTIVE,
                        onClick = onRemove
                    )
                }
                SocialRelation.INCOMING -> {
                    SocialPill(
                        label = "Accept",
                        icon = CurioIcons.Check,
                        tone = SocialPillTone.ACCENT,
                        onClick = onAccept
                    )
                    SocialPill(
                        label = "Decline",
                        icon = CurioIcons.Close,
                        onClick = onDecline
                    )
                }
                SocialRelation.OUTGOING -> {
                    SocialPill(
                        label = "Requested",
                        icon = CurioIcons.Check,
                        tone = SocialPillTone.NEUTRAL,
                        onClick = onAdd,
                        enabled = false
                    )
                    Spacer(Modifier.weight(1f))
                    SocialIconPill(
                        icon = CurioIcons.Close,
                        contentDescription = "Cancel the request to ${person.label}",
                        onClick = onRemove
                    )
                }
                SocialRelation.SELF -> {
                    SocialPill(
                        label = "This is you",
                        icon = CurioIcons.Person,
                        onClick = onAdd,
                        enabled = false
                    )
                }
                SocialRelation.NONE -> {
                    // ICON, not a word: adding someone is the one move this row
                    // exists for, and the accent disc says it louder than a
                    // label ever did (the content description keeps it
                    // readable to a screen reader).
                    SocialIconPill(
                        icon = CurioIcons.Add,
                        contentDescription = "Add ${person.label} as a friend",
                        tone = SocialPillTone.ACCENT,
                        onClick = onAdd
                    )
                }
            }
        }
    }
}

/**
 * A card with this device's like MOVED, without waiting for the server.
 *
 * The row holds ONE reaction per person (`community_reactions` is keyed by
 * card + user), so leaving a like takes back a dislike in the same tap — the
 * counts move together, or the pill pair would disagree with the server the
 * moment the call lands. Shared by the wall and a card's own page so both
 * answer a tap at the same speed.
 */
internal fun CommunityCard.toggleLike(): CommunityCard {
    val liking = !likedByMe
    return copy(
        likedByMe = liking,
        likeCount = (likeCount + if (liking) 1 else -1).coerceAtLeast(0),
        dislikedByMe = if (liking) false else dislikedByMe,
        dislikeCount = if (liking && dislikedByMe) (dislikeCount - 1).coerceAtLeast(0)
        else dislikeCount
    )
}

/** [toggleLike]'s twin, for the other pill. */
internal fun CommunityCard.toggleDislike(): CommunityCard {
    val disliking = !dislikedByMe
    return copy(
        dislikedByMe = disliking,
        dislikeCount = (dislikeCount + if (disliking) 1 else -1).coerceAtLeast(0),
        likedByMe = if (disliking) false else likedByMe,
        likeCount = if (disliking && likedByMe) (likeCount - 1).coerceAtLeast(0)
        else likeCount
    )
}

/**
 * v528 — WHEN A POST WAS POSTED, in the words a wall uses.
 *
 * The member: *"add post time with upto 24 hours and then days and then showing
 * date after a week"*. So the label walks one scale and stops:
 *
 *  - under a minute → "now";
 *  - under an hour → "7m";
 *  - under a day → "5h" (this is the 24-hour step);
 *  - under a week → "3d";
 *  - a week or more → the DATE, "4 Nov" — and the year too once it is not this
 *    one, because "4 Nov" with no year on a two-year-old post is a lie by
 *    omission.
 *
 * Deliberately short: it rides beside a handle on one line, so it never says
 * "ago" (the anchor is the present, and every reader knows it) and never spells
 * out "minutes". Replies keep their own "12m ago" wording — see [agoLabel].
 */
internal fun postAgeLabel(millis: Long): String {
    if (millis <= 0L) return ""
    val elapsed = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
    val minutes = elapsed / 60_000L
    val hours = elapsed / 3_600_000L
    val days = elapsed / 86_400_000L
    return when {
        minutes < 1L -> "now"
        hours < 1L -> "${minutes}m"
        hours < 24L -> "${hours}h"
        days < 7L -> "${days}d"
        else -> {
            val posted = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
            val pattern = if (posted.year == LocalDate.now().year) "d MMM" else "d MMM yyyy"
            DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(posted)
        }
    }
}

/**
 * A TEXT POST — the body of a NOTE or a QUOTE.
 *
 * A topic card is art plus words; a note is WORDS, and a quote is words plus
 * who said them. Drawing those through the share-card renderer would put a
 * topic they are not about behind them, so they get this instead: the app's
 * own text surface, sized by what was written, with the credit on its own
 * line for a quote.
 */
@Composable
internal fun SocialTextPost(
    card: CommunityCard,
    /** Null renders the post as a still — the composer's preview step. */
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** v523 — a hold on the words, so the post's page can reveal its own Share. */
    onHold: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.curioPressClickable(pressedScale = 0.99f, onClick = onClick)
                } else {
                    Modifier
                }
            )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // v513 — the picture the poster attached, drawn from the SVG TEXT
            // the server stores. It sits above the words for every kind, so a
            // note, a quote and a topic card all show their picture the same
            // way; a post without one draws nothing at all.
            // v517 — in the picture's OWN shape, not a 180dp band. A square
            // photograph is square on the wall now, a screenshot of a chat
            // stands up, and a panorama runs wide; see [CurioPicture].
            if (card.svg.isNotBlank()) {
                CurioPicture(
                    svg = card.svg,
                    contentDescription = "A picture attached to this post",
                    modifier = Modifier.fillMaxWidth(),
                    // The composer's preview is not a viewer; a posted picture is.
                    fullscreen = onClick != null
                )
            }
            if (card.kind == KIND_QUOTE) {
                // A QUOTE IS ITS OWN THING — see [SocialPullQuote]. The old
                // rendering was the same paragraph as a note with a “— name”
                // line under it, which is not what a quote looks like anywhere.
                SocialPullQuote(
                    words = card.factText,
                    credit = card.byline
                )
                return@Column
            }
            // v521 — the body carries its own quiet Translate door. The words
            // never leave the phone: ML Kit's on-device model does the work.
            // v523 — and on a POST that door is hidden until the words are held
            // (see [CurioTranslatedText]): a row under every post read like a
            // settings screen rather than a wall.
            CurioTranslatedText(
                text = card.factText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                holdToReveal = true,
                onHold = onHold
            )
        }
    }
}

/**
 * A PULL-QUOTE — the shape a quote has in print, used by BOTH the composer's
 * preview and the post on the wall.
 *
 * Two renderings existed and they disagreed: the composer drew a big centred
 * sentence with the credit under it, the wall drew a normal paragraph with a
 * dash. One composable now draws both, so what the writer sees before posting
 * is what the wall shows afterwards — which is the only reason a preview is
 * worth having.
 *
 * What makes it read as a quote rather than a paragraph: a DEEP COFFEE RULE down
 * the left carrying the whole block, an oversized opening mark, the words set
 * in the serif face the app reserves for writing, and the credit attached by a
 * short dash rather than floating under the text as a caption.
 *
 * v389 — AND THE RULE IS COFFEE, NOT THE ACCENT (user request: "in posts the
 * quote uses the same accent of theme instead use deep dark coffee color"). A
 * quotation is somebody else's words: in the member's own accent the rule and
 * the credit read as a highlight someone had selected, and on a rose theme the
 * whole quote went pink. The colour comes from the same helper the journal's own
 * quotes use (see personalQuoteDeepColor), so a quote looks like a quote
 * wherever the app draws one, and it is theme-aware — the deep coffee on a light
 * surface, its milky twin on a dark one.
 *
 * @param placeholder the composer's empty state: the words shown are an
 *   invitation, not somebody's words, so they stay quiet.
 */
@Composable
internal fun SocialPullQuote(
    words: String,
    credit: String,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false
) {
    val accent = personalQuoteDeepColor()
    Row(
        // IntrinsicSize.Min makes the rule exactly as tall as the words beside
        // it — a fixed height would leave the rule hanging past a short quote.
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(2.dp))
                .background(accent.copy(alpha = if (placeholder) 0.35f else 0.85f))
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "\u201C",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Bold,
                    // A tight line height: the mark is a mark, not a line of text
                    // that happens to hold one character.
                    lineHeight = 20.sp
                ),
                color = accent.copy(alpha = if (placeholder) 0.30f else 0.55f)
            )
            if (placeholder) {
                Text(
                    text = words,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FrauncesFontFamily,
                        lineHeight = 30.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // A quote is still a post, so it gets the same Translate door
                // in the quote's own serif face — and the same rule (v523): hidden
                // until the words are held.
                CurioTranslatedText(
                    text = words,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = FrauncesFontFamily,
                        lineHeight = 30.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    holdToReveal = true
                )
            }
            if (credit.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    // The dash that ties the words to their author: short, thick,
                    // in the accent, so the credit reads as part of the quote
                    // instead of a caption somebody added afterwards.
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(1.5.dp)
                            .background(accent.copy(alpha = 0.6f))
                    )
                    Text(
                        text = credit,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = accent
                    )
                }
            }
        }
    }
}

/**
 * ONE DENSE ROW — a portrait, a name, one line under it, an optional stamp, an
 * optional count, and an optional long press.
 *
 * Both social lists are this row: a CONVERSATION (the last line and when) and
 * a CONTACT (their @handle), which is what makes the inbox and the contacts
 * sidebar read as one system rather than two designs. Everything is optional
 * and nothing is inferred — a member with no presence stamp simply has no dot.
 *
 * The row is the tap target, so the whole surface opens the thread or the
 * profile, and a long press is the only place a destructive option lives.
 */
@Composable
internal fun SocialSidebarRow(
    person: CurioPerson,
    subtitle: String,
    onOpen: () -> Unit,
    meta: String? = null,
    badge: Int = 0,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val press = rememberCurioPressSource(pressedScale = 0.985f)
    val unread = badge > 0
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (unread) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
        else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            // Clip BEFORE the indication so the press wash follows the row's
            // 16dp corners instead of washing a square around them.
            .clip(RoundedCornerShape(16.dp))
            .then(press.modifier)
            .combinedClickable(
                interactionSource = press.interactionSource,
                indication = LocalIndication.current,
                onClickLabel = "Open ${person.label}",
                onLongClickLabel = onLongClick?.let { "Options for ${person.label}" },
                onLongClick = onLongClick?.let { action ->
                    {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        action()
                    }
                },
                onClick = onOpen
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            SocialAvatar(
                seed = blobatarSeed(person.userId, person.username),
                avatarSize = 50.dp,
                online = person.isActiveNow
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = person.label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.weight(1f))
                    if (meta != null) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unread) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (unread) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 22.dp)
                        .background(curioDialogActionColor(), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (badge > 9) "9+" else badge.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        // v412 — asks the badge fill, not a fixed white.
                        color = curioFillInk(curioDialogActionColor())
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

/**
 * The letter a contacts sidebar groups by, drawn as a quiet seam rather than a
 * heading — the section is a fact about the list, not a title for it.
 */
@Composable
internal fun SocialLetterHeader(letter: String) {
    Text(
        text = letter,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 2.dp)
    )
}

/**
 * The first letter a person is filed under — `#` when their name has no
 * letter to start with (a handle that begins with a digit or a symbol).
 */
internal fun socialLetterOf(label: String): String =
    label.trim().firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() }?.toString() ?: "#"

/**
 * THE SOCIAL CONFIRMATION — one dialog for every irreversible action in the
 * social layer (removing a friend, taking down a card, deleting a reply,
 * signing out).
 *
 * It exists because the destructive action used to be a single tap on a pill:
 * a remove button that fires on touch is a remove button that eventually fires
 * by accident. The dialog names the actual person or thing in [body] so nobody
 * confirms the wrong thing.
 */
@Composable
internal fun SocialConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    destructive: Boolean = true,
    busy: Boolean = false
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = curioDialogContainerColor(),
        shape = CurioDialogShape,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            CurioGlassWindowBlur()
            TextButton(
                onClick = { if (!busy) onConfirm() },
                colors = if (destructive) {
                    androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                } else {
                    curioDialogActionButtonColors()
                }
            ) {
                Text(
                    text = if (busy) "Working…" else confirmLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = curioDialogActionButtonColors()) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

/** An empty surface that says what the screen is FOR, not just that it is empty. */
@Composable
internal fun SocialEmptyCard(
    icon: String,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null
) {
    SocialCard {
        SocialCardHeading(icon = icon, title = title, subtitle = body)
        action?.invoke()
    }
}

/**
 * The conversation's date rule — "Today", "Yesterday", or a written date.
 * A chat needs the seam between days or a long thread reads as one sitting.
 */
@Composable
internal fun SocialDayDivider(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f))
        )
    }
}

/**
 * `14:32` for today, `Aug 12` for anything older — one short line that never
 * wraps and never pushes the content it sits beside.
 */
internal fun socialStamp(millis: Long): String {
    if (millis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(millis).atZone(zone)
    return if (time.toLocalDate() == LocalDate.now(zone)) {
        time.format(DateTimeFormatter.ofPattern("HH:mm"))
    } else {
        time.format(DateTimeFormatter.ofPattern("MMM d"))
    }
}

/**
 * One line of feedback under a section. An ERROR is a quiet on-surface line
 * with a small warning glyph — never a red slab: bright error ink across a
 * whole card read as a tester build's crash log rather than a sentence for a
 * person.
 */
@Composable
internal fun SocialNote(message: String, isError: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isError) {
            CurioIcon(
                name = CurioIcons.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 14.dp
            )
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The social search field — the same frosted pill as the message composer, so
 * finding a person looks like writing to one. It reports its own busy state in
 * place of a hint line, which keeps the field one line tall.
 */
@Composable
internal fun SocialSearchField(
    value: String,
    placeholder: String,
    busy: Boolean,
    onValueChange: (String) -> Unit
) {
    val dark = isCurioDarkTheme()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                if (dark) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.75f)
                else MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f)
            )
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f),
                shape = RoundedCornerShape(26.dp)
            )
            .padding(horizontal = 16.dp)
    ) {
        CurioIcon(
            name = CurioIcons.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            size = 18.dp
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(curioDialogActionColor()),
            modifier = Modifier.weight(1f)
        ) { inner ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                inner()
            }
        }
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        } else if (value.isNotEmpty()) {
            CurioIcon(
                name = CurioIcons.Close,
                contentDescription = "Clear the search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 17.dp,
                modifier = Modifier.clickable { onValueChange("") }
            )
        }
    }
}

/** `Today` / `Yesterday` / `Aug 12` — the day a message belongs to. */
internal fun socialDayLabel(millis: Long): String {
    if (millis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = LocalDate.now(zone)
    return when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("MMMM d"))
    }
}

/**
 * Curio's reaction palette.
 *
 * A reaction IS an emoji — the character is what the server stores, so a
 * reaction costs a few bytes, renders the same on every device and needs no
 * image of its own. [LEGACY] maps the icon NAMES the first release wrote, so a
 * conversation that already carries reactions keeps showing them instead of
 * going blank after this change.
 */
internal object SocialReactions {
    /**
     * THE ONE-TAP LIKE — the palette's own "Like" entry.
     *
     * It has a name because two places send it without a picker: the double
     * tap in a chat, and the LIKE action on a message notification (v389, user
     * decision — "like" on the shade is the same reaction the chat sends, on
     * the newest message). The palette below refers to it by name, so the two
     * can never drift apart.
     */
    const val LIKE = "👍"

    /** (emoji, what it means) — the order is also the picker's order. */
    val PALETTE: List<Pair<String, String>> = listOf(
        "❤️" to "Love",
        "😂" to "Haha",
        "😮" to "Wow",
        "😢" to "Sad",
        LIKE to "Like",
        "🙏" to "Thanks"
    )

    /** Icon names written by the previous build → the emoji they mean now. */
    private val LEGACY = mapOf(
        "ThumbUp" to "👍",
        "LocalFire" to "🔥",
        "MoodHappy" to "😂",
        "AutoAwesome" to "✨",
        "Star" to "⭐",
        "Lightbulb" to "💡"
    )

    /** What a legacy icon name meant, for its content description. */
    private val LEGACY_LABELS = mapOf(
        "ThumbUp" to "Like",
        "LocalFire" to "On fire",
        "MoodHappy" to "Haha",
        "AutoAwesome" to "Sparkle",
        "Star" to "Starred",
        "Lightbulb" to "Insightful"
    )

    /** The emoji for a stored reaction — a calm fallback when it is empty. */
    fun emojiFor(kind: String): String {
        val trimmed = kind.trim()
        if (trimmed.isEmpty()) return PALETTE.first().first
        if (PALETTE.any { it.first == trimmed }) return trimmed
        return LEGACY[trimmed] ?: trimmed
    }

    /** What a reaction means, for a content description. */
    fun labelFor(kind: String): String {
        val trimmed = kind.trim()
        return PALETTE.firstOrNull { it.first == trimmed }?.second
            ?: LEGACY_LABELS[trimmed]
            ?: "Reaction"
    }
}

/**
 * THE ON-DEVICE MESSAGE CACHE.
 *
 * Why it exists: a thread used to be empty until the network answered, so
 * opening a conversation you had just had showed a blank screen, and losing
 * signal lost the conversation. This keeps the last [CAP] messages of each
 * conversation on the device, so a thread renders instantly and the network
 * only confirms or extends it.
 *
 * ONE FILE PER CONVERSATION ([SocialCache], `thread` kind): writing a thread
 * touches that one small file instead of re-serializing every cached
 * conversation, entries expire after [SocialCache.TTL_THREAD_MS], and the
 * oldest threads are evicted past the kind's ceiling.
 *
 * The server keeps a message for 24 HOURS; this copy is the long-lived one,
 * because what you received is yours to keep (see [SocialCache.TTL_THREAD_MS]).
 * That is why opening a conversation merges the server window into what is
 * already here instead of replacing it. Writing the same conversation again
 * replaces its copy (no growth, no duplicates). Only text is ever kept — the
 * same rule as the online layer.
 */
internal object SocialMessageCache {
    private const val KIND = "thread"
    private const val CAP = 200

    /**
     * The cached conversation with [otherUserId], oldest first. [myUserId] is
     * only used to recompute who said what — never stored, so switching
     * accounts can never mislabel a bubble as "mine".
     */
    fun read(
        context: Context,
        otherUserId: String,
        myUserId: String
    ): List<CurioDirectMessage> {
        if (otherUserId.isBlank()) return emptyList()
        val entry = SocialCache
            .read(context, KIND, otherUserId, SocialCache.TTL_THREAD_MS)
            ?: return emptyList()
        return decode(entry.data, myUserId)
    }

    /** When this conversation was last written (0 when nothing is cached). */
    fun cachedAt(context: Context, otherUserId: String): Long =
        if (otherUserId.isBlank()) 0L
        else SocialCache.read(context, KIND, otherUserId, SocialCache.TTL_THREAD_MS)?.atMillis ?: 0L

    private fun decode(array: JSONArray, myUserId: String): List<CurioDirectMessage> {
        val out = ArrayList<CurioDirectMessage>(array.length())
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index) ?: continue
            val body = row.optString("b")
            if (body.isBlank()) continue
            val senderId = row.optString("s")
            out += CurioDirectMessage(
                id = row.optString("i"),
                senderId = senderId,
                body = body,
                createdAtMillis = row.optLong("t"),
                readAtMillis = row.optLong("r").takeIf { it > 0L },
                // The edit stamp and the quote parent are part of the row, so
                // they are part of the copy: a cached row that dropped them
                // used to shadow the server's own row on the next open, which
                // lost the "edited" marker (and every reply quote) while the
                // words stayed edited.
                editedAtMillis = row.optLong("e").takeIf { it > 0L },
                replyTo = row.optString("p").takeIf { it.isNotBlank() && it != "null" },
                mine = senderId == myUserId
            )
        }
        return out
    }

    /** Replaces the stored copy of one conversation (best-effort, silent). */
    private const val HIDDEN_KIND = "hidden-message"

    /** Message ids hidden only on this signed-in device. No message text is stored here. */
    fun hiddenIds(context: Context, otherUserId: String): Set<String> =
        SocialCache.read(context, HIDDEN_KIND, otherUserId, SocialCache.TTL_THREAD_MS)
            ?.data?.let { rows -> buildSet { for (index in 0 until rows.length()) add(rows.optString(index)) } }
            ?: emptySet()

    fun hide(context: Context, otherUserId: String, messageId: String) {
        val ids = hiddenIds(context, otherUserId).toMutableSet()
        ids += messageId
        SocialCache.write(
            context,
            HIDDEN_KIND,
            otherUserId,
            JSONArray(ids.toList().takeLast(250)),
            SocialCache.TTL_THREAD_MS
        )
    }

    fun write(
        context: Context,
        otherUserId: String,
        messages: List<CurioDirectMessage>
    ) {
        if (otherUserId.isBlank()) return
        val array = JSONArray()
        messages.takeLast(CAP).forEach { message ->
            array.put(
                JSONObject()
                    .put("i", message.id)
                    .put("s", message.senderId)
                    .put("b", message.body)
                    .put("t", message.createdAtMillis)
                    .put("r", message.readAtMillis ?: 0L)
                    .put("e", message.editedAtMillis ?: 0L)
                    .put("p", message.replyTo ?: JSONObject.NULL)
            )
        }
        SocialCache.write(context, KIND, otherUserId, array, SocialCache.TTL_THREAD_MS)
    }

    /**
     * Forgets THIS device's copy of one conversation.
     *
     * "Delete for me" is two things, not one: the server marker that keeps the
     * thread out of the inbox, and the copy this phone holds — leaving the
     * second behind is how a deleted chat keeps opening from its own tile.
     * The hidden-message set goes with it.
     */
    fun forget(context: Context, otherUserId: String) {
        if (otherUserId.isBlank()) return
        SocialCache.forget(context, KIND, otherUserId)
        SocialCache.forget(context, HIDDEN_KIND, otherUserId)
    }

    /**
     * Forgets the prefs blobs the older build wrote. Called once per screen
     * entry and answered by a single key lookup, so a user who upgrades never
     * pays for the previous shape sitting in storage.
     */
    fun migrateIfNeeded(context: Context) {
        runCatching {
            val legacy = context.applicationContext
                .getSharedPreferences(SOCIAL_CACHE_PREFS, Context.MODE_PRIVATE)
            if (legacy.contains("cache_version") || legacy.contains("feed_cards")) {
                legacy.edit().clear().apply()
            }
        }
    }

    /** Forgets every cached conversation (used when signing out). */
    fun clear(context: Context) {
        SocialCache.clear(context)
    }
}

/**
 * THE ON-DEVICE PEOPLE CACHE.
 *
 * Why it exists: a name is the FIRST thing a social surface draws, and every
 * surface used to ask the server for it after composing — so a friend's name
 * landed a beat late and the header wore a placeholder in the meantime. This
 * remembers the last resolved identity of each account (display name,
 * @username, portrait) so a row, a conversation header or a profile can draw
 * the real person on the first frame, and the network only ever REFINES it.
 *
 * One entry per account ([SocialCache], `person` kind) — a warm one is a map
 * lookup, so the first frame after the first open costs nothing. It holds
 * identity and nothing else — no message, no card, no email — and it is
 * cleared with the message cache when the account signs out.
 */
internal object SocialPeopleCache {
    private const val KIND = "person"

    fun read(context: Context, userId: String): CurioPerson? {
        if (userId.isBlank()) return null
        val entry = SocialCache.read(context, KIND, userId, SocialCache.TTL_PERSON_MS)
            ?: return null
        val row = entry.data.optJSONObject(0) ?: return null
        return CurioPerson(
            userId = row.optString("id").takeIf { it.isNotBlank() } ?: userId,
            displayName = row.optString("n"),
            username = row.optString("u"),
            avatarStyle = row.optInt("a", 0).coerceIn(0, SOCIAL_AVATAR_STYLE_COUNT - 1),
            bio = row.optString("b")
        )
    }

    /** Remembers one identity (best-effort — a cache write never fails a screen). */
    fun remember(context: Context, person: CurioPerson) {
        if (person.userId.isBlank()) return
        val array = JSONArray().put(
            JSONObject()
                .put("id", person.userId)
                .put("n", person.displayName)
                .put("u", person.username)
                .put("a", person.avatarStyle)
                .put("b", person.bio)
        )
        SocialCache.write(context, KIND, person.userId, array, SocialCache.TTL_PERSON_MS)
    }

    /** Remembers a whole page of identities in one pass. */
    fun remember(context: Context, people: Collection<CurioPerson>) {
        people.forEach { remember(context, it) }
    }

    /** Forgets every remembered identity (used when signing out). */
    fun clear(context: Context) {
        SocialCache.clear(context)
    }
}

/**
 * THE ON-DEVICE WALL CACHE.
 *
 * Why it exists: the community page was BLANK whenever the first request
 * failed — open the wall on a train and it said nothing at all. This keeps the
 * last page of cards the device actually saw, so opening Community offline
 * shows the wall it last loaded (with the age of that copy stated) instead of
 * an empty screen, and the network replaces it the moment it answers.
 *
 * Text only, like everything else in the social layer, and it is a cache: the
 * server owns the cards. Cards no longer expire (v513), so a cached copy is
 * never dropped for being old — the cache's own TTL decides when it is
 * refetched.
 */
internal object SocialFeedCache {
    private const val KIND = "wall"
    private const val KEY = "wall"
    private const val CAP = 40

    /** The last page of cards this device saw. */
    fun read(context: Context): List<CommunityCard> {
        val entry = SocialCache.read(context, KIND, KEY, SocialCache.TTL_WALL_MS)
            ?: return emptyList()
        val array = entry.data
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val card = fromJson(row)
                // v513 — cards are permanent, so a cached copy is never dropped
                // for being old; the wall's own cache TTL still decides when the
                // copy is refetched.
                add(card)
            }
        }
    }

    /** When the cached page was written (0 when there is nothing cached). */
    fun cachedAt(context: Context): Long =
        SocialCache.read(context, KIND, KEY, SocialCache.TTL_WALL_MS)?.atMillis ?: 0L

    fun write(context: Context, cards: List<CommunityCard>) {
        val array = JSONArray()
        cards.take(CAP).forEach { array.put(toJson(it)) }
        SocialCache.write(context, KIND, KEY, array, SocialCache.TTL_WALL_MS)
    }

    private fun toJson(card: CommunityCard): JSONObject = JSONObject()
        .put("id", card.id)
        .put("author", card.authorId)
        .put("handle", card.authorHandle)
        .put("name", card.authorName)
        .put("dname", card.authorDisplayName)
        .put("avatar", card.authorAvatar)
        .put("kind", card.kind)
        .put("topic", card.topicName)
        .put("cat", card.categoryName)
        .put("glyph", card.categoryGlyph)
        .put("accent", card.accentHex)
        .put("fact", card.factText)
        .put("caption", card.caption)
        .put("style", card.style)
        .put("aspect", card.aspect)
        .put("scale", card.bodyScale.toDouble())
        .put("byline", card.byline)
        .put("svg", card.svg)
        .put("created", card.createdAtMillis)
        .put("expires", card.expiresAtMillis)
        .put("likes", card.likeCount)
        .put("liked", card.likedByMe)
        .put("comments", card.commentCount)
        .put("mine", card.mine)

    private fun fromJson(row: JSONObject): CommunityCard = CommunityCard(
        id = row.optString("id"),
        authorId = row.optString("author"),
        authorHandle = row.optString("handle"),
        authorName = row.optString("name"),
        authorDisplayName = row.optString("dname"),
        authorAvatar = row.optInt("avatar", 0),
        kind = row.optString("kind").ifBlank { KIND_CARD },
        topicName = row.optString("topic"),
        categoryName = row.optString("cat"),
        categoryGlyph = row.optString("glyph"),
        accentHex = row.optString("accent"),
        factText = row.optString("fact"),
        caption = row.optString("caption"),
        style = row.optString("style"),
        aspect = row.optString("aspect"),
        bodyScale = row.optDouble("scale", 1.0).toFloat(),
        byline = row.optString("byline"),
        svg = row.optString("svg"),
        createdAtMillis = row.optLong("created"),
        expiresAtMillis = row.optLong("expires"),
        likeCount = row.optInt("likes"),
        likedByMe = row.optBoolean("liked"),
        commentCount = row.optInt("comments"),
        mine = row.optBoolean("mine")
    )
}

/**
 * THE ON-DEVICE INBOX CACHE — the thread list and the pending requests.
 *
 * Why it exists: Friends opened on a spinner. The inbox is two network reads
 * (conversations + requests) plus one identity resolution per counterpart, so
 * the list and its unread badges always landed a beat after the screen did.
 * The last inbox the device actually saw now draws the first frame, and the
 * network only refines it — including the unread counts, so a message that
 * arrived while the app was closed is already badged when Friends opens.
 *
 * One entry (`inbox` kind), 12-hour lifetime: friend state changes far more
 * slowly than a conversation does, and the live tick still replaces it.
 */
internal object SocialInboxCache {
    private const val KIND = "inbox"
    private const val KEY = "inbox"
    private const val CAP = 60

    /**
     * One cached inbox: the conversations, the pending requests and the
     * friends list, plus the moment it was written.
     */
    class Snapshot(
        val threads: List<CurioDmThread>,
        val requests: List<CurioFriendRequest>,
        val friends: List<CurioFriend>,
        val atMillis: Long
    )

    fun read(context: Context): Snapshot? {
        val entry = SocialCache.read(context, KIND, KEY, SocialCache.TTL_INBOX_MS) ?: return null
        val row = entry.data.optJSONObject(0) ?: return null
        return Snapshot(
            threads = threadsOf(row.optJSONArray("t")),
            requests = requestsOf(row.optJSONArray("r")),
            friends = friendsOf(row.optJSONArray("f")),
            atMillis = entry.atMillis
        )
    }

    /**
     * Replaces ONLY the conversation half of the snapshot.
     *
     * The inbox and the chats list are two screens over one stored snapshot,
     * and each one owns its own half: a chat deleted on the chats screen must
     * not blank the friends list the other screen wrote.
     */
    fun replaceThreads(context: Context, threads: List<CurioDmThread>) {
        val previous = read(context)
        write(context, threads, previous?.requests.orEmpty(), previous?.friends.orEmpty())
    }

    /** [replaceThreads]' twin, for the contacts half. */
    fun replaceContacts(
        context: Context,
        requests: List<CurioFriendRequest>,
        friends: List<CurioFriend>
    ) {
        val previous = read(context)
        write(context, previous?.threads.orEmpty(), requests, friends)
    }

    fun write(
        context: Context,
        threads: List<CurioDmThread>,
        requests: List<CurioFriendRequest>,
        friends: List<CurioFriend>
    ) {
        val threadRows = JSONArray()
        threads.take(CAP).forEach { thread ->
            threadRows.put(
                JSONObject()
                    .put("p", personJson(thread.person))
                    .put("v", thread.preview)
                    .put("a", thread.lastAtMillis)
                    .put("u", thread.unread)
            )
        }
        val requestRows = JSONArray()
        requests.take(CAP).forEach { request ->
            requestRows.put(
                JSONObject()
                    .put("i", request.id)
                    .put("p", personJson(request.person))
                    .put("in", request.incoming)
                    .put("a", request.createdAtMillis)
            )
        }
        val friendRows = JSONArray()
        friends.take(CAP).forEach { friend ->
            friendRows.put(
                JSONObject()
                    .put("i", friend.requestId)
                    .put("p", personJson(friend.person))
                    .put("a", friend.sinceMillis)
            )
        }
        val payload = JSONArray().put(
            JSONObject()
                .put("t", threadRows)
                .put("r", requestRows)
                .put("f", friendRows)
        )
        SocialCache.write(context, KIND, KEY, payload, SocialCache.TTL_INBOX_MS)
    }

    private fun friendsOf(array: JSONArray?): List<CurioFriend> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val person = personOf(row.optJSONObject("p")) ?: continue
                add(
                    CurioFriend(
                        requestId = row.optString("i"),
                        person = person,
                        sinceMillis = row.optLong("a")
                    )
                )
            }
        }
    }

    private fun threadsOf(array: JSONArray?): List<CurioDmThread> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val person = personOf(row.optJSONObject("p")) ?: continue
                add(
                    CurioDmThread(
                        person = person,
                        preview = row.optString("v"),
                        lastAtMillis = row.optLong("a"),
                        unread = row.optInt("u")
                    )
                )
            }
        }
    }

    private fun requestsOf(array: JSONArray?): List<CurioFriendRequest> {
        if (array == null) return emptyList()
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val person = personOf(row.optJSONObject("p")) ?: continue
                add(
                    CurioFriendRequest(
                        id = row.optString("i"),
                        person = person,
                        incoming = row.optBoolean("in"),
                        createdAtMillis = row.optLong("a")
                    )
                )
            }
        }
    }

    private fun personJson(person: CurioPerson): JSONObject = JSONObject()
        .put("id", person.userId)
        .put("n", person.displayName)
        .put("u", person.username)
        .put("a", person.avatarStyle)
        .put("b", person.bio)

    private fun personOf(row: JSONObject?): CurioPerson? {
        if (row == null) return null
        val id = row.optString("id")
        if (id.isBlank()) return null
        return CurioPerson(
            userId = id,
            displayName = row.optString("n"),
            username = row.optString("u"),
            avatarStyle = row.optInt("a", 0).coerceIn(0, SOCIAL_AVATAR_STYLE_COUNT - 1),
            bio = row.optString("b")
        )
    }
}

/**
 * THE ON-DEVICE REPLIES CACHE — one card's replies.
 *
 * Why it exists: the replies sheet opened empty and filled in a beat later,
 * so a card you had already opened looked like it had lost its replies. One
 * entry per card (`comments` kind, 60-minute lifetime — the shortest of the
 * caches, because replies are the part of the wall that actually moves).
 *
 * Like a thread's copy, "mine" is never stored: it is recomputed from the
 * signed-in id on read, so switching accounts can never offer you a delete
 * pill on somebody else's reply.
 */
internal object SocialCommentsCache {
    private const val KIND = "comments"

    /**
     * How many replies one card's entry keeps. Sized to the thread read
     * ([CommunityApi.comments] asks for the newest 200), so a cached thread is
     * the same thread the network would draw — a smaller cap silently dropped
     * the newest replies of a busy card on the first frame.
     */
    private const val CAP = 200

    fun read(context: Context, cardId: String, myUserId: String?): List<CommunityComment> {
        if (cardId.isBlank()) return emptyList()
        val entry = SocialCache.read(context, KIND, cardId, SocialCache.TTL_COMMENTS_MS)
            ?: return emptyList()
        val array = entry.data
        return buildList(array.length()) {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val body = row.optString("b")
                if (body.isBlank()) continue
                val authorId = row.optString("aid")
                add(
                    CommunityComment(
                        id = row.optString("id"),
                        authorId = authorId,
                        authorHandle = row.optString("h"),
                        authorName = row.optString("n"),
                        authorDisplayName = row.optString("dn"),
                        authorAvatar = row.optInt("av", 0)
                            .coerceIn(0, SOCIAL_AVATAR_STYLE_COUNT - 1),
                        body = body,
                        parentId = row.optString("p").takeIf { it.isNotBlank() },
                        createdAtMillis = row.optLong("t"),
                        // The edit stamp is part of the row: dropping it made an
                        // edited reply lose its "edited" mark the moment the
                        // cached copy drew it.
                        editedAtMillis = row.optLong("e").takeIf { it > 0L },
                        mine = myUserId != null && authorId == myUserId,
                        likes = row.optInt("l", 0),
                        // The heart's MINE flag is the one field a cached row
                        // cannot re-derive (a reply's author id says nothing
                        // about who hearted it), so it is stored as the last
                        // state seen for this device's account. It is only ever
                        // a FIRST FRAME: the network read that follows replaces
                        // the row, and a heart is idempotent on the wire.
                        likedByMe = myUserId != null && row.optBoolean("lm", false)
                    )
                )
            }
        }
    }

    fun write(context: Context, cardId: String, comments: List<CommunityComment>) {
        if (cardId.isBlank()) return
        val array = JSONArray()
        comments.takeLast(CAP).forEach { comment ->
            array.put(
                JSONObject()
                    .put("id", comment.id)
                    .put("aid", comment.authorId)
                    .put("h", comment.authorHandle)
                    .put("n", comment.authorName)
                    .put("dn", comment.authorDisplayName)
                    .put("av", comment.authorAvatar)
                    .put("b", comment.body)
                    .put("p", comment.parentId ?: "")
                    .put("t", comment.createdAtMillis)
                    .put("e", comment.editedAtMillis ?: 0L)
                    .put("l", comment.likes)
                    .put("lm", comment.likedByMe)
            )
        }
        SocialCache.write(context, KIND, cardId, array, SocialCache.TTL_COMMENTS_MS)
    }
}
