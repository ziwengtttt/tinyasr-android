package com.tinyasr.lab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tinyasr.lab.engine.AsrJsonParser
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.engine.VoiceNote
import com.tinyasr.lab.ui.MainUiState
import com.tinyasr.lab.ui.components.copyToClipboard
import com.tinyasr.lab.ui.components.formatDuration
import com.tinyasr.lab.ui.components.shareText
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onCloseNote: () -> Unit,
    onTogglePlay: (VoiceNote) -> Unit,
    onSeekNote: (VoiceNote, Float) -> Unit,
    onRenameNote: (VoiceNote, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onGoRecord: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val notesState = state.notes
    val filtered = remember(notesState.notes, notesState.searchQuery) {
        val q = notesState.searchQuery.trim()
        if (q.isEmpty()) notesState.notes
        else notesState.notes.filter { note ->
            note.title.contains(q, ignoreCase = true) ||
                note.formattedText.contains(q, ignoreCase = true) ||
                ModelCatalog.languageName(note.languageCode).contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = notesState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("搜索转写文本与语音笔记…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (notesState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清除")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Text(
                        text = if (notesState.notes.isEmpty()) "还没有语音笔记" else "没有匹配的笔记",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (notesState.notes.isEmpty()) {
                            "每次录音和分享进来的音频都会自动保存到这里，支持点词跳转播放和离线搜索。"
                        } else {
                            "换个关键词，或者清除搜索条件。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (notesState.notes.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(onClick = onGoRecord) {
                            Icon(Icons.Rounded.Mic, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("开始录音")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.id }) { note ->
                    val isPlayingThis = notesState.playingNoteId == note.id && notesState.isPlaying
                    VoiceNoteCard(
                        note = note,
                        isPlaying = isPlayingThis,
                        onClick = { onOpenNote(note.id) },
                        onTogglePlay = { onTogglePlay(note) }
                    )
                }
            }
        }
    }

    notesState.openedNote?.let { opened ->
        NoteDetailSheet(
            note = opened,
            isPlaying = notesState.playingNoteId == opened.id && notesState.isPlaying,
            playbackPosSec = if (notesState.playingNoteId == opened.id) notesState.playbackPositionSec else 0f,
            playbackDurationSec = if (notesState.playingNoteId == opened.id && notesState.playbackDurationSec > 0f) {
                notesState.playbackDurationSec
            } else {
                opened.audioDurationSec
            },
            onTogglePlay = { onTogglePlay(opened) },
            onSeek = { sec -> onSeekNote(opened, sec) },
            onRename = { newTitle -> onRenameNote(opened, newTitle) },
            onDelete = { onDeleteNote(opened.id) },
            onCopiedMessage = onCopiedMessage,
            onDismiss = onCloseNote
        )
    }
}

@Composable
private fun VoiceNoteCard(
    note: VoiceNote,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlay: () -> Unit
) {
    val dateStr = remember(note.createdAtMs) {
        SimpleDateFormat("M月d日 HH:mm", Locale.getDefault()).format(Date(note.createdAtMs))
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (note.sourceType == "FILE") MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.primaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (note.sourceType == "FILE") Icons.Rounded.AudioFile else Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (note.sourceType == "FILE") MaterialTheme.colorScheme.onTertiaryContainer
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$dateStr • ${formatDuration(note.audioDurationSec)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHighest
                            ) {
                                Text(
                                    text = note.languageCode.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                if (note.audioFilePath != null) {
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "暂停" else "播放"
                        )
                    }
                }
            }

            if (note.formattedText.isNotBlank()) {
                Text(
                    text = note.formattedText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = "（音频中未检测到语音）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NoteDetailSheet(
    note: VoiceNote,
    isPlaying: Boolean,
    playbackPosSec: Float,
    playbackDurationSec: Float,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showRenameDialog by remember { mutableStateOf(false) }
    var draftTitle by remember(note.title) { mutableStateOf(note.title) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = note.title,
                        style = MaterialTheme.typography.titleLarge
                    )
                    val meta = buildString {
                        append(ModelCatalog.languageName(note.languageCode))
                        append(" • ")
                        append(formatDuration(note.audioDurationSec))
                        note.realtimeFactor?.let { rtf ->
                            append(String.format(Locale.US, " • %.1f× 实时", rtf))
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { showRenameDialog = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "重命名笔记")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除笔记",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (note.audioFilePath != null) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledIconButton(
                            onClick = onTogglePlay,
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放"
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            val maxDur = playbackDurationSec.coerceAtLeast(0.1f)
                            Slider(
                                value = playbackPosSec.coerceIn(0f, maxDur),
                                onValueChange = { onSeek(it) },
                                valueRange = 0f..maxDur
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDuration(playbackPosSec),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "点任意词可跳转播放",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatDuration(maxDur),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Synchronized Tap-to-Seek Interactive Transcript
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (note.words.isNotEmpty() && note.audioFilePath != null) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        note.words.forEach { w ->
                            if (w.text.contains('\n')) {
                                Spacer(modifier = Modifier.fillMaxWidth().height(8.dp))
                            } else if (w.text.isNotBlank()) {
                                val isCurrent = playbackPosSec > 0f &&
                                    playbackPosSec >= w.start - 0.05f &&
                                    playbackPosSec <= w.end + 0.15f
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLowest,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSeek(w.start)
                                        }
                                ) {
                                    Text(
                                        text = w.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 18.sp,
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = note.formattedText.ifBlank { "（未检测到语音）" },
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        copyToClipboard(context, note.title, note.formattedText)
                        onCopiedMessage("文本已复制")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制")
                }
                FilledTonalButton(
                    onClick = {
                        copyToClipboard(context, "${note.title}.srt", AsrJsonParser.toSrt(note.words))
                        onCopiedMessage("SRT 字幕已复制")
                    },
                    enabled = note.words.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Subtitles, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("SRT")
                }
                OutlinedButton(
                    onClick = {
                        val md = "# ${note.title}\n\n${note.formattedText}"
                        shareText(context, note.title, md)
                    }
                ) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("重命名笔记") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRename(draftTitle)
                    showRenameDialog = false
                }) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
