package com.example.ui.notes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.FirestoreLimits
import com.example.data.firebase.ShiftNote
import com.example.ui.theme.BrushedSteel
import com.example.ui.theme.ForgedCharcoal
import com.example.ui.theme.ForgedObsidian
import com.example.ui.theme.MoltenAmber
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.SteelOutline
import com.example.ui.theme.TextMutedOnDark
import com.example.ui.theme.TextOnDark

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftNotesSheet(
    userDisplayName: String,
    userEmail: String?,
    currentPageUrl: String,
    notesState: ShiftNotesUiState,
    isSaving: Boolean,
    onAddNote: (title: String, note: String?, pageUrl: String) -> Unit,
    onToggleResolved: (noteId: String, resolved: Boolean) -> Unit,
    onDeleteNote: (noteId: String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var titleInput by remember { mutableStateOf("") }
    var detailInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ForgedObsidian,
        contentColor = TextOnDark,
        modifier = Modifier.testTag("shift_notes_sheet"),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                // Account header & sign-out action
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MoltenOrange.copy(alpha = 0.18f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = MoltenOrange,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = userDisplayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextOnDark,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (!userEmail.isNullOrBlank()) {
                                Text(
                                    text = userEmail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMutedOnDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, SteelOutline),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("sign_out_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(R.string.auth_sign_out),
                            tint = MoltenAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.auth_sign_out),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextOnDark,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = SteelOutline.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(R.string.notes_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextOnDark,
                )

                Spacer(modifier = Modifier.height(12.dp))

                val textFieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MoltenOrange,
                    unfocusedBorderColor = SteelOutline,
                    focusedTextColor = TextOnDark,
                    unfocusedTextColor = TextOnDark,
                    focusedLabelColor = MoltenOrange,
                    unfocusedLabelColor = TextMutedOnDark,
                    cursorColor = MoltenOrange,
                )

                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { if (it.length <= FirestoreLimits.MAX_TITLE_LENGTH) titleInput = it },
                    label = { Text(stringResource(R.string.notes_title_label)) },
                    placeholder = { Text(stringResource(R.string.notes_title_placeholder), color = TextMutedOnDark) },
                    singleLine = true,
                    colors = textFieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_title_input"),
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = detailInput,
                    onValueChange = { if (it.length <= FirestoreLimits.MAX_NOTE_LENGTH) detailInput = it },
                    label = { Text(stringResource(R.string.notes_detail_label)) },
                    placeholder = { Text(stringResource(R.string.notes_detail_placeholder), color = TextMutedOnDark) },
                    maxLines = 2,
                    colors = textFieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("note_detail_input"),
                )

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = {
                        val trimmedTitle = titleInput.trim()
                        if (trimmedTitle.isNotEmpty()) {
                            onAddNote(trimmedTitle, detailInput.trim().ifEmpty { null }, currentPageUrl)
                            titleInput = ""
                            detailInput = ""
                        }
                    },
                    enabled = !isSaving && titleInput.trim().isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MoltenOrange,
                        contentColor = Color.White,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_note_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.notes_save_button),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                when (notesState) {
                    ShiftNotesUiState.Loading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                        ) {
                            CircularProgressIndicator(color = MoltenOrange)
                        }
                    }
                    is ShiftNotesUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = notesState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                    is ShiftNotesUiState.Success -> {
                        if (notesState.notes.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = BrushedSteel,
                                border = BorderStroke(1.dp, SteelOutline.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(20.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.notes_empty_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextOnDark,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.notes_empty_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextMutedOnDark,
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .testTag("shift_notes_list"),
                            ) {
                                items(notesState.notes, key = { it.id }) { item ->
                                    ShiftNoteCard(
                                        item = item,
                                        onToggleResolved = { onToggleResolved(item.id, !item.resolved) },
                                        onOpenUrl = { item.pageUrl?.let(onOpenUrl) },
                                        onDelete = { onDeleteNote(item.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShiftNoteCard(
    item: ShiftNote,
    onToggleResolved: () -> Unit,
    onOpenUrl: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = BrushedSteel,
        border = BorderStroke(1.dp, if (item.resolved) MoltenOrange.copy(alpha = 0.45f) else SteelOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("shift_note_card"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            IconButton(
                onClick = onToggleResolved,
                modifier = Modifier.testTag("toggle_note_resolved_button"),
            ) {
                Icon(
                    imageVector = if (item.resolved) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = stringResource(R.string.cd_toggle_resolved),
                    tint = if (item.resolved) MoltenOrange else TextMutedOnDark,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (item.resolved) TextMutedOnDark else TextOnDark,
                    textDecoration = if (item.resolved) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!item.note.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMutedOnDark,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!item.pageUrl.isNullOrBlank()) {
                IconButton(
                    onClick = onOpenUrl,
                    modifier = Modifier.testTag("open_note_url_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInBrowser,
                        contentDescription = stringResource(R.string.cd_open_note_url),
                        tint = MoltenAmber,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_note_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_note),
                    tint = TextMutedOnDark,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
