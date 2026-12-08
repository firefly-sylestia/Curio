package com.curio.app.features.community

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.curio.app.ui.components.curioDarkGlow
import com.curio.app.ui.components.isLiquidGlassPillsActive
import com.curio.app.ui.components.liquidGlassCapsule
import com.curio.app.ui.components.liquidglass.CurioGlassWindowBlur
import com.curio.app.ui.theme.CurioIcon
import com.curio.app.ui.theme.CurioIcons
import com.curio.app.ui.theme.curioSheetContainerColor
import com.curio.app.ui.theme.curioSheetMaxWidth

/**
 * v525 — WHAT ARE YOU POSTING? (asked BEFORE the composer opens).
 *
 * The member: *"i hate it … take a totally new style … when tapping post it shows
 * options first instead of a full page from the beginning"*, and, on which
 * options: **photo, note & quote (one door), topic card**.
 *
 * The old flow dropped the member into a 1,400-line page whose FIRST control was a
 * three-way kind rail — a form asking what kind of form to fill in. Now the Post
 * button asks one question in a sheet, in the app's own glass, and the composer
 * opens already knowing the answer: no rail, no picking twice.
 *
 * The three doors are deliberately unequal in weight in the copy, not in size: a
 * photo post and a topic card are the two things people share, and the note door
 * carries quotes too, because a quote IS a note with an author on it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostStartSheet(
    onDismiss: () -> Unit,
    onPhoto: () -> Unit,
    onNote: () -> Unit,
    onTopic: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        sheetMaxWidth = curioSheetMaxWidth(),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = curioSheetContainerColor(MaterialTheme.colorScheme.surface),
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        CurioGlassWindowBlur()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "New post",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Pick what you are sharing. You can change your mind inside.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PostStartDoor(
                    icon = CurioIcons.PhotoLibrary,
                    title = "Photo",
                    body = "One picture, yours, with the pixel look or full quality",
                    onClick = onPhoto
                )
                PostStartDoor(
                    icon = CurioIcons.Note,
                    title = "Note or quote",
                    body = "A few words, or a line worth keeping",
                    onClick = onNote
                )
                PostStartDoor(
                    icon = CurioIcons.AutoAwesome,
                    title = "Topic card",
                    body = "A Curio topic as a share card you can style",
                    onClick = onTopic
                )
            }
        }
    }
}

/**
 * One door in [PostStartSheet] — a full-width glass row: glyph, name, one line.
 * The glass is the same capsule the round Social doors wear, so the sheet and the
 * wall feel like one surface.
 */
@Composable
private fun PostStartDoor(
    icon: String,
    title: String,
    body: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val fill = MaterialTheme.colorScheme.surfaceContainerHigh
    // The sheet is already a glass window (`CurioGlassWindowBlur`), so the rows
    // are plain frosted plates on top of it. Asking a row for its own refraction
    // would sample the very layer it is drawn in — the cyclic render node that
    // crashed the Social page (v260).
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .curioDarkGlow(3.dp, shape)
            .background(fill, shape)
            .clickable(onClickLabel = title, onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        RoundedCornerShape(50)
                    ),
                contentAlignment = Alignment.Center
            ) {
                CurioIcon(
                    name = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 19.dp
                )
            }
            Spacer(Modifier.size(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
